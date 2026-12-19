package ai.nexola.jarvis

sealed interface AgentAction {
    val toolId: ToolId

    data class PhoneCommand(override val toolId: ToolId, val command: String) : AgentAction
    data class SmartLifeCommand(override val toolId: ToolId, val command: String) : AgentAction
    data class MemoryCommand(override val toolId: ToolId, val command: String) : AgentAction
    data class SearchCommand(override val toolId: ToolId, val query: String) : AgentAction
    data class ScreenCommand(override val toolId: ToolId) : AgentAction
}

data class AgentPreparedAction(val plan: AgentPlan, val action: AgentAction)

sealed interface AgentPreparation {
    data object NotHandled : AgentPreparation
    data class Blocked(val reason: String, val toolId: ToolId?) : AgentPreparation
    data class Ready(val prepared: AgentPreparedAction) : AgentPreparation
}

data class AgentActionResult(val succeeded: Boolean, val message: String)

fun interface AgentActionAdapter {
    fun execute(action: AgentAction, completion: (AgentActionResult) -> Unit)
}

/**
 * Connects planner decisions to explicitly registered local adapters.
 * It never executes a plan without re-checking the active avatar and confirmation gate.
 */
class AgentEngine(
    private val planner: AgentPlanner = AgentPlanner(),
    private val permissions: PermissionManager = PermissionManager(),
    private val adapters: Map<ToolId, AgentActionAdapter>,
    private val history: ActionHistory = ActionHistory()
) {
    fun prepare(request: String, avatar: Avatar): AgentPreparation {
        val plan = planner.plan(request, avatar)
        if (plan.route == AgentRoute.CHAT) return AgentPreparation.NotHandled
        if (plan.route != AgentRoute.TOOL) {
            return AgentPreparation.Blocked(plan.reason, plan.toolId)
        }
        val tool = plan.toolId ?: return AgentPreparation.Blocked("टूल पहचान नहीं पाया", null)
        val action = createTypedAction(tool, request)
            ?: return AgentPreparation.Blocked("इस टूल के लिए typed Android adapter उपलब्ध नहीं है", tool)
        if (adapters[tool] == null) {
            return AgentPreparation.Blocked("इस Android action का adapter registered नहीं है", tool)
        }
        return AgentPreparation.Ready(AgentPreparedAction(plan, action))
    }

    fun authorization(prepared: AgentPreparedAction, avatar: Avatar, confirmed: Boolean): Authorization =
        permissions.authorize(prepared.plan, avatar, confirmed)

    fun execute(
        prepared: AgentPreparedAction,
        avatar: Avatar,
        confirmed: Boolean,
        nowEpochMillis: Long,
        completion: (AgentActionResult) -> Unit
    ): Authorization {
        val authorization = permissions.authorize(prepared.plan, avatar, confirmed)
        if (authorization != Authorization.ALLOW) return authorization
        val tool = prepared.action.toolId
        val adapter = adapters[tool] ?: return Authorization.DENY
        adapter.execute(prepared.action) { result ->
            history.append(
                ActionRecord(
                    toolId = tool,
                    outcome = if (result.succeeded) ActionOutcome.SUCCEEDED else ActionOutcome.FAILED,
                    atEpochMillis = nowEpochMillis
                )
            )
            completion(result)
        }
        return Authorization.ALLOW
    }

    fun recordCancelled(prepared: AgentPreparedAction, nowEpochMillis: Long) {
        history.append(ActionRecord(prepared.action.toolId, ActionOutcome.CANCELLED, nowEpochMillis))
    }

    fun recentHistory(limit: Int = 100): List<ActionRecord> = history.recent(limit)

    private fun createTypedAction(tool: ToolId, request: String): AgentAction? = when (tool) {
        ToolId.SET_TIMER, ToolId.SET_ALARM, ToolId.OPEN_APP, ToolId.FLASHLIGHT,
        ToolId.VOLUME, ToolId.DIAL, ToolId.SMS_COMPOSE, ToolId.BATTERY_READ ->
            AgentAction.PhoneCommand(tool, request.trim())
        ToolId.WEATHER_SEARCH, ToolId.LOCATION_READ, ToolId.NAVIGATION,
        ToolId.CALENDAR_READ, ToolId.CALENDAR_WRITE ->
            AgentAction.SmartLifeCommand(tool, request.trim())
        ToolId.MEMORY_SAVE, ToolId.MEMORY_DELETE ->
            AgentAction.MemoryCommand(tool, request.trim())
        ToolId.YOUTUBE_SEARCH, ToolId.WEB_SEARCH ->
            AgentAction.SearchCommand(tool, request.trim())
        ToolId.FILE_ANALYSIS, ToolId.VISION_ANALYZE, ToolId.MEETING_NOTES, ToolId.DEVICE_SETTINGS ->
            AgentAction.ScreenCommand(tool)
    }
}
