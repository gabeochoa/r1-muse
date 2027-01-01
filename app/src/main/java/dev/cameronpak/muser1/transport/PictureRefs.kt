package dev.cameronpak.muser1.transport

import org.json.JSONArray
import org.json.JSONObject

internal object PictureRefs {
    fun node(v: Any?): Any? = if (v is String && v.firstOrNull() in listOf('{', '[')) runCatching { if (v[0] == '{') JSONObject(v) else JSONArray(v) }.getOrDefault(v) else v
    fun from(value: Any?, key: String = "", depth: Int = 0): List<String> {
        if (depth > 7) return emptyList()
        return when (val v = node(value)) {
            is String -> {
                val path = v.substringBefore('?').lowercase()
                val named = listOf("image", "photo", "picture", "thumbnail", "preview", "attachment", "file", "path", "url").any { it in key.lowercase() }
                if (v.isNotBlank() && v != "null" && (listOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".avif", ".heic", ".heif").any { path.endsWith(it) } || named && (v.startsWith("https://") || "/fs/raw/" in v || v.startsWith("sandbox:"))))
                    listOf(v) else emptyList()
            }
            is JSONArray -> (0 until v.length()).flatMap { from(v.opt(it), key, depth + 1) }
            is JSONObject -> v.keys().asSequence().flatMap { k -> from(v.opt(k), k, depth + 1) }.toList()
            else -> emptyList()
        }
    }
}
