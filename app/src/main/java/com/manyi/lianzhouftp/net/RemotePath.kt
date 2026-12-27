package com.manyi.lianzhouftp.net

object RemotePath {
    private val invalidLocal = Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]")

    /** 规整远程 POSIX 路径，允许 .. 但不能越过根。 */
    fun normalize(path: String, base: String = "/"): String {
        val raw = path.trim().replace('\\', '/').ifBlank { "/" }
        val absolute = if (raw.startsWith("/")) raw else base.trimEnd('/') + "/" + raw
        val stack = ArrayDeque<String>()
        for (segment in absolute.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(segment)
            }
        }
        return "/" + stack.joinToString("/")
    }

    fun child(parent: String, name: String): String {
        if (name.isBlank() || name == "." || name == ".." || name.contains('/')) {
            return normalize(parent)
        }
        return normalize(parent.trimEnd('/') + "/" + name)
    }

    fun parent(path: String): String {
        val normalized = normalize(path)
        if (normalized == "/") return "/"
        val cut = normalized.lastIndexOf('/')
        return if (cut <= 0) "/" else normalized.substring(0, cut)
    }

    fun name(path: String): String {
        val normalized = normalize(path)
        return if (normalized == "/") "/" else normalized.substringAfterLast('/')
    }

    fun isRoot(path: String): Boolean = normalize(path) == "/"

    fun isSameOrInside(path: String, base: String): Boolean {
        val p = normalize(path)
        val b = normalize(base)
        return p == b || p == "/" || p.startsWith(b.trimEnd('/') + "/")
    }

    fun relative(path: String, base: String): String {
        val p = normalize(path)
        val b = normalize(base)
        if (p == b) return ""
        return if (b == "/") p.removePrefix("/") else p.removePrefix(b.trimEnd('/') + "/")
    }

    fun segments(path: String, base: String = "/"): List<String> {
        val rel = relative(path, base)
        return rel.split('/').filter { it.isNotBlank() }
    }

    fun localSegments(path: String, base: String): List<String> =
        segments(path, base).map { safeSegment(it) }.filter { it.isNotBlank() }

    fun safeSegment(segment: String): String {
        var value = segment.replace(invalidLocal, "_").trim()
        while (value.endsWith(".") || value.endsWith(" ")) value = value.dropLast(1)
        if (value.isBlank() || value == "." || value == "..") value = "_"
        return value.take(120)
    }

    fun safeFileName(name: String, fallback: String = "file"): String {
        val safe = safeSegment(name)
        return if (safe == "_") fallback else safe
    }

    fun withSuffix(name: String, suffix: Int): String {
        if (suffix <= 0) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        return "$base ($suffix)$ext"
    }

    fun display(base: String, path: String): String {
        val b = normalize(base)
        val p = normalize(path)
        if (p == b) return "/"
        val rel = relative(p, b)
        return "/" + rel
    }
}