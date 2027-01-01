package dev.cameronpak.muser1.transport

import org.json.JSONObject
import java.net.URI
import java.util.Base64

/** A web page as a small card: its name, its site and a picture. No Android here, so it can be tested. */
internal object LinkPreview {
    class Page(val title: String, val site: String, val image: String)
    private val address = Regex("""https://[^\s)\]>"'|]+""")
    private val marker = Regex("""\[\[[a-z0-9_]+:[^\]]*]]""")

    /** The pages a message links to; pictures, Muse's own files and links already drawn as a card are left out. */
    fun urls(text: String) = address.findAll(text.replace(marker, " ").replace(Regex("""!\[[^\]]*]\([^)]*\)"""), " ")).map { it.value.trimEnd('.', ',', ';', ':', '!', '?', '*', '_') }
        .filter { !PictureRefs.isPicture(it) && "/media/raw/" !in it && "/fs/raw/" !in it }.distinct().take(3).toList()

    fun site(url: String) = runCatching { URI(url).host }.getOrNull().orEmpty().removePrefix("www.")
    fun mark(url: String, title: String, site: String, file: String = "") = "[[r1_preview:" + Base64.getUrlEncoder().encodeToString(
        JSONObject().put("url", url).put("title", tidy(title)).put("site", site).put("file", file).toString().toByteArray()) + "]]"
    fun read(encoded: String): JSONObject? = runCatching { JSONObject(String(Base64.getUrlDecoder().decode(encoded))) }.getOrNull()

    /** What a page says of itself (Open Graph, then Twitter's names, then its title); null if it gives no name. */
    fun parse(html: String, url: String): Page? {
        val said = HashMap<String, String>()
        for (tag in Regex("""<meta\s[^>]*>""", RegexOption.IGNORE_CASE).findAll(html)) {
            val parts = Regex("""([a-zA-Z:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""").findAll(tag.value).associate { it.groupValues[1].lowercase() to it.groupValues[2].ifEmpty { it.groupValues[3] } }
            val name = (parts["property"] ?: parts["name"] ?: continue).lowercase()
            parts["content"]?.takeIf { it.isNotBlank() }?.let { said.putIfAbsent(name, plain(it)) }
        }
        val title = tidy(said["og:title"] ?: said["twitter:title"] ?: Regex("""<title[^>]*>([^<]*)</title>""", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)?.let { plain(it) } ?: "")
        if (title.isBlank()) return null
        val image = (said["og:image:secure_url"] ?: said["og:image"] ?: said["twitter:image"]).orEmpty()
        return Page(title, tidy(said["og:site_name"].orEmpty()).ifBlank { site(url) }, runCatching { URI(url).resolve(image.trim()).toString() }.getOrDefault("").takeIf { image.isNotBlank() && it.startsWith("https://") }.orEmpty())
    }
    private fun tidy(text: String) = text.replace(Regex("""^\(\d+\+?\)\s*"""), "").replace(Regex("""\s+"""), " ").trim().take(160)
    private fun plain(text: String) = text.replace(Regex("""&(#x?[0-9a-fA-F]+|[a-z]+);""")) { m ->
        val name = m.groupValues[1]
        when (name) { "amp" -> "&"; "lt" -> "<"; "gt" -> ">"; "quot" -> "\""; "apos" -> "'"; "nbsp" -> " "; "mdash" -> "—"; "ndash" -> "–"; "hellip" -> "…"; "rsquo" -> "’"; "lsquo" -> "‘"
            else -> (if (name.startsWith("#x")) name.drop(2).toIntOrNull(16) else if (name.startsWith("#")) name.drop(1).toIntOrNull() else null)
                ?.takeIf { Character.isValidCodePoint(it) }?.let { String(Character.toChars(it)) } ?: m.value }
    }
}
