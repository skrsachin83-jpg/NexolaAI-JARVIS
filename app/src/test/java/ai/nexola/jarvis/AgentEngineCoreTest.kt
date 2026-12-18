package ai.nexola.jarvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentEngineCoreTest {
    private val planner = AgentPlanner()
    private val permissions = PermissionManager()

    @Test fun timerRequestPlansTimerTool() {
        val plan = planner.plan("5 minute ka timer lagao", Avatar.NEXULA)
        assertEquals(AgentRoute.TOOL, plan.route)
        assertEquals(ToolId.SET_TIMER, plan.toolId)
        assertTrue(plan.requiresConfirmation)
    }

    @Test fun jarvisCannotUseToolOutsideItsAllowList() {
        val plan = planner.plan("search the web for today's news", Avatar.JARVIS)
        assertEquals(AgentRoute.BLOCKED, plan.route)
        assertEquals(ToolId.WEB_SEARCH, plan.toolId)
    }

    @Test fun dialRequiresExplicitConfirmation() {
        val plan = planner.plan("call Rahul", Avatar.NEXULA)
        assertEquals(Authorization.CONFIRMATION_REQUIRED,
            permissions.authorize(plan, Avatar.NEXULA, userConfirmed = false))
        assertEquals(Authorization.ALLOW,
            permissions.authorize(plan, Avatar.NEXULA, userConfirmed = true))
    }

    @Test fun calendarWriteIsNotMistakenForCalendarRead() {
        val plan = planner.plan("add a meeting event to my calendar", Avatar.NEXULA)
        assertEquals(ToolId.CALENDAR_WRITE, plan.toolId)
        assertTrue(plan.requiresConfirmation)
    }

    @Test fun deviceSettingsAreClassifiedBeforeGenericAppOpen() {
        val plan = planner.plan("open wifi settings", Avatar.NEXULA)
        assertEquals(ToolId.DEVICE_SETTINGS, plan.toolId)
    }

    @Test fun unmatchedRequestStaysOnChatRoute() {
        assertEquals(AgentRoute.CHAT, planner.plan("explain photosynthesis", Avatar.NEXULA).route)
    }

    @Test fun actionHistoryIsBoundedAndMetadataOnly() {
        val history = ActionHistory(capacity = 2)
        history.append(ActionRecord(ToolId.SET_TIMER, ActionOutcome.SUCCEEDED, 1L))
        history.append(ActionRecord(ToolId.DIAL, ActionOutcome.CANCELLED, 2L))
        history.append(ActionRecord(ToolId.OPEN_APP, ActionOutcome.FAILED, 3L))
        val recent = history.recent()
        assertEquals(2, recent.size)
        assertEquals(ToolId.DIAL, recent[0].toolId)
        assertEquals(ActionOutcome.FAILED, recent[1].outcome)
    }
}
