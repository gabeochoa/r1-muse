package dev.cameronpak.muser1.transport

import org.json.JSONArray
import org.json.JSONObject

internal object PictureRefs {
    private val picture = listOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".avif", ".heic", ".heif")
    private val named = listOf("image", "photo", "picture", "thumbnail", "screenshot")
    fun isPicture(path: String) = path.substringBefore('?').substringBefore('#').lowercase().let { p -> picture.any { p.endsWith(it) } }
    fun node(v: Any?): Any? = if (v is String && v.firstOrNull() in listOf('{', '[')) runCatching { if (v[0] == '{') JSONObject(v) else JSONArray(v) }.getOrDefault(v) else v
    /** Pictures in a card's data. An address that does not end as a picture counts only under a name that says it is one: a link is not a picture. */
    fun from(value: Any?, key: String = "", depth: Int = 0): List<String> {
        if (depth > 7) return emptyList()
        return when (val v = node(value)) {
            is String -> {
                val bare = '.' !in v.substringBefore('?').substringAfterLast('/')
                val says = named.any { it in key.lowercase() } || "preview" in key.substringAfterLast('.').lowercase()
                if (v.isNotBlank() && v != "null" && (isPicture(v) || says && bare && (v.startsWith("https://") || "/fs/raw/" in v || v.startsWith("sandbox:")))) listOf(v) else emptyList()
            }
            is JSONArray -> (0 until v.length()).flatMap { from(v.opt(it), key, depth + 1) }
            is JSONObject -> v.keys().asSequence().flatMap { k -> from(v.opt(k), "$key.$k", depth + 1) }.toList()
            else -> emptyList()
        }
    }
    /** The workspace path in an address on Muse's own machine; empty for any other address. */
    fun workspace(url: String) = runCatching { java.net.URLDecoder.decode(url.substringAfter("/fs/raw/", "").substringBefore('?'), "UTF-8") }.getOrDefault("")
    /** At most six, and not the same picture twice: a workspace file also comes with a web copy that needs a sign-in. */
    fun tidy(all: List<String>): List<String> {
        val own = all.filter { it.isNotBlank() && it != "null" }.distinctBy { it.removePrefix("sandbox:").trimStart('/') }
        return (if (own.any { !it.startsWith("https://") }) own.filter { !(it.startsWith("https://") && "/media/raw/" in it) } else own).take(6)
    }
}
