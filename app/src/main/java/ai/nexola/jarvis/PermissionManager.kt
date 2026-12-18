package ai.nexola.jarvis

enum class Authorization { ALLOW, CONFIRMATION_REQUIRED, DENY }

class PermissionManager(
    private val registry: ToolRegistry = ToolRegistry()
) {
    fun authorize(plan: AgentPlan, avatar: Avatar, userConfirmed: Boolean): Authorization {
        if (plan.route != AgentRoute.TOOL) return Authorization.DENY
        val tool = plan.toolId ?: return Authorization.DENY
        if (tool !in avatar.allowedTools) return Authorization.DENY
        val definition = registry.find(tool) ?: return Authorization.DENY
        if ((plan.requiresConfirmation || definition.requiresConfirmation) && !userConfirmed) {
            return Authorization.CONFIRMATION_REQUIRED
        }
        return Authorization.ALLOW
    }
}
