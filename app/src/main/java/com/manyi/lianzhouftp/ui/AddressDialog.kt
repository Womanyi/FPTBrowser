package com.manyi.lianzhouftp.ui

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.manyi.lianzhouftp.AppCore
import com.manyi.lianzhouftp.R
import com.manyi.lianzhouftp.data.model.Account
import com.manyi.lianzhouftp.data.model.FtpProtocol
import com.manyi.lianzhouftp.data.model.ServerAddress
import com.manyi.lianzhouftp.net.FtpErrors
import com.manyi.lianzhouftp.net.FtpSession
import com.manyi.lianzhouftp.net.RemotePath
import com.manyi.lianzhouftp.ui.design.WeilianDialogs
import com.manyi.lianzhouftp.ui.design.color
import com.manyi.lianzhouftp.ui.design.colorState
import com.manyi.lianzhouftp.ui.design.dp
import com.manyi.lianzhouftp.ui.design.iconButton
import com.manyi.lianzhouftp.ui.design.inputField
import com.manyi.lianzhouftp.ui.design.outlineButton
import com.manyi.lianzhouftp.ui.design.primaryButton
import com.manyi.lianzhouftp.ui.design.roundedBg
import com.manyi.lianzhouftp.ui.design.spacer
import com.manyi.lianzhouftp.ui.design.switchRow
import com.manyi.lianzhouftp.ui.design.textView
import com.manyi.lianzhouftp.ui.design.visible
import kotlinx.coroutines.launch

