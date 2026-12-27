package com.manyi.lianzhouftp.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.manyi.lianzhouftp.AppCore
import com.manyi.lianzhouftp.R
import com.manyi.lianzhouftp.data.model.Account
import com.manyi.lianzhouftp.data.model.FileKind
import com.manyi.lianzhouftp.data.model.RemoteEntry
import com.manyi.lianzhouftp.data.model.ServerAddress
import com.manyi.lianzhouftp.data.model.SortMode
import com.manyi.lianzhouftp.net.FtpErrors
import com.manyi.lianzhouftp.net.FtpSession
import com.manyi.lianzhouftp.net.RemotePath
import com.manyi.lianzhouftp.service.TransferService
import com.manyi.lianzhouftp.ui.design.BaseActivity
import com.manyi.lianzhouftp.ui.design.WeilianDialogs
import com.manyi.lianzhouftp.ui.design.card
import com.manyi.lianzhouftp.ui.design.color
import com.manyi.lianzhouftp.ui.design.colorState
import com.manyi.lianzhouftp.ui.design.dp
import com.manyi.lianzhouftp.ui.design.iconButton
import com.manyi.lianzhouftp.ui.design.image
import com.manyi.lianzhouftp.ui.design.outlineButton
import com.manyi.lianzhouftp.ui.design.primaryButton
import com.manyi.lianzhouftp.ui.design.rippleBg
import com.manyi.lianzhouftp.ui.design.roundedBg
import com.manyi.lianzhouftp.ui.design.textButton
import com.manyi.lianzhouftp.ui.design.textView
import com.manyi.lianzhouftp.ui.design.tag
import com.manyi.lianzhouftp.ui.design.visible
import com.manyi.lianzhouftp.ui.widget.FileTypeIconView
import com.manyi.lianzhouftp.util.Formatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class BrowserActivity : BaseActivity() {
    private var accountId: String = ""
    private var addressId: String = ""
    private var account: Account? = null
    private var address: ServerAddress? = null
    private var currentPath: String = "/"
    private var entries: List<RemoteEntry> = emptyList()
    private var selected = linkedSetOf<String>()
    private var loadJob: Job? = null
    private var generation = 0
    private var session: FtpSession? = null
    private var sessionKey = ""
    private var pendingDownloads: List<RemoteEntry> = emptyList()

    private lateinit var titleView: android.widget.TextView
    private lateinit var addressChip: LinearLayout
    private lateinit var addressChipText: android.widget.TextView
    private lateinit var breadcrumbBox: LinearLayout
    private lateinit var itemCountView: android.widget.TextView
    private lateinit var selectionBar: LinearLayout
    private lateinit var selectionCount: android.widget.TextView
    private lateinit var selectAllButton: com.google.android.material.button.MaterialButton
    private lateinit var downloadSelectedButton: com.google.android.material.button.MaterialButton
    private lateinit var stateHost: FrameLayout
    private lateinit var listView: RecyclerView
    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var adapter: FileListAdapter
    private lateinit var contentHost: FrameLayout

    private val uploadLauncher = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (!uris.isNullOrEmpty()) uploadFiles(uris)
    }
    private val storageLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val pending = pendingDownloads
        pendingDownloads = emptyList()
        if (granted) enqueueInternal(pending) else toast(getString(R.string.permission_storage))
    }
    private val notificationLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppCore.init(this)
        accountId = intent.getStringExtra("account_id").orEmpty()
        addressId = intent.getStringExtra("address_id").orEmpty()
        val requestedPath = intent.getStringExtra("path")
        val acc = AppCore.accounts.get(accountId)
        if (acc == null) {
            toast("账号不存在")
            finish()
            return
        }
        account = acc
        address = acc.addresses.firstOrNull { it.id == addressId } ?: acc.activeAddress
        addressId = address?.id.orEmpty()
        val base = address?.basePath ?: "/"
        currentPath = RemotePath.normalize(requestedPath ?: address?.lastPath ?: base)
        if (!RemotePath.isSameOrInside(currentPath, base)) currentPath = base

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(R.color.weilian_background))
        }
        root.addView(buildTopBar())
        root.addView(buildBreadcrumbRow())
        selectionBar = buildSelectionBar()
        root.addView(selectionBar)
        contentHost = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        swipe = SwipeRefreshLayout(this).apply {
            setColorSchemeColors(color(R.color.weilian_primary), color(R.color.weilian_secondary))
            setProgressBackgroundColorSchemeColor(color(R.color.weilian_surface))
            setOnRefreshListener { load(currentPath, showLoading = false) }
        }
        listView = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@BrowserActivity)
            clipToPadding = false
            setPadding(dp(6), dp(4), dp(6), dp(16))
        }
        adapter = FileListAdapter(
            context = this,
            isSelected = { entry -> entry.path in selected },
            onClick = { entry -> onEntryClick(entry) },
            onLongClick = { entry -> onEntryLongClick(entry) },
            onMore = { entry -> showEntryMenu(entry) },
        )
        listView.adapter = adapter
        swipe.addView(listView, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        contentHost.addView(swipe, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        stateHost = FrameLayout(this).apply {
            visibility = View.GONE
            isClickable = true
        }
        contentHost.addView(stateHost, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(contentHost)
        setContentView(root)
        updateHeader()
        load(currentPath, showLoading = true)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = handleBack()
        })
    }

    override fun onResume() {
        super.onResume()
        val latest = AppCore.accounts.get(accountId) ?: run {
            finish()
            return
        }
        val previousVersion = account?.updatedAt
        var needsReload = false
        account = latest
        val newAddress = latest.addresses.firstOrNull { it.id == addressId } ?: latest.activeAddress
        if (newAddress == null) {
            finish()
            return
        }
        if (newAddress.id != addressId) {
            addressId = newAddress.id
            currentPath = newAddress.lastPath.ifBlank { newAddress.basePath }
            session?.close()
            session = null
            needsReload = true
        }
        address = newAddress
        if (!RemotePath.isSameOrInside(currentPath, address!!.basePath)) currentPath = address!!.basePath
        if (previousVersion != latest.updatedAt) {
            session?.close()
            session = null
            needsReload = true
        }
        if (needsReload) {
            updateHeader()
            load(currentPath, showLoading = false)
        } else {
            updateHeader()
            updateBreadcrumb()
        }
    }

    override fun onDestroy() {
        loadJob?.cancel()
        session?.close()
        session = null
        super.onDestroy()
    }

    private fun buildTopBar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(5))
            setBackgroundColor(color(R.color.weilian_background))
        }
        val back = iconButton(R.drawable.ic_back, R.color.weilian_on_surface, background = false)
        back.setOnClickListener { handleBack() }
        bar.addView(back)
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), 0, dp(4), 0)
        }
        titleView = textView("", 17f, R.color.weilian_on_surface, true).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setOnClickListener { showAccountSheet() }
        }
        titles.addView(titleView)
        addressChip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rippleBg(color(R.color.weilian_surface_variant), 9f, 0x14000000)
            setPadding(dp(7), dp(3), dp(7), dp(3))
            isClickable = true
            setOnClickListener { showAddressSheet() }
        }
        addressChip.addView(image(R.drawable.ic_link, 12, R.color.weilian_on_surface_variant))
        addressChipText = textView("", 10.5f, R.color.weilian_on_surface_variant).apply {
            setPadding(dp(4), 0, 0, 0)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        addressChip.addView(addressChipText)
        titles.addView(addressChip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
        })
        bar.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val more = iconButton(R.drawable.ic_more, R.color.weilian_on_surface_variant, background = false)
        more.setOnClickListener { showBrowserMenu() }
        bar.addView(more)
        return bar
    }

    private fun buildBreadcrumbRow(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(14), dp(5))
        }
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        breadcrumbBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        scroll.addView(breadcrumbBox)
        row.addView(scroll)
        itemCountView = textView("", 10.5f, R.color.weilian_icon_muted).apply {
            gravity = Gravity.END
            setPadding(dp(8), 0, 0, 0)
        }
        row.addView(itemCountView)
        return row
    }

    private fun buildSelectionBar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(color(R.color.weilian_primary_container), 16f)
            setPadding(dp(10), dp(5), dp(6), dp(5))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(14); marginEnd = dp(14); bottomMargin = dp(5)
            }
        }
        selectionCount = textView("", 11.5f, R.color.weilian_on_primary_container, true)
        bar.addView(selectionCount, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        selectAllButton = textButton("全选", R.color.weilian_on_primary_container)
        selectAllButton.textSize = 11.5f
        selectAllButton.setOnClickListener { toggleSelectAll() }
        bar.addView(selectAllButton)
        downloadSelectedButton = primaryButton("下载")
        downloadSelectedButton.textSize = 11.5f
        downloadSelectedButton.minHeight = dp(34)
        downloadSelectedButton.minimumHeight = dp(34)
        downloadSelectedButton.setPadding(dp(12), 0, dp(12), 0)
        downloadSelectedButton.setOnClickListener { enqueueDownloads(selectedEntries()) }
        bar.addView(downloadSelectedButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(4)
        })
        val delete = textButton("删除", R.color.weilian_error)
        delete.textSize = 11.5f
        delete.setOnClickListener { confirmDelete(selectedEntries()) }
        bar.addView(delete)
        val close = iconButton(R.drawable.ic_close, R.color.weilian_on_primary_container, background = false)
        close.layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
        close.setOnClickListener { clearSelection() }
        bar.addView(close)
        return bar
    }

    private fun updateHeader() {
        val acc = account ?: return
        val addr = address
        titleView.text = acc.safeName
        if (addr != null) {
            addressChipText.text = "${addr.protocol.label} · ${addr.host}:${addr.port}"
            addressChip.visible(true)
        } else {
            addressChipText.text = "未配置地址"
            addressChip.visible(false)
        }
        updateBreadcrumb()
    }

    private fun updateBreadcrumb() {
        if (!::breadcrumbBox.isInitialized) return
        breadcrumbBox.removeAllViews()
        val addr = address ?: return
        val base = RemotePath.normalize(addr.basePath.ifBlank { "/" })
        val rootLabel = if (base == "/") "根" else RemotePath.name(base).ifBlank { "根" }
        breadcrumbBox.addView(breadcrumbChip(rootLabel, base, currentPath == base))
        val currentSegments = RemotePath.segments(currentPath, base)
        var path = base
        currentSegments.forEach { segment ->
            path = RemotePath.child(path, segment)
            breadcrumbBox.addView(textView("/", 12f, R.color.weilian_icon_muted).apply {
                setPadding(dp(2), 0, dp(2), 0)
            })
            breadcrumbBox.addView(breadcrumbChip(segment, path, path == currentPath))
        }
        val visibleCount = entries.count { AppCore.settings.showHidden || !it.name.startsWith(".") }
        itemCountView.text = if (visibleCount > 0) "$visibleCount" else ""
    }

    private fun breadcrumbChip(label: String, path: String, current: Boolean): View =
        textView(label, 11f, if (current) R.color.weilian_primary else R.color.weilian_on_surface_variant, current).apply {
            setPadding(dp(7), dp(4), dp(7), dp(4))
            background = if (current) roundedBg(color(R.color.weilian_primary_container), 8f)
            else rippleBg(android.graphics.Color.TRANSPARENT, 8f, 0x12000000)
            isClickable = true
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setOnClickListener {
                if (path != currentPath) {
                    clearSelection()
                    load(path, showLoading = true)
                }
            }
        }

    private fun load(path: String, showLoading: Boolean) {
        val acc = account ?: return
        val addr = address ?: return
        val base = RemotePath.normalize(addr.basePath.ifBlank { "/" })
        currentPath = RemotePath.normalize(path)
        if (!RemotePath.isSameOrInside(currentPath, base)) currentPath = base
        generation++
        val gen = generation
        clearSelection()
        updateBreadcrumb()
        if (showLoading) showLoadingState() else swipe.isRefreshing = true
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            try {
                val list = withContext(Dispatchers.IO) {
                    val ftp = sessionFor(acc, addr)
                    ftp.list(currentPath)
                }
                if (gen != generation) return@launch
                entries = list
                applyFilterAndSort()
                swipe.isRefreshing = false
                withContext(Dispatchers.IO) {
                    AppCore.accounts.touch(acc.id, addr.id, currentPath)
                }
                account = AppCore.accounts.get(acc.id) ?: account
                updateBreadcrumb()
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                if (gen == generation) {
                    swipe.isRefreshing = false
                    showErrorState(t)
                }
            }
        }
    }

    private fun sessionFor(acc: Account, addr: ServerAddress): FtpSession {
        val key = "${acc.id}:${addr.id}:${acc.username.hashCode()}:${acc.password.hashCode()}"
        val existing = session
        if (existing != null && sessionKey == key) return existing
        existing?.close()
        return FtpSession(acc, addr, AppCore.settings.timeoutSeconds * 1000).also {
            session = it
            sessionKey = key
        }
    }

    private fun applyFilterAndSort() {
        val filtered = entries.filter { AppCore.settings.showHidden || !it.name.startsWith(".") }
        val mode = AppCore.settings.sortMode
        val asc = AppCore.settings.sortAscending
        val sorted = filtered.sortedWith { a, b ->
            if (a.isDirectory != b.isDirectory) {
                if (a.isDirectory) -1 else 1
            } else {
                val result = when (mode) {
                    SortMode.NAME -> a.name.lowercase(Locale.getDefault()).compareTo(b.name.lowercase(Locale.getDefault()))
                    SortMode.SIZE -> a.size.compareTo(b.size)
                    SortMode.DATE -> a.modified.compareTo(b.modified)
                }
                if (asc) result else -result
            }
        }
        adapter.selectionMode = selected.isNotEmpty()
        adapter.submitList(sorted)
        itemCountView.text = if (sorted.isEmpty()) "" else "${sorted.size}"
        if (sorted.isEmpty()) showEmptyState() else hideState()
        updateSelectionUi()
    }

    private fun onEntryClick(entry: RemoteEntry) {
        if (selected.isNotEmpty()) {
            toggleSelection(entry)
            return
        }
        if (entry.isDirectory) load(entry.path, showLoading = true) else preview(entry)
    }

    private fun onEntryLongClick(entry: RemoteEntry) {
        listView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        if (selected.isEmpty()) {
            selected.add(entry.path)
            updateSelectionUi()
        } else {
            toggleSelection(entry)
        }
    }

    private fun toggleSelection(entry: RemoteEntry) {
        if (!selected.add(entry.path)) selected.remove(entry.path)
        updateSelectionUi()
    }

    private fun updateSelectionUi() {
        val count = selected.size
        selectionBar.visible(count > 0)
        adapter.selectionMode = count > 0
        adapter.notifyDataSetChanged()
        if (count == 0) return
        selectionCount.text = getString(R.string.selected_count, count)
        val visible = entries.filter { AppCore.settings.showHidden || !it.name.startsWith(".") }
        val allSelected = visible.isNotEmpty() && visible.all { it.path in selected }
        selectAllButton.text = if (allSelected) getString(R.string.deselect_all) else getString(R.string.select_all)
        downloadSelectedButton.text = "下载 $count"
    }

    private fun toggleSelectAll() {
        val visible = entries.filter { AppCore.settings.showHidden || !it.name.startsWith(".") }
        if (visible.isNotEmpty() && visible.all { it.path in selected }) {
            selected.removeAll(visible.map { it.path }.toSet())
        } else {
            visible.forEach { selected.add(it.path) }
        }
        updateSelectionUi()
    }

    private fun clearSelection() {
        if (selected.isEmpty()) return
        selected.clear()
        updateSelectionUi()
    }

    private fun selectedEntries(): List<RemoteEntry> =
        entries.filter { it.path in selected }

    private fun showEntryMenu(entry: RemoteEntry) {
        val items = mutableListOf<WeilianDialogs.SheetItem>()
        items.add(
            WeilianDialogs.SheetItem(
                if (entry.isDirectory) "打开文件夹" else "预览",
                entry.path,
                if (entry.isDirectory) R.drawable.ic_folder else R.drawable.ic_file,
                onClick = { if (entry.isDirectory) load(entry.path, true) else preview(entry) },
            )
        )
        items.add(
            WeilianDialogs.SheetItem(
                if (entry.isDirectory) "下载文件夹" else "下载",
                if (entry.isDirectory) "递归下载，保留目录结构" else Formatters.size(entry.size),
                R.drawable.ic_download,
                onClick = { enqueueDownloads(listOf(entry)) },
            )
        )
        items.add(
            WeilianDialogs.SheetItem("重命名", "", R.drawable.ic_edit, onClick = { renameEntry(entry) })
        )
        items.add(
            WeilianDialogs.SheetItem("删除", "不可恢复", R.drawable.ic_delete, danger = true, onClick = { confirmDelete(listOf(entry)) })
        )
        items.add(
            WeilianDialogs.SheetItem("详情", "大小、时间与完整路径", R.drawable.ic_info, onClick = { showDetails(entry) })
        )
        WeilianDialogs.showSheet(this, entry.name, entry.path, items)
    }

    private fun preview(entry: RemoteEntry) {
        startActivity(
            Intent(this, PreviewActivity::class.java).apply {
                putExtra("account_id", accountId)
                putExtra("address_id", addressId)
                putExtra("path", entry.path)
                putExtra("name", entry.name)
                putExtra("size", entry.size)
            }
        )
    }

    private fun showDetails(entry: RemoteEntry) {
        val details = buildString {
            append(getString(R.string.name)).append("：").append(entry.name).append("\n")
            append(getString(R.string.path)).append("：").append(entry.path).append("\n")
            append(getString(R.string.type)).append("：").append(entry.kind.label).append("\n")
            append(getString(R.string.size)).append("：").append(if (entry.isDirectory) "—" else Formatters.size(entry.size)).append("\n")
            append(getString(R.string.modified)).append("：").append(Formatters.date(entry.modified))
            if (entry.isSymlink) append("\n链接：是")
        }
        WeilianDialogs.message(this, getString(R.string.file_details), details)
    }

    private fun showBrowserMenu() {
        WeilianDialogs.showSheet(
            this,
            account?.safeName ?: "浏览",
            currentPath,
            listOf(
                WeilianDialogs.SheetItem(getString(R.string.refresh), "重新读取当前目录", R.drawable.ic_refresh, onClick = { load(currentPath, true) }),
                WeilianDialogs.SheetItem(getString(R.string.new_folder), "在当前目录创建", R.drawable.ic_new_folder, onClick = { promptNewFolder() }),
                WeilianDialogs.SheetItem(getString(R.string.upload), "从手机选择文件", R.drawable.ic_upload, onClick = { uploadLauncher.launch(arrayOf("*/*")) }),
                WeilianDialogs.SheetItem(getString(R.string.sort), "文件夹始终排在前面", R.drawable.ic_sort, onClick = { showSortSheet() }),
                WeilianDialogs.SheetItem(
                    if (AppCore.settings.showHidden) "隐藏隐藏文件" else "显示隐藏文件",
                    "以 . 开头的文件",
                    if (AppCore.settings.showHidden) R.drawable.ic_eye_off else R.drawable.ic_eye,
                    onClick = {
                        AppCore.settings.showHidden = !AppCore.settings.showHidden
                        applyFilterAndSort()
                    },
                ),
                WeilianDialogs.SheetItem(getString(R.string.account_settings), account?.username.orEmpty(), R.drawable.ic_edit, onClick = { openAccountSettings() }),
                WeilianDialogs.SheetItem(getString(R.string.switch_account), "多账号快速切换", R.drawable.ic_accounts, onClick = { showAccountSheet() }),
                WeilianDialogs.SheetItem(getString(R.string.switch_address), "${account?.addressCount ?: 0} 个地址", R.drawable.ic_link, onClick = { showAddressSheet() }),
            ),
        )
    }

    private fun showSortSheet() {
        val mode = AppCore.settings.sortMode
        val asc = AppCore.settings.sortAscending
        WeilianDialogs.showSheet(
            this,
            getString(R.string.sort),
            "文件夹始终排在前面",
            listOf(
                WeilianDialogs.SheetItem("按名称", "", R.drawable.ic_sort, selected = mode == SortMode.NAME, onClick = {
                    AppCore.settings.sortMode = SortMode.NAME
                    applyFilterAndSort()
                }),
                WeilianDialogs.SheetItem("按大小", "", R.drawable.ic_sort, selected = mode == SortMode.SIZE, onClick = {
                    AppCore.settings.sortMode = SortMode.SIZE
                    applyFilterAndSort()
                }),
                WeilianDialogs.SheetItem("按修改时间", "", R.drawable.ic_sort, selected = mode == SortMode.DATE, onClick = {
                    AppCore.settings.sortMode = SortMode.DATE
                    applyFilterAndSort()
                }),
                WeilianDialogs.SheetItem(if (asc) "升序 ↑" else "降序 ↓", "点击切换排序方向", R.drawable.ic_transfers, onClick = {
                    AppCore.settings.sortAscending = !asc
                    applyFilterAndSort()
                }),
            ),
        )
    }

    private fun showAccountSheet() {
        val accounts = AppCore.accounts.all()
        if (accounts.isEmpty()) return
        WeilianDialogs.showSheet(
            this,
            getString(R.string.switch_account),
            "每个账号保留自己的最近路径",
            accounts.map { acc ->
                WeilianDialogs.SheetItem(
                    acc.safeName,
                    "${acc.addressCount} 个地址 · ${acc.activeAddress?.endpoint.orEmpty()}",
                    R.drawable.ic_accounts,
                    selected = acc.id == accountId,
                    onClick = { switchAccount(acc) },
                )
            },
        )
    }

    private fun switchAccount(acc: Account) {
        if (acc.id == accountId) return
        val target = acc.activeAddress ?: return
        session?.close()
        session = null
        sessionKey = ""
        accountId = acc.id
        account = acc
        addressId = target.id
        address = target
        currentPath = RemotePath.normalize(acc.lastPath.ifBlank { target.lastPath.ifBlank { target.basePath } })
        if (!RemotePath.isSameOrInside(currentPath, target.basePath)) currentPath = target.basePath
        updateHeader()
        load(currentPath, true)
        toast(getString(R.string.account_switched, acc.safeName))
    }

    private fun showAddressSheet() {
        val acc = account ?: return
        if (acc.addresses.isEmpty()) return
        WeilianDialogs.showSheet(
            this,
            getString(R.string.switch_address),
            acc.safeName,
            acc.addresses.map { addr ->
                WeilianDialogs.SheetItem(
                    addr.displayName,
                    "${addr.protocol.label} · ${addr.endpoint} · ${addr.basePath}",
                    R.drawable.ic_link,
                    selected = addr.id == addressId,
                    onClick = { switchAddress(addr) },
                )
            },
        )
    }

    private fun switchAddress(addr: ServerAddress) {
        if (addr.id == addressId) return
        session?.close()
        session = null
        sessionKey = ""
        addressId = addr.id
        address = addr
        currentPath = RemotePath.normalize(addr.lastPath.ifBlank { addr.basePath })
        if (!RemotePath.isSameOrInside(currentPath, addr.basePath)) currentPath = addr.basePath
        updateHeader()
        load(currentPath, true)
        toast(getString(R.string.address_switched, addr.displayName))
    }

    private fun openAccountSettings() {
        startActivity(
            Intent(this, AccountEditActivity::class.java).putExtra("account_id", accountId)
        )
    }

    private fun promptNewFolder() {
        WeilianDialogs.prompt(this, getString(R.string.new_folder), getString(R.string.folder_name)) { name ->
            if (name.contains('/') || name.contains('\\')) {
                toast("名称不能包含斜杠")
                return@prompt
            }
            val target = RemotePath.child(currentPath, name)
            lifecycleScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val acc = account ?: return@withContext
                        val addr = address ?: return@withContext
                        sessionFor(acc, addr).makeDirectory(target)
                    }
                    toast(getString(R.string.folder_created))
                    load(currentPath, false)
                } catch (t: Throwable) {
                    WeilianDialogs.message(this@BrowserActivity, "新建失败", FtpErrors.friendly(t, "新建文件夹"))
                }
            }
        }
    }

    private fun renameEntry(entry: RemoteEntry) {
        WeilianDialogs.prompt(
            this,
            getString(R.string.rename),
            getString(R.string.new_name),
            initial = entry.name,
        ) { name ->
            if (name.contains('/') || name.contains('\\')) {
                toast("名称不能包含斜杠")
                return@prompt
            }
            val target = RemotePath.child(RemotePath.parent(entry.path), name)
            lifecycleScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val acc = account ?: return@withContext
                        val addr = address ?: return@withContext
                        sessionFor(acc, addr).rename(entry.path, target)
                    }
                    toast(getString(R.string.renamed))
                    load(currentPath, false)
                } catch (t: Throwable) {
                    WeilianDialogs.message(this@BrowserActivity, "重命名失败", FtpErrors.friendly(t, "重命名"))
                }
            }
        }
    }

    private fun confirmDelete(items: List<RemoteEntry>) {
        if (items.isEmpty()) return
        val hasDir = items.any { it.isDirectory }
        val message = getString(R.string.delete_confirm_message, items.size) +
            if (hasDir) "\n\n" + getString(R.string.delete_folder_warning) else ""
        WeilianDialogs.confirm(
            this,
            getString(R.string.delete_confirm_title),
            message,
            positive = getString(R.string.delete),
            danger = true,
        ) {
            performDelete(items)
        }
    }

    private fun performDelete(items: List<RemoteEntry>) {
        val progress = WeilianDialogs.progress(this, getString(R.string.delete_running))
        lifecycleScope.launch {
            val failures = mutableListOf<String>()
            try {
                withContext(Dispatchers.IO) {
                    val acc = account ?: return@withContext
                    val addr = address ?: return@withContext
                    val ftp = sessionFor(acc, addr)
                    items.forEachIndexed { index, entry ->
                        runOnUiThread {
                            progress.setMessage("${getString(R.string.delete_running)} ${index + 1}/${items.size}")
                        }
                        try {
                            val errors = ftp.delete(entry.path, entry.isDirectory)
                            if (errors.isNotEmpty()) failures.addAll(errors)
                        } catch (t: Throwable) {
                            failures.add("${entry.name}：${FtpErrors.friendly(t, "删除")}")
                        }
                    }
                }
            } catch (t: Throwable) {
                failures.add(FtpErrors.friendly(t, "删除"))
            } finally {
                progress.dismiss()
            }
            clearSelection()
            if (failures.isEmpty()) {
                toast(getString(R.string.delete_done))
            } else {
                toast(getString(R.string.delete_partial, failures.size))
                WeilianDialogs.message(this@BrowserActivity, "部分删除失败", failures.take(8).joinToString("\n"))
            }
            load(currentPath, false)
        }
    }

    private fun enqueueDownloads(items: List<RemoteEntry>) {
        if (items.isEmpty()) return
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownloads = items
            storageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        enqueueInternal(items)
    }

    private fun enqueueInternal(items: List<RemoteEntry>) {
        if (items.isEmpty()) return
        val acc = account ?: return
        val addr = address ?: return
        val tasks = items.map {
            AppCore.taskFor(acc, addr, it.path, it.name, it.isDirectory, it.size)
        }
        val added = AppCore.transfers.add(tasks)
        if (added.isEmpty()) {
            toast("这些文件已经在下载队列里了")
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !AppCore.settings.notificationAsked
        ) {
            AppCore.settings.notificationAsked = true
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        TransferService.start(this)
        toast(getString(R.string.starting_download) + " · ${added.size} 项")
        clearSelection()
    }

    private fun uploadFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val progress = WeilianDialogs.progress(this, getString(R.string.uploading))
        lifecycleScope.launch {
            var uploaded = 0
            var failed: String? = null
            try {
                withContext(Dispatchers.IO) {
                    val acc = account ?: return@withContext
                    val addr = address ?: return@withContext
                    val ftp = sessionFor(acc, addr)
                    uris.forEachIndexed { index, uri ->
                        val name = displayName(uri) ?: "upload_${index + 1}"
                        val temp = File.createTempFile("upload_", ".tmp", cacheDir)
                        try {
                            contentResolver.openInputStream(uri)?.use { input ->
                                temp.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
                            } ?: throw java.io.IOException("无法读取选择的文件")
                            val remoteName = uniqueRemoteName(RemotePath.safeFileName(name, "upload"))
                            val remote = RemotePath.child(currentPath, remoteName)
                            ftp.upload(temp, remote, onProgress = { done, total ->
                                val percent = if (total > 0) (done * 100 / total).toInt() else 0
                                runOnUiThread {
                                    progress.setMessage("${getString(R.string.uploading)} ${index + 1}/${uris.size} · ${remoteName} ${percent}%")
                                }
                            }, isCancelled = { false })
                            uploaded++
                        } catch (t: Throwable) {
                            failed = "${name}：${FtpErrors.friendly(t, "上传")}"
                        } finally {
                            temp.delete()
                        }
                    }
                }
            } finally {
                progress.dismiss()
            }
            if (failed != null) {
                WeilianDialogs.message(this@BrowserActivity, getString(R.string.upload_failed, ""), failed.orEmpty())
            } else {
                toast(getString(R.string.upload_done))
            }
            if (uploaded > 0) load(currentPath, false)
        }
    }

    private fun displayName(uri: Uri): String? {
        if (uri.scheme == "content") {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) return cursor.getString(index)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun uniqueRemoteName(name: String): String {
        val existing = entries.map { it.name }.toMutableSet()
        if (!existing.contains(name)) return name
        for (index in 1..999) {
            val candidate = RemotePath.withSuffix(name, index)
            if (!existing.contains(candidate)) return candidate
        }
        return "${System.currentTimeMillis()}_$name"
    }

    private fun handleBack() {
        if (selected.isNotEmpty()) {
            clearSelection()
            return
        }
        val base = address?.basePath?.let { RemotePath.normalize(it) } ?: "/"
        if (currentPath != base) {
            val parent = RemotePath.parent(currentPath)
            if (RemotePath.isSameOrInside(parent, base)) {
                load(parent, true)
                return
            }
        }
        finish()
    }

    private fun showLoadingState() {
        swipe.visibility = View.GONE
        swipe.isRefreshing = false
        stateHost.removeAllViews()
        stateHost.setBackgroundColor(color(R.color.weilian_background))
        stateHost.visibility = View.VISIBLE
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), 0, dp(24), 0)
        }
        val spinner = CircularProgressIndicator(this).apply {
            isIndeterminate = true
            setIndicatorColor(color(R.color.weilian_primary))
            setTrackColor(color(R.color.weilian_primary_container))
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
        }
        box.addView(spinner)
        box.addView(textView(getString(R.string.loading), 12.5f, R.color.weilian_on_surface_variant).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, 0)
        })
        stateHost.addView(box, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER
        })
        stateHost.elevation = dp(8).toFloat()
        stateHost.bringToFront()
    }

    private fun showEmptyState() {
        swipe.visibility = View.GONE
        stateHost.removeAllViews()
        stateHost.setBackgroundColor(color(R.color.weilian_background))
        stateHost.visibility = View.VISIBLE
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(30), 0, dp(30), 0)
        }
        box.addView(
            FileTypeIconView(this, FileKind.FOLDER, tile = false),
            LinearLayout.LayoutParams(dp(88), dp(88)),
        )
        box.addView(textView(getString(R.string.empty_dir), 17f, R.color.weilian_on_surface, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, 0)
        })
        box.addView(textView(getString(R.string.empty_dir_hint), 12.5f, R.color.weilian_on_surface_variant).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(5), 0, dp(16))
        })
        val upload = primaryButton(getString(R.string.upload), R.drawable.ic_upload)
        upload.setOnClickListener { uploadLauncher.launch(arrayOf("*/*")) }
        box.addView(upload, LinearLayout.LayoutParams(dp(180), ViewGroup.LayoutParams.WRAP_CONTENT))
        stateHost.addView(box, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER
        })
        stateHost.elevation = dp(8).toFloat()
        stateHost.bringToFront()
    }

    private fun showErrorState(error: Throwable) {
        swipe.visibility = View.GONE
        stateHost.removeAllViews()
        stateHost.setBackgroundColor(color(R.color.weilian_background))
        stateHost.visibility = View.VISIBLE
        val cardView = card()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(24), dp(22), dp(22))
        }
        box.addView(image(R.drawable.ic_warning, 34, R.color.weilian_warning))
        box.addView(textView(getString(R.string.load_failed), 17f, R.color.weilian_on_surface, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, 0)
        })
        box.addView(textView(FtpErrors.friendly(error, "读取目录"), 12.5f, R.color.weilian_on_surface_variant).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(16))
            setLineSpacing(dp(4).toFloat(), 1f)
        })
        val retry = primaryButton(getString(R.string.retry), R.drawable.ic_refresh)
        retry.setOnClickListener { load(currentPath, true) }
        box.addView(retry, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        if ((account?.addressCount ?: 0) > 1) {
            val switch = outlineButton(getString(R.string.switch_address))
            switch.setOnClickListener { showAddressSheet() }
            box.addView(switch, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            })
        }
        cardView.addView(box)
        stateHost.addView(cardView, FrameLayout.LayoutParams((resources.displayMetrics.widthPixels - dp(48)).coerceAtMost(dp(400)), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER
        })
        stateHost.elevation = dp(8).toFloat()
        stateHost.bringToFront()
    }

    private fun hideState() {
        swipe.visibility = View.VISIBLE
        stateHost.visibility = View.GONE
        stateHost.removeAllViews()
    }
}
