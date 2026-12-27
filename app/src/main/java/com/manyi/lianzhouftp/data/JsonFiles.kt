package com.manyi.lianzhouftp.data

import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets

object JsonFiles {
    fun read(file: File): JSONObject? {
        if (!file.exists()) return null
        return runCatching { JSONObject(file.readText(StandardCharsets.UTF_8)) }.getOrNull()
    }

    fun write(file: File, json: JSONObject) {
        val parent = file.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        val atomic = AtomicFile(file)
        var output: java.io.FileOutputStream? = null
        try {
            output = atomic.startWrite()
            output.write(json.toString(2).toByteArray(StandardCharsets.UTF_8))
            atomic.finishWrite(output)
        } catch (t: Throwable) {
            output?.let { atomic.failWrite(it) }
            throw t
        }
    }
}