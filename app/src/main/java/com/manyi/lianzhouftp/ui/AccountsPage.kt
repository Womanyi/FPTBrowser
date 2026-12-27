package com.manyi.lianzhouftp.ui

import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.widget.AppCompatEditText
import androidx.appcompat.widget.AppCompatImageView
import com.manyi.lianzhouftp.AppCore
import com.manyi.lianzhouftp.R
import com.manyi.lianzhouftp.data.model.Account
import com.manyi.lianzhouftp.data.model.FtpProtocol
import com.manyi.lianzhouftp.ui.design.WeilianDialogs
import com.manyi.lianzhouftp.ui.design.WeilianMotion
import com.manyi.lianzhouftp.ui.design.WeilianTokens
import com.manyi.lianzhouftp.ui.design.card
import com.manyi.lianzhouftp.ui.design.color
import com.manyi.lianzhouftp.ui.design.colorState
import com.manyi.lianzhouftp.ui.design.dp
import com.manyi.lianzhouftp.ui.design.gradientBg
import com.manyi.lianzhouftp.ui.design.iconButton
import com.manyi.lianzhouftp.ui.design.image
import com.manyi.lianzhouftp.ui.design.outlineButton
import com.manyi.lianzhouftp.ui.design.primaryButton
import com.manyi.lianzhouftp.ui.design.roundedBg
import com.manyi.lianzhouftp.ui.design.section
import com.manyi.lianzhouftp.ui.design.spacer
import com.manyi.lianzhouftp.ui.design.tag
import com.manyi.lianzhouftp.ui.design.textView

class AccountsPage(private val owner: MainActivity) : FrameLayout(owner) {
    private val scroll = ScrollView(owner)
    private val content = LinearLayout(owner)
    private var listSection: LinearLayout? = null
    private var countView: android.widget.TextView? = null
    private var query = ""

    init {
        setBackgroundColor(owner.color(R.color.weilian_background))
        scroll.isFillViewport = true
        scroll.clipToPadding = false
        addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(owner.dp(18), owner.dp(14), owner.dp(18), owner.dp(24))
        scroll.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        refresh()
    }

    fun onShown() {
        refresh()
    }

    fun refresh() {
        content.removeAllViews()
        content.addView(buildHeader())
        content.addView(owner.spacer(16))
        content.addView(buildSearch())
        content.addView(owner.spacer(14))
        val sectionRow = LinearLayout(owner).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        sectionRow.addView(owner.section("我的站点"), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val count = owner.textView("0", 12f, R.color.weilian_on_surface_variant)
        countView = count
        sectionRow.addView(count)
        content.addView(sectionRow)
        content.addView(owner.spacer(10))
        val section = LinearLayout(owner).apply { orientation = LinearLayout.VERTICAL }
        listSection = section
        content.addView(section)
        val all = AppCore.accounts.all()
        renderAccounts(all)
        if (all.isNotEmpty()) {
            val add = outlineButton(owner.getString(R.string.add_account), R.drawable.ic_add)
            add.setOnClickListener { owner.openAccountEditor() }
            content.addView(add, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = owner.dp(4)
            })
        }
    }

