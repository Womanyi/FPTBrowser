package com.manyi.lianzhouftp.data.model

import java.io.File
import java.util.UUID

enum class FtpProtocol(val label: String, val defaultPort: Int, val scheme: String) {
    FTP("FTP", 21, "ftp"),
    FTPES("FTPES", 21, "ftpes"),
    FTPS("FTPS", 990, "ftps");

    val isTls: Boolean get() = this != FTP
    val shortLabel: String get() = if (this == FTP) "FTP" else "FTPS"

    companion object {
        fun fromName(value: String?): FtpProtocol =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: FTP
    }
}

data class ServerAddress(
    val id: String = UUID.randomUUID().toString(),
    val label: String = "",
    val protocol: FtpProtocol = FtpProtocol.FTP,
    val host: String = "",
    val port: Int = protocol.defaultPort,
    val basePath: String = "/",
    val passive: Boolean = true,
    val encoding: String = "AUTO",
    val strictTls: Boolean = true,
    val lastPath: String = basePath,
) {
    val displayName: String
        get() = label.ifBlank { host.ifBlank { "未命名地址" } }

    val endpoint: String
        get() = "$host:$port"

    fun summary(): String = "${protocol.label} · $host:$port"
}

data class Account(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val username: String = "",
    val password: String = "",
    val passwordEnc: String = "",
    val addresses: List<ServerAddress> = emptyList(),
    val activeAddressId: String = "",
    val colorIndex: Int = 0,
    val lastPath: String = "/",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val activeAddress: ServerAddress?
        get() = addresses.firstOrNull { it.id == activeAddressId } ?: addresses.firstOrNull()

    val addressCount: Int get() = addresses.size

    val safeName: String get() = name.ifBlank { username.ifBlank { "未命名站点" } }

    fun withActiveAddress(addressId: String): Account =
        copy(activeAddressId = addressId, updatedAt = System.currentTimeMillis())

    override fun toString(): String = "Account(id=$id, name=$name, addresses=$addressCount)"
}

data class RemoteEntry(
    val name: String,
    val path: String,
    val size: Long,
    val modified: Long,
    val isDirectory: Boolean,
    val isSymlink: Boolean = false,
) {
    val kind: FileKind get() = FileKind.of(name, isDirectory)
}

enum class FileKind(val label: String) {
    FOLDER("文件夹"),
    WORD("Word 文档"),
    PPT("PPT 演示文稿"),
    EXCEL("Excel 表格"),
    PDF("PDF 文档"),
    IMAGE("图片"),
    TEXT("文本"),
    AUDIO("音频"),
    VIDEO("视频"),
    ARCHIVE("压缩包"),
    OTHER("文件");

    companion object {
        private val image = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "svg")
        private val text = setOf("txt", "md", "log", "json", "xml", "html", "htm", "css", "js", "kt", "java", "py", "ini", "conf", "yaml", "yml", "csv", "properties", "sh")
        private val audio = setOf("mp3", "wav", "flac", "aac", "ogg", "m4a", "opus", "wma")
        private val video = setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "flv", "m4v", "ts")
        private val archive = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz")
        private val word = setOf("doc", "docx", "rtf", "odt")
        private val ppt = setOf("ppt", "pptx", "key", "odp")
        private val excel = setOf("xls", "xlsx", "ods")

        fun of(name: String, isDirectory: Boolean): FileKind {
            if (isDirectory) return FOLDER
            val ext = name.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "pdf" -> PDF
                in word -> WORD
                in ppt -> PPT
                in excel -> EXCEL
                in image -> IMAGE
                in text -> TEXT
                in audio -> AUDIO
                in video -> VIDEO
                in archive -> ARCHIVE
                "epub" -> OTHER
                else -> OTHER
            }
        }
    }
}

enum class SortMode(val label: String) {
    NAME("名称"),
    SIZE("大小"),
    DATE("修改时间");

    companion object {
        fun fromName(value: String?): SortMode =
            entries.firstOrNull { it.name == value } ?: NAME
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色");

    companion object {
        fun fromName(value: String?): ThemeMode =
            entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

enum class TransferStatus {
    QUEUED, RUNNING, PAUSED, DONE, FAILED, CANCELED;

    val isActive: Boolean get() = this == QUEUED || this == RUNNING || this == PAUSED
    val isFinished: Boolean get() = this == DONE || this == FAILED || this == CANCELED
}

data class TransferTask(
    val id: String = UUID.randomUUID().toString(),
    val accountId: String,
    val accountName: String,
    val addressId: String,
    val remotePath: String,
    val name: String,
    val isDirectory: Boolean = false,
    val size: Long = -1L,
    val status: TransferStatus = TransferStatus.QUEUED,
    val bytesDone: Long = 0L,
    val totalBytes: Long = 0L,
    val speed: Long = 0L,
    val error: String = "",
    val localUri: String = "",
    val localPath: String = "",
    val completedFiles: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val progress: Int
        get() = when {
            status == TransferStatus.DONE -> 100
            totalBytes > 0 -> ((bytesDone * 100) / totalBytes).toInt().coerceIn(0, 100)
            else -> 0
        }

    val displaySize: String
        get() = when {
            totalBytes > 0 -> com.manyi.lianzhouftp.util.Formatters.size(bytesDone) + " / " + com.manyi.lianzhouftp.util.Formatters.size(totalBytes)
            size > 0 -> com.manyi.lianzhouftp.util.Formatters.size(size)
            else -> ""
        }

    fun markCompletedFile(path: String): TransferTask = copy(
        completedFiles = (completedFiles + path).distinct(),
        updatedAt = System.currentTimeMillis(),
    )
}

data class PreviewItem(
    val path: String,
    val name: String,
    val size: Long,
    val kind: FileKind,
)

fun File.safeNameOr(fallback: String): String = name.ifBlank { fallback }
