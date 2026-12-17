package ai.nexola

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** SANDAR COLLECTION admin dashboard shell. Live commerce data is intentionally not fabricated. */
class JarvisBusinessView(context: Context) : LinearLayout(context) {
    interface Listener { fun onModuleSelected(module: String) }
    var listener: Listener? = null
    private val muted = NexulaTheme.TEXT_MUTED

    init {
        orientation = VERTICAL
        background = NexulaTheme.screenBackground()
        setPadding(dp(18), dp(18), dp(18), dp(12))
        val scroll = ScrollView(context).apply { overScrollMode = View.OVER_SCROLL_NEVER }
        val content = LinearLayout(context).apply { orientation = VERTICAL }
        scroll.addView(content)
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        content.addView(TextView(context).apply {
            text = "BUSINESS COMMAND"
            textSize = 22f
            letterSpacing = 0.09f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(NexulaTheme.CYAN_BRIGHT)
        })
        content.addView(TextView(context).apply {
            text = "SANDAR COLLECTION  •  ADMIN CONSOLE"
            textSize = 10f
            letterSpacing = 0.08f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(NexulaTheme.GOLD)
            setPadding(0, dp(5), 0, dp(14))
        })

        content.addView(TextView(context).apply {
            text = "●  ADMIN API NOT CONNECTED"
            textSize = 10f
            letterSpacing = 0.08f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(NexulaTheme.WARNING)
            background = panel(NexulaTheme.GOLD)
            setPadding(dp(12), dp(11), dp(12), dp(11))
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        })

        val metrics = listOf("TODAY'S SALES", "ORDERS", "PRODUCTS", "LOW STOCK")
        metrics.chunked(2).forEach { pair ->
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            pair.forEach { label ->
                val card = LinearLayout(context).apply {
                    orientation = VERTICAL
                    background = panel(NexulaTheme.GOLD)
                    setPadding(dp(13), dp(13), dp(13), dp(13))
                    addView(TextView(context).apply {
                        text = label
                        textSize = 9f
                        letterSpacing = 0.05f
                        setTextColor(muted)
                    })
                    addView(TextView(context).apply {
                        text = "—"
                        textSize = 22f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(NexulaTheme.GOLD)
                        setPadding(0, dp(5), 0, 0)
                    })
                }
                row.addView(card, LayoutParams(0, dp(78), 1f).apply {
                    marginEnd = dp(8)
                    bottomMargin = dp(8)
                })
            }
            content.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }

        content.addView(TextView(context).apply {
            text = "STORE MANAGEMENT"
            textSize = 10f
            letterSpacing = 0.12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(NexulaTheme.GOLD)
            setPadding(0, dp(12), 0, dp(9))
        })
        listOf("Orders", "Products", "Inventory", "Customers", "Gallery & Banners", "Coupons & Discounts", "Reports", "Website Content")
            .chunked(2).forEach { pair ->
                val row = LinearLayout(context).apply { orientation = HORIZONTAL }
                pair.forEach { module ->
                    val card = TextView(context).apply {
                        text = "▦  $module  ›"
                        textSize = 11f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(NexulaTheme.TEXT_PRIMARY)
                        gravity = Gravity.CENTER_VERTICAL
                        background = panel(NexulaTheme.GOLD)
                        setPadding(dp(12), dp(15), dp(7), dp(15))
                        isClickable = true
                        isFocusable = true
                        setOnClickListener { listener?.onModuleSelected(module) }
                    }
                    row.addView(card, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(8)
                        bottomMargin = dp(8)
                    })
                }
                content.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            }
        content.addView(TextView(context).apply {
            text = "अभी केवल dashboard layout तैयार है। वास्तविक orders, stock और product बदलाव सुरक्षित authenticated API जुड़ने के बाद ही सक्रिय होंगे।"
            textSize = 10f
            setTextColor(muted)
            setPadding(dp(2), dp(8), dp(2), dp(14))
        })
    }

    private fun panel(accent: Int) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(0xD9163652.toInt(), 0xD9081A2D.toInt())
    ).apply {
        cornerRadius = dp(13).toFloat()
        setStroke(dp(1), (accent and 0x00FFFFFF) or 0x66000000)
    }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
