package ai.nexola

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Visual directory for the existing Nexula character/agent profiles. */
class JarvisAgentsView(context: Context) : LinearLayout(context) {
    interface Listener { fun onAvatarSelected() }
    var listener: Listener? = null
    private val muted = NexulaTheme.TEXT_MUTED

    init {
        orientation = VERTICAL
        background = NexulaTheme.screenBackground()
        setPadding(dp(18), dp(18), dp(18), dp(12))
        val scroll = ScrollView(context).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            isFillViewport = true
        }
        val content = LinearLayout(context).apply { orientation = VERTICAL }
        scroll.addView(content)
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        content.addView(TextView(context).apply {
            text = "AGENT NETWORK"
            textSize = 23f
            letterSpacing = 0.10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(NexulaTheme.CYAN_BRIGHT)
        })
        content.addView(TextView(context).apply {
            text = "PERSONA PROFILES  •  TOOL-GOVERNED AI"
            textSize = 9f
            letterSpacing = 0.10f
            setTextColor(muted)
            setPadding(0, dp(5), 0, dp(16))
        })
        content.addView(TextView(context).apply {
            text = "CHARACTER SELECTOR"
            textSize = 10f
            letterSpacing = 0.12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(NexulaTheme.GOLD)
            setPadding(0, dp(6), 0, dp(10))
        })
        ai.nexola.jarvis.Avatar.values().forEach { avatar ->
            val card = LinearLayout(context).apply {
                orientation = VERTICAL
                background = panel(avatar.baseColor)
                setPadding(dp(15), dp(13), dp(15), dp(13))
                isClickable = true
                isFocusable = true
                setOnClickListener { listener?.onAvatarSelected() }
            }
            card.addView(TextView(context).apply {
                text = avatar.displayName.uppercase()
                textSize = 15f
                letterSpacing = 0.08f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(avatar.baseColor)
            })
            card.addView(TextView(context).apply {
                text = avatar.roleTitle
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(NexulaTheme.TEXT_PRIMARY)
                setPadding(0, dp(4), 0, dp(3))
            })
            card.addView(TextView(context).apply {
                text = avatar.strengths.joinToString("  •  ")
                textSize = 10f
                setTextColor(muted)
            })
            content.addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            })
        }
        content.addView(TextView(context).apply {
            text = "Avatar बदलने पर मौजूदा voice routing और character rules लागू रहेंगे।"
            textSize = 10f
            setTextColor(muted)
            setPadding(dp(2), dp(5), dp(2), dp(14))
        })
        val manage = TextView(context).apply {
            text = "MANAGE ACTIVE AVATAR  →"
            textSize = 11f
            gravity = android.view.Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(NexulaTheme.GOLD)
            background = panel(NexulaTheme.GOLD)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            isClickable = true
            isFocusable = true
            setOnClickListener { listener?.onAvatarSelected() }
        }
        addView(manage, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun panel(accent: Int) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(0xD9153A59.toInt(), 0xD9081A2D.toInt())
    ).apply {
        cornerRadius = dp(14).toFloat()
        setStroke(dp(1), (accent and 0x00FFFFFF) or 0x66000000)
    }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
