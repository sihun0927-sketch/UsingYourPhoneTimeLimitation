package app.phonelimit.core

import java.time.Duration

/** 지금 낼 사전 경고와, 그것을 낸 뒤의 발송 기록. */
data class WarningDue(val thresholdMinutes: Int, val fired: Set<Int>)

/** 차단과 사전 경고의 규칙. */
object BlockRules {
    fun isBlocked(usage: Duration, limit: Duration): Boolean = usage >= limit

    /** [foreground] 위에 차단 화면을 덮을지. */
    fun shouldCover(blocked: Boolean, foreground: String?, exempt: Set<String>, classifier: AppClassifier): Boolean =
        blocked && foreground != null && classifier.blocks(foreground, exempt)

    /** 이미 지나친 시점 가운데 가장 가까운 것 하나만 내고, 나머지는 낸 것으로 친다. */
    fun dueWarning(remaining: Duration, fired: Set<Int>): WarningDue? {
        if (remaining <= Duration.ZERO) return null
        val reached = Config.WARNING_MINUTES.filter { remaining <= Duration.ofMinutes(it.toLong()) }
        val nearest = reached.minOrNull() ?: return null
        return if (nearest in fired) null else WarningDue(nearest, fired + reached)
    }
}
