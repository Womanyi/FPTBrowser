package com.manyi.lianzhouftp.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatDelegate
import com.manyi.lianzhouftp.AppCore
import com.manyi.lianzhouftp.BuildConfig
import com.manyi.lianzhouftp.R
import com.manyi.lianzhouftp.data.model.ThemeMode
import com.manyi.lianzhouftp.ui.design.WeilianDialogs
import com.manyi.lianzhouftp.ui.design.card
import com.manyi.lianzhouftp.ui.design.color
import com.manyi.lianzhouftp.ui.design.dp
import com.manyi.lianzhouftp.ui.design.gradientBg
import com.manyi.lianzhouftp.ui.design.image
import com.manyi.lianzhouftp.ui.design.inputField
import com.manyi.lianzhouftp.ui.design.roundedBg
import com.manyi.lianzhouftp.ui.design.rippleBg
import com.manyi.lianzhouftp.ui.design.section
import com.manyi.lianzhouftp.ui.design.spacer
import com.manyi.lianzhouftp.ui.design.switchRow
import com.manyi.lianzhouftp.ui.design.tag
import com.manyi.lianzhouftp.ui.design.textButton
import com.manyi.lianzhouftp.ui.design.textView
import com.manyi.lianzhouftp.util.Formatters

class SettingsPage(private val owner: MainActivity) : FrameLayout(owner) {
    private val scroll = ScrollView(owner)
    private val content = LinearLayout(owner)

    init {
        setBackgroundColor(owner.color(R.color.weilian_background))
        scroll.isFillViewport = true
        scroll.clipToPadding = false
        addView(scroll, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(owner.dp(18), owner.dp(16), owner.dp(18), owner.dp(28))
        scroll.addView(content)
        refresh()
    }

    fun onShown() = refresh()

    fun refresh() {
        content.removeAllViews()
        content.addView(owner.textView("我的", 25f, R.color.weilian_on_background, true))
        content.addView(owner.textView("把习惯调成你喜欢的样子", 12f, R.color.weilian_on_surface_variant).apply {
            setPadding(0, owner.dp(4), 0, owner.dp(14))
        })
        content.addView(buildBrandCard())
        content.addView(owner.spacer(18))

        content.addView(owner.section("偏好"))
        content.addView(owner.spacer(8))
        content.addView(
            settingsCard(
                listOf(
                    row(R.drawable.ic_eye, "外观", "跟随系统、浅色或深色", AppCore.settings.themeMode.label) { showThemeSheet() },
                    row(R.drawable.ic_transfers, "同时下载", "1–3 个任务并行", "${AppCore.settings.concurrency} 个") { showConcurrencySheet() },
                    row(R.drawable.ic_refresh, "连接超时", "网络较慢时可调大", "${AppCore.settings.timeoutSeconds} 秒") { showTimeoutPrompt() },
                )
            )
        )
        content.addView(owner.spacer(8))
        val switches = card()
        val switchBox = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(owner.dp(14), owner.dp(6), owner.dp(12), owner.dp(6))
        }
        switchBox.addView(switchRow(
            owner.getString(R.string.show_hidden),
            "以 . 开头的文件是否出现在列表里",
            AppCore.settings.showHidden,
        ) {
            AppCore.settings.showHidden = it
        })
        switches.addView(switchBox)
        content.addView(switches)

        content.addView(owner.spacer(18))
        content.addView(owner.section("缓存"))
        content.addView(owner.spacer(8))
        content.addView(
            settingsCard(
                listOf(
                    row(R.drawable.ic_file, "预览缓存", "图片、文本、PDF 的临时文件", Formatters.size(AppCore.cache.sizeBytes())) {
                        WeilianDialogs.confirm(
                            owner,
                            "清理预览缓存？",
                            "只会删除应用内的临时预览文件，不会删除已经下载到系统下载目录的文件。",
                            positive = "清理",
                            danger = true,
                        ) {
                            AppCore.cache.clear()
                            owner.toast(owner.getString(R.string.cache_cleared))
                            refresh()
                        }
                    },
                    row(R.drawable.ic_info, "查看缓存大小", "刷新当前占用", "") { refresh() },
                )
            )
        )

        content.addView(owner.spacer(18))
        content.addView(owner.section("协议与关于"))
        content.addView(owner.spacer(8))
        content.addView(
            settingsCard(
                listOf(
                    row(R.drawable.ic_info, owner.getString(R.string.user_agreement), "使用本应用前请阅读", "") {
                        openDoc(owner.getString(R.string.user_agreement), "agreement.md")
                    },
                    row(R.drawable.ic_warning, owner.getString(R.string.disclaimer), "数据与传输风险说明", "") {
                        openDoc(owner.getString(R.string.disclaimer), "disclaimer.md")
                    },
                    row(R.drawable.ic_edit, owner.getString(R.string.changelog), "每个版本的改变", "") {
                        openDoc(owner.getString(R.string.changelog), "changelog.md")
                    },
                    row(R.drawable.ic_file, owner.getString(R.string.licenses), "开源组件与版权", "") {
                        openDoc(owner.getString(R.string.licenses), "licenses.md")
                    },
                )
            )
        )
        content.addView(owner.spacer(18))
        content.addView(buildAuthorCard())
        content.addView(owner.textView(owner.getString(R.string.made_with), 11f, R.color.weilian_on_surface_variant).apply {
            gravity = Gravity.CENTER
            setPadding(0, owner.dp(16), 0, 0)
        })
        content.addView(owner.textView(owner.getString(R.string.copyright), 10.5f, R.color.weilian_icon_muted).apply {
            gravity = Gravity.CENTER
            setPadding(0, owner.dp(5), 0, 0)
        })
    }

