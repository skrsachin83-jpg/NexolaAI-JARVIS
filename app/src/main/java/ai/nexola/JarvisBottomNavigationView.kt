package ai.nexola

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Typeface

/** Persistent five-destination navigation for the Nexula 2.0 shell. */
class JarvisBottomNavigationView(context: Context) : LinearLayout(context) {
    interface Listener { fun onNavigate(destination: String) }
    var listener: Listener? = null
    private val items = listOf(
        Triple("⌂", "HOME", "HOME"),
        Triple("◉", "CHAT", "CHAT"),
        Triple("◇", "AGENTS", "AGENTS"),
        Triple("▦", "BUSINESS", "BUSINESS"),
        Triple("⚙", "SETTINGS", "SETTINGS")
    )
    private val labels = mutableMapOf<String, TextView>()
    private val glyphs = mutableMapOf<String, TextView>()

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        setPadding(dp(7), dp(7), dp(7), dp(7))
        background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xF4102D49.toInt(), 0xF9081A2D.toInt())
        ).apply {
            cornerRadius = dp(17).toFloat()
            setStroke(dp(1), 0xAA287DA5.toInt())
        }
        elevation = dp(12).toFloat()
        isHapticFeedbackEnabled = false
        items.forEach { (symbol, title, destination) ->
            val item = LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                isHapticFeedbackEnabled = false
                contentDescription = title
                setPadding(dp(2), dp(2), dp(2), dp(2))
                setOnClickListener { listener?.onNavigate(destination) }
            }
            val icon = TextView(context).apply {
                text = symbol
                textSize = 20f
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            val label = TextView(context).apply {
                text = title
                textSize = 8f
                letterSpacing = 0.04f
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            item.addView(icon, LayoutParams(LayoutParams.MATCH_PARENT, dp(27)))
            item.addView(label, LayoutParams(LayoutParams.MATCH_PARENT, dp(17)))
            addView(item, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            labels[destination] = label
            glyphs[destination] = icon
        }
        setSelectedDestination("HOME")
    }

    fun setSelectedDestination(destination: String) {
        items.forEach { (_, _, key) ->
            val active = key == destination
            labels[key]?.setTextColor(if (active) NexulaTheme.GOLD else NexulaTheme.TEXT_MUTED)
            glyphs[key]?.setTextColor(if (active) NexulaTheme.CYAN_BRIGHT else NexulaTheme.TEXT_SECONDARY)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
