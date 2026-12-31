package dev.cameronpak.muser1

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs

/** Curtain of chats. Jolly's tile straddles its edge; each chat carries a polka dot of its own. */
internal class ChatSidebar(context: Context, chats: List<Chat>, current: String, connected: Boolean,
                           private val onPick: (String, String) -> Unit, private val onNew: () -> Unit,
                           private val onSpaces: () -> Unit, private val onClose: () -> Unit) : FrameLayout(context) {
    class Chat(val session: String, val title: String, val preview: String, val pinned: Boolean, val channel: Boolean, val unread: Boolean)
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    private val panel = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; isClickable = true }
    private val scrim = View(context).apply { setBackgroundColor(Color.BLACK); alpha = 0f; setOnClickListener { close() } }
    private val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false }
    private var closing = false
    private var downX = 0f
    private val dots = listOf(Color.rgb(232, 74, 60), Color.rgb(255, 194, 75), Color.rgb(94, 168, 255), Color.rgb(101, 204, 143), Color.rgb(242, 130, 184))
    val panelWidth get() = (resources.displayMetrics.widthPixels * .84f).toInt()

    init {
        val ink = Color.rgb(255, 247, 234); val faded = Color.rgb(168, 157, 152)
        panel.background = GradientDrawable().apply {
            cornerRadii = floatArrayOf(0f, 0f, dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat(), 0f, 0f)
            setColor(Color.rgb(23, 18, 22)); setStroke(1, Color.rgb(58, 45, 52))
        }
        val head = FrameLayout(context)
        head.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(32), 0, 0)
            addView(TextView(context).apply { text = "JOLLY"; textSize = 24f; setTextColor(ink); typeface = Typeface.create("sans-serif-black", Typeface.NORMAL); letterSpacing = .04f; includeFontPadding = false })
            addView(TextView(context).apply { text = if (connected) "● READY" else "● OFFLINE"; textSize = 10f; letterSpacing = .14f; typeface = Typeface.MONOSPACE; setTextColor(if (connected) dots[3] else dots[0]); setPadding(dp(2), dp(4), 0, 0) })
        })
        panel.addView(head, LinearLayout.LayoutParams(-1, dp(90)))
        scroll.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(2), dp(10), dp(8))
            var section = ""
            chats.forEach { chat ->
                val session = chat.session; val title = chat.title; val preview = chat.preview
                val sec = when { session.isBlank() -> ""; chat.channel -> "CHANNELS"; else -> "SIDE CHATS" }
                if (sec.isNotBlank() && sec != section) { section = sec; addView(TextView(context).apply { text = sec; textSize = 10f; letterSpacing = .16f; typeface = Typeface.MONOSPACE; setTextColor(Color.rgb(94, 168, 255)); setPadding(dp(12), dp(13), 0, dp(5)) }) }
                val active = session == current
                val row = LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(9), dp(10), dp(9)); isClickable = true
                    background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(if (active) Color.rgb(51, 37, 44) else Color.TRANSPARENT); if (active) setStroke(1, Color.rgb(87, 61, 70)) }
                    setOnClickListener { rowAnim(this); close { onPick(session, title) } }
                }
                row.addView(View(context).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(dots[Math.floorMod((session.ifBlank { "main" }).hashCode(), dots.size)]) } },
                    LinearLayout.LayoutParams(dp(if (active) 13 else 9), dp(if (active) 13 else 9)).apply { rightMargin = dp(12); leftMargin = dp(if (active) 0 else 2) })
                row.addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    val titleRow = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
                    if (chat.pinned) titleRow.addView(ImageView(context).apply { setImageResource(R.drawable.ic_pin); imageTintList = android.content.res.ColorStateList.valueOf(Color.rgb(255, 194, 75)); contentDescription = "Pinned" }, LinearLayout.LayoutParams(dp(14), dp(14)).apply { rightMargin = dp(4) })
                    titleRow.addView(TextView(context).apply { text = title; textSize = 17f; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setTextColor(ink); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); includeFontPadding = false })
                    addView(titleRow)
                    if (preview.isNotBlank()) addView(TextView(context).apply { text = preview; textSize = 12f; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setTextColor(faded); setPadding(0, dp(3), 0, 0); includeFontPadding = false })
                }, LinearLayout.LayoutParams(0, -2, 1f))
                if (chat.unread) row.addView(View(context).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.rgb(232, 74, 60)) } }, LinearLayout.LayoutParams(dp(9), dp(9)))
                addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(2) })
            }
        })
        panel.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        panel.addView(LinearLayout(context).apply {
            setPadding(dp(14), dp(10), dp(14), dp(14))
            fun pill(label: String, fill: Int, fg: Int, act: () -> Unit) = TextView(context).apply {
                text = label; gravity = Gravity.CENTER; textSize = 14f; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); setTextColor(fg)
                background = GradientDrawable().apply { cornerRadius = dp(21).toFloat(); setColor(fill) }; setOnClickListener { rowAnim(this); close(act) }
            }
            addView(pill("+  New chat", Color.rgb(232, 74, 60), Color.WHITE, onNew), LinearLayout.LayoutParams(0, dp(42), 1.25f).apply { rightMargin = dp(8) })
            addView(pill("Spaces", Color.rgb(51, 42, 49), ink, onSpaces), LinearLayout.LayoutParams(0, dp(42), 1f))
        })
        addView(scrim, LayoutParams(-1, -1))
        addView(panel, LayoutParams(panelWidth, -1))
        // Jolly peeking over the curtain's edge: the live avatar will settle in this same square.
        AvatarSync.still(context)?.let { still ->
            val src = BitmapFactory.decodeFile(still.path)
            if (src != null) {
                // Crop to the face up front; a scaled child escapes its parent's outline.
                val w = (src.width * .52f).toInt()
                val face = android.graphics.Bitmap.createBitmap(src, (src.width - w) / 2, (src.height * .04f).toInt(), w, w)
                val tile = ImageView(context).apply {
                    setImageBitmap(face); scaleType = ImageView.ScaleType.CENTER_CROP; tag = "jolly"; clipToOutline = true
                    outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(15).toFloat()) }
                    background = GradientDrawable().apply { cornerRadius = dp(15).toFloat(); setColor(Color.BLACK) }
                    foreground = GradientDrawable().apply { cornerRadius = dp(15).toFloat(); setStroke(dp(2), Color.rgb(255, 194, 75)) }
                }
                addView(tile, LayoutParams(dp(62), dp(62)).apply { leftMargin = panelWidth - dp(31); topMargin = dp(26) })
            }
        }
        panel.translationX = -panelWidth.toFloat()
        findViewWithTag<View>("jolly")?.translationX = -panelWidth.toFloat()
        post {
            panel.animate().translationX(0f).setDuration(280).setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
            findViewWithTag<View>("jolly")?.animate()?.translationX(0f)?.setDuration(280)?.setInterpolator(android.view.animation.DecelerateInterpolator(1.6f))?.start()
            scrim.animate().alpha(.42f).setDuration(220).start()
        }
    }

    private fun rowAnim(v: View) { v.animate().scaleX(.97f).scaleY(.97f).setDuration(70).withEndAction { v.animate().scaleX(1f).scaleY(1f).duration = 110 }.start() }
    fun wheel(direction: Int): Boolean { scroll.smoothScrollBy(0, direction * dp(58)); return true }
    fun close(then: () -> Unit = {}) {
        if (closing) return; closing = true
        panel.animate().translationX(-panelWidth.toFloat()).setDuration(210).setInterpolator(android.view.animation.AccelerateInterpolator()).start()
        findViewWithTag<View>("jolly")?.animate()?.translationX(-panelWidth.toFloat())?.setDuration(210)?.start()
        scrim.animate().alpha(0f).setDuration(210).withEndAction { onClose(); then() }.start()
    }
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) downX = e.x
        if (e.actionMasked == MotionEvent.ACTION_UP && downX < panelWidth && downX - e.x > dp(70) && abs(downX - e.x) > 20) { close(); return true }
        return super.dispatchTouchEvent(e)
    }
}
