package com.manyi.lianzhouftp.ui

import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.widget.AppCompatEditText
import androidx.lifecycle.lifecycleScope
import com.manyi.lianzhouftp.AppCore
import com.manyi.lianzhouftp.R
import com.manyi.lianzhouftp.data.model.Account
import com.manyi.lianzhouftp.data.model.FtpProtocol
import com.manyi.lianzhouftp.data.model.ServerAddress
import com.manyi.lianzhouftp.ui.design.BaseActivity
import com.manyi.lianzhouftp.ui.design.WeilianDialogs
import com.manyi.lianzhouftp.ui.design.card
import com.manyi.lianzhouftp.ui.design.color
import com.manyi.lianzhouftp.ui.design.dp
import com.manyi.lianzhouftp.ui.design.gradientBg
import com.manyi.lianzhouftp.ui.design.iconButton
import com.manyi.lianzhouftp.ui.design.image
import com.manyi.lianzhouftp.ui.design.inputField
import com.manyi.lianzhouftp.ui.design.outlineButton
import com.manyi.lianzhouftp.ui.design.primaryButton
import com.manyi.lianzhouftp.ui.design.roundedBg
import com.manyi.lianzhouftp.ui.design.section
import com.manyi.lianzhouftp.ui.design.tag
import com.manyi.lianzhouftp.ui.design.textButton
import com.manyi.lianzhouftp.ui.design.textView
import com.manyi.lianzhouftp.ui.design.visible

class AccountEditActivity : BaseActivity() {
    private var existing: Account? = null
    private val addresses = mutableListOf<ServerAddress>()
    private var activeAddressId = ""
    private var dirty = false

