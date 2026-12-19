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
import java.net.HttpURLConnection
import java.net.URL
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
        title = "Jarvis Instagram Assistant"
        buildUi()
        refreshSavedProfiles()
        renderConversation()
    }

    private var selectedProfileId: String? = null
    private var latestDraft: String = ""
    private var busy = false
    private lateinit var conversationArea: LinearLayout
    private lateinit var replyInput: EditText
    private lateinit var draftView: TextView
    private lateinit var copyButton: Button
    private lateinit var profileList: LinearLayout
    private lateinit var activityStatus: TextView
    private lateinit var profileForm: LinearLayout
    private lateinit var addProfileButton: Button
    private val appPrefs by lazy { getSharedPreferences("nexolaai", MODE_PRIVATE) }
    private val api = "https://nexolaai.skrsachin83.workers.dev"
    private val origin = "https://nexolaai.web1337.net"

    private fun buildUi() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(24))
            setBackgroundColor(backgroundColor)
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(page) }
        setContentView(scroll)
        page.addView(label("J A R V I S   /   I N S T A G R A M", 13f, cyan, true))
        page.addView(label("Instagram Relationship Assistant", 24f, primary, true).apply { setPadding(0, dp(5), 0, dp(3)) })
        page.addView(label("प्रोफाइल समझें, बातचीत का संदर्भ रखें और Jarvis से सही जवाब तैयार करें।", 12f, muted))
        page.addView(section("PLATFORM"))
        var openButton: Button? = null
        page.addView(chipRow(platforms, selectedPlatform) {
            selectedPlatform = it
            openButton?.text = "OPEN $it"
            refreshSavedProfiles()
            renderConversation()
        })
        val open = actionButton("OPEN $selectedPlatform")
        openButton = open
        open.setOnClickListener { openPlatform(selectedPlatform) }
        page.addView(open)

        page.addView(section("CHAT STYLE"))
        page.addView(chipRow(modes, selectedMode) { selectedMode = it })

        page.addView(section("ADD A PROFILE"))
        addProfileButton = actionButton("ADD NEW PROFILE").apply {
            setOnClickListener {
                val opening = profileForm.visibility != View.VISIBLE
                profileForm.visibility = if (opening) View.VISIBLE else View.GONE
                text = if (opening) "CLOSE PROFILE FORM" else "ADD NEW PROFILE"
            }
        }
        page.addView(addProfileButton)
        profileForm = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), dp(10), dp(11), dp(11))
            background = rounded(panel)
            visibility = View.GONE
        }
        nameInput = field("Name / username")
        urlInput = field("Public profile link (optional)")
        profileInput = field("Public bio, interests or details you noticed")
        interestsInput = field("Your interests: music, travel, books...")
        intentInput = field("Your intention: friendship, dating, serious relationship")
        profileForm.addView(nameInput); profileForm.addView(urlInput); profileForm.addView(profileInput)
        profileForm.addView(interestsInput); profileForm.addView(intentInput)
        profileForm.addView(actionButton("SAVE PROFILE").apply { setOnClickListener { saveProfile() } })
        page.addView(profileForm)

        page.addView(section("YOUR SHORTLIST"))
        page.addView(label("किसी प्रोफाइल को चुनें। उसकी बातचीत नीचे खुलेगी।", 10f, muted))
        profileList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(profileList)

        page.addView(section("SELECTED CONVERSATION"))
        activityStatus = label("Activity: Unknown", 11f, muted)
        page.addView(activityStatus)
        val statusRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        statusRow.addView(smallButton("ACTIVE NOW") { setActivityStatus("Active now") })
        statusRow.addView(smallButton("RECENT") { setActivityStatus("Recently active") })
        statusRow.addView(smallButton("UNKNOWN") { setActivityStatus("Unknown") })
        page.addView(statusRow)
        page.addView(label(
            "Activity status तभी चुनें जब official app में खुद दिखाई दे। Nexula इसे detect नहीं करती। Bumble में ऐसा status उपलब्ध नहीं होता।",
            10f, muted
        ).apply { setPadding(0, dp(5), 0, 0) })

        conversationArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), dp(10), dp(11), dp(10))
            background = rounded(panel)
        }
        page.addView(conversationArea)
        replyInput = field("उनका नया मैसेज यहाँ paste करें...")
        page.addView(replyInput)
        page.addView(actionButton("UNDERSTAND & DRAFT NEXT REPLY").apply {
            setOnClickListener { draftReplyFromIncoming() }
        })
        page.addView(actionButton("CREATE FIRST MESSAGE").apply { setOnClickListener { requestDraft(false, "") } })
        page.addView(actionButton("ANALYZE PUBLIC PROFILE").apply { setOnClickListener { requestDraft(false, "", true) } })

        page.addView(section("NEXULA DRAFT"))
        draftView = label("आपका message draft यहाँ दिखाई देगा।", 14f, primary)
        draftView.setPadding(dp(12), dp(12), dp(12), dp(12))
        draftView.background = rounded(panel)
        page.addView(draftView)
        copyButton = actionButton("COPY DRAFT").apply { setOnClickListener { copyLatestDraft() } }
        copyButton.isEnabled = false
        page.addView(copyButton)
        page.addView(actionButton("OPEN SELECTED PROFILE").apply {
            setOnClickListener {
                val profile = selectedProfile()
                if (profile == null) showStatus("पहले shortlist से प्रोफाइल चुनें।") else openSavedProfile(profile)
            }
        })
        page.addView(actionButton("REMOVE SELECTED PROFILE").apply {
            setOnClickListener {
                val profile = selectedProfile()
                if (profile != null) removeProfile(profile.optString("id"))
                else showStatus("पहले प्रोफाइल चुनें।")
            }
        })
        page.addView(actionButton("MARK MESSAGE AS SENT").apply {
            setOnClickListener {
                val profile = selectedProfile()
                if (profile != null) updateStage(profile.optString("id"), "Sent manually")
                else showStatus("पहले प्रोफाइल चुनें।")
            }
        })
        status = label("Ready • आपकी shortlist इसी फोन में सुरक्षित रहती है।", 11f, muted)
        status.setPadding(0, dp(12), 0, dp(4))
        page.addView(status)
        page.addView(label(
            "Nexula profile scrape नहीं करती, inbox नहीं पढ़ती, online status track नहीं करती और DM खुद नहीं भेजती। आप official app में message review करके भेजेंगे।",
            10f, muted
        ).apply { setPadding(0, dp(8), 0, 0) })
    }

    private fun saveProfile() {
        val name = nameInput.text.toString().trim()
        val url = urlInput.text.toString().trim()
        val bio = profileInput.text.toString().trim()
        if (name.isEmpty() && bio.isEmpty() && url.isEmpty()) {
            showStatus("कम-से-कम नाम, लिंक या public profile details भरें।"); return
        }
        if (url.isNotEmpty()) {
            val parsed = runCatching { Uri.parse(url) }.getOrNull()
            if (parsed == null || parsed.scheme !in listOf("https", "http") || parsed.host.isNullOrBlank()) {
                showStatus("Profile link सही https:// या http:// URL होना चाहिए।"); return
            }
        }
        val id = UUID.randomUUID().toString()
        val profile = JSONObject().apply {
            put("id", id); put("platform", selectedPlatform); put("name", name); put("url", url)
            put("bio", bio); put("myInterests", interestsInput.text.toString().trim())
            put("intent", intentInput.text.toString().trim()); put("stage", "Saved")
            put("activityStatus", "Unknown"); put("conversationId", UUID.randomUUID().toString())
            put("history", JSONArray()); put("latestDraft", ""); put("createdAt", System.currentTimeMillis())
        }
        val profiles = readProfiles(); profiles.put(profile)
        store.edit().putString("profiles", profiles.toString()).apply()
        selectedProfileId = id
        nameInput.text.clear(); urlInput.text.clear(); profileInput.text.clear()
        profileForm.visibility = View.GONE
        addProfileButton.text = "ADD NEW PROFILE"
        showStatus("Profile saved • Interest overlap ${interestScore(profile)}%")
        refreshSavedProfiles(); renderConversation()
    }

    private fun readProfiles(): JSONArray =
        runCatching { JSONArray(store.getString("profiles", "[]")) }.getOrElse { JSONArray() }

    private fun refreshSavedProfiles() {
        if (!::profileList.isInitialized) return
        profileList.removeAllViews()
        val profiles = readProfiles()
        var visible = 0
        for (index in profiles.length() - 1 downTo 0) {
            val item = profiles.optJSONObject(index) ?: continue
            if (item.optString("platform") != selectedPlatform) continue
            visible++
            val id = item.optString("id")
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(11), dp(9), dp(11), dp(9))
                background = rounded(if (id == selectedProfileId) Color.rgb(27, 53, 73) else panel)
            }
            card.addView(label(item.optString("name").ifBlank { "Unnamed profile" }, 14f, primary, true))
            card.addView(label(
                "${item.optString("stage", "Saved")}  •  Interest overlap ${interestScore(item)}%",
                10f, cyan
            ))
            card.setOnClickListener {
                selectedProfileId = id
                latestDraft = ""; draftView.text = "आपका message draft यहाँ दिखाई देगा।"
                copyButton.isEnabled = false
                refreshSavedProfiles(); renderConversation()
            }
            profileList.addView(card, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) })
        }
        if (visible == 0) {
            profileList.addView(label("इस platform की shortlist खाली है। ऊपर से पहली profile save करें।", 11f, muted))
            selectedProfileId = null
        } else if (selectedProfile() == null) {
            for (index in profiles.length() - 1 downTo 0) {
                val item = profiles.optJSONObject(index) ?: continue
                if (item.optString("platform") == selectedPlatform) {
                    selectedProfileId = item.optString("id"); break
                }
            }
        }
    }

    private fun selectedProfile(): JSONObject? {
        val profiles = readProfiles()
        for (i in profiles.length() - 1 downTo 0) {
            val item = profiles.optJSONObject(i) ?: continue
            if (item.optString("id") == selectedProfileId && item.optString("platform") == selectedPlatform) return item
        }
        return null
    }

    private fun interestScore(profile: JSONObject): Int {
        val own = profile.optString("myInterests").lowercase()
            .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 }.toSet()
        val theirs = profile.optString("bio").lowercase()
            .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 }.toSet()
        if (own.isEmpty() || theirs.isEmpty()) return 0
        return ((own.intersect(theirs).size.toDouble() / own.size) * 100).toInt().coerceIn(0, 100)
    }

    private fun renderConversation() {
        if (!::conversationArea.isInitialized) return
        conversationArea.removeAllViews()
        val profile = selectedProfile()
        if (profile == null) {
            conversationArea.addView(label("बातचीत शुरू करने के लिए shortlist से profile चुनें।", 12f, muted))
            if (::activityStatus.isInitialized) activityStatus.text = "Activity: Unknown"
            latestDraft = ""
            if (::draftView.isInitialized) draftView.text = "आपका message draft यहाँ दिखाई देगा।"
            if (::copyButton.isInitialized) copyButton.isEnabled = false
            return
        }
        latestDraft = profile.optString("latestDraft")
        if (::draftView.isInitialized) draftView.text = latestDraft.ifBlank { "आपका message draft यहाँ दिखाई देगा।" }
        if (::copyButton.isInitialized) copyButton.isEnabled = latestDraft.isNotBlank()
        conversationArea.addView(label(
            "${profile.optString("platform")}  •  ${profile.optString("name").ifBlank { "Selected profile" }}",
            15f, primary, true
        ))
        if (profile.optString("bio").isNotBlank()) conversationArea.addView(label(profile.optString("bio"), 11f, muted))
        conversationArea.addView(label("Conversation history • इसी profile के साथ सुरक्षित", 10f, muted))
        if (::activityStatus.isInitialized) activityStatus.text = "Activity: ${profile.optString("activityStatus", "Unknown")}"
        val history = profile.optJSONArray("history") ?: JSONArray()
        if (history.length() == 0) {
            conversationArea.addView(label("अभी बातचीत शुरू नहीं हुई। पहला message draft करें।", 11f, muted))
        } else {
            for (i in 0 until history.length()) {
                val message = history.optJSONObject(i) ?: continue
                val fromUser = message.optString("role") == "user"
                val bubble = label(message.optString("text"), 12f, if (fromUser) muted else primary)
                bubble.setPadding(dp(9), dp(8), dp(9), dp(8))
                bubble.background = rounded(if (fromUser) Color.rgb(29, 39, 55) else Color.rgb(20, 63, 78))
                val wrapper = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = if (fromUser) Gravity.END else Gravity.START
                }
                wrapper.addView(label(if (fromUser) "YOU" else "JARVIS", 9f, cyan, true))
                wrapper.addView(bubble)
                conversationArea.addView(wrapper, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(7) })
            }
        }
    }

    private fun setActivityStatus(value: String) {
        val profile = selectedProfile() ?: run { showStatus("पहले shortlist से profile चुनें।"); return }
        if (profile.optString("platform") == "Bumble" && value != "Unknown") {
            showStatus("Bumble online/last-active status नहीं दिखाता; इसे Unknown ही रखें।"); return
        }
        profile.put("activityStatus", value); persistProfile(profile); renderConversation()
        showStatus("Activity note saved: $value (आपके द्वारा देखा गया)")
    }

    private fun draftReplyFromIncoming() {
        val incoming = replyInput.text.toString().trim()
        if (incoming.isEmpty()) { showStatus("पहले सामने वाले का नया message paste करें।"); return }
        val profile = selectedProfile() ?: run { showStatus("पहले shortlist से profile चुनें।"); return }
        requestDraft(true, incoming)
    }

    private fun requestDraft(isReply: Boolean, incoming: String, isAnalysis: Boolean = false) {
        if (busy) return
        val profile = selectedProfile() ?: run { showStatus("पहले shortlist से profile चुनें।"); return }
        if (isReply && incoming.isBlank()) { showStatus("जवाब का text खाली है।"); return }
        val prompt = makePrompt(isReply, profile, incoming, isAnalysis)
        busy = true; showStatus("Jarvis सोच रहा है…")
        draftView.text = "Jarvis आपके लिए प्रोफाइल विश्लेषण या natural reply तैयार कर रहा है…"
        copyButton.isEnabled = false
        Thread {
            val result = runCatching { askDatingWorker(prompt, profile) }
            runOnUiThread {
                busy = false
                val answer = result.getOrElse { "Connection Error: ${it.message ?: "Unknown error"}" }
                if (answer.startsWith("Connection Error:") || answer.startsWith("API Error:")) {
                    draftView.text = answer
                    showStatus("Draft नहीं बन पाया। Connection जाँचकर फिर कोशिश करें।")
                    return@runOnUiThread
                }
                latestDraft = answer.trim()
                profile.put("latestDraft", latestDraft)
                if (isReply) appendHistory(profile, "user", incoming)
                appendHistory(profile, "assistant", latestDraft)
                persistProfile(profile)
                if (isReply && selectedProfileId == profile.optString("id")) replyInput.text.clear()
                renderConversation()
                showStatus(if (isAnalysis) "प्रोफाइल विश्लेषण तैयार है। तथ्य और सुझाव review करें।" else "Draft तैयार है। Review करें, फिर Copy करके official app में भेजें।")
            }
        }.start()
    }

    private fun askDatingWorker(message: String, profile: JSONObject): String {
        val userId = appPrefs.getString("userId", null)
            ?: ("user_" + UUID.randomUUID().toString().replace("-", "").take(16)).also {
                appPrefs.edit().putString("userId", it).apply()
            }
        val conversationId = profile.optString("conversationId").ifBlank {
            UUID.randomUUID().toString().also { profile.put("conversationId", it) }
        }
        val systemPrompt = """
            You are Jarvis, the user's respectful Instagram relationship assistant.
            Reply in natural Hindi/Hinglish or English matching the user's language.
            Be a thoughtful gentleman: concise, confident, warm and context-aware.
            For profile analysis, use only public details manually supplied by the user.
            Do not infer private facts, sensitive traits, mental health, or certain personality.
            Never pressure, manipulate, impersonate, mass-message, invent facts,
            or claim to have sent anything. The user reviews and sends every message manually.
            Keep context only for this selected profile's conversation.
        """.trimIndent()
        val messages = JSONArray().put(JSONObject().put("role", "user").put("content", message))
        val payload = JSONObject()
            .put("userId", userId).put("conversationId", conversationId)
            .put("avatar", "jarvis").put("systemPrompt", systemPrompt)
            .put("message", message).put("messages", messages)
        val conn = URL("$api/chat").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"; conn.connectTimeout = 20000; conn.readTimeout = 60000
            conn.doOutput = true
            conn.setRequestProperty("Origin", origin)
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() } ?: "Empty server response"
            val json = runCatching { JSONObject(body) }.getOrNull()
                ?: return "API Error: Server ने valid JSON response नहीं दिया।"
            if (code !in 200..299) return "API Error: ${json.optString("error").ifBlank { "HTTP $code" }}"
            return json.optString("reply").ifBlank {
                json.optString("response").ifBlank { "API Error: Empty AI reply" }
            }
        } finally { conn.disconnect() }
    }

    private fun makePrompt(reply: Boolean, profile: JSONObject, incoming: String, analysis: Boolean = false): String {
        val task = when {
            analysis -> "दिए गए सार्वजनिक प्रोफाइल विवरण का संक्षिप्त और तथ्य-आधारित विश्लेषण"
            reply -> "सामने वाले के नवीनतम message का जवाब"
            else -> "पहला conversation starter"
        }
        return buildString {
            append("Instagram relationship assistant. ")
            append("Style: $selectedMode. Task: $task. ")
            append("Chosen public profile details: ${profile.optString("name")}. ${profile.optString("bio")}. ")
            append("My interests: ${profile.optString("myInterests")}. Intention: ${profile.optString("intent")}. ")
            if (analysis) {
                append("Analyze only the supplied public details. Give: (1) visible interests/topics, ")
                append("(2) genuine common-ground opportunities, (3) 2 respectful conversation openers, ")
                append("(4) what remains unknown. Do not diagnose personality or infer sensitive/private traits. ")
                append("Keep it concise in simple Hindi/Hinglish. Clearly label observations as tentative. ")
                return@buildString
            }
            val history = profile.optJSONArray("history") ?: JSONArray()
            if (history.length() > 0) {
                append("Recent conversation context: ")
                for (i in maxOf(0, history.length() - 10) until history.length()) {
                    val entry = history.optJSONObject(i) ?: continue
                    append(if (entry.optString("role") == "user") "Me: " else "You: ")
                    append(entry.optString("text")).append(" | ")
                }
            }
            if (incoming.isNotBlank()) append("Their latest message: $incoming. ")
            append("Write 1-2 short natural Hinglish lines, connected to the profile or their message. ")
            append("Ask at most one genuine follow-up question. No fake claims, pressure, or pickup clichés. ")
            append("Return only the message draft, never claim it was sent.")
        }
    }

    private fun appendHistory(profile: JSONObject, role: String, text: String) {
        val history = profile.optJSONArray("history") ?: JSONArray()
        history.put(JSONObject().put("role", role).put("text", text).put("time", System.currentTimeMillis()))
        while (history.length() > 60) history.remove(0)
        profile.put("history", history)
    }

    private fun persistProfile(profile: JSONObject) {
        val profiles = readProfiles()
        val id = profile.optString("id")
        for (i in 0 until profiles.length()) {
            val current = profiles.optJSONObject(i) ?: continue
            if (current.optString("id") == id) {
                profiles.put(i, profile)
                store.edit().putString("profiles", profiles.toString()).apply()
                return
            }
        }
    }

    private fun copyLatestDraft() {
        if (latestDraft.isBlank()) return
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Nexula message draft", latestDraft))
        showStatus("Draft clipboard में copy हो गया।")
    }

    private fun showStatus(message: String) { if (::status.isInitialized) status.text = message }

    private fun openSavedProfile(profile: JSONObject) {
        val url = profile.optString("url")
        openUrl(if (url.isNotBlank()) url else platformUrl(profile.optString("platform", selectedPlatform)))
    }

    private fun openPlatform(platform: String) = openUrl(platformUrl(platform))

    private fun platformUrl(platform: String): String = when (platform) {
        "Bumble" -> "https://bumble.com/"
        "Tinder" -> "https://tinder.com/"
        else -> "https://www.instagram.com/"
    }

    private fun openUrl(value: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(value))) }
            .onFailure { Toast.makeText(this, "Compatible app/browser नहीं मिला।", Toast.LENGTH_SHORT).show() }
    }

    private fun updateStage(id: String, stage: String) {
        val profiles = readProfiles()
        for (i in 0 until profiles.length()) {
            val item = profiles.optJSONObject(i) ?: continue
            if (item.optString("id") == id) item.put("stage", stage)
        }
        store.edit().putString("profiles", profiles.toString()).apply()
        showStatus("Status updated: $stage"); refreshSavedProfiles()
    }

    private fun removeProfile(id: String) {
        val old = readProfiles(); val updated = JSONArray()
        for (i in 0 until old.length()) {
            val item = old.optJSONObject(i) ?: continue
            if (item.optString("id") != id) updated.put(item)
        }
        store.edit().putString("profiles", updated.toString()).apply()
        if (selectedProfileId == id) selectedProfileId = null
        latestDraft = ""; draftView.text = "आपका message draft यहाँ दिखाई देगा।"
        copyButton.isEnabled = false
        refreshSavedProfiles(); renderConversation()
        showStatus("Profile और उसकी local conversation हटा दी गई।")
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
