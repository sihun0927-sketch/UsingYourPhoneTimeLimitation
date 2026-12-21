package app.phonelimit.core

import java.time.Instant
import java.time.ZoneId

/** 예외 앱의 설정 변경 규칙. 돌려주는 목록은 적용 시각 순서이고, 한 시각에 변경은 하나다. */
internal object ExemptRules {
    /** 예외추가변경. 다음 사용일부터 [pkg]를 예외 앱으로 한다. */
    fun add(changes: List<ExemptChange>, pkg: String, now: Instant, zone: ZoneId): List<ExemptChange> =
        updateFrom(changes, UsageDay.at(now, zone).end) { it + pkg }

    /** 예외제거변경. [now]부터 [pkg]는 예외 앱이 아니고, 예약된 추가도 사라진다. */
    fun remove(changes: List<ExemptChange>, pkg: String, now: Instant): List<ExemptChange> =
        updateFrom(changes, now) { it - pkg }

    /** 예약된 예외추가변경을 취소한다. [pkg]의 예약이 없으면 그대로 돌려준다. */
    fun cancelPendingAdd(changes: List<ExemptChange>, pkg: String, now: Instant): List<ExemptChange> {
        if (pkg !in pendingAdds(changes, now)) return changes
        return changes.map { if (it.effectiveFrom > now) it.copy(exempt = it.exempt - pkg) else it }
    }

    /** 예약되어 아직 적용되지 않은 예외추가변경의 앱. */
    fun pendingAdds(changes: List<ExemptChange>, now: Instant): Set<String> =
        changes.filter { it.effectiveFrom > now }.flatMap { it.exempt }.toSet() - ExemptTimeline(changes).at(now)

    /** [before]와 그 뒤의 예외 앱을 아는 데 필요한 변경만 남긴다. */
    fun prune(changes: List<ExemptChange>, before: Instant): List<ExemptChange> {
        val (past, future) = changes.sortedBy { it.effectiveFrom }.partition { it.effectiveFrom <= before }
        return past.takeLast(1) + future
    }

    /** [from]에 적용되는 변경을 없으면 만들고, 그 변경과 그 뒤의 모든 변경을 [update]로 고친다. */
    private fun updateFrom(
        changes: List<ExemptChange>,
        from: Instant,
        update: (Set<String>) -> Set<String>,
    ): List<ExemptChange> {
        val (before, after) = changes.sortedBy { it.effectiveFrom }.partition { it.effectiveFrom < from }
        val atFrom = ExemptChange(from, ExemptTimeline(changes).at(from))
        val later = after.filter { it.effectiveFrom > from }
        return before + (listOf(atFrom) + later).map { it.copy(exempt = update(it.exempt)) }
    }
}
