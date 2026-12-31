package dev.cameronpak.muser1

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import dev.cameronpak.muser1.transport.SideChats
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * The Gadget route has no side-chat list. Like Hanabi's web import, read muse.ai's own
 * Chats drawer in a WebView the owner signs in to once: web order, channels, pins, unread.
 * A row Muse hasn't told us about is opened to learn its thread id from the URL.
 */
internal object WebChats {
    class Row(val session: String, val title: String, val pinned: Boolean, val channel: Boolean, val unread: Boolean)

    private suspend fun WebView.js(code: String): String? = suspendCancellableCoroutine { c ->
        post { evaluateJavascript(code) { if (c.isActive) c.resume(if (it == "null") null else runCatching { JSONArray("[$it]").optString(0) }.getOrNull() ?: it) } }
    }

    fun web(context: Context): WebView {
        // One-time session handoff from Hanabi's Chrome (scripts/import-hanabi-chats.py).
        val file = java.io.File(context.noBackupFilesDir, "web-cookies.json")
        if (file.exists()) runCatching {
            val rows = JSONArray(file.readText()); val jar = CookieManager.getInstance()
            for (i in 0 until rows.length()) rows.getJSONObject(i).let { c ->
                val domain = c.getString("domain"); val url = "https://" + domain.trimStart('.') + c.optString("path", "/")
                jar.setCookie(url, "${c.getString("name")}=${c.getString("value")}; Domain=$domain; Path=${c.optString("path", "/")}" + (if (c.optBoolean("secure")) "; Secure" else ""))
            }
            jar.flush()
        }.also { file.delete() }
        return WebView(context).apply {
        settings.javaScriptEnabled = true; settings.domStorageEnabled = true
        settings.useWideViewPort = true; settings.loadWithOverviewMode = true
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        webViewClient = WebViewClient()
        }
    }

    private val rowsJs = """(() => {let sec='',out=[];let r=document.querySelector('[data-testid=hatch-thread-row]');if(!r)return '[]';let p=r;for(let i=0;i<6;i++)p=p.parentElement;for(let e of p.querySelectorAll('*')){if(e.children.length===0&&['Channels','Side chats'].includes(e.innerText))sec=e.innerText;if(e.dataset&&e.dataset.testid==='hatch-thread-row')out.push({title:e.querySelector('[title]')?.title||'',channel:sec==='Channels',pinned:!!e.querySelector('p svg'),unread:e.innerText.includes('Unread updates')})}return JSON.stringify(out)})()"""
    private suspend fun drawer(web: WebView): JSONArray {
        repeat(20) {
            val rows = runCatching { JSONArray(web.js(rowsJs) ?: "[]") }.getOrDefault(JSONArray())
            if (rows.length() > 0) return rows
            web.js("""(() => {let b=[...document.querySelectorAll('button')].find(e=>{let r=e.getBoundingClientRect();let t=e.getAttribute('aria-label')||e.innerText||'';return /^chats$/i.test(t)||(r.x<70&&r.y<90&&r.width>0)});if(b){b.click();return 'y'}return ''})()""")
            delay(700)
        }
        return JSONArray()
    }

    suspend fun sync(context: Context, web: WebView, loginWaitMs: Long = 12_000, progress: (String) -> Unit = {}): Boolean {
        if (web.url?.contains("muse.ai") != true) withContext(Dispatchers.Main) { web.loadUrl("https://muse.ai/") }
        val until = System.currentTimeMillis() + loginWaitMs
        while (System.currentTimeMillis() < until) {
            if (web.js("document.querySelector('textarea,[contenteditable=true]')?'y':''") == "y") break
            delay(500)
        }
        if (web.js("document.querySelector('textarea,[contenteditable=true]')?'y':''") != "y") return false
        progress("Reading chats…")
        val rows = drawer(web); if (rows.length() == 0) return false
        val prefs = context.getSharedPreferences("chats", Context.MODE_PRIVATE)
        val old = mutableMapOf<String, String>()
        runCatching { JSONArray(prefs.getString("list", "[]")).let { for (i in 0 until it.length()) it.getJSONObject(i).let { o -> old[o.getString("title")] = o.getString("session") } } }
        val out = mutableListOf<Row>()
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i); val title = row.optString("title")
            if (title == "Main chat" || title.isBlank()) continue
            var session = old[title] ?: ""
            if (session.isBlank()) {
                progress("Found $title")
                drawer(web)
                web.js("document.querySelectorAll('[data-testid=hatch-thread-row]')[$i]?.click();''")
                repeat(16) {
                    delay(500)
                    Regex("/thread/([^/?#]+)").find(web.url ?: "")?.let { session = it.groupValues[1] }
                    if (session.isNotBlank()) return@repeat
                }
            }
            if (SideChats.id.matches(session)) out += Row(session, title, row.optBoolean("pinned"), row.optBoolean("channel"), row.optBoolean("unread"))
        }
        if (out.isEmpty()) return false
        // Web order is the order. A local new chat the web hasn't shown yet follows.
        val local = runCatching { JSONArray(prefs.getString("list", "[]")) }.getOrDefault(JSONArray())
        prefs.edit().putString("list", JSONArray().apply {
            out.forEach { put(JSONObject().put("session", it.session).put("title", it.title).put("pinned", it.pinned).put("channel", it.channel)) }
            for (i in 0 until local.length()) { val o = local.getJSONObject(i); if (out.none { it.session == o.optString("session") } && o.optBoolean("local")) put(o) }
        }.toString()).putStringSet("unread", (prefs.getStringSet("unread", emptySet()).orEmpty() + out.filter { it.unread }.map { it.session })).apply()
        android.util.Log.i("MuseR1", "web chats=" + out.size + " pinned=" + out.count { it.pinned })
        return true
    }
}

class WebChatsActivity : Activity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var web: WebView
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
        web = WebChats.web(this)
        val note = TextView(this).apply { text = "Sign in to Muse — chats import automatically"; setTextColor(Color.WHITE); setBackgroundColor(Color.rgb(23, 18, 22)); gravity = Gravity.CENTER; setPadding(dp(10), dp(8), dp(10), dp(8)); textSize = 13f }
        setContentView(FrameLayout(this).apply {
            addView(web, FrameLayout.LayoutParams(-1, -1).apply { topMargin = dp(38) })
            addView(note, FrameLayout.LayoutParams(-1, dp(38)))
        })
        scope.launch {
            val ok = WebChats.sync(this@WebChatsActivity, web, 600_000) { note.text = it }
            note.text = if (ok) "Done" else "Couldn't read chats"
            delay(800); finish()
        }
    }
    override fun onDestroy() { scope.cancel(); web.destroy(); CookieManager.getInstance().flush(); super.onDestroy() }
}
