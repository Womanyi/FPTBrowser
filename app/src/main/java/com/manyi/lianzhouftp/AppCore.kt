package com.manyi.lianzhouftp

import android.content.Context
import com.manyi.lianzhouftp.data.AccountStore
import com.manyi.lianzhouftp.data.PreviewCache
import com.manyi.lianzhouftp.data.SettingsStore
import com.manyi.lianzhouftp.data.TransferStore
import com.manyi.lianzhouftp.data.model.Account
import com.manyi.lianzhouftp.data.model.FtpProtocol
import com.manyi.lianzhouftp.data.model.ServerAddress
import com.manyi.lianzhouftp.data.model.TransferTask
import com.manyi.lianzhouftp.net.RemotePath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object AppCore {
    @Volatile
    private var initialized = false

    lateinit var appContext: Context
        private set

    lateinit var accounts: AccountStore
        private set

    lateinit var settings: SettingsStore
        private set

    lateinit var transfers: TransferStore
        private set

    lateinit var cache: PreviewCache
        private set

    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            appContext = context.applicationContext
            accounts = AccountStore(appContext)
            settings = SettingsStore(appContext)
            transfers = TransferStore(appContext)
            cache = PreviewCache(appContext)
            initialized = true
            scope.launch { cache.cleanupStartup() }
        }
    }

    fun taskFor(
        account: Account,
        address: ServerAddress,
        path: String,
        name: String,
        isDirectory: Boolean,
        size: Long,
    ): TransferTask = TransferTask(
        accountId = account.id,
        accountName = account.safeName,
        addressId = address.id,
        remotePath = RemotePath.normalize(path),
        name = name,
        isDirectory = isDirectory,
        size = size,
    )

    /**
     * 首次升级时预置局域网默认服务器。只执行一次；不会覆盖已有账号。
     * IIS FTP 的 LIST 使用 GBK，默认地址直接使用 GBK，避免中文目录显示为空或乱码。
     */
    fun ensureDefaultServer() {
        if (settings.defaultServerSeeded) return
        val all = accounts.all()
        val existing = all.firstOrNull { account ->
            account.addresses.any { it.host == "192.168.6.3" }
        }
        if (existing != null) {
            val target = existing.addresses.first { it.host == "192.168.6.3" }
            val updatedAddresses = existing.addresses.map {
                if (it.id == target.id && (it.encoding.equals("AUTO", true) || it.encoding.equals("UTF-8", true))) {
                    it.copy(encoding = "GBK")
                } else it
            }
            runCatching {
                accounts.save(
                    existing.copy(
                        activeAddressId = target.id,
                        addresses = updatedAddresses,
                    )
                )
            }.onSuccess { settings.defaultServerSeeded = true }
            return
        }
        val address = ServerAddress(
            label = "局域网 192.168.6.3",
            protocol = FtpProtocol.FTP,
            host = "192.168.6.3",
            port = 21,
            basePath = "/",
            passive = true,
            encoding = "GBK",
            strictTls = true,
            lastPath = "/",
        )
        val account = Account(
            name = "本地 FTP",
            username = "anonymous",
            password = "anonymous@",
            addresses = listOf(address),
            activeAddressId = address.id,
            colorIndex = accounts.nextColorIndex(),
            lastPath = "/",
        )
        runCatching { accounts.save(account) }
            .onSuccess { settings.defaultServerSeeded = true }
    }
}
