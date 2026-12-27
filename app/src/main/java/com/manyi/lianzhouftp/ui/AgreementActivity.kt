package com.manyi.lianzhouftp.ui

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.OnBackPressedCallback
import com.google.android.material.checkbox.MaterialCheckBox
import com.manyi.lianzhouftp.AppCore
import com.manyi.lianzhouftp.R
import com.manyi.lianzhouftp.data.SettingsStore
import com.manyi.lianzhouftp.ui.design.BaseActivity
import com.manyi.lianzhouftp.ui.design.card
import com.manyi.lianzhouftp.ui.design.color
import com.manyi.lianzhouftp.ui.design.colorState
import com.manyi.lianzhouftp.ui.design.dp
import com.manyi.lianzhouftp.ui.design.gradientBg
import com.manyi.lianzhouftp.ui.design.outlineButton
import com.manyi.lianzhouftp.ui.design.primaryButton
import com.manyi.lianzhouftp.ui.design.roundedBg
import com.manyi.lianzhouftp.ui.design.textView

class AgreementActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppCore.init(this)
        val review = intent.getBooleanExtra("review", false)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(R.color.weilian_background))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = gradientBg(0f, color(R.color.weilian_header_start), color(R.color.weilian_header_end))
            setPadding(dp(24), dp(30), dp(24), dp(24))
        }
        top.addView(androidx.appcompat.widget.AppCompatImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(dp(54), dp(54))
        })
        top.addView(textView("涟舟 FTP", 24f, R.color.weilian_white, true).apply {
            setPadding(0, dp(10), 0, 0)
        })
        top.addView(textView("在把文件交给你之前，先说清楚我们的约定。", 12.5f, R.color.weilian_white).apply {
            alpha = 0.86f
            setPadding(0, dp(5), 0, 0)
        })
        root.addView(top)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            clipToPadding = false
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(16))
        }
        body.addView(textView("用户协议与免责声明", 20f, R.color.weilian_on_background, true))
        body.addView(textView(
            "涟舟 FTP 是一个本地运行的多账号 FTP / FTPS 文件管理工具。它不提供服务器、文件资源或代理服务。\n\n" +
                "使用本应用即表示你确认：你只会访问自己拥有或已经获得明确授权的服务器与文件；删除、上传、覆盖等操作可能造成数据丢失，请先自行备份；FTP 是明文协议，FTPS 也可能受服务器配置影响，传输风险由你自行承担；下载内容的版权与合法性由你负责；自签名证书模式会跳过证书校验，仅应在可信网络使用。\n\n" +
                "完整条款请阅读下方两份文档。",
            14f, R.color.weilian_on_surface_variant
        ).apply {
            setLineSpacing(dp(5).toFloat(), 1.04f)
            setPadding(0, dp(10), 0, dp(14))
        })
        val summary = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(color(R.color.weilian_surface), 20f, color(R.color.weilian_outline))
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        summary.addView(textView("简单说三件事", 14.5f, R.color.weilian_on_surface, true))
        summary.addView(textView(
            "1. 只管理你有权管理的服务器和文件。\n" +
                "2. 删除与上传之前，请自己留好备份。\n" +
                "3. 明文 FTP 与自签名证书有安全风险，知情后自行选择。",
            13f, R.color.weilian_on_surface_variant
        ).apply {
            setLineSpacing(dp(4).toFloat(), 1.02f)
            setPadding(0, dp(8), 0, dp(12))
        })
        val links = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val agreement = outlineButton(getString(R.string.user_agreement))
        val disclaimer = outlineButton(getString(R.string.disclaimer))
        agreement.textSize = 12f
        disclaimer.textSize = 12f
        agreement.setOnClickListener { openDoc("用户协议", "agreement.md") }
        disclaimer.setOnClickListener { openDoc("免责声明", "disclaimer.md") }
        links.addView(agreement, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        links.addView(disclaimer, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(8)
        })
        summary.addView(links)
        body.addView(summary)
        body.addView(textView(
            "作者：ManYi（LuLu） · womanyi2023@outlook.com\n" +
                "版本 1.0.3 · 更新日期 2026-12-27",
            11.5f, R.color.weilian_on_surface_variant
        ).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, 0)
        })
        scroll.addView(body)
        root.addView(scroll)

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(14))
            setBackgroundColor(color(R.color.weilian_surface))
        }
        if (review) {
            val back = primaryButton("返回")
            back.setOnClickListener { finish() }
            footer.addView(back, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        } else {
            val check = MaterialCheckBox(this).apply {
                text = getString(R.string.agreement_check)
                textSize = 12.5f
                setTextColor(color(R.color.weilian_on_surface))
                buttonTintList = colorState(R.color.weilian_primary)
                setPadding(0, 0, 0, dp(4))
            }
            footer.addView(check)
            val accept = primaryButton(getString(R.string.agreement_accept))
            accept.setOnClickListener {
                if (!check.isChecked) {
                    toast(getString(R.string.agreement_required))
                    return@setOnClickListener
                }
                AppCore.settings.agreedVersion = SettingsStore.CURRENT_AGREEMENT_VERSION
                setResult(RESULT_OK)
                finish()
            }
            footer.addView(accept, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val exit = outlineButton(getString(R.string.agreement_exit))
            exit.setOnClickListener { exitApp() }
            footer.addView(exit, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            })
            onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = exitApp()
            })
        }
        root.addView(footer)
        setContentView(root)
    }

    private fun openDoc(title: String, asset: String) {
        startActivity(
            Intent(this, DocumentActivity::class.java)
                .putExtra("title", title)
                .putExtra("asset", asset)
        )
    }

    private fun exitApp() {
        setResult(RESULT_CANCELED)
        finishAffinity()
    }
}
