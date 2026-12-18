package ai.nexola

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Privacy-first Dating Finder workspace.
 *
 * Discovery happens in the official app. The user chooses which public profile
 * details to save. This screen never scrapes profiles, reads private inboxes,
 * monitors online status, or sends messages automatically.
 */
class DatingAssistantActivity : Activity() {

    private val platforms = listOf("Instagram", "Bumble", "Tinder")
    private val modes = listOf("Gentleman", "Friendly", "Funny", "Romantic", "Light Flirty", "Caring", "Serious")
    private var selectedPlatform = "Instagram"
    private var selectedMode = "Gentleman"

    private lateinit var nameInput: EditText
    private lateinit var urlInput: EditText
    private lateinit var profileInput: EditText
    private lateinit var interestsInput: EditText
    private lateinit var intentInput: EditText
    private lateinit var incomingInput: EditText
    private lateinit var status: TextView
    private lateinit var savedProfiles: LinearLayout

    private val store by lazy { getSharedPreferences("nexola_dating_finder", MODE_PRIVATE) }
    private val cyan = Color.rgb(76, 210, 245)
    private val backgroundColor = Color.rgb(7, 14, 28)
    private val panel = Color.rgb(18, 29, 48)
    private val primary = Color.rgb(242, 246, 252)
    private val muted = Color.rgb(157, 174, 195)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Nexula Dating Finder"
        buildUi()
        refreshSavedProfiles()
    }

    private fun buildUi() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(24))
            setBackgroundColor(backgroundColor)
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(page)
        }
        setContentView(scroll)

        page.addView(label("N E X U L A  •  DATING FINDER", 18f, cyan, true))
        page.addView(label("Find • Match • Approach • Track", 22f, primary, true).apply {
            setPadding(0, dp(8), 0, dp(3))
        })
        page.addView(label(
            "Nexula helps you shortlist people, understand shared interests, draft a natural opener and track replies.",
            12f, muted
        ))

        page.addView(section("1  •  CHOOSE PLATFORM"))
        var openAppButton: Button? = null
        page.addView(chipRow(platforms, selectedPlatform) {
            selectedPlatform = it
            openAppButton?.text = "OPEN $it"
        })
        val openApp = actionButton("OPEN $selectedPlatform")
        openAppButton = openApp
        openApp.setOnClickListener { openPlatform(selectedPlatform) }
        page.addView(openApp)
        page.addView(label(
            "Browse in the official app. When you find someone interesting, add only the public details you choose to share below.",
            10f, muted
        ).apply { setPadding(0, dp(6), 0, 0) })
        val discoveryPlan = actionButton("CREATE SMART DISCOVERY SEARCH PLAN")
        discoveryPlan.setOnClickListener {
            val interests = interestsInput.text.toString().trim()
            val intention = intentInput.text.toString().trim()
            sendPrompt(
                "Nexula Dating Finder: For $selectedPlatform, create a practical in-app discovery plan using these interests: $interests. " +
                    "My intention: $intention. Suggest relevant search words, public hashtags or interest themes and respectful profile filters. " +
                    "Do not claim to have searched live profiles or verified who is online. Use only official in-app discovery features."
            )
        }
        page.addView(discoveryPlan)

        page.addView(section("2  •  SAVE A PROFILE YOU LIKE"))
        nameInput = field("Name or profile handle (optional)")
        page.addView(nameInput)
        urlInput = field("Public profile link (optional)")
        page.addView(urlInput)
        profileInput = field("Public bio / interests / captions you noticed")
        page.addView(profileInput)
        interestsInput = field("Your interests to compare, e.g. music, travel, books")
        page.addView(interestsInput)
        intentInput = field("Your intention: friendship, dating, or serious relationship")
        page.addView(intentInput)
        val save = actionButton("SAVE PROFILE & CHECK INTEREST MATCH")
        save.setOnClickListener { saveProfile() }
        page.addView(save)

        page.addView(section("3  •  PERSONALIZED APPROACH"))
        page.addView(chipRow(modes, selectedMode) { selectedMode = it })
        incomingInput = field("Paste their reply here when they respond")
        page.addView(incomingInput)
        val opener = actionButton("CREATE PERSONALIZED FIRST MESSAGE")
        opener.setOnClickListener { sendPrompt(makePrompt(false, selectedProfile())) }
        page.addView(opener)
        val reply = actionButton("UNDERSTAND REPLY & DRAFT NEXT MESSAGE")
        reply.setOnClickListener {
            if (incomingInput.text.toString().trim().isEmpty()) {
                status.text = "पहले सामने वाले का जवाब यहाँ पेस्ट करें।"
            } else {
                sendPrompt(makePrompt(true, selectedProfile()))
            }
        }
        page.addView(reply)

        page.addView(section("4  •  YOUR SAVED SHORTLIST"))
        page.addView(label(
            "Interest match is based only on keyword overlap with the interests you enter. It is not an online-status or reply-probability score.",
            10f, muted
        ))
        savedProfiles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(savedProfiles)

        status = label("Ready • Profiles stay on this phone", 11f, muted)
        status.setPadding(0, dp(14), 0, dp(4))
        page.addView(status)
        page.addView(label(
            "Privacy & platform limits: no profile scraping, private inbox access, online-status tracking, auto-swiping, or automatic DMs. You review and send messages yourself. Availability of official integrations depends on each platform.",
            10f, muted
        ).apply { setPadding(0, dp(8), 0, 0) })
    }

    private fun saveProfile() {
        val name = nameInput.text.toString().trim()
        val url = urlInput.text.toString().trim()
        val bio = profileInput.text.toString().trim()
        if (name.isEmpty() && bio.isEmpty() && url.isEmpty()) {
            status.text = "कम-से-कम नाम, लिंक या सार्वजनिक प्रोफाइल जानकारी भरें।"
            return
        }
        if (url.isNotEmpty()) {
            val parsed = runCatching { Uri.parse(url) }.getOrNull()
            if (parsed == null || parsed.scheme !in listOf("https", "http") || parsed.host.isNullOrBlank()) {
                status.text = "प्रोफाइल लिंक सही https:// या http:// URL होना चाहिए।"
                return
            }
        }
        val profile = JSONObject().apply {
            put("id", UUID.randomUUID().toString())
            put("platform", selectedPlatform)
            put("name", name)
            put("url", url)
            put("bio", bio)
            put("myInterests", interestsInput.text.toString().trim())
            put("intent", intentInput.text.toString().trim())
            put("stage", "Saved")
            put("createdAt", System.currentTimeMillis())
        }
        val profiles = readProfiles()
        profiles.put(profile)
        store.edit().putString("profiles", profiles.toString()).apply()
        nameInput.text.clear()
        urlInput.text.clear()
        profileInput.text.clear()
        status.text = "Profile saved locally. Interest match: ${interestScore(profile)}%"
        refreshSavedProfiles()
    }

    private fun readProfiles(): JSONArray =
        runCatching { JSONArray(store.getString("profiles", "[]")) }.getOrElse { JSONArray() }

    private fun refreshSavedProfiles() {
        if (!::savedProfiles.isInitialized) return
        savedProfiles.removeAllViews()
        val profiles = readProfiles()
        if (profiles.length() == 0) {
            savedProfiles.addView(label("अभी shortlist खाली है। Official app में profile देखें और पसंद आने पर यहाँ save करें।", 12f, muted))
            return
        }
        for (index in profiles.length() - 1 downTo 0) {
            val item = profiles.optJSONObject(index) ?: continue
            val id = item.optString("id")
            val title = item.optString("name").ifBlank { "Unnamed profile" }
            val bio = item.optString("bio")
            val score = interestScore(item)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(11), dp(12), dp(11))
                background = rounded(panel)
            }
            card.addView(label("${item.optString("platform")}  •  $title", 14f, primary, true))
            card.addView(label("Interest overlap: $score%  •  Status: ${item.optString("stage", "Saved")}", 11f, cyan))
            if (bio.isNotBlank()) card.addView(label(bio, 11f, muted).apply { setPadding(0, dp(5), 0, dp(4)) })
            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            actions.addView(smallButton("OPEN") { openSavedProfile(item) })
            actions.addView(smallButton("SENT") { updateStage(id, "Sent manually") })
            actions.addView(smallButton("REPLIED") { updateStage(id, "Replied") })
            actions.addView(smallButton("REMOVE") { removeProfile(id) })
            card.addView(actions)
            val draft = actionButton("DRAFT MESSAGE FOR THIS PROFILE").apply {
                setOnClickListener { sendPrompt(makePrompt(false, item)) }
            }
            card.addView(draft)
            val replyDraft = actionButton("DRAFT REPLY FOR THIS PROFILE").apply {
                setOnClickListener {
                    if (incomingInput.text.toString().trim().isEmpty()) {
                        status.text = "ऊपर उनका जवाब पेस्ट करें, फिर यहाँ से reply draft करें।"
                    } else {
                        sendPrompt(makePrompt(true, item))
                    }
                }
            }
            card.addView(replyDraft)
            savedProfiles.addView(card, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(9) })
        }
    }

    private fun interestScore(profile: JSONObject): Int {
        val own = profile.optString("myInterests").lowercase()
            .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 }.toSet()
        val theirs = profile.optString("bio").lowercase()
            .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 }.toSet()
        if (own.isEmpty() || theirs.isEmpty()) return 0
        return ((own.intersect(theirs).size.toDouble() / own.size) * 100).toInt().coerceIn(0, 100)
    }

    private fun selectedProfile(): JSONObject? {
        val profiles = readProfiles()
        return if (profiles.length() > 0) profiles.optJSONObject(profiles.length() - 1) else null
    }

    private fun openSavedProfile(profile: JSONObject) {
        val url = profile.optString("url")
        if (url.isNotBlank()) {
            openUrl(url)
        } else {
            openPlatform(profile.optString("platform", selectedPlatform))
        }
    }

    private fun openPlatform(platform: String) {
        val url = when (platform) {
            "Bumble" -> "https://bumble.com/"
            "Tinder" -> "https://tinder.com/"
            else -> "https://www.instagram.com/"
        }
        openUrl(url)
    }

    private fun openUrl(value: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(value)))
        }.onFailure {
            Toast.makeText(this, "इस लिंक को खोलने के लिए compatible app/browser नहीं मिला।", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateStage(id: String, stage: String) {
        val profiles = readProfiles()
        for (i in 0 until profiles.length()) {
            val item = profiles.optJSONObject(i) ?: continue
            if (item.optString("id") == id) item.put("stage", stage)
        }
        store.edit().putString("profiles", profiles.toString()).apply()
        status.text = "Status updated: $stage"
        refreshSavedProfiles()
    }

    private fun removeProfile(id: String) {
        val old = readProfiles()
        val updated = JSONArray()
        for (i in 0 until old.length()) {
            val item = old.optJSONObject(i) ?: continue
            if (item.optString("id") != id) updated.put(item)
        }
        store.edit().putString("profiles", updated.toString()).apply()
        status.text = "Profile removed from your local shortlist."
        refreshSavedProfiles()
    }

    private fun makePrompt(reply: Boolean, profile: JSONObject?): String {
        val incoming = incomingInput.text.toString().trim()
        val task = if (reply) "उसके दिए हुए मैसेज का जवाब" else "एक पहला बातचीत शुरू करने वाला मैसेज"
        return buildString {
            append("Nexula Dating Finder: ")
            append("Platform: ").append(profile?.optString("platform") ?: selectedPlatform).append(". ")
            append("Style: ").append(selectedMode).append(". ")
            append("काम: ").append(task).append(" तैयार करो। ")
            if (profile != null) {
                append("मेरे द्वारा चुनी गई सार्वजनिक प्रोफाइल जानकारी: ")
                append(profile.optString("name")).append(" ")
                append(profile.optString("bio")).append(". ")
                append("मेरे साझा किए गए रुचि मिलान: ").append(profile.optString("myInterests")).append(". ")
                append("मेरी मंशा: ").append(profile.optString("intent")).append(". ")
            }
            if (incoming.isNotEmpty()) append("सामने वाले का नवीनतम मैसेज: ").append(incoming).append(". ")
            append("जवाब 1-2 छोटी, स्वाभाविक Hinglish लाइनों में हो; प्रोफाइल से जुड़ा एक वास्तविक सवाल पूछो। ")
            append("झूठा दावा, दबाव, mass-message या बनावटी pickup line न हो। सामने वाले की सहमति और सीमाओं का सम्मान करो। ")
            append("केवल ड्राफ्ट दो, मैसेज खुद न भेजो।")
        }
    }

    private fun sendPrompt(prompt: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_DATING_PROMPT, prompt)
        }
        startActivity(intent)
        finish()
    }

    private fun chipRow(items: List<String>, selected: String, onSelect: (String) -> Unit): View {
        val scroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        items.forEach { item ->
            val chip = TextView(this).apply {
                text = item
                textSize = 11f
                setTextColor(if (item == selected) backgroundColor else primary)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = rounded(if (item == selected) cyan else panel)
                setOnClickListener {
                    onSelect(item)
                    for (i in 0 until row.childCount) {
                        val child = row.getChildAt(i) as TextView
                        val active = child.text.toString() == item
                        child.setTextColor(if (active) backgroundColor else primary)
                        child.background = rounded(if (active) cyan else panel)
                    }
                }
            }
            row.addView(chip, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(7) })
        }
        scroll.addView(row)
        return scroll
    }

    private fun section(text: String) = label(text, 10f, cyan, true).apply {
        setPadding(0, dp(18), 0, dp(7))
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun field(hintText: String) = EditText(this).apply {
        hint = hintText
        textSize = 13f
        setTextColor(primary)
        setHintTextColor(muted)
        minLines = 2
        maxLines = 4
        gravity = Gravity.TOP
        setPadding(dp(12), dp(11), dp(12), dp(11))
        background = rounded(panel)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(6) }
    }

    private fun actionButton(text: String) = Button(this).apply {
        this.text = text
        textSize = 11f
        isAllCaps = false
        setTextColor(backgroundColor)
        typeface = Typeface.DEFAULT_BOLD
        background = rounded(cyan)
        setPadding(dp(8), dp(5), dp(8), dp(5))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
        ).apply { topMargin = dp(9) }
    }

    private fun smallButton(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text
        textSize = 9f
        isAllCaps = false
        setTextColor(primary)
        background = rounded(Color.rgb(34, 49, 70))
        setPadding(dp(5), dp(2), dp(5), dp(2))
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(
            0, dp(40), 1f
        ).apply { marginEnd = dp(4) }
    }

    private fun rounded(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(13).toFloat()
        setStroke(dp(1), Color.argb(55, 76, 210, 245))
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_DATING_PROMPT = "ai.nexola.extra.DATING_PROMPT"
    }
}
