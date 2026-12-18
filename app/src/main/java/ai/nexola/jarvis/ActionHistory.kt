package ai.nexola.jarvis

enum class ActionOutcome { SUCCEEDED, FAILED, CANCELLED, BLOCKED }

data class ActionRecord(
    val toolId: ToolId,
    val outcome: ActionOutcome,
    val atEpochMillis: Long,
    /** Short status only; never store prompts, message bodies, credentials, or arguments. */
    val summary: String
)

class ActionHistory(private val capacity: Int = 100) {
    private val records = mutableListOf<ActionRecord>()

    init { require(capacity > 0) }

    @Synchronized
    fun append(record: ActionRecord) {
        records += record.copy(summary = record.summary.take(120))
        while (records.size > capacity) records.removeAt(0)
    }

    @Synchronized
    fun recent(limit: Int = capacity): List<ActionRecord> =
        records.takeLast(limit.coerceAtLeast(0))

    @Synchronized
    fun clear() = records.clear()
}
