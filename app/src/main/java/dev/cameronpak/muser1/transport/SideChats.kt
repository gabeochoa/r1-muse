package dev.cameronpak.muser1.transport

import dev.cameronpak.muser1.ConversationTurn
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** Stored chat rows -> turns, as Hanabi's Muse bridge reads them: rows may nest the message under payload. */
internal object SideChats {
    val id = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,127}")
    fun turns(rows: JSONArray, session: String): List<ConversationTurn> {
        data class Row(val role: String, val text: String, val id: String, val seq: Long)
        val held = (0 until rows.length()).mapNotNull { i ->
            val row = rows.optJSONObject(i) ?: return@mapNotNull null
            val p = row.optJSONObject("payload") ?: JSONObject()
            fun s(k: String) = row.optString(k).ifBlank { p.optString(k) }
            if (s("session_id").isNotBlank() && session.isNotBlank() && s("session_id") != session) return@mapNotNull null
            val role = when (s("event_name").ifBlank { s("event") }) { "message.user" -> "user"; "message.assistant", "delta.message_done", "delta.presentation" -> "assistant"; "" -> s("role"); else -> return@mapNotNull null }
            if (role !in setOf("user", "assistant")) return@mapNotNull null
            if ((row.has("display_text_ready") && !row.optBoolean("display_text_ready", true)) || (p.has("display_text_ready") && !p.optBoolean("display_text_ready", true))) return@mapNotNull null
            // A finished Space is a card that opens it, not a picture.
            if (s("kind") == "space_build_completed") return@mapNotNull spaceCard(p)?.let { Row(role, it, s("message_id").ifBlank { s("id") }, row.optLong("seq", p.optLong("seq"))) }
            val pics = mutableListOf<String>()
            val built = mutableListOf<String>()
            for (o in listOf(p, row)) o.optJSONArray("widgets")?.let { all -> for (i in 0 until all.length()) { val w = all.optJSONObject(i) ?: continue
                if (w.optString("kind") == "space_build_completed") spaceCard(w)?.let { built += it } else pics += PictureRefs.from(w, "widgets") } }
            for (o in listOf(p, row)) for (k in listOf("data", "presentations", "resources", "segments", "attachments", "files", "images", "image", "image_path", "image_url", "file", "path")) pics += PictureRefs.from(o.opt(k), k)
            val kind = s("kind"); val data = PictureRefs.node(p.opt("data")) as? JSONObject
            if (kind == "browser_task" && data != null) {
                // One task is stored several times as it goes on; the last one stands for it. The page it ended on is a card.
                val site = data.optJSONObject("current_site"); val tab = data.optJSONObject("latest_tab")
                fun said(o: JSONObject?, k: String) = o?.optString(k).orEmpty().takeIf { it != "null" }.orEmpty()
                val url = said(site, "url").ifBlank { said(tab, "url") }.takeIf { it.startsWith("https://") }.orEmpty()
                val name = said(tab, "title").ifBlank { said(site, "page_title") }.ifBlank { text(p) }.ifBlank { return@mapNotNull null }
                val shot = said(data.optJSONObject("latest_screenshot"), "url")
                return@mapNotNull Row(role, LinkPreview.mark(url, name, LinkPreview.site(url).ifBlank { "Browser" }, if (shot.startsWith("sandbox:")) "remote:$shot" else ""),
                    "browser-" + data.optString("browser_task_id").ifBlank { s("message_id") }, row.optLong("seq", p.optLong("seq")))
            }
            var text = text(p).ifBlank { text(row) }
            if (kind == "file") data?.optJSONObject("file")?.let { f ->
                if (!PictureRefs.isPicture(f.optString("path"))) text = (if (f.optString("mime").startsWith("video/")) "\uD83C\uDFAC " else "\uD83D\uDCC4 ") + f.optString("label").ifBlank { text }
            }
            pics += Regex("""\[file:\s*([^\]]+)""").findAll(text).map { it.groupValues[1].trim() }.filter { PictureRefs.from(it).isNotEmpty() }
            pics += Regex("""!\[[^\]]*]\(([^)\s]+)\)""").findAll(text).map { it.groupValues[1] }.filter { PictureRefs.isPicture(it) || it.startsWith("https://") }
            text = text.replace(Regex("""\s*!\[[^\]]*]\([^)\s]+\)"""), "")
            if (role == "user") text = text.substringBefore("\n[file:").trim().takeUnless { it == "[Voice note]" } ?: ""
            text = text.replace(Regex("[\u2066-\u2069]"), "").trim()
            val widgets = row.optJSONArray("widgets") ?: p.optJSONArray("widgets")
            if (text.isBlank() && widgets != null && built.isEmpty()) text = (0 until widgets.length()).joinToString("\n") { widgets.optJSONObject(it)?.optString("fallback_text").orEmpty() }.trim()
            val paths = PictureRefs.tidy(pics)
            if (paths.isNotEmpty()) text = listOfNotNull("[[r1_remote:" + paths.joinToString("|") { URLEncoder.encode(it, "UTF-8") } + "]]", text.takeIf { it.isNotBlank() }).joinToString("\n")
            if (built.isNotEmpty()) text = (listOf(text) + built.distinct()).filter { it.isNotBlank() }.joinToString("\n")
            if (text.isBlank()) null else Row(role, text, s("message_id").ifBlank { s("id") }, row.optLong("seq", p.optLong("seq")))
        }.sortedBy { it.seq }.distinctBy { if (it.id.startsWith("browser-")) "${it.id}/${it.seq}" else it.id.ifBlank { "${it.seq}/${it.role}/${it.text}" } }
        val lastOf = held.filter { it.id.startsWith("browser-") }.associate { it.id to it.seq }
        val out = mutableListOf<ConversationTurn>()
        for (row in held) {
            if (row.seq < (lastOf[row.id] ?: 0)) continue
            if (row.role == "user") out += ConversationTurn(row.text, linkedMapOf())
            else {
                if (out.isEmpty()) out += ConversationTurn(null, linkedMapOf())
                out.last().replies[row.id.ifBlank { "s${row.seq}" }] = row.text }
        }
        return out
    }
    private fun spaceCard(widget: JSONObject): String? {
        val (slug, name) = SpaceRef.fromWidget(widget).firstOrNull() ?: return null
        val shots = (PictureRefs.node(widget.opt("data")) as? JSONObject)?.optJSONObject("preview_image")
        // The drawing of an older build is thrown away when a newer one is made; the icon stays.
        val files = listOf("preview_card_url", "icon_url").map { PictureRefs.workspace(shots?.optString(it).orEmpty()) }.filter { it.isNotBlank() }
        return LinkPreview.mark("r1space:$slug", name, "Space", if (files.isEmpty()) "" else "remote:" + files.joinToString("|"))
    }
    private fun text(o: JSONObject): String {
        o.optString("text").takeIf { it.isNotBlank() }?.let { return it }
        o.optString("display_text").takeIf { it.isNotBlank() }?.let { return it }
        for (key in listOf("segments", "transcript")) o.optJSONArray(key)?.let { a ->
            val parts = (0 until a.length()).mapNotNull { i ->
                val seg = a.optJSONObject(i) ?: return@mapNotNull null
                seg.optString("text").takeIf { it.isNotBlank() } ?: seg.optJSONArray("blocks")?.let { b ->
                    (0 until b.length()).joinToString("") { val x = b.optJSONObject(it); if (x?.optString("type") == "text") x.optString("text") else "" }.takeIf { it.isNotBlank() } }
            }
            if (parts.isNotEmpty()) return parts.joinToString("\n\n")
        }
        return o.optString("fallback_text")
    }
}