class AddressDialog(
    private val activity: AppCompatActivity,
    private val original: ServerAddress?,
    private val usernameProvider: () -> String,
    private val passwordProvider: () -> String,
    private val onSave: (ServerAddress) -> Unit,
) {
    private val dialog = Dialog(activity, R.style.Theme_Lianzhou_Transparent)
    private var protocol = original?.protocol ?: FtpProtocol.FTP
    private var encoding = original?.encoding ?: "AUTO"

    private lateinit var protocolButtons: LinearLayout
    private lateinit var encodingButtons: LinearLayout
    private lateinit var tlsStrictRow: LinearLayout
    private lateinit var warningText: android.widget.TextView
    private lateinit var passiveSwitch: com.google.android.material.materialswitch.MaterialSwitch
    private lateinit var strictSwitch: com.google.android.material.materialswitch.MaterialSwitch
    private lateinit var hostField: android.widget.EditText
    private lateinit var portField: android.widget.EditText
    private lateinit var pathField: android.widget.EditText
    private lateinit var nameField: android.widget.EditText

    fun show() {
        val metrics = activity.resources.displayMetrics
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = activity.roundedBg(color(R.color.weilian_surface), 24f, color(R.color.weilian_outline))
            setPadding(activity.dp(20), activity.dp(16), activity.dp(20), activity.dp(14))
        }
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titles = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        titles.addView(activity.textView(if (original == null) "添加服务器地址" else "编辑服务器地址", 19f, R.color.weilian_on_surface, true))
        titles.addView(activity.textView("同一账号可以保存多条连接路径", 11.5f, R.color.weilian_on_surface_variant).apply {
            setPadding(0, activity.dp(4), 0, 0)
        })
        header.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val close = activity.iconButton(R.drawable.ic_close, R.color.weilian_on_surface_variant, background = false)
        close.setOnClickListener { dialog.dismiss() }
        header.addView(close)
        panel.addView(header)

        val scroll = ScrollView(activity).apply {
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, activity.dp(14), 0, activity.dp(8))
        }

        body.addView(fieldLabel("地址备注"))
        nameField = activity.inputField(activity.getString(R.string.address_name_hint), original?.label.orEmpty()).apply {
            isSingleLine = true
        }
        body.addView(nameField)
        body.addView(activity.spacer(12))

        body.addView(fieldLabel(activity.getString(R.string.protocol)))
        protocolButtons = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        FtpProtocol.entries.forEachIndexed { index, p ->
            val button = activity.outlineButton(p.label)
            button.textSize = 12.5f
            button.minHeight = activity.dp(40)
            button.minimumHeight = activity.dp(40)
            button.setOnClickListener {
                val oldDefault = protocol.defaultPort
                protocol = p
                val current = portField.text?.toString()?.trim()?.toIntOrNull()
                if (current == null || current == oldDefault) portField.setText(p.defaultPort.toString())
                refreshProtocol()
            }
            protocolButtons.addView(button, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (index > 0) marginStart = activity.dp(7)
            })
        }
        body.addView(protocolButtons)
        body.addView(activity.textView("FTP 明文 · FTPES 显式 TLS · FTPS 隐式 TLS（通常 990）", 10.5f, R.color.weilian_on_surface_variant).apply {
            setPadding(activity.dp(2), activity.dp(5), 0, 0)
        })
        body.addView(activity.spacer(12))

        body.addView(fieldLabel(activity.getString(R.string.host)))
        hostField = activity.inputField("ftp.example.com", original?.host.orEmpty()).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        body.addView(hostField)
        body.addView(activity.spacer(10))

        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        val portBox = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        portBox.addView(fieldLabel(activity.getString(R.string.port)))
        portField = activity.inputField("21", (original?.port ?: protocol.defaultPort).toString()).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        portBox.addView(portField)
        row.addView(portBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.38f))
        val pathBox = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        pathBox.addView(fieldLabel(activity.getString(R.string.base_path)))
        pathField = activity.inputField("/", original?.basePath ?: "/").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        pathBox.addView(pathField)
        row.addView(pathBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.62f).apply {
            marginStart = activity.dp(10)
        })
        body.addView(row)
        body.addView(activity.spacer(12))

        body.addView(fieldLabel("控制编码"))
        encodingButtons = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("AUTO" to "自动", "UTF-8" to "UTF-8", "GBK" to "GBK").forEachIndexed { index, pair ->
            val button = activity.outlineButton(pair.second)
            button.textSize = 12f
            button.minHeight = activity.dp(38)
            button.minimumHeight = activity.dp(38)
            button.setOnClickListener {
                encoding = pair.first
                refreshEncoding()
            }
            encodingButtons.addView(button, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (index > 0) marginStart = activity.dp(7)
            })
        }
        body.addView(encodingButtons)
        body.addView(activity.spacer(10))

        val passive = activity.switchRow(
            activity.getString(R.string.passive_mode),
            "多数家用 NAS / 公网服务器建议开启",
            original?.passive ?: true,
        ) { }
        passiveSwitch = passive.getChildAt(1) as com.google.android.material.materialswitch.MaterialSwitch
        body.addView(passive)
        tlsStrictRow = activity.switchRow(
            activity.getString(R.string.strict_tls),
            "关闭后允许自签名证书，存在中间人攻击风险",
            original?.strictTls ?: true,
        ) { refreshWarnings() }
        strictSwitch = tlsStrictRow.getChildAt(1) as com.google.android.material.materialswitch.MaterialSwitch
        body.addView(tlsStrictRow)
        warningText = activity.textView("", 11f, R.color.weilian_warning).apply {
            setLineSpacing(activity.dp(3).toFloat(), 1f)
            setPadding(activity.dp(2), activity.dp(6), activity.dp(2), 0)
        }
        body.addView(warningText)
        scroll.addView(body)
        panel.addView(scroll)

        val actions = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, activity.dp(8), 0, 0)
        }
        val test = activity.outlineButton(activity.getString(R.string.test_connection))
        test.textSize = 12.5f
        test.setOnClickListener { testConnection() }
        actions.addView(test, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.45f))
        val save = activity.primaryButton(activity.getString(R.string.save))
        save.setOnClickListener { saveAddress() }
        actions.addView(save, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.55f).apply {
            marginStart = activity.dp(8)
        })
        panel.addView(actions)

        dialog.setContentView(panel, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        dialog.window?.let { window ->
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window.setLayout((metrics.widthPixels - activity.dp(32)).coerceAtLeast(activity.dp(280)), (metrics.heightPixels * 0.88f).toInt())
            window.setGravity(Gravity.CENTER)
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0.38f)
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        refreshProtocol()
        refreshEncoding()
        refreshWarnings()
        dialog.show()
        dialog.window?.setLayout((metrics.widthPixels - activity.dp(32)).coerceAtLeast(activity.dp(280)), (metrics.heightPixels * 0.88f).toInt())
    }

    private fun fieldLabel(value: String): View =
        activity.textView(value, 11.5f, R.color.weilian_on_surface_variant, true).apply {
            setPadding(activity.dp(2), 0, 0, activity.dp(6))
        }

    private fun refreshProtocol() {
        FtpProtocol.entries.forEachIndexed { index, p ->
            val button = protocolButtons.getChildAt(index) as? com.google.android.material.button.MaterialButton ?: return@forEachIndexed
            val selected = p == protocol
            button.backgroundTintList = activity.colorState(if (selected) R.color.weilian_primary else R.color.weilian_surface)
            button.setTextColor(activity.color(if (selected) R.color.weilian_on_primary else R.color.weilian_on_surface))
            button.strokeColor = activity.colorState(if (selected) R.color.weilian_primary else R.color.weilian_outline_variant)
        }
        tlsStrictRow.visible(protocol.isTls)
        refreshWarnings()
    }

    private fun refreshEncoding() {
        listOf("AUTO", "UTF-8", "GBK").forEachIndexed { index, value ->
            val button = encodingButtons.getChildAt(index) as? com.google.android.material.button.MaterialButton ?: return@forEachIndexed
            val selected = value == encoding
            button.backgroundTintList = activity.colorState(if (selected) R.color.weilian_primary_container else R.color.weilian_surface)
            button.setTextColor(activity.color(if (selected) R.color.weilian_on_primary_container else R.color.weilian_on_surface))
        }
    }

    private fun refreshWarnings() {
        if (!::warningText.isInitialized) return
        val strict = if (::strictSwitch.isInitialized) strictSwitch.isChecked else true
        warningText.text = when {
            protocol == FtpProtocol.FTP -> activity.getString(R.string.ftp_plain_warning)
            !strict -> activity.getString(R.string.tls_self_signed_warning)
            else -> ""
        }
        warningText.visible(warningText.text.isNotBlank())
    }

    private fun buildCurrent(): ServerAddress? {
        val host = hostField.text?.toString()?.trim().orEmpty()
        if (host.isBlank()) {
            hostField.error = activity.getString(R.string.field_required)
            return null
        }
        val port = portField.text?.toString()?.trim()?.toIntOrNull()
        if (port == null || port !in 1..65535) {
            portField.error = activity.getString(R.string.invalid_port)
            return null
        }
        val strict = if (::strictSwitch.isInitialized) strictSwitch.isChecked else true
        return ServerAddress(
            id = original?.id ?: java.util.UUID.randomUUID().toString(),
            label = nameField.text?.toString()?.trim().orEmpty(),
            protocol = protocol,
            host = host,
            port = port,
            basePath = RemotePath.normalize(pathField.text?.toString()?.trim().orEmpty().ifBlank { "/" }),
            passive = if (::passiveSwitch.isInitialized) passiveSwitch.isChecked else true,
            encoding = encoding,
            strictTls = strict,
            lastPath = if (original != null && original.basePath == RemotePath.normalize(pathField.text?.toString().orEmpty().ifBlank { "/" })) {
                original.lastPath
            } else {
                RemotePath.normalize(pathField.text?.toString().orEmpty().ifBlank { "/" })
            },
        )
    }

    private fun testConnection() {
        val address = buildCurrent() ?: return
        val account = Account(
            name = "测试连接",
            username = usernameProvider(),
            password = passwordProvider(),
        )
        val progress = WeilianDialogs.progress(activity, activity.getString(R.string.testing))
        activity.lifecycleScope.launch {
            try {
                val start = System.currentTimeMillis()
                val info = FtpSession.testConnection(account, address, AppCore.settings.timeoutSeconds * 1000)
                val elapsed = System.currentTimeMillis() - start
                progress.dismiss()
                WeilianDialogs.message(
                    activity,
                    activity.getString(R.string.test_success),
                    activity.getString(
                        R.string.connection_info,
                        info.server,
                        info.workingDirectory,
                        elapsed,
                    ),
                )
            } catch (t: Throwable) {
                progress.dismiss()
                WeilianDialogs.message(
                    activity,
                    activity.getString(R.string.test_failed),
                    FtpErrors.friendly(t, "连接"),
                )
            }
        }
    }

    private fun saveAddress() {
        val address = buildCurrent() ?: return
        onSave(address)
        dialog.dismiss()
    }
}