    private fun buildHeader(): View {
        val accounts = AppCore.accounts.all()
        val addressCount = accounts.sumOf { it.addressCount }
        val card = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            background = gradientBg(24f, color(R.color.weilian_header_start), color(R.color.weilian_header_end))
            setPadding(owner.dp(20), owner.dp(18), owner.dp(20), owner.dp(18))
        }
        val top = LinearLayout(owner).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val mark = FrameLayout(owner).apply {
            background = roundedBg(0x33FFFFFF, 14f)
            layoutParams = LinearLayout.LayoutParams(owner.dp(46), owner.dp(46))
        }
        mark.addView(AppCompatImageView(owner).apply {
            setImageResource(R.mipmap.ic_launcher)
            layoutParams = FrameLayout.LayoutParams(owner.dp(46), owner.dp(46))
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
        })
        top.addView(mark)
        val titles = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(owner.dp(12), 0, 0, 0)
        }
        titles.addView(owner.textView("涟舟 FTP", 24f, R.color.weilian_white, true))
        titles.addView(owner.textView(owner.getString(R.string.app_tagline), 12f, R.color.weilian_white).apply {
            alpha = 0.84f
            setPadding(0, owner.dp(4), 0, 0)
        })
        top.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val add = iconButton(R.drawable.ic_add, R.color.weilian_white, background = false)
        add.background = roundedBg(0x2EFFFFFF, 14f)
        add.setOnClickListener { owner.openAccountEditor() }
        top.addView(add)
        card.addView(top)
        val stats = LinearLayout(owner).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, owner.dp(18), 0, 0)
        }
        stats.addView(statPill("${accounts.size} 个账号", "份远方"))
        stats.addView(statPill("$addressCount 个地址", "条小径").apply {
            setPadding(owner.dp(8), 0, 0, 0)
        })
        card.addView(stats)
        return card
    }

    private fun statPill(value: String, hint: String): View {
        val box = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(0x24FFFFFF, 12f)
            setPadding(owner.dp(12), owner.dp(7), owner.dp(12), owner.dp(7))
        }
        box.addView(owner.textView(value, 12.5f, R.color.weilian_white, true))
        box.addView(owner.textView(hint, 9.5f, R.color.weilian_white).apply { alpha = 0.65f })
        return box
    }

    private fun buildSearch(): View {
        val box = LinearLayout(owner).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(color(R.color.weilian_surface), 14f, color(R.color.weilian_outline))
            setPadding(owner.dp(12), 0, owner.dp(12), 0)
        }
        box.addView(image(R.drawable.ic_search, 19, R.color.weilian_icon_muted))
        val input = AppCompatEditText(owner).apply {
            hint = owner.getString(R.string.account_search_hint)
            setText(query)
            setSelection(text?.length ?: 0)
            textSize = 14f
            setTextColor(color(R.color.weilian_on_surface))
            setHintTextColor(color(R.color.weilian_on_surface_variant))
            background = null
            setSingleLine(true)
            setPadding(owner.dp(8), owner.dp(12), 0, owner.dp(12))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    query = s?.toString().orEmpty()
                    renderAccounts(AppCore.accounts.all())
                }
            })
        }
        box.addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return box
    }

    private fun renderAccounts(all: List<Account>) {
        val box = listSection ?: return
        box.removeAllViews()
        val accounts = all.filter { matches(it) }
        countView?.text = "${accounts.size}"
        if (all.isEmpty()) {
            box.addView(buildEmpty())
            return
        }
        if (accounts.isEmpty()) {
            box.addView(buildNoResult())
            return
        }
        accounts.forEachIndexed { index, account ->
            val card = buildAccountCard(account)
            box.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = owner.dp(10)
            })
            WeilianMotion.enterUp(card, (index * 35L).coerceAtMost(210L))
        }
    }

    private fun buildAccountCard(account: Account): View {
        val card = card()
        card.isClickable = true
        card.isFocusable = true
        val body = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(owner.dp(16), owner.dp(14), owner.dp(16), owner.dp(14))
        }
        val header = LinearLayout(owner).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val color = WeilianTokens.avatarColors[account.colorIndex.mod(WeilianTokens.avatarColors.size)]
        val avatar = owner.textView(account.safeName.take(1).uppercase(), 19f, R.color.weilian_white, true).apply {
            gravity = Gravity.CENTER
            background = roundedBg(color, 14f)
            layoutParams = LinearLayout.LayoutParams(owner.dp(46), owner.dp(46))
        }
        header.addView(avatar)
        val titles = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(owner.dp(12), 0, owner.dp(4), 0)
        }
        titles.addView(owner.textView(account.safeName, 16f, R.color.weilian_on_surface, true).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        val meta = LinearLayout(owner).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, owner.dp(5), 0, 0)
        }
        val address = account.activeAddress
        if (address != null) {
            meta.addView(protocolTag(address.protocol))
            meta.addView(owner.textView(address.endpoint, 11.5f, R.color.weilian_on_surface_variant).apply {
                setPadding(owner.dp(7), 0, 0, 0)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
        } else {
            meta.addView(owner.textView("还没有配置地址", 11.5f, R.color.weilian_warning))
        }
        titles.addView(meta)
        header.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val more = iconButton(R.drawable.ic_more, R.color.weilian_on_surface_variant, background = false)
        more.setOnClickListener { showAccountMenu(account) }
        header.addView(more)
        body.addView(header)
        val info = LinearLayout(owner).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(owner.dp(58), owner.dp(8), owner.dp(0), 0)
        }
        info.addView(image(R.drawable.ic_folder, 14, R.color.weilian_icon_muted))
        info.addView(owner.textView(account.lastPath.ifBlank { address?.basePath ?: "/" }, 11f, R.color.weilian_on_surface_variant).apply {
            setPadding(owner.dp(5), 0, 0, 0)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        info.addView(owner.textView(owner.getString(R.string.address_count, account.addressCount), 10.5f, R.color.weilian_icon_muted))
        body.addView(info)
        val actions = LinearLayout(owner).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(owner.dp(58), owner.dp(10), 0, 0)
        }
        val browse = outlineButton(owner.getString(R.string.browse))
        browse.textSize = 12.5f
        browse.minHeight = owner.dp(34)
        browse.minimumHeight = owner.dp(34)
        browse.setPadding(owner.dp(14), 0, owner.dp(14), 0)
        browse.setOnClickListener { open(account) }
        actions.addView(browse)
        actions.addView(owner.textView("打开远端文件，预览或批量下载", 10.5f, R.color.weilian_icon_muted).apply {
            setPadding(owner.dp(10), 0, 0, 0)
            maxLines = 1
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        body.addView(actions)
        card.addView(body)
        card.setOnClickListener { open(account) }
        return card
    }

    private fun protocolTag(protocol: FtpProtocol): View {
        val tls = protocol.isTls
        return owner.tag(
            protocol.label,
            if (tls) R.color.weilian_secondary_container else R.color.weilian_primary_container,
            if (tls) R.color.weilian_on_secondary_container else R.color.weilian_on_primary_container,
        )
    }

    private fun open(account: Account) {
        val address = account.activeAddress
        if (address == null) {
            owner.toast("这个账号还没有服务器地址")
            owner.openAccountEditor(account.id)
            return
        }
        owner.openBrowser(account.id, address.id, account.lastPath)
    }

    private fun showAccountMenu(account: Account) {
        WeilianDialogs.showSheet(
            owner,
            account.safeName,
            account.activeAddress?.summary() ?: "还没有配置地址",
            listOf(
                WeilianDialogs.SheetItem("浏览文件", "打开当前主地址", R.drawable.ic_folder, onClick = { open(account) }),
                WeilianDialogs.SheetItem("编辑账号", "名称、用户名与密码", R.drawable.ic_edit, onClick = { owner.openAccountEditor(account.id) }),
                WeilianDialogs.SheetItem("管理地址", "${account.addressCount} 个地址", R.drawable.ic_link, onClick = { owner.openAccountEditor(account.id) }),
                WeilianDialogs.SheetItem("删除账号", "只删除本机配置，不删服务器文件", R.drawable.ic_delete, danger = true, onClick = {
                    WeilianDialogs.confirm(
                        owner,
                        owner.getString(R.string.delete_account),
                        owner.getString(R.string.delete_account_message),
                        positive = owner.getString(R.string.delete),
                        danger = true,
                    ) {
                        AppCore.accounts.delete(account.id)
                        owner.toast("已删除「${account.safeName}」")
                        refresh()
                    }
                }),
            ),
        )
    }

    private fun buildEmpty(): View {
        val box = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = roundedBg(color(R.color.weilian_surface), 20f, color(R.color.weilian_outline))
            setPadding(owner.dp(20), owner.dp(26), owner.dp(20), owner.dp(24))
        }
        val iconWrap = FrameLayout(owner).apply {
            background = roundedBg(color(R.color.weilian_primary_container), 28f)
            layoutParams = LinearLayout.LayoutParams(owner.dp(72), owner.dp(72))
        }
        iconWrap.addView(image(R.drawable.ic_accounts, 32, R.color.weilian_primary), FrameLayout.LayoutParams(owner.dp(32), owner.dp(32)).apply {
            gravity = Gravity.CENTER
        })
        box.addView(iconWrap)
        box.addView(owner.textView(owner.getString(R.string.no_accounts_title), 18f, R.color.weilian_on_surface, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, owner.dp(16), 0, 0)
        })
        box.addView(owner.textView(owner.getString(R.string.no_accounts_hint), 13f, R.color.weilian_on_surface_variant).apply {
            gravity = Gravity.CENTER
            setLineSpacing(owner.dp(4).toFloat(), 1f)
            setPadding(owner.dp(12), owner.dp(8), owner.dp(12), 0)
        })
        val add = primaryButton(owner.getString(R.string.add_account), R.drawable.ic_add)
        add.setOnClickListener { owner.openAccountEditor() }
        box.addView(add, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = owner.dp(20)
        })
        return box
    }

    private fun buildNoResult(): View {
        val box = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(0, owner.dp(32), 0, owner.dp(24))
        }
        box.addView(image(R.drawable.ic_search, 30, R.color.weilian_icon_muted))
        box.addView(owner.textView("没有找到匹配的站点", 14f, R.color.weilian_on_surface_variant).apply {
            gravity = Gravity.CENTER
            setPadding(0, owner.dp(10), 0, 0)
        })
        return box
    }

    private fun matches(account: Account): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        val inName = account.name.contains(q, true) || account.username.contains(q, true)
        val inAddress = account.addresses.any { it.host.contains(q, true) || it.label.contains(q, true) || it.endpoint.contains(q, true) }
        return inName || inAddress
    }
}
