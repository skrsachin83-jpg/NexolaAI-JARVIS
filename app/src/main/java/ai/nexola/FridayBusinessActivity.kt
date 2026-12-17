package ai.nexola

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.text.InputType
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.Locale

/**
 * Friday's SANDAR COLLECTION business workspace.
 *
 * Voice capture and prompt hand-off are active. Live store operations are
 * intentionally disabled until the authenticated Worker route is integrated.
 */
class FridayBusinessActivity : Activity() {

    private lateinit var commandInput: EditText
    private lateinit var status: TextView
    private lateinit var ownerTokenInput: EditText
    private lateinit var resultView: TextView
    private lateinit var sessionStore: FridayBusinessSessionStore
    private val io = Executors.newSingleThreadExecutor()
    private var pendingCommand = ""

    private val cyan = Color.rgb(217, 181, 110)
    private val backgroundColor = Color.rgb(8, 12, 22)
    private val panel = Color.rgb(24, 27, 38)
    private val primary = Color.rgb(246, 243, 235)
    private val muted = Color.rgb(177, 177, 183)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Friday Business Manager"
        sessionStore = FridayBusinessSessionStore(this)
        buildUi()
        if (sessionStore.read() != null) status.text = "SESSION SAVED SECURELY • Reconnect is available for this device."
    }

    private fun buildUi() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(24))
            setBackgroundColor(backgroundColor)
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(page)
        }
        setContentView(scroll)

        page.addView(label("F R I D A Y  •  BUSINESS MANAGER", 18f, cyan, true))
        page.addView(label("SANDAR COLLECTION", 23f, primary, true).apply {
            setPadding(0, dp(9), 0, dp(4))
        })
        page.addView(label(
            "Voice-first workspace for products, stock and orders.",
            12f, muted
        ))

        val statusPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), dp(12), dp(13), dp(12))
            background = rounded(panel)
        }
        statusPanel.addView(label("STORE CONNECTION", 10f, cyan, true))
        status = label(
            "NOT CONNECTED • Secure owner login and Worker routes are prepared in source, but not deployed.",
            12f, primary
        ).apply { setPadding(0, dp(6), 0, 0) }
        statusPanel.addView(status)
        page.addView(statusPanel, match().apply { topMargin = dp(18) })

        page.addView(section("SECURE STORE LOGIN"))
        ownerTokenInput = EditText(this).apply {
            hint = "Dedicated Business Owner Token (32+ characters)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            textSize = 13f
            setTextColor(primary)
            setHintTextColor(muted)
            setSingleLine(true)
            setPadding(dp(13), dp(12), dp(13), dp(12))
            background = rounded(panel)
        }
        page.addView(ownerTokenInput, match())
        val connect = actionButton("SECURELY CONNECT SANDAR")
        connect.setOnClickListener { connectStore() }
        page.addView(connect)
        val loadProducts = actionButton("वेबसाइट से Products पढ़ें")
        loadProducts.setOnClickListener { loadStoreData("/business/v1/products?page=1&per=10", "Products") }
        page.addView(loadProducts)
        val loadOrders = actionButton("वेबसाइट से Orders पढ़ें")
        loadOrders.setOnClickListener { loadStoreData("/business/v1/orders?page=1&per=10", "Orders") }
        page.addView(loadOrders)
        val disconnect = actionButton("Business Session हटाएँ")
        disconnect.setOnClickListener {
            sessionStore.clear()
            status.text = "DISCONNECTED • इस डिवाइस का encrypted session हटाया गया।"
            resultView.text = ""
        }
        page.addView(disconnect)
        resultView = label("Live store results यहाँ दिखेंगे।", 11f, muted).apply {
            setPadding(0, dp(8), 0, dp(4))
        }
        page.addView(resultView)

        page.addView(section("QUICK BUSINESS COMMANDS"))
        val quickCommands = listOf(
            "मेरे products और stock की स्थिति बताओ" to "PRODUCTS",
            "Pending और नए orders की सूची बताओ" to "ORDERS",
            "इस product का stock बदलने की तैयारी करो" to "STOCK",
            "नए product की listing का draft बनाओ" to "LISTING",
            "आज की sales report उपलब्ध है या नहीं बताओ" to "SALES"
        )
        quickCommands.forEach { (caption, kind) ->
            val button = actionButton(caption)
            button.setOnClickListener {
                commandInput.setText(caption)
                commandInput.setSelection(commandInput.text.length)
                pendingCommand = kind
                status.text = "Command तैयार है। भेजने से पहले विवरण जाँचें।"
            }
            page.addView(button)
        }

        page.addView(section("SPEAK TO FRIDAY"))
        val voice = actionButton("🎙  बोलकर Business Command दें")
        voice.setOnClickListener { startVoiceInput() }
        page.addView(voice)

        page.addView(section("YOUR BUSINESS REQUEST"))
        commandInput = EditText(this).apply {
            hint = "उदाहरण: Black T-shirt का stock 0 कर दो"
            textSize = 14f
            setTextColor(primary)
            setHintTextColor(muted)
            minLines = 3
            maxLines = 6
            gravity = Gravity.TOP
            setPadding(dp(13), dp(12), dp(13), dp(12))
            background = rounded(panel)
        }
        page.addView(commandInput, match())

        val send = actionButton("FRIDAY से सलाह / DRAFT लें")
        send.setOnClickListener {
            val command = commandInput.text.toString().trim()
            if (command.isBlank()) {
                Toast.makeText(this, "पहले command बोलें या लिखें।", Toast.LENGTH_SHORT).show()
            } else {
                sendToChat(command, pendingCommand)
            }
        }
        page.addView(send)

        page.addView(section("CURRENT LIMITS"))
        page.addView(label(
            "• इस स्क्रीन से अभी products, stock या orders में कोई बदलाव नहीं होता।\n" +
                "• Voice input केवल आपकी बोली को text में बदलता है।\n" +
                "• Friday Chat में request का draft/analysis देगा; live API response के बिना success नहीं बताएगा।\n" +
                "• Website API में sales analytics और image upload endpoint उपलब्ध नहीं हैं।",
            11f, muted
        ).apply { setPadding(0, 0, 0, dp(10)) })

        val back = actionButton("वापस Home पर")
        back.setOnClickListener { finish() }
        page.addView(back)
    }

    private fun connectStore() {
        val ownerToken = ownerTokenInput.text.toString()
        if (ownerToken.length < 32) {
            Toast.makeText(this, "Owner Token कम-से-कम 32 characters का होना चाहिए।", Toast.LENGTH_LONG).show()
            return
        }
        status.text = "CONNECTING • Owner authentication जाँची जा रही है..."
        io.execute {
            try {
                val (code, response) = requestWorker(
                    "/business/auth",
                    "POST",
                    JSONObject().put("ownerToken", ownerToken),
                    null
                )
                val token = response.optString("sessionToken")
                runOnUiThread {
                    if (code in 200..299 && token.isNotBlank()) {
                        sessionStore.save(token)
                        ownerTokenInput.text.clear()
                        status.text = "OWNER SESSION ACTIVE • 20-minute secure session इस डिवाइस में encrypted है।"
                        resultView.text = "SANDAR connection authenticated. अब Products या Orders पढ़ें।"
                    } else {
                        status.text = "CONNECTION FAILED • " + response.optString("error", "HTTP $code")
                    }
                }
            } catch (error: Exception) {
                runOnUiThread { status.text = "CONNECTION FAILED • " + (error.message ?: "Network error") }
            }
        }
    }

    private fun loadStoreData(path: String, label: String) {
        val token = sessionStore.read()
        if (token.isNullOrBlank()) {
            Toast.makeText(this, "पहले Secure Store Login करें।", Toast.LENGTH_SHORT).show()
            return
        }
        status.text = "$label पढ़े जा रहे हैं..."
        io.execute {
            try {
                val (code, response) = requestWorker(path, "GET", null, token)
                runOnUiThread {
                    if (code in 200..299) {
                        status.text = "$label • API response received."
                        resultView.text = response.toString(2).take(5000)
                    } else {
                        if (code == 401 || code == 403) sessionStore.clear()
                        status.text = "$label पढ़ना असफल • " + response.optString("error", "HTTP $code")
                        resultView.text = ""
                    }
                }
            } catch (error: Exception) {
                runOnUiThread { status.text = "$label पढ़ना असफल • " + (error.message ?: "Network error") }
            }
        }
    }

    private fun requestWorker(
        path: String,
        method: String,
        body: JSONObject?,
        bearer: String?
    ): Pair<Int, JSONObject> {
        val connection = URL("$WORKER_BASE$path").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 12000
            connection.readTimeout = 20000
            connection.setRequestProperty("Origin", WORKER_ORIGIN)
            connection.setRequestProperty("Accept", "application/json")
            if (bearer != null) connection.setRequestProperty("Authorization", "Bearer $bearer")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val response = try {
                JSONObject(raw)
            } catch (_: Exception) {
                JSONObject().put("error", raw.take(500).ifBlank { "Empty server response" })
            }
            return code to response
        } finally {
            connection.disconnect()
        }
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    private fun startVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Friday को business command बोलिए")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            startActivityForResult(intent, REQUEST_VOICE)
        } catch (_: Exception) {
            Toast.makeText(this, "इस फोन में Speech Recognition उपलब्ध नहीं है।", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Uses the platform speech recognizer activity for broad Android compatibility.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_VOICE || resultCode != RESULT_OK) return
        val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()?.trim().orEmpty()
        if (spoken.isNotBlank()) {
            commandInput.setText(spoken)
            commandInput.setSelection(commandInput.text.length)
            pendingCommand = "VOICE"
            status.text = "आपकी voice command text में बदल गई है। अब उसे जाँचकर Friday को भेजें।"
        }
    }

    private fun sendToChat(command: String, kind: String) {
        val prompt = buildString {
            append("Friday Business Manager for SANDAR COLLECTION. ")
            append("User request type: ").append(kind.ifBlank { "GENERAL" }).append(". ")
            append("User's exact request: ").append(command).append("\n")
            append("Important system limits: The app currently has only a preview UI. ")
            append("The authenticated business Worker route is prepared in source but is not deployed/configured yet. ")
            append("Do not call or pretend to call the store API. Do not claim products, stock, orders, prices, or sales were changed or fetched. ")
            append("Do not invent product facts, prices, SKU, stock, order data, or analytics. ")
            append("Help clarify the request and prepare a proposed action/draft only. ")
            append("For any future write, state the exact proposed change and require explicit confirmation. ")
            append("Sales analytics and product image upload are not supported by the current website API. ")
            append("Reply in concise natural Hindi/Hinglish, as Friday, and clearly say when live integration is still pending.")
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_FRIDAY_PROMPT, prompt)
        }
        startActivity(intent)
        finish()
    }

    private fun section(text: String) = label(text, 10f, cyan, true).apply {
        setPadding(0, dp(20), 0, dp(8))
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun actionButton(text: String) = Button(this).apply {
        this.text = text
        textSize = 12f
        isAllCaps = false
        setTextColor(backgroundColor)
        typeface = Typeface.DEFAULT_BOLD
        background = rounded(cyan)
        setPadding(dp(10), dp(7), dp(10), dp(7))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(50)
        ).apply { topMargin = dp(7) }
    }

    private fun rounded(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(13).toFloat()
        setStroke(dp(1), Color.argb(55, 217, 181, 110))
    }

    private fun match() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQUEST_VOICE = 810
        private const val WORKER_BASE = "https://nexolaai.skrsachin83.workers.dev"
        private const val WORKER_ORIGIN = "https://nexolaai.web1337.net"
        const val EXTRA_FRIDAY_PROMPT = "ai.nexola.extra.FRIDAY_PROMPT"
    }
}
