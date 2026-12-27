package com.manyi.lianzhouftp.ui

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import com.manyi.lianzhouftp.AppCore
import com.manyi.lianzhouftp.R
import com.manyi.lianzhouftp.ui.design.BaseActivity
import com.manyi.lianzhouftp.ui.design.color
import com.manyi.lianzhouftp.ui.design.colorState
import com.manyi.lianzhouftp.ui.design.dp
import com.manyi.lianzhouftp.ui.design.image
import com.manyi.lianzhouftp.ui.design.rippleBg
import com.manyi.lianzhouftp.ui.design.textView
import com.manyi.lianzhouftp.ui.design.visible

class MainActivity : BaseActivity() {
    lateinit var accountsPage: AccountsPage
        private set
    lateinit var transfersPage: TransfersPage
        private set
    lateinit var settingsPage: SettingsPage
        private set

    private lateinit var pageHost: FrameLayout
    private lateinit var navHost: LinearLayout
    private val navItems = mutableListOf<LinearLayout>()
    private var current = 0
    private var agreementActive = false

    private val agreementLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        agreementActive = false
        if (result.resultCode == RESULT_OK) {
            AppCore.ensureDefaultServer()
            if (::accountsPage.isInitialized) accountsPage.refresh()
        } else if (!AppCore.settings.isAgreed()) {
            finishAffinity()
        }
    }

    private val editLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        accountsPage.refresh()
        transfersPage.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppCore.init(this)
        if (AppCore.settings.isAgreed()) AppCore.ensureDefaultServer()
        if (!AppCore.settings.isAgreed() && savedInstanceState == null && !agreementActive) {
            agreementActive = true
            agreementLauncher.launch(Intent(this, AgreementActivity::class.java))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(R.color.weilian_background))
        }
        pageHost = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        accountsPage = AccountsPage(this)
        transfersPage = TransfersPage(this)
        settingsPage = SettingsPage(this)
        listOf<View>(accountsPage, transfersPage, settingsPage).forEach { page ->
            pageHost.addView(page, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        navHost = buildNav()
        root.addView(pageHost)
        root.addView(navHost)
        setContentView(root)
        showPage(savedInstanceState?.getInt("page", 0) ?: 0)
        handleIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("page", current)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        if (::accountsPage.isInitialized) accountsPage.refresh()
        if (::transfersPage.isInitialized) transfersPage.refresh()
        if (::settingsPage.isInitialized) settingsPage.refresh()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent?.let(::handleIntent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra("open_transfers", false) == true) showPage(1)
    }

    private fun buildNav(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(7), dp(14), dp(8))
            setBackgroundColor(color(R.color.weilian_nav_bg))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val items = listOf(
            Triple("站点", R.drawable.ic_accounts, 0),
            Triple("传输", R.drawable.ic_transfers, 1),
            Triple("我的", R.drawable.ic_settings, 2),
        )
        items.forEach { (label, icon, index) ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(0, dp(6), 0, dp(5))
                isClickable = true
                isFocusable = true
                background = context.rippleBg(color(R.color.weilian_transparent), 16f, 0x14000000)
            }
            val iconView = image(icon, 22, R.color.weilian_icon_muted)
            val labelView = textView(label, 10.5f, R.color.weilian_icon_muted, true).apply {
                setPadding(0, dp(3), 0, 0)
            }
            item.addView(iconView, LinearLayout.LayoutParams(dp(22), dp(22)).apply { gravity = Gravity.CENTER })
            item.addView(labelView)
            item.setOnClickListener { showPage(index) }
            navItems.add(item)
            bar.addView(item, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        return bar
    }

    fun showPage(index: Int) {
        if (index !in 0..2) return
        current = index
        accountsPage.visible(index == 0)
        transfersPage.visible(index == 1)
        settingsPage.visible(index == 2)
        navItems.forEachIndexed { i, item ->
            val selected = i == index
            item.background = this@MainActivity.rippleBg(
                color(if (selected) R.color.weilian_nav_selected else R.color.weilian_transparent),
                16f,
                if (selected) 0x18FA709E else 0x14000000,
            )
            val iconView = item.getChildAt(0) as android.widget.ImageView
            val label = item.getChildAt(1) as android.widget.TextView
            iconView.imageTintList = this@MainActivity.colorState(if (selected) R.color.weilian_primary else R.color.weilian_icon_muted)
            label.setTextColor(color(if (selected) R.color.weilian_primary else R.color.weilian_icon_muted))
        }
        when (index) {
            0 -> accountsPage.onShown()
            1 -> transfersPage.onShown()
            2 -> settingsPage.onShown()
        }
    }

    fun openAccountEditor(accountId: String? = null) {
        editLauncher.launch(
            Intent(this, AccountEditActivity::class.java).apply {
                if (accountId != null) putExtra("account_id", accountId)
            }
        )
    }

    fun openBrowser(accountId: String, addressId: String? = null, path: String? = null) {
        startActivity(
            Intent(this, BrowserActivity::class.java).apply {
                putExtra("account_id", accountId)
                if (addressId != null) putExtra("address_id", addressId)
                if (path != null) putExtra("path", path)
            }
        )
    }

    fun showTransfers() = showPage(1)

    fun showSettings() = showPage(2)

    override fun onBackPressed() {
        if (current != 0) {
            showPage(0)
        } else {
            super.onBackPressed()
        }
    }
}
