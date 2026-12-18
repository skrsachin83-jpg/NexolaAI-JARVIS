package ai.nexola

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import android.util.Base64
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
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import android.net.Uri
import java.util.concurrent.Executors
import java.util.Locale
import java.util.UUID

/**
 * Friday's SANDAR COLLECTION business workspace.
 *
 * Voice capture supports explicit, structured business intents. All writes
 * still require owner authentication and a final on-screen confirmation.
 */
class FridayBusinessActivity : Activity() {

    private lateinit var commandInput: EditText
    private lateinit var status: TextView
    private lateinit var ownerTokenInput: EditText
    private lateinit var resultView: TextView
    private lateinit var sessionStore: FridayBusinessSessionStore
    private val io = Executors.newSingleThreadExecutor()
    private var pendingCommand = ""
    private var pendingPhotoAnalysis: ((JSONObject) -> Unit)? = null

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
        val listing = actionButton("AI SEO Listing बनाएँ / Product सेव करें")
        listing.setOnClickListener { showProductEditor() }
        page.addView(listing)
        val stockAction = actionButton("Product Stock बदलें • 0 = Sold Out")
        stockAction.setOnClickListener { showStockEditor() }
        page.addView(stockAction)
        val orderAction = actionButton("Order Status बदलें")
        orderAction.setOnClickListener { showOrderStatusEditor() }
        page.addView(orderAction)
        val deleteAction = actionButton("Product वेबसाइट से हटाएँ")
        deleteAction.setOnClickListener { showDeleteEditor() }
        page.addView(deleteAction)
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
            "• AI listing copy और SEO draft बनाता है; Price, SKU, Stock, Size और Color आपको verify करने होंगे।\n" +
                "• Product, Stock और Order changes केवल Preview और आपकी final confirmation के बाद भेजे जाते हैं।\n" +
                "• Product हटाना अभी reversible soft-delete/hide है; permanent deletion उपलब्ध नहीं।\n" +
                "• Voice से exact Product ID/SKU का stock, Order ID status और listing editor खोला जा सकता है; final confirmation जरूरी है।\n" +
                "• Gallery photo से AI visual draft बन सकता है; photo को वेबसाइट पर upload करने, sales analytics और customer CRUD के लिए website API विस्तार बाकी है।",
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