    private fun buildBrandCard(): View {
        val card = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            background = gradientBg(22f, owner.color(R.color.weilian_header_start), owner.color(R.color.weilian_header_end))
            setPadding(owner.dp(18), owner.dp(16), owner.dp(18), owner.dp(15))
        }
        val top = LinearLayout(owner).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(androidx.appcompat.widget.AppCompatImageView(owner).apply {
            setImageResource(R.mipmap.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(owner.dp(48), owner.dp(48))
        })
        val texts = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(owner.dp(12), 0, 0, 0)
        }
        texts.addView(owner.textView(owner.getString(R.string.app_name), 19f, R.color.weilian_white, true))
        texts.addView(owner.textView(owner.getString(R.string.app_tagline), 11f, R.color.weilian_white).apply {
            alpha = 0.8f
            setPadding(0, owner.dp(4), 0, 0)
        })
        top.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(owner.tag("本地 · 无追踪", R.color.weilian_secondary_container, R.color.weilian_on_secondary_container))
        card.addView(top)
        card.addView(owner.textView(
            "${owner.getString(R.string.version_label, BuildConfig.VERSION_NAME)} · 构建 ${BuildConfig.VERSION_CODE}",
            10.5f, R.color.weilian_white
        ).apply {
            alpha = 0.72f
            setPadding(0, owner.dp(12), 0, 0)
        })
        return card
    }

    private fun buildAuthorCard(): View {
        val card = card()
        val body = LinearLayout(owner).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(owner.dp(14), owner.dp(14), owner.dp(12), owner.dp(14))
        }
        val avatar = owner.textView("涟", 18f, R.color.weilian_white, true).apply {
            gravity = Gravity.CENTER
            background = roundedBg(owner.color(R.color.weilian_primary), 14f)
            layoutParams = LinearLayout.LayoutParams(owner.dp(44), owner.dp(44))
        }
        body.addView(avatar)
        val texts = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(owner.dp(12), 0, 0, 0)
        }
        texts.addView(owner.textView(owner.getString(R.string.author), 11f, R.color.weilian_on_surface_variant, true))
        texts.addView(owner.textView(owner.getString(R.string.author_name), 14f, R.color.weilian_on_surface, true).apply {
            setPadding(0, owner.dp(3), 0, 0)
        })
        texts.addView(owner.textView(owner.getString(R.string.author_email), 11f, R.color.weilian_on_surface_variant).apply {
            setPadding(0, owner.dp(3), 0, 0)
        })
        body.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val mail = textButton("发邮件", R.color.weilian_primary)
        mail.setOnClickListener { sendEmail() }
        body.addView(mail)
        card.addView(body)
        card.setOnClickListener {
            val clipboard = owner.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("邮箱", owner.getString(R.string.author_email)))
            owner.toast(owner.getString(R.string.copied))
        }
        return card
    }

    private fun settingsCard(rows: List<View>): View {
        val card = card()
        val box = LinearLayout(owner).apply { orientation = LinearLayout.VERTICAL }
        rows.forEachIndexed { index, view ->
            box.addView(view)
            if (index != rows.lastIndex) {
                box.addView(View(owner).apply {
                    setBackgroundColor(owner.color(R.color.weilian_outline))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, owner.dp(1)).apply {
                        marginStart = owner.dp(52)
                    }
                })
            }
        }
        card.addView(box)
        return card
    }

    private fun row(
        iconRes: Int,
        title: String,
        subtitle: String,
        trailing: String,
        onClick: () -> Unit,
    ): View {
        val row = LinearLayout(owner).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(owner.dp(14), owner.dp(11), owner.dp(12), owner.dp(11))
            background = owner.rippleBg(android.graphics.Color.TRANSPARENT, 0f, 0x12000000)
            isClickable = true
        }
        val iconWrap = FrameLayout(owner).apply {
            background = roundedBg(owner.color(R.color.weilian_surface_variant), 11f)
            layoutParams = LinearLayout.LayoutParams(owner.dp(34), owner.dp(34))
        }
        iconWrap.addView(owner.image(iconRes, 18, R.color.weilian_on_surface_variant), FrameLayout.LayoutParams(owner.dp(18), owner.dp(18)).apply {
            gravity = Gravity.CENTER
        })
        row.addView(iconWrap)
        val texts = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(owner.dp(11), 0, owner.dp(6), 0)
        }
        texts.addView(owner.textView(title, 14f, R.color.weilian_on_surface))
        if (subtitle.isNotBlank()) {
            texts.addView(owner.textView(subtitle, 10.8f, R.color.weilian_on_surface_variant).apply {
                setPadding(0, owner.dp(3), 0, 0)
            })
        }
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (trailing.isNotBlank()) {
            row.addView(owner.textView(trailing, 11.5f, R.color.weilian_on_surface_variant).apply {
                setPadding(0, 0, owner.dp(4), 0)
            })
        }
        row.addView(owner.image(R.drawable.ic_chevron_right, 16, R.color.weilian_icon_muted))
        row.setOnClickListener { onClick() }
        return row
    }

    private fun showThemeSheet() {
        WeilianDialogs.showSheet(
            owner,
            "外观",
            "深色模式会同时调整状态栏与卡片",
            ThemeMode.entries.map { mode ->
                WeilianDialogs.SheetItem(mode.label, "", R.drawable.ic_eye, selected = mode == AppCore.settings.themeMode) {
                    AppCore.settings.themeMode = mode
                    AppCompatDelegate.setDefaultNightMode(
                        when (mode) {
                            ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                            ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                            ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
                        }
                    )
                    owner.recreate()
                }
            },
        )
    }

    private fun showConcurrencySheet() {
        WeilianDialogs.showSheet(
            owner,
            "同时下载",
            "数量越大越占带宽，建议 2 个",
            (1..3).map { count ->
                WeilianDialogs.SheetItem("$count 个任务", "", R.drawable.ic_transfers, selected = count == AppCore.settings.concurrency) {
                    AppCore.settings.concurrency = count
                    refresh()
                }
            },
        )
    }

    private fun showTimeoutPrompt() {
        val field = owner.inputField("5–120 秒", AppCore.settings.timeoutSeconds.toString()).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        val container = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(owner.dp(22), owner.dp(8), owner.dp(22), 0)
            addView(field)
        }
        val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(owner)
            .setTitle("连接超时")
            .setMessage("网络较慢时，可以适当调大。")
            .setView(container)
            .setNegativeButton(owner.getString(R.string.cancel), null)
            .setPositiveButton(owner.getString(R.string.save), null)
            .create()
        dialog.setOnShowListener {
            val button = dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
            button.setTextColor(owner.color(R.color.weilian_primary))
            button.setOnClickListener {
                val seconds = field.text?.toString()?.trim()?.toIntOrNull()
                if (seconds == null || seconds !in 5..120) {
                    field.error = "请输入 5–120 之间的秒数"
                    return@setOnClickListener
                }
                AppCore.settings.timeoutSeconds = seconds
                dialog.dismiss()
                refresh()
            }
        }
        dialog.show()
    }

    private fun openDoc(title: String, asset: String) {
        owner.startActivity(
            Intent(owner, DocumentActivity::class.java)
                .putExtra("title", title)
                .putExtra("asset", asset)
        )
    }

    private fun sendEmail() {
        runCatching {
            owner.startActivity(
                Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:${owner.getString(R.string.author_email)}")
                    putExtra(Intent.EXTRA_SUBJECT, "关于涟舟 FTP")
                }
            )
        }.onFailure {
            val clipboard = owner.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("邮箱", owner.getString(R.string.author_email)))
            owner.toast(owner.getString(R.string.copied))
        }
    }
}
