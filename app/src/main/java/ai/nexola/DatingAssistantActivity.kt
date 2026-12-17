package ai.nexola

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Manual, privacy-first workspace for drafting dating/social conversation messages.
 * It never reads another app's inbox or sends messages on the user's behalf.
 */
class DatingAssistantActivity : Activity() {

    private val platforms = listOf("Instagram", "Snapchat", "Tinder", "Bumble", "Hinge", "Threads")
    private val modes = listOf("Gentleman", "Friendly", "Funny", "Romantic", "Light Flirty", "Caring", "Serious")
    private var selectedPlatform = "Instagram"
    private var selectedMode = "Gentleman"
    private lateinit var profileInput: EditText
    private lateinit var incomingInput: EditText
    private lateinit var contextInput: EditText
    private lateinit var status: TextView

    private val cyan = Color.rgb(76, 210, 245)
    private val backgroundColor = Color.rgb(7, 14, 28)
    private val panel = Color.rgb(18, 29, 48)
    private val primary = Color.rgb(242, 246, 252)
    private val muted = Color.rgb(157, 174, 195)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "JARVIS Dating Assistant"
        buildUi()
    }

    private fun buildUi() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(20))
            setBackgroundColor(backgroundColor)
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(page)
        }
        setContentView(scroll)

        page.addView(label("J A R V I S  •  SOCIAL INTELLIGENCE", 19f, cyan, true))
        page.addView(label("Dating Assistant", 23f, primary, true).apply { setPadding(0, dp(8), 0, dp(2)) })
        page.addView(label("Short, natural Hinglish suggestions. You review and send messages yourself.", 12f, muted))
        page.addView(section("PLATFORM"))
        val platformRow = chipRow(platforms, selectedPlatform) { selectedPlatform = it }
        page.addView(platformRow)
        page.addView(section("CHAT STYLE"))
        page.addView(chipRow(modes, selectedMode) { selectedMode = it })
        page.addView(section("PUBLIC PROFILE DETAILS"))
        page.addView(label("Paste only public bio, captions, interests, or details you choose to share.", 11f, muted))
        profileInput = field("Example: likes travel, books, indie music; bio says coffee + mountains")
        page.addView(profileInput)
        page.addView(section("YOUR CONVERSATION CONTEXT"))
        contextInput = field("What do you genuinely want to say or ask?")
        page.addView(contextInput)
        page.addView(section("THEIR LATEST MESSAGE (OPTIONAL)"))
        incomingInput = field("Paste the reply here to draft a short response")
        page.addView(incomingInput)

        val opener = actionButton("CREATE PERSONALIZED OPENER")
        opener.setOnClickListener { sendPrompt(makePrompt(false)) }
        page.addView(opener)

        val reply = actionButton("DRAFT SHORT REPLY")
        reply.setOnClickListener {
            if (incomingInput.text.toString().trim().isEmpty()) {
                status.text = "पहले सामने वाले का मैसेज पेस्ट करें।"
            } else sendPrompt(makePrompt(true))
        }
        page.addView(reply)

        status = label("Ready • No account login or automatic messaging", 11f, muted)
        status.setPadding(0, dp(14), 0, dp(4))
        page.addView(status)
        page.addView(label("Privacy: JARVIS does not monitor online status, access private inboxes, scrape profiles, or send DMs. Use only content you intentionally provide.", 10f, muted))
    }

    private fun makePrompt(reply: Boolean): String {
        val profile = profileInput.text.toString().trim()
        val context = contextInput.text.toString().trim()
        val incoming = incomingInput.text.toString().trim()
        val task = if (reply) "उसके दिए हुए मैसेज का जवाब" else "एक पहला बातचीत शुरू करने वाला मैसेज"
        return buildString {
            append("JARVIS Dating Assistant: ")
            append("Platform: ").append(selectedPlatform).append(". ")
            append("Style: ").append(selectedMode).append(". ")
            append("काम: ").append(task).append(" तैयार करो। ")
            if (profile.isNotEmpty()) append("मेरे द्वारा साझा की गई सार्वजनिक प्रोफाइल जानकारी: ").append(profile).append(". ")
            if (context.isNotEmpty()) append("मेरा वास्तविक संदर्भ/इरादा: ").append(context).append(". ")
            if (incoming.isNotEmpty()) append("सामने वाले का नवीनतम मैसेज: ").append(incoming).append(". ")
            append("जवाब 1-2 छोटी, स्वाभाविक Hinglish लाइनों में हो; बनावटी pickup line या झूठा दावा न हो। ")
            append("सामने वाले की पसंद, निजता और सीमाओं का सम्मान करो। रुचि न दिखे या मना करे तो आगे बढ़ने का दबाव न डालो। ")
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

    private fun chipRow(items: List<String>, selected: String, onSelect: (String) -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val scroll = HorizontalChipContainer(this)
        items.forEach { item ->
            val chip = TextView(this).apply {
                text = item
                textSize = 11f
                setTextColor(if (item == selected) backgroundColor else primary)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = rounded(if (item == selected) cyan else panel)
                setOnClickListener {
                    onSelect(item)
                    (parent as? android.view.ViewGroup)?.let { group ->
                        for (index in 0 until group.childCount) {
                            val child = group.getChildAt(index) as? TextView ?: continue
                            val active = child.text.toString() == item
                            child.setTextColor(if (active) backgroundColor else primary)
                            child.background = rounded(if (active) cyan else panel)
                        }
                    }
                }
            }
            scroll.addChip(chip)
        }
        row.addView(scroll)
        return row
    }

    private class HorizontalChipContainer(context: android.content.Context) : android.widget.HorizontalScrollView(context) {
        init {
            isHorizontalScrollBarEnabled = false
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dpStatic(context, 2), 0, dpStatic(context, 2))
            })
        }
        fun addChip(chip: View) {
            (getChildAt(0) as LinearLayout).addView(chip, LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dpStatic(context, 7) })
        }
        companion object {
            private fun dpStatic(context: android.content.Context, value: Int) =
                (value * context.resources.displayMetrics.density).toInt()
        }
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
    }

    private fun actionButton(text: String) = Button(this).apply {
        this.text = text
        textSize = 11f
        isAllCaps = false
        setTextColor(backgroundColor)
        typeface = Typeface.DEFAULT_BOLD
        this.background = rounded(cyan)
        setPadding(dp(8), dp(5), dp(8), dp(5))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(50)
        ).apply { topMargin = dp(10) }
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
