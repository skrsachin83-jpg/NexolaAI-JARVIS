package ai.nexola

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Receives user-shared Instagram profile text only; never scrapes or logs in. */
class InstagramShareImportActivity : Activity() {
    private val bg = Color.rgb(7, 14, 28)
    private val panel = Color.rgb(18, 29, 48)
    private val cyan = Color.rgb(76, 210, 245)
    private val primary = Color.rgb(242, 246, 252)
    private val muted = Color.rgb(157, 174, 195)
    private lateinit var username: EditText
    private lateinit var link: EditText
    private lateinit var details: EditText
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shared = if (intent?.action == Intent.ACTION_SEND)
            intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        else intent?.dataString.orEmpty()
        val parsed = parseShared(shared)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
            setBackgroundColor(bg)
        }
        page.addView(label("N E X O L A A I  /  I N S T A G R A M", 12f, cyan, true))
        page.addView(label("Instagram profile import", 23f, primary, true))
        page.addView(label("Instagram से share किया गया link जाँचें। Save करने पर profile Jarvis की shortlist में खुलेगी।", 13f, muted))
        username = field("Instagram username").apply { setText(parsed.first) }
        link = field("Instagram profile link").apply { setText(parsed.second) }
        details = field("Share में मिले public details (optional)").apply { setText(parsed.third) }
        page.addView(username); page.addView(link); page.addView(details)
        status = label("केवल आपके द्वारा share की गई जानकारी इस्तेमाल होगी।", 11f, muted)
        page.addView(status)
        page.addView(button("SAVE & OPEN JARVIS") { saveAndOpen() })
        page.addView(button("CANCEL") { finish() })
        page.addView(label("यह सुविधा profile scrape नहीं करती, private account/inbox नहीं पढ़ती और DM नहीं भेजती। Analysis के लिए public bio/details आप खुद जोड़ें।", 10f, muted))
        setContentView(android.widget.ScrollView(this).apply { addView(page) })
    }

    private fun parseShared(text: String): Triple<String, String, String> {
        val match = Regex("https?://(?:www\\.)?instagram\\.com/[A-Za-z0-9._]+/?(?:\\?[^\\s]*)?", RegexOption.IGNORE_CASE).find(text)
        val normalized = match?.value?.let { normalize(it) }.orEmpty()
        val handle = if (normalized.isNotBlank()) Uri.parse(normalized).pathSegments.firstOrNull().orEmpty()
            else Regex("@([A-Za-z0-9._]{1,30})").find(text)?.groupValues?.getOrNull(1).orEmpty()
        val extra = text.replace(match?.value.orEmpty(), " ")
            .replace(Regex("@[A-Za-z0-9._]{1,30}"), " ").trim()
        return Triple(handle, normalized, extra)
    }

    private fun normalize(value: String): String? {
        val candidate = value.trim().let { if (it.startsWith("@")) "https://www.instagram.com/" + it.drop(1) + "/" else it }
        val uri = runCatching { Uri.parse(candidate) }.getOrNull() ?: return null
        if (uri.scheme !in listOf("https", "http") ||
            uri.host?.lowercase() !in listOf("instagram.com", "www.instagram.com") ||
            uri.pathSegments.size != 1) return null
        val handle = uri.pathSegments.first()
        if (!handle.matches(Regex("[A-Za-z0-9._]{1,30}"))) return null
        return "https://www.instagram.com/" + handle + "/"
    }

    private fun saveAndOpen() {
        val handle = username.text.toString().trim().removePrefix("@")
        val normalized = normalize(link.text.toString().trim())
            ?: if (handle.matches(Regex("[A-Za-z0-9._]{1,30}"))) "https://www.instagram.com/" + handle + "/" else null
        if (normalized == null) {
            status.text = "Valid Instagram username या instagram.com profile link डालें।"
            return
        }
        val finalHandle = handle.ifBlank { Uri.parse(normalized).pathSegments.firstOrNull().orEmpty() }
        if (finalHandle.isBlank()) {
            status.text = "Instagram username पहचान नहीं पाया।"
            return
        }
        val prefs = getSharedPreferences("nexola_dating_finder", MODE_PRIVATE)
        val profiles = runCatching { JSONArray(prefs.getString("profiles", "[]")) }.getOrElse { JSONArray() }
        profiles.put(JSONObject().apply {
            put("id", UUID.randomUUID().toString())
            put("platform", "Instagram")
            put("name", finalHandle)
            put("url", normalized)
            put("bio", details.text.toString().trim())
            put("myInterests", "")
            put("intent", "")
            put("stage", "Imported from Instagram")
            put("activityStatus", "Unknown")
            put("conversationId", UUID.randomUUID().toString())
            put("history", JSONArray())
            put("latestDraft", "")
            put("createdAt", System.currentTimeMillis())
        })
        prefs.edit().putString("profiles", profiles.toString()).apply()
        Toast.makeText(this, "Profile Jarvis shortlist में save हुई।", Toast.LENGTH_SHORT).show()
        startActivity(Intent(this, DatingAssistantActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        })
        finish()
    }

    private fun field(hintText: String) = EditText(this).apply {
        hint = hintText; textSize = 14f; setTextColor(primary); setHintTextColor(muted)
        minLines = 2; maxLines = 4; gravity = Gravity.TOP
        setPadding(dp(12), dp(11), dp(12), dp(11)); background = rounded(panel)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) }
    }

    private fun button(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text; textSize = 12f; isAllCaps = false
        setTextColor(bg); typeface = Typeface.DEFAULT_BOLD; background = rounded(cyan)
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) }
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply { text = value; textSize = size; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD }

    private fun rounded(color: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(13).toFloat()
        setStroke(dp(1), Color.argb(55, 76, 210, 245))
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
