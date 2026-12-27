package ai.nexola

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Separate NIFTY/BANKNIFTY analysis screen.
 * Until a verified broker feed is connected, all market values remain unavailable.
 */
class MarketAnalyzerActivity : Activity() {
    private val bg = Color.rgb(5, 13, 27)
    private val panel = Color.rgb(13, 31, 49)
    private val cyan = Color.rgb(68, 220, 255)
    private val white = Color.WHITE
    private val muted = Color.rgb(157, 180, 198)
    private var symbol = "NIFTY"
    private var timeframe = "5 MIN"
    private lateinit var symbolStatus: TextView
    private lateinit var marketStatus: TextView
    private lateinit var content: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        buildScreen()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply { setBackgroundColor(bg) }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(28))
        }
        scroll.addView(content)
        setContentView(scroll)

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(label("‹", 30f, cyan).apply {
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(42), dp(48)))
        top.addView(label("MARKET ANALYZER", 19f, white, true), LinearLayout.LayoutParams(0, dp(48), 1f))
        top.addView(label("DEMO", 10f, Color.BLACK, true).apply {
            background = rounded(cyan, 20)
            setPadding(dp(10), dp(6), dp(10), dp(6))
        })
        content.addView(top)

        content.addView(label("NIFTY & BANKNIFTY • OPTIONS INSIGHTS", 10f, muted).apply {
            setPadding(dp(2), dp(2), 0, dp(12))
        })
        content.addView(card().apply {
            addView(label("●  DEMO MODE — LIVE DATA NOT CONNECTED", 11f, Color.rgb(255, 203, 91), true))
            addView(label("यह स्क्रीन अभी वास्तविक बाजार भाव नहीं दिखाती। Angel One SmartAPI की पुष्टि और सुरक्षित कनेक्शन के बाद ही Live Mode खुलेगा।", 12f, white).apply {
                setPadding(0, dp(8), 0, 0)
            })
        })

        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("NIFTY", "BANKNIFTY").forEach { name ->
            tabs.addView(actionButton(name) {
                symbol = name
                updateSymbol()
            }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { setMargins(dp(3), dp(4), dp(3), dp(4)) })
        }
        content.addView(tabs)
        symbolStatus = label("NIFTY • PRICE: — • FEED: DISCONNECTED", 12f, cyan, true)
        content.addView(symbolStatus.apply { setPadding(dp(4), dp(10), 0, dp(10)) })

        content.addView(label("MARKET METERS", 11f, muted, true).apply { setPadding(0, dp(12), 0, dp(8)) })
        val meterRows = listOf(listOf("MARKET", "—"), listOf("VOLUME", "—"), listOf("RSI", "—"), listOf("PCR", "—"))
        meterRows.chunked(2).forEach { rowData ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowData.forEach { (name, value) ->
                val box = card()
                box.addView(label(name, 10f, muted, true))
                box.addView(label(value, 23f, white, true).apply { setPadding(0, dp(7), 0, dp(2)) })
                box.addView(label("Waiting for verified feed", 9f, muted))
                row.addView(box, LinearLayout.LayoutParams(0, dp(92), 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
            }
            content.addView(row)
        }

        content.addView(label("CHART TIMEFRAME", 11f, muted, true).apply { setPadding(0, dp(16), 0, dp(8)) })
        val times = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("1 MIN", "3 MIN", "5 MIN", "15 MIN").forEach { value ->
            times.addView(actionButton(value) { timeframe = value; updateSymbol() },
                LinearLayout.LayoutParams(0, dp(40), 1f).apply { setMargins(dp(2), 0, dp(2), 0) })
        }
        content.addView(times)
        content.addView(card().apply {
            addView(label("CANDLESTICK CHART", 12f, white, true))
            addView(label("Chart will appear after verified candle data is available.", 11f, muted).apply {
                setPadding(0, dp(8), 0, 0)
            })
            addView(label("Selected: $timeframe", 10f, cyan).apply { setPadding(0, dp(6), 0, 0) })
        })

        content.addView(label("INDICATORS", 11f, muted, true).apply { setPadding(0, dp(14), 0, dp(8)) })
        content.addView(card().apply {
            listOf("VWAP", "EMA 9 / 21", "RSI", "FIBONACCI", "SUPERTREND", "MACD").forEach {
                addView(label("□  $it", 12f, white).apply { setPadding(dp(4), dp(7), 0, dp(7)) })
            }
            addView(label("Indicator calculations activate when candle history is connected.", 10f, muted))
        })

        section("EARLY ALERTS", "Support / resistance proximity, forming patterns, breakout levels and next level — unavailable until real candles are received.")
        section("SUPPORT & RESISTANCE", "Auto levels, trendlines and manual lines will be calculated from verified candle history.")
        section("PATTERN DETECTION", "Engulfing • Hammer • Shooting Star • Doji • Morning/Evening Star • Double Top/Bottom • Head & Shoulders • Triangle. Forming and confirmed states will be kept separate.")
        section("OPTION CHAIN", "OI • OI change • PCR • maximum OI support/resistance. Expiry, strikes and lot size will come from the broker instrument file; nothing is hard-coded.")
        section("VOLUME & PRESSURE", "Index analysis will use the relevant futures volume. Buying/selling pressure is an estimate, not a confirmed order-flow reading.")
        section("HISTORICAL CHECK", "No demo accuracy is displayed. Backtest results will be calculated only from actual historical candles with transparent sample size.")
        section("LOT RISK CALCULATOR", "Risk estimate will require verified lot size and your entered entry, stop-loss and quantity.")

        marketStatus = label("STATUS: DISCONNECTED — NO SIGNALS", 11f, Color.rgb(255, 190, 90), true)
        marketStatus.setPadding(dp(4), dp(16), 0, dp(6))
        content.addView(marketStatus)
        content.addView(label("यह ऐप अभी केवल विश्लेषण स्क्रीन है। यह कोई ट्रेड या ऑर्डर नहीं लगाता और लाभ की गारंटी नहीं देता।", 10f, muted).apply {
            setPadding(dp(2), dp(6), dp(2), dp(10))
        })
    }

    private fun section(title: String, description: String) {
        content.addView(card().apply {
            addView(label(title, 12f, cyan, true))
            addView(label(description, 11f, white).apply { setPadding(0, dp(7), 0, 0) })
        })
    }

    private fun updateSymbol() {
        symbolStatus.text = "$symbol • PRICE: — • FEED: DISCONNECTED"
        marketStatus.text = "STATUS: $symbol / $timeframe • WAITING FOR VERIFIED DATA"
    }

    private fun actionButton(text: String, action: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            textSize = 10f
            isAllCaps = false
            setTextColor(cyan)
            background = rounded(panel, 12)
            setOnClickListener { action() }
        }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(panel, 14)
        setPadding(dp(13), dp(12), dp(13), dp(12))
        val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        params.setMargins(0, dp(5), 0, dp(5))
        layoutParams = params
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), Color.rgb(34, 95, 125))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