    private fun showProductEditor(prefillName: String = "") {
        if (sessionStore.read().isNullOrBlank()) {
            Toast.makeText(this, "पहले Secure Store Login करें।", Toast.LENGTH_SHORT).show()
            return
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val scroll = ScrollView(this).apply { addView(form) }
        fun addField(hintText: String, lines: Int = 1, type: Int = InputType.TYPE_CLASS_TEXT): EditText {
            val edit = EditText(this).apply {
                hint = hintText
                inputType = type
                textSize = 13f
                setTextColor(primary)
                setHintTextColor(muted)
                minLines = lines
                maxLines = if (lines == 1) 1 else 5
                setPadding(dp(10), dp(8), dp(10), dp(8))
                background = rounded(panel)
            }
            form.addView(edit, match().apply { topMargin = dp(5) })
            return edit
        }
        val id = addField("Existing Product ID (नया product हो तो खाली)")
        val sku = addField("SKU (optional)")
        val name = addField("Product Name / Title *").apply { if (prefillName.isNotBlank()) setText(prefillName) }
        val price = addField("Selling Price ₹ *", type = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        val category = addField("Category")
        val size = addField("Available Sizes (जैसे S, M, L, XL)")
        val color = addField("Color")
        val oldPrice = addField("MRP / Original Price ₹ (optional)", type = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        val stock = addField("Stock Quantity", type = InputType.TYPE_CLASS_NUMBER).apply { setText("0") }
        val short = addField("Short Description", 2)
        val description = addField("Full Product Description", 4)
        val seoTitle = addField("SEO Title")
        val seoDescription = addField("SEO Meta Description", 3)
        val imageUrl = addField("Product Image URL(s) — हर URL अलग line में; phone photo upload अभी pending", 3)

        val analyzePhoto = Button(this).apply {
            text = "📷 Gallery से Product Photo चुनें और AI से पहचानें"
            isAllCaps = false
            setOnClickListener {
                pendingPhotoAnalysis = { facts ->
                    val suggestedName = facts.optString("product_title")
                    if (name.text.isNullOrBlank() && suggestedName.isNotBlank()) name.setText(suggestedName)
                    if (category.text.isNullOrBlank()) category.setText(facts.optString("category"))
                    if (color.text.isNullOrBlank()) color.setText(facts.optString("color"))
                    if (short.text.isNullOrBlank()) short.setText(facts.optString("short_description"))
                    if (description.text.isNullOrBlank()) description.setText(facts.optString("description"))
                    resultView.text = "फोटो से AI draft आया। रंग/नाम/विवरण जाँचें। Price, Stock, SKU और Size फोटो से अनुमान नहीं लगाए गए। फोटो वेबसाइट पर upload नहीं हुई है।"
                }
                val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                }
                try {
                    startActivityForResult(picker, REQUEST_PRODUCT_PHOTO)
                } catch (_: Exception) {
                    pendingPhotoAnalysis = null
                    Toast.makeText(this@FridayBusinessActivity, "Gallery picker उपलब्ध नहीं है।", Toast.LENGTH_LONG).show()
                }
            }
        }
        form.addView(analyzePhoto, match().apply { topMargin = dp(8) })
        val generate = Button(this).apply {
            text = "AI से Product Copy + SEO तैयार करें"
            isAllCaps = false
            setOnClickListener {
                val productName = name.text.toString().trim()
                if (productName.isBlank()) {
                    Toast.makeText(this@FridayBusinessActivity, "पहले Product Name लिखें।", Toast.LENGTH_SHORT).show()
                } else {
                    generateSeoDraft(productName, category.text.toString(), short.text.toString(), description.text.toString()) { draft ->
                        name.setText(draft.optString("product_title", productName))
                        short.setText(draft.optString("short_description", short.text.toString()))
                        description.setText(draft.optString("description", description.text.toString()))
                        seoTitle.setText(draft.optString("seo_title"))
                        seoDescription.setText(draft.optString("seo_description"))
                        resultView.text = "AI listing draft तैयार है। सेव करने से पहले सभी तथ्य, कीमत और स्टॉक जाँचें।"
                    }
                }
            }
        }
        form.addView(generate, match().apply { topMargin = dp(8) })

        val dialog = AlertDialog.Builder(this)
            .setTitle("Product Listing + SEO")
            .setView(scroll)
            .setNegativeButton("रद्द करें", null)
            .setPositiveButton("Preview", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val productName = name.text.toString().trim()
                val amount = price.text.toString().toDoubleOrNull()
                val quantity = stock.text.toString().toIntOrNull()
                if (productName.isBlank() || amount == null || amount <= 0 || quantity == null || quantity < 0) {
                    Toast.makeText(this, "Product Name, सही Price और Stock भरें।", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val payload = JSONObject()
                    .put("name", productName)
                    .put("price", amount)
                    .put("category", category.text.toString().trim())
                    .put("size", size.text.toString().trim())
                    .put("color", color.text.toString().trim())
                    .put("stock", quantity)
                    .put("short_description", short.text.toString().trim())
                    .put("description", description.text.toString().trim())
                    .put("seo_title", seoTitle.text.toString().trim())
                    .put("seo_description", seoDescription.text.toString().trim())
                val productId = id.text.toString().trim()
                val productSku = sku.text.toString().trim()
                if (productId.isNotBlank()) payload.put("id", productId.toIntOrNull() ?: -1)
                if (productSku.isNotBlank()) payload.put("sku", productSku)
                val mrp = oldPrice.text.toString().toDoubleOrNull()
                if (mrp != null && mrp > 0) payload.put("old_price", mrp)
                val photos = imageUrl.text.toString().lineSequence().map { it.trim() }.filter { it.isNotBlank() }.take(5).toList()
                if (photos.isNotEmpty()) payload.put("images", JSONArray(photos))
                dialog.dismiss()
                showWriteConfirmation(
                    "यह Product Listing वेबसाइट पर " + (if (productId.isBlank() && productSku.isBlank()) "बनाई" else "अपडेट") + " होगी।",
                    payload,
                    "/business/v1/product",
                    "Product"
                )
            }
        }
        dialog.show()
    }


    private fun analyzeProductPhoto(uri: Uri, onReady: (JSONObject) -> Unit) {
        if (sessionStore.read().isNullOrBlank()) {
            status.text = "पहले Secure Store Login करें।"
            return
        }
        status.text = "Photo को सुरक्षित रूप से छोटा करके AI Vision को भेजा जा रहा है..."
        io.execute {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    ?: throw IllegalStateException("Photo file पढ़ी नहीं जा सकी")
                var sample = 1
                while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                val bitmap = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    ?: throw IllegalStateException("Photo decode नहीं हुई")
                val bytes = ByteArrayOutputStream().use { output ->
                    var quality = 84
                    do {
                        output.reset()
                        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)
                        quality -= 8
                    } while (output.size() > 4_500_000 && quality >= 48)
                    output.toByteArray()
                }
                bitmap.recycle()
                if (bytes.size > 5_000_000) throw IllegalArgumentException("Photo बहुत बड़ी है; छोटी image चुनें")
                val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                val question = "You are a careful ecommerce catalog assistant for an Indian clothing store. " +
                    "Inspect this product photo and return ONLY valid JSON with keys product_title, category, color, " +
                    "short_description, description, visible_text, uncertainty. " +
                    "Only describe clearly visible visual facts. Never guess fabric, material, brand, size, measurements, " +
                    "price, stock, SKU, origin, quality, or certification. If uncertain, use an empty string and explain " +
                    "uncertainty. Do not claim a feature that cannot be verified from the image."
                val body = JSONObject()
                    .put("imageBase64", encoded)
                    .put("mimeType", "image/jpeg")
                    .put("question", question)
                val (code, response) = requestWorker("/vision", "POST", body, null)
                val raw = response.optString("reply")
                val start = raw.indexOf('{')
                val end = raw.lastIndexOf('}')
                val cleaned = if (start >= 0 && end > start) raw.substring(start, end + 1) else ""
                val facts = if (code in 200..299 && cleaned.isNotBlank()) JSONObject(cleaned) else null
                runOnUiThread {
                    if (facts != null) {
                        onReady(facts)
                        status.text = "PHOTO ANALYSIS COMPLETE • Listing fields में visual draft भरा गया।"
                    } else {
                        status.text = "Photo analysis असफल • " + response.optString("error").ifBlank { "HTTP $code" }
                        resultView.text = response.optString("detail").ifBlank { response.toString(2).take(1200) }
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    status.text = "Photo analysis असफल • " + (error.message ?: "Image error")
                }
            }
        }
    }

    private fun generateSeoDraft(
        productName: String,
        category: String,
        shortDescription: String,
        description: String,
        onReady: (JSONObject) -> Unit
    ) {
        resultView.text = "AI Product Copy और SEO तैयार कर रहा है..."
        val system = "You are a professional Indian ecommerce product copywriter and SEO specialist for SANDAR COLLECTION. " +
            "Never invent price, fabric, material, brand, size, color, warranty, origin or other product facts. " +
            "Use only the supplied facts. Return ONLY valid JSON with keys product_title, short_description, description, seo_title, seo_description. " +
            "Write natural, search-friendly copy; avoid keyword stuffing and unsupported claims."
        val prompt = "Create polished ecommerce copy and SEO metadata. Name: " + productName +
            ". Category: " + category + ". Known short details: " + shortDescription + ". Known details: " + description +
            ". If facts are missing, keep wording neutral and do not fabricate them."
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", system))
            .put(JSONObject().put("role", "user").put("content", prompt))
        val body = JSONObject()
            .put("userId", "friday-business")
            .put("conversationId", UUID.randomUUID().toString())
            .put("message", prompt)
            .put("messages", messages)
        io.execute {
            try {
                val (code, response) = requestWorker("/chat", "POST", body, null)
                val raw = response.optString("reply").ifBlank { response.optString("response") }
                val start = raw.indexOf('{')
                val end = raw.lastIndexOf('}')
                val cleaned = if (start >= 0 && end > start) raw.substring(start, end + 1) else ""
                val draft = if (code in 200..299 && cleaned.isNotBlank()) JSONObject(cleaned) else null
                runOnUiThread {
                    if (draft != null) onReady(draft)
                    else {
                        resultView.text = "AI SEO draft नहीं बना: " + response.optString("error").ifBlank { raw.take(300) }
                        Toast.makeText(this, "AI response को JSON listing में parse नहीं किया जा सका।", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (error: Exception) {
                runOnUiThread { resultView.text = "AI listing failed: " + (error.message ?: "Network error") }
            }
        }
    }

    private fun showStockEditor() {
        showTwoFieldDialog("Stock Update", "Product ID या SKU", "New Stock Quantity (0 = Sold Out)") { key, value ->
            val quantity = value.toIntOrNull()
            if (quantity == null || quantity < 0) {
                Toast.makeText(this, "Stock 0 या उससे अधिक होना चाहिए।", Toast.LENGTH_SHORT).show()
            } else {
                val payload = JSONObject().put("stock", quantity)
                if (key.toIntOrNull() != null) payload.put("id", key.toInt()) else payload.put("sku", key)
                showWriteConfirmation("Stock को " + quantity + " किया जाएगा।", payload, "/business/v1/stock", "Stock")
            }
        }
    }

    private fun showOrderStatusEditor() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(8), dp(18), 0) }
        val idInput = EditText(this).apply { hint = "Order ID"; setTextColor(primary); setHintTextColor(muted) }
        val statuses = arrayOf("confirmed", "shipped", "delivered", "cancelled", "new")
        val statusInput = android.widget.Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(this@FridayBusinessActivity, android.R.layout.simple_spinner_dropdown_item, statuses)
        }
        box.addView(idInput, match())
        box.addView(statusInput, match())
        AlertDialog.Builder(this).setTitle("Order Status बदलें").setView(box)
            .setNegativeButton("रद्द करें", null)
            .setPositiveButton("Preview") { _, _ ->
                val orderId = idInput.text.toString().toIntOrNull()
                if (orderId == null || orderId <= 0) {
                    Toast.makeText(this, "सही Order ID भरें।", Toast.LENGTH_LONG).show()
                } else {
                    val next = statuses[statusInput.selectedItemPosition]
                    val payload = JSONObject().put("id", orderId).put("order_status", next)
                    showWriteConfirmation("Order #" + orderId + " का status '" + next + "' होगा।", payload, "/business/v1/order_status", "Order")
                }
            }.show()
    }

    private fun showDeleteEditor() {
        showInputDialog("Product ID या SKU जिसे वेबसाइट से हटाना है") { key ->
            val payload = JSONObject()
            if (key.toIntOrNull() != null) payload.put("id", key.toInt()) else payload.put("sku", key)
            showWriteConfirmation(
                "Product " + key + " वेबसाइट से छिपाया जाएगा (soft delete)। Permanent database deletion नहीं होगी।",
                payload,
                "/business/v1/delete",
                "Delete"
            )
        }
    }

    private fun showInputDialog(hintText: String, onValue: (String) -> Unit) {
        val input = EditText(this).apply { hint = hintText; setTextColor(primary); setHintTextColor(muted) }
        AlertDialog.Builder(this).setTitle("Product पहचानें").setView(input)
            .setNegativeButton("रद्द करें", null)
            .setPositiveButton("आगे बढ़ें") { _, _ ->
                val value = input.text.toString().trim()
                if (value.isNotBlank()) onValue(value)
                else Toast.makeText(this, "ID या SKU जरूरी है।", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun showTwoFieldDialog(
        titleText: String,
        firstHint: String,
        secondHint: String,
        onValues: (String, String) -> Unit
    ) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(8), dp(18), 0) }
        val first = EditText(this).apply { hint = firstHint; setTextColor(primary); setHintTextColor(muted) }
        val second = EditText(this).apply {
            hint = secondHint
            inputType = InputType.TYPE_CLASS_NUMBER
            setTextColor(primary)
            setHintTextColor(muted)
        }
        box.addView(first, match())
        box.addView(second, match())
        AlertDialog.Builder(this).setTitle(titleText).setView(box)
            .setNegativeButton("रद्द करें", null)
            .setPositiveButton("Preview") { _, _ ->
                val key = first.text.toString().trim()
                val value = second.text.toString().trim()
                if (key.isNotBlank() && value.isNotBlank()) onValues(key, value)
                else Toast.makeText(this, "दोनों जानकारी भरें।", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun showWriteConfirmation(
        summary: String,
        payload: JSONObject,
        path: String,
        operation: String
    ) {
        AlertDialog.Builder(this)
            .setTitle(operation + " की अंतिम पुष्टि")
            .setMessage(summary + "\n\nसिर्फ आपकी पुष्टि के बाद वेबसाइट API को request भेजी जाएगी।")
            .setNegativeButton("नहीं, वापस जाएँ", null)
            .setPositiveButton("हाँ, लागू करें") { _, _ ->
                val token = sessionStore.read()
                if (token.isNullOrBlank()) {
                    status.text = "SESSION EXPIRED • फिर से Secure Store Login करें।"
                    return@setPositiveButton
                }
                payload.put("confirmed", true)
                status.text = operation + " request भेजी जा रही है..."
                io.execute {
                    try {
                        val (code, response) = requestWorker(path, "POST", payload, token)
                        runOnUiThread {
                            if (code in 200..299 && response.optBoolean("ok", true)) {
                                status.text = operation + " • Website API ने success response दिया।"
                                resultView.text = response.toString(2).take(5000)
                            } else {
                                if (code == 401 || code == 403) sessionStore.clear()
                                status.text = operation + " असफल • " + response.optString("error").ifBlank { "HTTP " + code }
                                resultView.text = response.toString(2).take(3000)
                            }
                        }
                    } catch (error: Exception) {
                        runOnUiThread { status.text = operation + " असफल • " + (error.message ?: "Network error") }
                    }
                }
            }
            .show()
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
            connection.readTimeout = 60000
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
        if (requestCode == REQUEST_PRODUCT_PHOTO) {
            val uri = if (resultCode == RESULT_OK) data?.data else null
            val callback = pendingPhotoAnalysis
            pendingPhotoAnalysis = null
            if (uri != null && callback != null) analyzeProductPhoto(uri, callback)
            else if (resultCode != RESULT_OK) status.text = "Photo selection रद्द की गई।"
            return
        }
        if (requestCode != REQUEST_VOICE || resultCode != RESULT_OK) return
        val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()?.trim().orEmpty()
        if (spoken.isNotBlank()) {
            commandInput.setText(spoken)
            commandInput.setSelection(commandInput.text.length)
            pendingCommand = "VOICE"
            if (!handleRecognizedBusinessCommand(spoken)) {
                status.text = "कमांड पहचानी गई। यह अभी सामान्य अनुरोध है—Friday Chat में भेजने से पहले जाँचें।"
            }
        }
    }


    /**
     * Parses explicit business commands. Name-based stock changes first query
     * the authenticated product API and require an exact normalized name match.
     * Every write still requires the existing final confirmation dialog.
     */
    private fun handleRecognizedBusinessCommand(raw: String): Boolean {
        val text = raw.trim()
        val lower = text.lowercase(Locale.ROOT)

        val stockMatch = Regex(
            """(?:stock|स्टॉक).*?(?:product\s*)?(?:id|sku|आईडी)\s*[:#]?\s*([A-Za-z0-9_-]{1,80}).*?(?:to|कर\s*दो|रखो|में)\s*(\d{1,6})""",
            RegexOption.IGNORE_CASE
        ).find(text)
        if (stockMatch != null) {
            val key = stockMatch.groupValues[1]
            val quantity = stockMatch.groupValues[2].toIntOrNull() ?: return false
            proposeStockChange(key, quantity)
            return true
        }

        val namedStockMatch = Regex(
            """^(?:friday[, ]*)?(?:stock\s+)?(.+?)\s+(?:(?:का|ka)\s+)?(?:stock\s*)?(?:(?:to|में)\s*(\d{1,6})|(\d{1,6})\s*(?:(?:कर|kar)\s*दो|do|रखो|rakh\s*do))$""",
            RegexOption.IGNORE_CASE
        ).find(text)
        if (namedStockMatch != null) {
            val name = namedStockMatch.groupValues[1].trim()
                .removePrefix("product ").removePrefix("प्रोडक्ट ")
            val quantity = (namedStockMatch.groupValues[2].ifBlank { namedStockMatch.groupValues[3] }).toIntOrNull() ?: return false
            if (name.isBlank() || name.length > 100) return false
            resolveProductNameForStock(name, quantity)
            return true
        }

        val orderMatch = Regex(
            """(?:order|ऑर्डर)\s*(?:id|आईडी)?\s*[:#]?\s*(\d{1,10}).*?(confirmed|confirm|shipped|ship|delivered|deliver|cancelled|cancel|new|कन्फर्म|भेज|डिलीवर|रद्द)""",
            RegexOption.IGNORE_CASE
        ).find(text)
        if (orderMatch != null) {
            val id = orderMatch.groupValues[1].toIntOrNull() ?: return false
            val word = orderMatch.groupValues[2].lowercase(Locale.ROOT)
            val next = when (word) {
                "confirm", "confirmed", "कन्फर्म" -> "confirmed"
                "ship", "shipped", "भेज" -> "shipped"
                "deliver", "delivered", "डिलीवर" -> "delivered"
                "cancel", "cancelled", "रद्द" -> "cancelled"
                "new" -> "new"
                else -> return false
            }
            val payload = JSONObject().put("id", id).put("order_status", next)
            status.text = "Voice command समझी: Order #$id → $next।"
            showWriteConfirmation("Order #$id का status '$next' होगा.",
                payload, "/business/v1/order_status", "Order")
            return true
        }

        val deleteMatch = Regex(
            """(?:delete|remove|हटा|मिटा)\s+(?:product|प्रोडक्ट)?\s*(?:id|sku|आईडी)?\s*[:#]?\s*([A-Za-z0-9_-]{1,80})""",
            RegexOption.IGNORE_CASE
        ).find(text)
        if (deleteMatch != null) {
            val key = deleteMatch.groupValues[1]
            val payload = JSONObject()
            if (key.toIntOrNull() != null) payload.put("id", key.toInt()) else payload.put("sku", key)
            status.text = "Voice command समझी: Product $key को वेबसाइट से hide करना।"
            showWriteConfirmation("Product $key वेबसाइट से hide होगा। यह reversible soft-delete है; permanent deletion नहीं।",
                payload, "/business/v1/delete", "Product Hide")
            return true
        }

        if (lower.contains("listing") || lower.contains("लिस्टिंग") ||
            lower.contains("नया product") || lower.contains("नया प्रोडक्ट")) {
            val name = text
                .replace(Regex("(?i)^(please\\s+)?(make|create|add|new product|listing)\\s*"), "")
                .replace(Regex("(?i)^(product\\s+)?listing\\s*(for)?\\s*"), "")
                .replace(Regex("^(नया\\s+)?(प्रोडक्ट|product)?\\s*(की|का)?\\s*(लिस्टिंग|बनाओ|बना दो)\\s*"), "")
                .trim()
            status.text = "Voice command समझी: नई Product Listing का editor खोल रहा हूँ।"
            showProductEditor(name)
            return true
        }

        return false
    }

    private fun proposeStockChange(key: String, quantity: Int) {
        val payload = JSONObject().put("stock", quantity)
        if (key.toIntOrNull() != null) payload.put("id", key.toInt()) else payload.put("sku", key)
        status.text = "Product $key का stock $quantity प्रस्तावित है।"
        showWriteConfirmation("Product $key का stock $quantity किया जाएगा। 0 का अर्थ Sold Out है।",
            payload, "/business/v1/stock", "Stock")
    }

    private fun resolveProductNameForStock(name: String, quantity: Int) {
        val token = sessionStore.read()
        if (token.isNullOrBlank()) {
            Toast.makeText(this, "पहले Secure Store Login करें।", Toast.LENGTH_SHORT).show()
            return
        }
        status.text = "‘$name’ नाम का Product वेबसाइट पर खोजा जा रहा है..."
        io.execute {
            try {
                val path = "/business/v1/products?page=1&per=100&q=" + Uri.encode(name)
                val (code, response) = requestWorker(path, "GET", null, token)
                val products = extractProducts(response)
                val exact = products.filter {
                    normalizeProductName(it.optString("name")) == normalizeProductName(name)
                }
                runOnUiThread {
                    when {
                        code == 401 || code == 403 -> {
                            sessionStore.clear()
                            status.text = "SESSION EXPIRED • फिर से Secure Store Login करें।"
                        }
                        code !in 200..299 -> {
                            status.text = "Product search असफल • " + response.optString("error", "HTTP $code")
                        }
                        exact.isEmpty() -> {
                            status.text = "‘$name’ का exact नाम वाला Product नहीं मिला। कोई बदलाव नहीं किया गया।"
                            resultView.text = "Search result में exact name match नहीं मिला। सही नाम बोलें या Product ID/SKU इस्तेमाल करें।"
                        }
                        exact.size == 1 -> {
                            val product = exact.first()
                            val key = product.optString("id").ifBlank { product.optString("sku") }
                            if (key.isBlank()) {
                                status.text = "Product मिला, लेकिन API ने ID/SKU नहीं दिया। कोई बदलाव नहीं किया।"
                            } else {
                                val display = product.optString("name", name)
                                val payload = JSONObject().put("stock", quantity)
                                if (product.optString("id").isNotBlank()) payload.put("id", product.optInt("id"))
                                else payload.put("sku", product.optString("sku"))
                                status.text = "Exact Product मिला: $display"
                                showWriteConfirmation(
                                    "‘$display’ (ID/SKU: $key) का stock $quantity किया जाएगा। 0 = Sold Out।",
                                    payload, "/business/v1/stock", "Stock"
                                )
                            }
                        }
                        else -> showProductNameChoices(exact, name, quantity)
                    }
                }
            } catch (error: Exception) {
                runOnUiThread { status.text = "Product search असफल • " + (error.message ?: "Network error") }
            }
        }
    }

    private fun extractProducts(response: JSONObject): List<JSONObject> {
        val candidates = listOf("products", "data", "items")
        for (key in candidates) {
            val value = response.opt(key)
            if (value is JSONArray) {
                return (0 until value.length()).mapNotNull { value.optJSONObject(it) }
            }
            if (value is JSONObject) {
                val nested = value.optJSONArray("products") ?: value.optJSONArray("items")
                if (nested != null) return (0 until nested.length()).mapNotNull { nested.optJSONObject(it) }
            }
        }
        return emptyList()
    }

    private fun normalizeProductName(value: String): String =
        value.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]"), "")

    private fun showProductNameChoices(products: List<JSONObject>, spokenName: String, quantity: Int) {
        val labels = products.map { product ->
            val id = product.optString("id").ifBlank { product.optString("sku", "ID unavailable") }
            product.optString("name", spokenName) + " • " + id
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("एक से अधिक समान नाम वाले Products मिले")
            .setItems(labels) { _, which ->
                val product = products[which]
                val id = product.optString("id")
                val sku = product.optString("sku")
                val key = id.ifBlank { sku }
                if (key.isBlank()) {
                    status.text = "चुने गए Product की ID/SKU उपलब्ध नहीं। कोई बदलाव नहीं किया।"
                    return@setItems
                }
                val payload = JSONObject().put("stock", quantity)
                if (id.isNotBlank()) payload.put("id", id.toIntOrNull() ?: -1) else payload.put("sku", sku)
                showWriteConfirmation(
                    "‘${product.optString("name", spokenName)}’ (ID/SKU: $key) का stock $quantity किया जाएगा।",
                    payload, "/business/v1/stock", "Stock"
                )
            }
            .setNegativeButton("रद्द करें", null)
            .show()
    }

    private fun sendToChat(command: String, kind: String) {
        val prompt = buildString {
            append("Friday Business Manager for SANDAR COLLECTION. ")
            append("User request type: ").append(kind.ifBlank { "GENERAL" }).append(". ")
            append("User's exact request: ").append(command).append("\n")
            append("Important system limits: The Friday screen has explicit owner-confirmed write controls, but the Worker integration is not deployed/configured yet. ")
            append("This chat hand-off cannot execute store API actions. ")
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
        private const val REQUEST_PRODUCT_PHOTO = 811
        private const val WORKER_BASE = "https://nexolaai.skrsachin83.workers.dev"
        private const val WORKER_ORIGIN = "https://nexolaai.web1337.net"
        const val EXTRA_FRIDAY_PROMPT = "ai.nexola.extra.FRIDAY_PROMPT"
    }
}
