package ai.nexola.jarvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentEngineTest {
    private fun engine(history: ActionHistory = ActionHistory()): AgentEngine {
        val adapter = AgentActionAdapter { _, done -> done(AgentActionResult(true, "ok")) }
        return AgentEngine(adapters = ToolId.values().associateWith { adapter }, history = history)
    }

    @Test fun plannerOutputBecomesTypedPhoneAction() {
        val result = engine().prepare("5 minute timer", Avatar.NEXULA)
        assertTrue(result is AgentPreparation.Ready)
        val action = (result as AgentPreparation.Ready).prepared.action
        assertTrue(action is AgentAction.PhoneCommand)
        assertEquals(ToolId.SET_TIMER, action.toolId)
    }

    @Test fun disallowedAvatarIsBlockedBeforeAdapterExecution() {
        var executed = false
        val adapter = AgentActionAdapter { _, done ->
            executed = true
            done(AgentActionResult(true, "ok"))
        }
        val agent = AgentEngine(adapters = mapOf(ToolId.WEB_SEARCH to adapter))
        val result = agent.prepare("web search for news", Avatar.JARVIS)
        assertTrue(result is AgentPreparation.Blocked)
        assertFalse(executed)
    }

    @Test fun sensitiveActionsRequireConfirmation() {
        val agent = engine()
        val sensitive = listOf(
            "call Rahul" to ToolId.DIAL,
            "sms send message to Rahul" to ToolId.SMS_COMPOSE,
            "add a meeting event to my calendar" to ToolId.CALENDAR_WRITE,
            "where am i" to ToolId.LOCATION_READ,
            "forget this memory" to ToolId.MEMORY_DELETE,
            "remember that my meeting is Monday" to ToolId.MEMORY_SAVE
        )
        sensitive.forEach { (request, tool) ->
            val prepared = agent.prepare(request, Avatar.NEXULA) as AgentPreparation.Ready
            assertEquals(tool, prepared.prepared.action.toolId)
            assertEquals(Authorization.CONFIRMATION_REQUIRED,
                agent.authorization(prepared.prepared, Avatar.NEXULA, confirmed = false))
            assertEquals(Authorization.ALLOW,
                agent.authorization(prepared.prepared, Avatar.NEXULA, confirmed = true))
        }
    }

    @Test fun historyStoresOnlyToolAndOutcomeMetadataAndHonorsCapacity() {
        val history = ActionHistory(capacity = 2)
        val agent = engine(history)
        val first = (agent.prepare("5 minute timer", Avatar.NEXULA) as AgentPreparation.Ready).prepared
        agent.execute(first, Avatar.NEXULA, true, 1L) {}
        val second = (agent.prepare("call Rahul", Avatar.NEXULA) as AgentPreparation.Ready).prepared
        agent.recordCancelled(second, 2L)
        val third = (agent.prepare("open whatsapp", Avatar.NEXULA) as AgentPreparation.Ready).prepared
        agent.execute(third, Avatar.NEXULA, true, 3L) {}
        val records = agent.recentHistory()
        assertEquals(2, records.size)
        assertEquals(ToolId.DIAL, records[0].toolId)
        assertEquals(ActionOutcome.CANCELLED, records[0].outcome)
        assertEquals(ToolId.OPEN_APP, records[1].toolId)
        assertEquals(ActionOutcome.SUCCEEDED, records[1].outcome)
        assertEquals(3L, records[1].atEpochMillis)
        assertFalse(records.any { it.toString().contains("Rahul") || it.toString().contains("whatsapp") })
    }
}
