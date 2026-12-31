package dev.cameronpak.muser1

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Chats drawer, following Muse on the web: white, quiet, search on top, Channels then Side chats in web order. */
internal class ChatSidebar(context: Context, private val chats: List<Chat>, private val current: String, connected: Boolean,
                           private val onPick: (String, String) -> Unit, private val onNew: () -> Unit,
                           private val onSpaces: () -> Unit, private val onClose: () -> Unit) : FrameLayout(context) {
    class Chat(val session: String, val title: String, val preview: String, val pinned: Boolean, val channel: Boolean, val unread: Boolean)
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    private val panel = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; isClickable = true; setBackgroundColor(Color.WHITE); elevation = dp(10).toFloat() }
    private val scrim = View(context).apply { setBackgroundColor(Color.BLACK); alpha = 0f; setOnClickListener { close() } }
    private val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false }
    private val rows = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(2), dp(10), dp(10)) }
    private var closing = false
    private var downX = 0f
    private val panelWidth get() = (resources.displayMetrics.widthPixels * .76f).toInt()
    private val ink = Color.rgb(22, 22, 24)
    private val faded = Color.rgb(116, 116, 120)

    init {
        val search = EditText(context).apply {
            hint = "Search"; textSize = 16f; setTextColor(ink); setHintTextColor(faded); isSingleLine = true; imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(16), 0, dp(12), 0)
            background = GradientDrawable().apply { cornerRadius = dp(20).toFloat(); setColor(Color.WHITE); setStroke(1, Color.rgb(222, 222, 226)) }
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) = fill(s?.toString().orEmpty())
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        panel.addView(search, LinearLayout.LayoutParams(-1, dp(40)).apply { setMargins(dp(12), dp(30), dp(12), dp(10)) })
        scroll.addView(rows); panel.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        panel.addView(TextView(context).apply {
            text = if (connected) "Spaces" else "Spaces · offline"; textSize = 16f; setTextColor(ink); gravity = Gravity.CENTER_VERTICAL; setPadding(dp(20), 0, 0, 0)
            setOnClickListener { close(onSpaces) }
        }, LinearLayout.LayoutParams(-1, dp(48)))
        fill("")
        addView(scrim, LayoutParams(-1, -1)); addView(panel, LayoutParams(panelWidth, -1))
        panel.translationX = -panelWidth.toFloat()
        post {
            panel.animate().translationX(0f).setDuration(240).setInterpolator(android.view.animation.DecelerateInterpolator(1.5f)).start()
            scrim.animate().alpha(.18f).setDuration(200).start()
        }
    }

    private fun fill(query: String) {
        rows.removeAllViews(); var section = ""
        for (chat in chats.filter { query.isBlank() || it.title.contains(query, true) }) {
            val sec = when { chat.session.isBlank() -> ""; chat.channel -> "Channels"; else -> "Side chats" }
            if (sec.isNotBlank() && sec != section) {
                section = sec
                val head = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), dp(10), dp(4), dp(2)) }
                head.addView(TextView(context).apply { text = "$sec ⌄"; textSize = 15f; setTextColor(Color.rgb(82, 82, 86)) }, LinearLayout.LayoutParams(0, -2, 1f))
                if (sec == "Side chats") head.addView(TextView(context).apply { text = "+"; textSize = 24f; setTextColor(ink); gravity = Gravity.CENTER; contentDescription = "New chat"; setOnClickListener { close(onNew) } }, LinearLayout.LayoutParams(dp(36), dp(32)))
                rows.addView(head)
            }
            val row = LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), 0, dp(8), 0); isClickable = true
                if (chat.session == current) background = GradientDrawable().apply { cornerRadius = dp(11).toFloat(); setColor(Color.rgb(244, 244, 246)) }
                setOnClickListener { close { onPick(chat.session, chat.title) } }
            }
            if (chat.channel) row.addView(TextView(context).apply { text = "◎"; textSize = 19f; setTextColor(ink); gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(26), -2))
            else if (chat.pinned) row.addView(ImageView(context).apply { setImageResource(R.drawable.ic_pin); imageTintList = android.content.res.ColorStateList.valueOf(faded); contentDescription = "Pinned"; setPadding(dp(6), dp(6), dp(6), dp(6)) }, LinearLayout.LayoutParams(dp(26), dp(26)))
            else if (chat.session.isNotBlank()) row.addView(View(context), LinearLayout.LayoutParams(dp(6), 1))
            row.addView(TextView(context).apply {
                text = chat.title; textSize = 16f; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setTextColor(ink)
                typeface = Typeface.create("sans-serif", if (chat.unread || chat.session == current) Typeface.BOLD else Typeface.NORMAL)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            if (chat.unread) row.addView(View(context).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.rgb(232, 74, 60)) } }, LinearLayout.LayoutParams(dp(8), dp(8)))
            rows.addView(row, LinearLayout.LayoutParams(-1, dp(42)))
        }
    }

    fun wheel(direction: Int): Boolean { scroll.smoothScrollBy(0, direction * dp(54)); return true }
    fun close(then: () -> Unit = {}) {
        if (closing) return; closing = true
        panel.animate().translationX(-panelWidth.toFloat()).setDuration(190).setInterpolator(android.view.animation.AccelerateInterpolator()).start()
        scrim.animate().alpha(0f).setDuration(190).withEndAction { onClose(); then() }.start()
    }
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) downX = e.x
        if (e.actionMasked == MotionEvent.ACTION_UP && downX < panelWidth && downX - e.x > dp(70)) { close(); return true }
        return super.dispatchTouchEvent(e)
    }
}