    private lateinit var nameField: AppCompatEditText
    private lateinit var usernameField: AppCompatEditText
    private lateinit var passwordField: AppCompatEditText
    private lateinit var addressList: LinearLayout
    private lateinit var addressCountView: android.widget.TextView
    private var passwordVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppCore.init(this)
        existing = intent.getStringExtra("account_id")?.let { AppCore.accounts.get(it) }
        existing?.let {
            addresses.addAll(it.addresses)
            activeAddressId = it.activeAddressId.ifBlank { it.addresses.firstOrNull()?.id.orEmpty() }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(R.color.weilian_background))
        }
        root.addView(buildTopBar())
        val scroll = ScrollView(this).apply {
            isFillViewport = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(22))
        }
        body.addView(buildIntro())
        body.addView(spacer(14))
        body.addView(fieldLabel(getString(R.string.account_name)))
        nameField = inputField(getString(R.string.account_name), existing?.name.orEmpty())
        body.addView(nameField)
        body.addView(spacer(10))
        body.addView(fieldLabel(getString(R.string.username)))
        usernameField = inputField(getString(R.string.username), existing?.username.orEmpty()).apply {
            inputType = InputType.TYPE_CLASS_TEXT
        }
        body.addView(usernameField)
        body.addView(spacer(10))
        body.addView(fieldLabel(getString(R.string.password)))
        body.addView(buildPasswordRow())
        if (existing?.passwordEnc?.isNotBlank() == true && existing?.password.isNullOrEmpty()) {
            body.addView(textView(getString(R.string.password_missing), 11.5f, R.color.weilian_warning).apply {
                setPadding(dp(2), dp(6), 0, 0)
            })
        }
        body.addView(spacer(18))

        val addressHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        addressHeader.addView(section(getString(R.string.addresses)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addressCountView = textView("", 11.5f, R.color.weilian_on_surface_variant)
        addressHeader.addView(addressCountView)
        body.addView(addressHeader)
        body.addView(textView("一个账号可保存多个服务器地址，浏览时随时切换。", 11.5f, R.color.weilian_on_surface_variant).apply {
            setPadding(0, dp(3), 0, dp(8))
        })
        addressList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(addressList)
        val addAddress = outlineButton(getString(R.string.add_address), R.drawable.ic_add)
        addAddress.setOnClickListener { editAddress(null) }
        body.addView(addAddress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
        })
        scroll.addView(body)
        root.addView(scroll)
        root.addView(buildBottomBar())
        setContentView(root)
        renderAddresses()
        nameField.addTextChangedListener(watcher())
        usernameField.addTextChangedListener(watcher())
        passwordField.addTextChangedListener(watcher())
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (dirty) confirmDiscard() else finish()
            }
        })
    }

    private fun buildTopBar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(12), dp(6))
            setBackgroundColor(color(R.color.weilian_background))
        }
        val back = iconButton(R.drawable.ic_back, R.color.weilian_on_surface, background = false)
        back.setOnClickListener { if (dirty) confirmDiscard() else finish() }
        bar.addView(back)
        bar.addView(textView(if (existing == null) getString(R.string.new_account) else getString(R.string.edit_account), 18f, R.color.weilian_on_background, true).apply {
            setPadding(dp(6), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (existing != null) {
            val delete = iconButton(R.drawable.ic_delete, R.color.weilian_error, background = false)
            delete.setOnClickListener {
                WeilianDialogs.confirm(
                    this,
                    getString(R.string.delete_account),
                    getString(R.string.delete_account_message),
                    positive = getString(R.string.delete),
                    danger = true,
                ) {
                    AppCore.accounts.delete(existing!!.id)
                    dirty = false
                    finish()
                }
            }
            bar.addView(delete)
        }
        return bar
    }

    private fun buildIntro(): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = gradientBg(20f, color(R.color.weilian_primary_container), color(R.color.weilian_secondary_container))
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        box.addView(image(R.drawable.ic_link, 26, R.color.weilian_primary))
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        texts.addView(textView("把站点收进涟舟", 15f, R.color.weilian_on_surface, true))
        texts.addView(textView("账号共用用户名与密码；每个地址可以有自己的根路径和编码。", 11.5f, R.color.weilian_on_surface_variant).apply {
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, dp(3), 0, 0)
        })
        box.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return box
    }

    private fun buildPasswordRow(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        passwordField = inputField(getString(R.string.password), existing?.password.orEmpty(), password = true).apply {
            setPadding(dp(14), dp(12), dp(48), dp(12))
        }
        row.addView(passwordField, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val eye = iconButton(R.drawable.ic_eye, R.color.weilian_on_surface_variant, background = false)
        eye.setOnClickListener {
            passwordVisible = !passwordVisible
            val selection = passwordField.selectionEnd
            passwordField.inputType = if (passwordVisible) {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            } else {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            passwordField.setSelection(selection.coerceIn(0, passwordField.text?.length ?: 0))
            eye.setIconResource(if (passwordVisible) R.drawable.ic_eye_off else R.drawable.ic_eye)
        }
        row.addView(eye, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginStart = dp(6) })
        return row
    }

    private fun buildBottomBar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(12))
            setBackgroundColor(color(R.color.weilian_surface))
        }
        val cancel = outlineButton(getString(R.string.cancel))
        cancel.setOnClickListener { if (dirty) confirmDiscard() else finish() }
        bar.addView(cancel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.34f))
        val save = primaryButton(getString(R.string.save))
        save.setOnClickListener { saveAccount() }
        bar.addView(save, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.66f).apply {
            marginStart = dp(8)
        })
        return bar
    }

    private fun renderAddresses() {
        if (!::addressList.isInitialized) return
        addressCountView.text = "${addresses.size} 个"
        addressList.removeAllViews()
        if (addresses.isEmpty()) {
            val empty = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = roundedBg(color(R.color.weilian_surface), 20f, color(R.color.weilian_outline))
                setPadding(dp(16), dp(18), dp(16), dp(18))
            }
            empty.addView(image(R.drawable.ic_link, 24, R.color.weilian_icon_muted))
            empty.addView(textView("还没有服务器地址", 13f, R.color.weilian_on_surface_variant).apply {
                setPadding(0, dp(8), 0, 0)
            })
            addressList.addView(empty)
            return
        }
        addresses.forEach { address ->
            val card = card()
            card.isClickable = true
            val body = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(12), dp(9))
            }
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            header.addView(protocolTag(address.protocol))
            header.addView(textView(address.label.ifBlank { address.host }, 14f, R.color.weilian_on_surface, true).apply {
                setPadding(dp(8), 0, 0, 0)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (address.id == activeAddressId) {
                header.addView(tag(getString(R.string.primary_address), R.color.weilian_secondary_container, R.color.weilian_on_secondary_container))
            }
            body.addView(header)
            body.addView(textView("${address.host}:${address.port}", 12f, R.color.weilian_on_surface_variant).apply {
                setPadding(dp(2), dp(5), 0, 0)
            })
            val meta = buildString {
                append("根路径 ").append(address.basePath)
                append(" · ").append(if (address.passive) "被动" else "主动")
                append(" · ").append(address.encoding)
                if (address.protocol.isTls && !address.strictTls) append(" · 自签名")
            }
            body.addView(textView(meta, 10.5f, R.color.weilian_icon_muted).apply {
                setPadding(dp(2), dp(4), 0, dp(2))
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            if (address.id != activeAddressId) {
                val primary = textButton(getString(R.string.set_primary), R.color.weilian_secondary)
                primary.setOnClickListener {
                    activeAddressId = address.id
                    dirty = true
                    renderAddresses()
                }
                actions.addView(primary)
            }
            val edit = textButton(getString(R.string.edit_address), R.color.weilian_on_surface_variant)
            edit.setOnClickListener { editAddress(address) }
            actions.addView(edit)
            val delete = textButton(getString(R.string.delete_address), R.color.weilian_error)
            delete.setOnClickListener { deleteAddress(address) }
            actions.addView(delete)
            actions.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            body.addView(actions)
            card.addView(body)
            card.setOnClickListener { editAddress(address) }
            addressList.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(9)
            })
        }
    }

    private fun protocolTag(protocol: FtpProtocol): View {
        val tls = protocol.isTls
        return tag(
            protocol.label,
            if (tls) R.color.weilian_secondary_container else R.color.weilian_primary_container,
            if (tls) R.color.weilian_on_secondary_container else R.color.weilian_on_primary_container,
        )
    }

    private fun editAddress(address: ServerAddress?) {
        AddressDialog(
            this,
            address,
            usernameProvider = { usernameField.text?.toString().orEmpty() },
            passwordProvider = { passwordField.text?.toString().orEmpty() },
        ) { saved ->
            val index = addresses.indexOfFirst { it.id == saved.id }
            if (index >= 0) addresses[index] = saved else addresses.add(saved)
            if (activeAddressId.isBlank()) activeAddressId = saved.id
            dirty = true
            renderAddresses()
            if (saved.protocol == FtpProtocol.FTP) {
                toast(getString(R.string.ftp_plain_warning))
            } else if (!saved.strictTls) {
                toast(getString(R.string.tls_self_signed_warning))
            }
        }.show()
    }

    private fun deleteAddress(address: ServerAddress) {
        if (addresses.size <= 1) {
            toast("至少保留一个服务器地址")
            return
        }
        WeilianDialogs.confirm(
            this,
            getString(R.string.delete_address),
            getString(R.string.delete_address_message),
            positive = getString(R.string.delete),
            danger = true,
        ) {
            addresses.removeAll { it.id == address.id }
            if (activeAddressId == address.id) activeAddressId = addresses.firstOrNull()?.id.orEmpty()
            dirty = true
            renderAddresses()
        }
    }

    private fun saveAccount() {
        if (addresses.isEmpty()) {
            toast(getString(R.string.at_least_one_address))
            return
        }
        val name = nameField.text?.toString()?.trim().orEmpty()
        val username = usernameField.text?.toString()?.trim().orEmpty()
        val password = passwordField.text?.toString().orEmpty()
        val current = existing
        val account = Account(
            id = current?.id ?: java.util.UUID.randomUUID().toString(),
            name = name.ifBlank { username.ifBlank { "我的站点" } },
            username = username,
            password = password,
            passwordEnc = current?.passwordEnc.orEmpty(),
            addresses = addresses.toList(),
            activeAddressId = activeAddressId.ifBlank { addresses.first().id },
            colorIndex = current?.colorIndex ?: AppCore.accounts.nextColorIndex(),
            lastPath = current?.lastPath ?: addresses.first().basePath,
            createdAt = current?.createdAt ?: System.currentTimeMillis(),
        )
        runCatching { AppCore.accounts.save(account) }
            .onSuccess {
                dirty = false
                setResult(RESULT_OK)
                toast(getString(R.string.saved))
                finish()
            }
            .onFailure {
                WeilianDialogs.message(this, "保存失败", it.message ?: "请检查填写内容")
            }
    }

    private fun confirmDiscard() {
        WeilianDialogs.confirm(
            this,
            "放弃修改？",
            getString(R.string.unsaved_changes),
            positive = "放弃",
            danger = true,
        ) {
            dirty = false
            finish()
        }
    }

    private fun fieldLabel(value: String): View =
        textView(value, 11.5f, R.color.weilian_on_surface_variant, true).apply {
            setPadding(dp(2), 0, 0, dp(6))
        }

    private fun watcher(): TextWatcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(s: Editable?) {
            dirty = true
        }
    }

    private fun spacer(height: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(height))
    }
}
