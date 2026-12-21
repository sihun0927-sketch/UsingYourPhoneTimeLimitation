@file:UseContextualSerialization(Instant::class)

package app.phonelimit.core

import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseContextualSerialization

/** [effectiveFrom]부터 예외 앱은 [exempt]다. 항상 예외인 앱은 넣지 않는다([SystemRoles.alwaysExempt]). */
@Serializable
data class ExemptChange(val effectiveFrom: Instant, val exempt: Set<String>)

/** 시각별 예외 앱 집합. */
internal class ExemptTimeline(val changes: List<ExemptChange>) {
    fun at(t: Instant): Set<String> =
        changes.filter { it.effectiveFrom <= t }.maxByOrNull { it.effectiveFrom }?.exempt.orEmpty()

    /** ([from], [to]] 안에서 집합이 바뀌는 시각을 이른 것부터 돌려준다. */
    fun changeTimesIn(from: Instant, to: Instant): List<Instant> =
        changes.map { it.effectiveFrom }.filter { it > from && it <= to }.sorted()
}
