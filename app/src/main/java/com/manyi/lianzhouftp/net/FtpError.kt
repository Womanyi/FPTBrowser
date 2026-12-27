package com.manyi.lianzhouftp.net

import java.io.IOException

class FtpException(
    override val message: String,
    val replyCode: Int = 0,
    cause: Throwable? = null,
) : IOException(message, cause)

object FtpErrors {
    fun friendly(error: Throwable, context: String = "操作"): String {
        val raw = error.message?.trim().orEmpty()
        return when (error) {
            is FtpException -> raw.ifBlank { "$context 失败" }
            is java.net.UnknownHostException -> "找不到服务器地址，请检查主机名"
            is java.net.ConnectException -> "连接被拒绝，请检查地址与端口"
            is java.net.SocketTimeoutException -> "连接超时，请检查网络或服务器状态"
            is java.net.NoRouteToHostException -> "无法到达服务器，请检查网络"
            is javax.net.ssl.SSLException -> "TLS 握手失败，请检查协议、端口或证书设置"
            is java.io.FileNotFoundException -> "文件不存在或没有访问权限"
            is SecurityException -> "没有访问权限"
            is IOException -> raw.ifBlank { "$context 失败，请稍后重试" }
            else -> raw.ifBlank { "$context 失败：${error.javaClass.simpleName}" }
        }
    }

    fun replyMessage(code: Int, serverReply: String?): String {
        val detail = serverReply?.trim()?.lineSequence()?.firstOrNull()?.take(160)
        return when (code) {
            421 -> "服务器连接数已满或暂时不可用"
            425 -> "无法建立数据传输连接"
            426 -> "数据传输中断"
            430 -> "用户名或密码错误"
            434 -> "请求的地址不可用"
            450 -> "文件暂时不可用"
            451 -> "服务器处理失败"
            452 -> "服务器空间不足"
            500 -> "服务器不支持该操作"
            501 -> "参数不正确"
            502 -> "服务器未实现该操作"
            503 -> "登录顺序不正确"
            504 -> "服务器不支持该参数"
            530 -> "登录失败，请检查用户名和密码"
            532 -> "需要权限才能执行该操作"
            550 -> "文件不存在或没有权限"
            551 -> "页面类型无效"
            552 -> "超过存储分配"
            553 -> "文件名不允许"
            else -> detail?.takeIf { it.isNotBlank() } ?: "服务器返回错误码 $code"
        }
    }
}