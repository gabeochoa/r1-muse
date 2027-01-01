package dev.cameronpak.muser1

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

internal object Sheet {
    val back = Color.rgb(24, 24, 29); val field = Color.rgb(42, 42, 50); val pale = Color.rgb(242, 242, 246); val soft = Color.rgb(160, 162, 174)
    fun round(color: Int, radius: Float) = GradientDrawable().apply { setColor(color); cornerRadius = radius }
}

/** What can be done with one message, rising from the bottom of the chat. The wheel moves, a press picks, a touch does both. */
internal class MessageSheet(context: Context, excerpt: String, private val accent: Int, private val onPick: (Int) -> Unit, private val onGone: () -> Unit) : FrameLayout(context) {
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    private var at = 0
    private val rows = mutableListOf<LinearLayout>()
    private val panel = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL; isClickable = true; setPadding(dp(12), dp(14), dp(12), dp(18))
        background = GradientDrawable().apply { setColor(Sheet.back); val r = dp(26).toFloat(); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
    }
    init {
        setBackgroundColor(Color.argb(150, 0, 0, 0)); setOnClickListener { onGone() }
        panel.addView(TextView(context).apply { text = excerpt.replace(Regex("\\s+"), " "); maxLines = 1; ellipsize = TextUtils.TruncateAt.END; textSize = 14f; setTextColor(Sheet.soft); setPadding(dp(14), 0, dp(14), dp(10)) })
        listOf(R.drawable.ic_copy to "Copy", R.drawable.ic_share to "Share", R.drawable.ic_reply to "Reply").forEachIndexed { i, (icon, label) ->
            val row = LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), 0, dp(14), 0); isClickable = true; contentDescription = label
                addView(ImageView(context).apply { setImageResource(icon); imageTintList = ColorStateList.valueOf(Sheet.pale) }, LinearLayout.LayoutParams(dp(24), dp(24)).apply { rightMargin = dp(16) })
                addView(TextView(context).apply { text = UiText.translate(context, label); textSize = 19f; setTextColor(Sheet.pale); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) })
                setOnClickListener { onPick(i) }
            }
            rows += row; panel.addView(row, LinearLayout.LayoutParams(-1, dp(54)))
        }
        addView(panel, LayoutParams(-1, -2, Gravity.BOTTOM)); show()
        alpha = 0f; animate().alpha(1f).setDuration(140).start()
        panel.translationY = dp(180).toFloat(); panel.animate().translationY(0f).setDuration(220).setInterpolator(android.view.animation.DecelerateInterpolator(1.8f)).start()
    }
    private fun show() = rows.forEachIndexed { i, row -> row.background = if (i == at) Sheet.round(Color.argb(110, Color.red(accent), Color.green(accent), Color.blue(accent)), dp(17).toFloat()) else null }
    fun move(by: Int) { at = (at + by).mod(rows.size); show(); performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP) }
    fun pick() = onPick(at)
}

/** The box to type in, sitting on the keyboard: what is being answered, the words, and a round send button. */
internal class ComposerSheet(context: Context, private val accent: Int, private val input: EditText, title: String, quote: String?) : MuseDialog(context, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar) {
    private fun dp(n: Int) = (n * context.resources.displayMetrics.density).toInt()
    var onSend: () -> Unit = {}
    var onKeyboard: () -> Unit = {}
    /** Set when talking instead is possible: the round button is then a microphone until something is typed. */
    var onMic: (() -> Unit)? = null
        set(value) { field = value; ready() }
    private var ready: () -> Unit = {}
    private fun icon(picture: Int, label: String, act: () -> Unit) = ImageView(context).apply {
        setImageResource(picture); contentDescription = label; isClickable = true; setOnClickListener { act() }; setPadding(dp(11), dp(11), dp(11), dp(11)); imageTintList = ColorStateList.valueOf(Sheet.soft)
    }
    init {
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(8), dp(10), dp(10))
            background = GradientDrawable().apply { setColor(Sheet.back); val r = dp(24).toFloat(); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
        }
        val head = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), 0, 0, 0) }
        if (quote != null) head.addView(View(context).apply { background = Sheet.round(accent, dp(2).toFloat()) }, LinearLayout.LayoutParams(dp(4), dp(36)).apply { rightMargin = dp(10) })
        head.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(context).apply { text = title; textSize = 14f; setTextColor(if (quote != null) accent else Sheet.soft); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) })
            if (quote != null) addView(TextView(context).apply { text = quote; textSize = 14f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setTextColor(Sheet.soft) })
        }, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(TextView(context).apply { text = "\u2715"; textSize = 17f; gravity = Gravity.CENTER; setTextColor(Sheet.soft); contentDescription = UiText.translate(context, "Close"); setOnClickListener { dismiss() } }, LinearLayout.LayoutParams(dp(44), dp(40)))
        panel.addView(head, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        input.apply {
            setTextColor(Sheet.pale); setHintTextColor(Sheet.soft); textSize = 18f; minLines = 1; maxLines = 3; setPadding(dp(16), dp(10), dp(14), dp(10)); background = Sheet.round(Sheet.field, dp(23).toFloat())
            highlightColor = Color.argb(90, Color.red(accent), Color.green(accent), Color.blue(accent))
            if (android.os.Build.VERSION.SDK_INT >= 29) textCursorDrawable = GradientDrawable().apply { setColor(accent); setSize(dp(2), dp(22)) }
        }
        val send = ImageView(context).apply { setImageResource(R.drawable.ic_send); contentDescription = UiText.translate(context, "Send"); setPadding(dp(11), dp(11), dp(11), dp(11)); imageTintList = ColorStateList.valueOf(Color.WHITE); setOnClickListener { val mic = onMic; if (input.text.isBlank() && mic != null) mic() else onSend() } }
        ready = {
            val talk = input.text.isBlank() && onMic != null; val off = input.text.isBlank() && !talk
            send.setImageResource(if (talk) R.drawable.ic_mic else R.drawable.ic_send); send.contentDescription = UiText.translate(context, if (talk) "Tap to talk" else "Send")
            send.background = Sheet.round(if (off) Sheet.field else accent, dp(23).toFloat()); send.alpha = if (off) .5f else 1f
        }
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) = ready()
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        ready()
        panel.addView(LinearLayout(context).apply {
            gravity = Gravity.BOTTOM
            addView(icon(R.drawable.ic_keyboard, "Keyboard language") { onKeyboard() }, LinearLayout.LayoutParams(dp(40), dp(46)))
            addView(input, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(2); rightMargin = dp(8) })
            addView(send, LinearLayout.LayoutParams(dp(46), dp(46)))
        })
        setContentView(panel); setCanceledOnTouchOutside(true)
        window?.apply {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)); setLayout(-1, -2); setGravity(Gravity.BOTTOM); setDimAmount(.6f)
            decorView.setPadding(0, 0, 0, 0)
            setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        }
    }
}
