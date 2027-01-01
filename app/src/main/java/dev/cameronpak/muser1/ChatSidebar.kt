package dev.cameronpak.muser1

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Outline
import android.view.ViewOutlineProvider
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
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
    private val rows = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(4), dp(2), dp(4), dp(8)) }
    private var closing = false
    var onHome: () -> Unit = {}
    private var downX = 0f; private var downY = 0f
    private val muse = context.getSharedPreferences("gadget_ui", Context.MODE_PRIVATE).getString("sidebar_style", "r1") == "muse"
    private val panelWidth get() = (resources.displayMetrics.widthPixels * if (muse) .76f else .90f).toInt()
    private val ink = Color.rgb(19, 12, 8)
    private val faded = Color.rgb(116, 116, 120)
    private var picked = maxOf(0, chats.indexOfFirst { it.session == current })
    private var query = ""
    private val shown get() = chats.filter { query.isBlank() || it.title.contains(query, true) }
    private val ch = TextView(context)

    init {
        if (!muse) panel.setBackgroundColor(Color.rgb(18, 13, 12))
        val search = EditText(context).apply {
            hint = "Search"; textSize = 11f; minHeight = 0; minimumHeight = 0; setTextColor(ink); setHintTextColor(faded); isSingleLine = true; imeOptions = EditorInfo.IME_ACTION_SEARCH
            isFocusable = false
            setOnClickListener { isFocusable = true; isFocusableInTouchMode = true; requestFocus(); (context.getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(this, 0) }
            setOnKeyListener { _, k, e -> if (k in intArrayOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN)) e.action != KeyEvent.ACTION_DOWN || wheel(if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_VOLUME_UP) -1 else 1) else false }
            setPadding(dp(11), 0, dp(8), 0)
            background = GradientDrawable().apply { cornerRadius = dp(20).toFloat(); setColor(if (muse) Color.WHITE else Color.rgb(255, 240, 230)); if (muse) setStroke(1, Color.rgb(222, 222, 226)) else setStroke(dp(2), if (muse) ink else Color.rgb(255,240,230)) }
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) = fill(s?.toString().orEmpty())
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        panel.addView(search, LinearLayout.LayoutParams(-1, dp(24)).apply { setMargins(dp(10), if (muse) dp(34) else dp(10), if (muse) dp(10) else dp(64), dp(14)) })
        scroll.addView(rows); panel.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        panel.addView(TextView(context).apply {
            text = if (muse) "Spaces" else if (connected) "SPACES  ›" else "SPACES · OFFLINE"; textSize = if (muse) 16f else 13f; if (!muse) typeface = Typeface.MONOSPACE; setTextColor(if (muse) ink else Color.rgb(255,106,42)); gravity = Gravity.CENTER_VERTICAL; setPadding(dp(20), 0, 0, 0)
            setOnClickListener { close(onSpaces) }
        }, LinearLayout.LayoutParams(-1, dp(48)))
        fill(""); scroll.post { scroll.scrollTo(0, maxOf(0, (picked - 2) * dp(46))) }
        addView(scrim, LayoutParams(-1, -1)); addView(panel, LayoutParams(panelWidth, -1))
        if (!muse) AvatarSync.still(context)?.let { still -> BitmapFactory.decodeFile(still.path)?.let { src ->
            val w = (src.width * .52f).toInt(); val face = android.graphics.Bitmap.createBitmap(src, (src.width - w) / 2, (src.height * .04f).toInt(), w, w)
            panel.addView(ImageView(context).apply { setImageBitmap(face); clipToOutline = true
                outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(8).toFloat()) }
                foreground = GradientDrawable().apply { cornerRadius = dp(8).toFloat(); setStroke(dp(2), if (muse) ink else Color.rgb(255,240,230)) }
            }, 0, LinearLayout.LayoutParams(dp(44), dp(44)).apply { gravity = Gravity.END; setMargins(0, dp(24), dp(10), -dp(44)) })
        } }
        panel.translationX = -panelWidth.toFloat()
        post {
            panel.animate().translationX(0f).setDuration(240).setInterpolator(android.view.animation.DecelerateInterpolator(1.5f)).start()
            scrim.animate().alpha(.18f).setDuration(200).start()
        }
    }

    private fun fill(q: String) {
        if (q != query) picked = 0
        query = q; picked = picked.coerceIn(0, maxOf(0, shown.size - 1))
        ch.text = "R1 · CH %02d".format(picked)
        rows.removeAllViews(); var section = ""; var n = -1
        for (chat in shown) {
            val sec = when { chat.session.isBlank() -> ""; chat.channel -> "Channels"; else -> "Side chats" }
            if (sec.isNotBlank() && sec != section) {
                section = sec
                val head = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(6), dp(8), dp(2), dp(2)) }
                head.addView(TextView(context).apply { text = if (muse) "$sec ⌄" else sec.uppercase(); textSize = if (muse) 15f else 11f; if (!muse) typeface = Typeface.MONOSPACE; if (!muse) letterSpacing = .12f; setTextColor(if (muse) Color.rgb(82, 82, 86) else Color.rgb(255, 106, 42)) }, LinearLayout.LayoutParams(0, -2, 1f))
                if (sec == "Side chats") head.addView(TextView(context).apply { text = "+"; textSize = 24f; setTextColor(if (muse) ink else Color.rgb(255,106,42)); gravity = Gravity.CENTER; contentDescription = "New chat"; setOnClickListener { close(onNew) } }, LinearLayout.LayoutParams(dp(36), dp(32)))
                rows.addView(head)
            }
            n++; val sel = n == picked

            val row = LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(7), 0, dp(6), 0); isClickable = true
                if (!muse) { background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(listOf(Color.rgb(255,77,0),Color.rgb(56,189,248),Color.rgb(139,124,246),Color.rgb(255,92,168),Color.rgb(255,210,63),Color.rgb(52,224,123))[n % 6]); setStroke(dp(if (sel) 3 else 2), if (sel) Color.WHITE else ink) }; rotation = if (sel) 0f else if (n % 2 == 0) -.7f else .7f }
                else if (sel) background = GradientDrawable().apply { cornerRadius = dp(11).toFloat(); setColor(Color.rgb(244, 244, 246)) }
                setOnClickListener { android.util.Log.i("MuseR1","chat row "+chat.session.take(8)); val c=chat; onClose(); onPick(c.session,c.title) }
            }
            val fg = ink
            if (!muse) row.addView(TextView(context).apply { text = "%02d".format(n); textSize = 14f; typeface = Typeface.MONOSPACE; setTextColor(fg) }, LinearLayout.LayoutParams(dp(26), -2))
            if (chat.channel) row.addView(TextView(context).apply { text = "◎"; textSize = 19f; setTextColor(fg); gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(26), -2))
            else if (chat.pinned) row.addView(ImageView(context).apply { setImageResource(R.drawable.ic_pin); imageTintList = android.content.res.ColorStateList.valueOf(if (muse) faded else fg); contentDescription = "Pinned"; setPadding(dp(6), dp(6), dp(6), dp(6)) }, LinearLayout.LayoutParams(dp(26), dp(26)))
            else row.addView(View(context), LinearLayout.LayoutParams(dp(26), 1))
            row.addView(TextView(context).apply {
                text = if (muse) chat.title else chat.title.uppercase(); textSize = if (muse) 18f else 17f; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setTextColor(fg)
                typeface = Typeface.create(if (muse) Typeface.DEFAULT else Typeface.MONOSPACE, if (chat.unread || chat.session == current) Typeface.BOLD else Typeface.NORMAL)
                val room = panelWidth - dp(if (muse) 55 else 82) - if (chat.unread) dp(10) else 0
                while (textSize > dp(10) && paint.measureText(text.toString()) > room) textSize = textSize / resources.displayMetrics.scaledDensity - .5f
            }, LinearLayout.LayoutParams(0, -2, 1f))
            if (chat.unread) row.addView(View(context).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.rgb(232, 74, 60)) } }, LinearLayout.LayoutParams(dp(8), dp(8)))
            rows.addView(row, LinearLayout.LayoutParams(-1, dp(if (muse) 44 else 50)).apply { setMargins(dp(3), 0, dp(3), if (muse) 0 else -dp(5)) })
        }
    }

    fun wheel(direction: Int): Boolean { picked = (picked + direction).coerceIn(0, maxOf(0, shown.size - 1)); fill(query); scroll.post { rows.getChildAt(0); scroll.smoothScrollTo(0, maxOf(0, (picked - 2) * dp(46))) }; performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP); return true }
    fun pick(): Boolean { shown.getOrNull(picked)?.let { close { onPick(it.session, it.title) } }; return true }
    fun close(then: () -> Unit = {}) {
        if (closing) return; closing = true
        panel.animate().translationX(-panelWidth.toFloat()).setDuration(190).setInterpolator(android.view.animation.AccelerateInterpolator()).start()
        postDelayed({ if (parent != null) { onClose(); then() } }, 240)
        scrim.animate().alpha(0f).setDuration(190).withEndAction { if (parent != null) { onClose(); then() } }.start()
    }
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { downX = e.x; downY = e.y }
        if ((e.actionMasked == MotionEvent.ACTION_MOVE || e.actionMasked == MotionEvent.ACTION_UP) && downX < panelWidth && downX - e.x > dp(45) && downX - e.x > kotlin.math.abs(e.y - downY) * 1.3f) { close(onHome); return true }
        return super.dispatchTouchEvent(e)
    }
}
