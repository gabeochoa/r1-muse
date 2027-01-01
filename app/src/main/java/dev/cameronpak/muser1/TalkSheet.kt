package dev.cameronpak.muser1

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Answer by voice: one large button to talk, and the keyboard for who wants it. A press of the side button does what the large button does. */
internal class TalkSheet(context: Context, val quote: String?, private val accent: Int, private val onTalk: () -> Unit, private val onType: () -> Unit,
                         private val onCancel: () -> Unit, private val onGone: () -> Unit) : FrameLayout(context) {
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    private var listening = false
    private val label = TextView(context).apply { textSize = 19f; gravity = Gravity.CENTER; setTextColor(Sheet.pale); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
    private val button = ImageView(context).apply { setPadding(dp(34), dp(34), dp(34), dp(34)); imageTintList = ColorStateList.valueOf(Color.WHITE); setOnClickListener { performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP); onTalk() } }
    private val side = TextView(context).apply { textSize = 17f; gravity = Gravity.CENTER; setTextColor(Sheet.pale); setPadding(dp(22), 0, dp(22), 0); background = Sheet.round(Sheet.field, dp(23).toFloat()); setOnClickListener { if (listening) onCancel() else onType() } }
    private val pulse = object : Runnable { override fun run() {
        if (!listening) { button.scaleX = 1f; button.scaleY = 1f; return }
        val s = 1f + .06f * kotlin.math.abs(kotlin.math.sin(android.os.SystemClock.uptimeMillis() / 420.0)).toFloat()
        button.scaleX = s; button.scaleY = s; postOnAnimation(this)
    } }
    init {
        setBackgroundColor(Color.argb(150, 0, 0, 0)); setOnClickListener { onCancel(); onGone() }
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; isClickable = true; setPadding(dp(18), dp(12), dp(10), dp(18))
            background = GradientDrawable().apply { setColor(Sheet.back); val r = dp(26).toFloat(); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
        }
        val head = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        if (quote != null) head.addView(View(context).apply { background = Sheet.round(accent, dp(2).toFloat()) }, LinearLayout.LayoutParams(dp(4), dp(36)).apply { rightMargin = dp(10) })
        head.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(context).apply { text = UiText.translate(context, if (quote != null) "Reply" else "Message Muse"); textSize = 14f; setTextColor(if (quote != null) accent else Sheet.soft); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) })
            if (quote != null) addView(TextView(context).apply { text = quote; textSize = 14f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setTextColor(Sheet.soft) })
        }, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(TextView(context).apply { text = "\u2715"; textSize = 17f; gravity = Gravity.CENTER; setTextColor(Sheet.soft); contentDescription = UiText.translate(context, "Close"); setOnClickListener { onCancel(); onGone() } }, LinearLayout.LayoutParams(dp(48), dp(44)))
        panel.addView(head, LinearLayout.LayoutParams(-1, -2))
        panel.addView(button, LinearLayout.LayoutParams(dp(116), dp(116)).apply { topMargin = dp(12); bottomMargin = dp(12); rightMargin = dp(8) })
        panel.addView(label, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14); rightMargin = dp(8) })
        panel.addView(side, LinearLayout.LayoutParams(-2, dp(46)).apply { rightMargin = dp(8) })
        addView(panel, LayoutParams(-1, -2, Gravity.BOTTOM)); show(false)
        alpha = 0f; animate().alpha(1f).setDuration(140).start()
        panel.translationY = dp(200).toFloat(); panel.animate().translationY(0f).setDuration(220).setInterpolator(android.view.animation.DecelerateInterpolator(1.8f)).start()
    }
    fun show(on: Boolean) {
        listening = on
        button.setImageResource(if (on) R.drawable.ic_send else R.drawable.ic_mic)
        button.contentDescription = UiText.translate(context, if (on) "Send" else "Tap to talk")
        button.background = Sheet.round(if (on) Color.rgb(232, 74, 60) else accent, dp(58).toFloat())
        say(if (on) "Listening. Tap to send" else "Tap to talk")
        side.text = UiText.translate(context, if (on) "Cancel" else "Type")
        removeCallbacks(pulse); pulse.run()
    }
    fun say(text: String) { label.text = UiText.translate(context, text) }
    override fun onDetachedFromWindow() { listening = false; super.onDetachedFromWindow(); onGone() }
}
