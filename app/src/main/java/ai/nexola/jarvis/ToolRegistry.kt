package ai.nexola.jarvis

data class ToolDefinition(
    val id: ToolId,
    val description: String,
    val requiresConfirmation: Boolean,
    val changesExternalState: Boolean
)

/** Metadata only: adapters are registered separately and are not invoked by the planner. */
class ToolRegistry {
    private val definitions = listOf(
        ToolDefinition(ToolId.SET_TIMER, "Set a device timer", true, true),
        ToolDefinition(ToolId.SET_ALARM, "Set a device alarm", true, true),
        ToolDefinition(ToolId.OPEN_APP, "Open an installed app", true, true),
        ToolDefinition(ToolId.FLASHLIGHT, "Toggle the flashlight", true, true),
        ToolDefinition(ToolId.VOLUME, "Change device volume", true, true),
        ToolDefinition(ToolId.YOUTUBE_SEARCH, "Search YouTube", false, false),
        ToolDefinition(ToolId.WEB_SEARCH, "Search the web", false, false),
        ToolDefinition(ToolId.CALENDAR_READ, "Read calendar events", false, false),
        ToolDefinition(ToolId.MEMORY_SAVE, "Save an explicitly requested memory", true, true),
        ToolDefinition(ToolId.MEMORY_DELETE, "Delete a selected saved memory", true, true),
        ToolDefinition(ToolId.DIAL, "Prepare a phone call", true, true),
        ToolDefinition(ToolId.SMS_COMPOSE, "Prepare an SMS message", true, true),
        ToolDefinition(ToolId.WEATHER_SEARCH, "Get weather information", false, false),
        ToolDefinition(ToolId.LOCATION_READ, "Read current device location", true, true),
        ToolDefinition(ToolId.NAVIGATION, "Prepare navigation", true, true),
        ToolDefinition(ToolId.CALENDAR_WRITE, "Create or change a calendar event", true, true),
        ToolDefinition(ToolId.BATTERY_READ, "Read battery status", false, false),
        ToolDefinition(ToolId.FILE_ANALYSIS, "Analyze a user-selected file", true, false),
        ToolDefinition(ToolId.VISION_ANALYZE, "Analyze a user-selected image", true, false),
        ToolDefinition(ToolId.MEETING_NOTES, "Create meeting notes from user-provided content", true, true),
        ToolDefinition(ToolId.DEVICE_SETTINGS, "Open device settings", true, true)
    ).associateBy { it.id }

    fun find(id: ToolId): ToolDefinition? = definitions[id]
    fun all(): List<ToolDefinition> = definitions.values.sortedBy { it.id.name }
}
