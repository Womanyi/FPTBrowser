package com.manyi.lianzhouftp.data

import android.content.Context
import com.manyi.lianzhouftp.data.model.Account
import com.manyi.lianzhouftp.data.model.FtpProtocol
import com.manyi.lianzhouftp.data.model.ServerAddress
import com.manyi.lianzhouftp.net.RemotePath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class AccountStore(context: Context) {
    private val file = File(context.filesDir, "accounts.json")
    private val lock = Any()
    private val _accounts = MutableStateFlow<List<Account>>(emptyList())
    val accounts: StateFlow<List<Account>> = _accounts.asStateFlow()

    init {
        _accounts.value = readFromDisk()
    }

    fun all(): List<Account> = _accounts.value

    fun get(id: String?): Account? = _accounts.value.firstOrNull { it.id == id }

    fun nextColorIndex(): Int = _accounts.value.size % 6

    fun save(account: Account): Account {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            val normalizedAddresses = account.addresses.map { address ->
                address.copy(
                    host = address.host.trim(),
                    basePath = RemotePath.normalize(address.basePath.ifBlank { "/" }),
                    lastPath = RemotePath.normalize(address.lastPath.ifBlank { address.basePath }),
                    port = address.port.coerceIn(1, 65535),
                )
            }
            if (normalizedAddresses.isEmpty()) error("至少需要一个服务器地址")
            val active = normalizedAddresses.firstOrNull { it.id == account.activeAddressId }
                ?: normalizedAddresses.first()
            val passwordEnc = when {
                account.password.isNotEmpty() -> Crypto.encrypt(account.password)
                account.passwordEnc.isNotEmpty() -> account.passwordEnc
                else -> ""
            }
            val saved = account.copy(
                name = account.name.trim().ifBlank { account.username.trim() },
                username = account.username.trim(),
                addresses = normalizedAddresses,
                activeAddressId = active.id,
                passwordEnc = passwordEnc,
                lastPath = RemotePath.normalize(account.lastPath.ifBlank { active.basePath }),
                updatedAt = now,
            )
            val list = _accounts.value.toMutableList()
            val index = list.indexOfFirst { it.id == saved.id }
            if (index >= 0) list[index] = saved else list.add(saved)
            _accounts.value = list
            writeToDisk(list)
            return saved
        }
    }

    fun delete(id: String) {
        synchronized(lock) {
            val list = _accounts.value.filterNot { it.id == id }
            _accounts.value = list
            writeToDisk(list)
        }
    }

    fun touch(accountId: String, addressId: String, path: String) {
        synchronized(lock) {
            val current = _accounts.value.toMutableList()
            val index = current.indexOfFirst { it.id == accountId }
            if (index < 0) return
            val account = current[index]
            val normalized = RemotePath.normalize(path)
            val addresses = account.addresses.map {
                if (it.id == addressId) it.copy(lastPath = normalized) else it
            }
            current[index] = account.copy(
                activeAddressId = addressId,
                lastPath = normalized,
                addresses = addresses,
                updatedAt = System.currentTimeMillis(),
            )
            _accounts.value = current
            writeToDisk(current)
        }
    }

    private fun readFromDisk(): List<Account> {
        val root = JsonFiles.read(file) ?: return emptyList()
        val array = root.optJSONArray("accounts") ?: return emptyList()
        val result = ArrayList<Account>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            runCatching { parseAccount(obj) }.getOrNull()?.let(result::add)
        }
        return result
    }

    private fun parseAccount(obj: JSONObject): Account {
        val encrypted = obj.optString("passwordEnc")
        val addressesJson = obj.optJSONArray("addresses") ?: JSONArray()
        val addresses = ArrayList<ServerAddress>(addressesJson.length())
        for (i in 0 until addressesJson.length()) {
            val a = addressesJson.optJSONObject(i) ?: continue
            val protocol = FtpProtocol.fromName(a.optString("protocol"))
            addresses.add(
                ServerAddress(
                    id = a.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                    label = a.optString("label"),
                    protocol = protocol,
                    host = a.optString("host"),
                    port = a.optInt("port", protocol.defaultPort).coerceIn(1, 65535),
                    basePath = RemotePath.normalize(a.optString("basePath", "/")),
                    passive = a.optBoolean("passive", true),
                    encoding = a.optString("encoding", "AUTO").ifBlank { "AUTO" },
                    strictTls = a.optBoolean("strictTls", true),
                    lastPath = RemotePath.normalize(a.optString("lastPath", "/")),
                )
            )
        }
        return Account(
            id = obj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
            name = obj.optString("name"),
            username = obj.optString("username"),
            password = Crypto.decrypt(encrypted),
            passwordEnc = encrypted,
            addresses = addresses,
            activeAddressId = obj.optString("activeAddressId"),
            colorIndex = obj.optInt("colorIndex", 0),
            lastPath = RemotePath.normalize(obj.optString("lastPath", "/")),
            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
        )
    }

    private fun writeToDisk(list: List<Account>) {
        val root = JSONObject()
        root.put("version", 1)
        val array = JSONArray()
        list.forEach { account ->
            val obj = JSONObject()
            obj.put("id", account.id)
            obj.put("name", account.name)
            obj.put("username", account.username)
            obj.put("passwordEnc", account.passwordEnc)
            obj.put("activeAddressId", account.activeAddressId)
            obj.put("colorIndex", account.colorIndex)
            obj.put("lastPath", account.lastPath)
            obj.put("createdAt", account.createdAt)
            obj.put("updatedAt", account.updatedAt)
            val addresses = JSONArray()
            account.addresses.forEach { address ->
                addresses.put(
                    JSONObject().apply {
                        put("id", address.id)
                        put("label", address.label)
                        put("protocol", address.protocol.name)
                        put("host", address.host)
                        put("port", address.port)
                        put("basePath", address.basePath)
                        put("passive", address.passive)
                        put("encoding", address.encoding)
                        put("strictTls", address.strictTls)
                        put("lastPath", address.lastPath)
                    }
                )
            }
            obj.put("addresses", addresses)
            array.put(obj)
        }
        root.put("accounts", array)
        JsonFiles.write(file, root)
    }
}