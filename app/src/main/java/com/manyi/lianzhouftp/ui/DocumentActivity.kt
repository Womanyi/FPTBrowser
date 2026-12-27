package com.manyi.lianzhouftp.ui

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import com.manyi.lianzhouftp.AppCore
import com.manyi.lianzhouftp.R
import com.manyi.lianzhouftp.ui.design.BaseActivity
import com.manyi.lianzhouftp.ui.design.color
import com.manyi.lianzhouftp.ui.design.dp
import com.manyi.lianzhouftp.ui.design.iconButton
import com.manyi.lianzhouftp.ui.design.roundedBg
import com.manyi.lianzhouftp.ui.design.textView

class DocumentActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppCore.init(this)
        val title = intent.getStringExtra("title") ?: "文档"
        val asset = intent.getStringExtra("asset") ?: ""
        val content = runCatching {
            assets.open("docs/$asset").bufferedReader().use { it.readText() }
        }.getOrElse { "暂时读不到这份文档。\n\n作者：ManYi（LuLu） · womanyi2023@outlook.com" }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(R.color.weilian_background))
            setPadding(dp(18), dp(10), dp(18), 0)
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val back = iconButton(R.drawable.ic_back, R.color.weilian_on_surface, background = false)
        back.setOnClickListener { finish() }
        top.addView(back)
        top.addView(textView(title, 18f, R.color.weilian_on_background, true).apply {
            setPadding(dp(8), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(top)
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val body = textView(content, 14f, R.color.weilian_on_surface).apply {
            setLineSpacing(dp(6).toFloat(), 1.05f)
            setTextIsSelectable(true)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            background = roundedBg(color(R.color.weilian_surface), 20f, color(R.color.weilian_outline))
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(14), 0, dp(28))
            addView(body)
            addView(textView("作者：ManYi（LuLu） · womanyi2023@outlook.com", 11.5f, R.color.weilian_on_surface_variant).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(16), 0, 0)
            })
        }
        scroll.addView(wrapper)
        root.addView(scroll)
        setContentView(root)
    }
}
