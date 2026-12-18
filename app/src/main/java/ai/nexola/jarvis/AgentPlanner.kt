package ai.nexola.jarvis

/**
 * Converts an explicit user request into a proposed route.
 * Planning never executes a device action.
 */
enum class AgentRoute { CHAT, TOOL, BLOCKED, CLARIFY }

data class AgentPlan(
    val route: AgentRoute,
    val toolId: ToolId? = null,
    val requiresConfirmation: Boolean = false,
    val reason: String
)

class AgentPlanner(
    private val registry: ToolRegistry = ToolRegistry()
) {
    private data class Rule(val tool: ToolId, val patterns: List<Regex>)

    // Specific rules precede broad rules to avoid classifying writes as reads.
    private val rules = listOf(
        Rule(ToolId.DEVICE_SETTINGS, listOf(Regex("""\b(device settings|bluetooth settings|wifi settings)\b|सेटिंग्स खोलो|वाई.?फाई सेटिंग""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.MEETING_NOTES, listOf(Regex("""\b(meeting notes|meeting minutes)\b|मीटिंग नोट्स|बैठक के नोट्स""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.FILE_ANALYSIS, listOf(Regex("""\b(analy[sz]e|summari[sz]e|read)\b.*\b(file|document|pdf)\b|फाइल.*(पढ़|विश्लेषण)|दस्तावेज़.*(पढ़|समझाओ)""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.VISION_ANALYZE, listOf(Regex("""\b(analy[sz]e|describe|what is in)\b.*\b(image|photo|picture)\b|तस्वीर.*(समझाओ|बताओ)|फोटो.*(समझाओ|बताओ)""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.CALENDAR_WRITE, listOf(Regex("""\b(add|create|schedule)\b.*\b(event|meeting|appointment)\b|कैलेंडर में.*(जोड़|डाल)|मीटिंग शेड्यूल""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.MEMORY_DELETE, listOf(Regex("""\b(forget|delete memory|remove memory)\b|भूल जाओ|मेमोरी हटाओ""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.SET_TIMER, listOf(Regex("""\b(timer|countdown)\b|टाइमर|गिनती शुरू""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.SET_ALARM, listOf(Regex("""\b(alarm|wake me)\b|अलार्म|जगा देना""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.FLASHLIGHT, listOf(Regex("""\b(flashlight|torch)\b|टॉर्च|फ्लैशलाइट""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.VOLUME, listOf(Regex("""\b(volume)\b|आवाज़ तेज|आवाज तेज|वॉल्यूम""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.YOUTUBE_SEARCH, listOf(Regex("""\byoutube\b.*\b(search|find|play)\b|यूट्यूब.*(खोज|चलाओ|ढूँढ)""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.WEB_SEARCH, listOf(Regex("""\b(search the web|web search|look up online)\b|वेब पर खोज|इंटरनेट पर खोज""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.CALENDAR_READ, listOf(Regex("""\b(calendar|schedule|appointments)\b|कैलेंडर|आज का शेड्यूल""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.MEMORY_SAVE, listOf(Regex("""\b(remember|save to memory)\b|याद रखना|याद रखो""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.DIAL, listOf(Regex("""\b(call|dial)\b|कॉल लगाओ|फोन लगाओ""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.SMS_COMPOSE, listOf(Regex("""\b(text|sms|message)\b.*\b(send|write|compose)\b|मैसेज लिखो|एसएमएस""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.WEATHER_SEARCH, listOf(Regex("""\b(weather|forecast|temperature)\b|मौसम|तापमान""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.LOCATION_READ, listOf(Regex("""\b(my location|where am i)\b|मेरी लोकेशन|मैं कहाँ हूँ""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.NAVIGATION, listOf(Regex("""\b(navigate|directions|route to)\b|रास्ता बताओ|नेविगेशन""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.BATTERY_READ, listOf(Regex("""\b(battery|battery level)\b|बैटरी कितनी|बैटरी स्टेटस""", RegexOption.IGNORE_CASE))),
        Rule(ToolId.OPEN_APP, listOf(Regex("""\b(open|launch)\s+[\p{L}\p{N} ._-]+|खोलो|ऐप खोल""", RegexOption.IGNORE_CASE)))
    )

    fun plan(request: String, avatar: Avatar): AgentPlan {
        val query = request.trim()
        if (query.isEmpty()) return AgentPlan(AgentRoute.CLARIFY, reason = "खाली अनुरोध")
        val rule = rules.firstOrNull { candidate -> candidate.patterns.any { it.containsMatchIn(query) } }
            ?: return AgentPlan(AgentRoute.CHAT, reason = "कोई स्थानीय टूल स्पष्ट रूप से मेल नहीं खाता")
        val definition = registry.find(rule.tool)
            ?: return AgentPlan(AgentRoute.BLOCKED, rule.tool, reason = "टूल रजिस्ट्री में उपलब्ध नहीं")
        if (rule.tool !in avatar.allowedTools) {
            return AgentPlan(AgentRoute.BLOCKED, rule.tool, reason = "यह टूल सक्रिय character की अनुमति सूची में नहीं है")
        }
        return AgentPlan(
            route = AgentRoute.TOOL,
            toolId = rule.tool,
            requiresConfirmation = definition.requiresConfirmation,
            reason = "अनुरोध उपलब्ध टूल से मेल खाता है; execution से पहले policy जाँची जाएगी"
        )
    }
}
