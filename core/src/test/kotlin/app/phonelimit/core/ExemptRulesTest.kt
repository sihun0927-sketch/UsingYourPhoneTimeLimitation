package app.phonelimit.core

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class ExemptRulesTest {
    private val kst = ZoneId.of("Asia/Seoul")
    private val now = Instant.parse("2026-12-20T06:00:00Z") // 12-20 15:00 KST
    private val nextReset = Instant.parse("2026-12-20T19:00:00Z") // 12-21 04:00 KST
    private val base = listOf(ExemptChange(Instant.EPOCH, setOf("a")))

    private fun List<ExemptChange>.at(t: Instant) = ExemptTimeline(this).at(t)

    @Test
    fun `예외추가변경은 다음 사용일부터 적용된다`() {
        val changes = ExemptRules.add(base, "b", now, kst)
        assertEquals(setOf("a"), changes.at(now))
        assertEquals(setOf("a"), changes.at(nextReset.minusSeconds(1)))
        assertEquals(setOf("a", "b"), changes.at(nextReset))
        assertEquals(setOf("b"), ExemptRules.pendingAdds(changes, now))
        assertEquals(emptySet<String>(), ExemptRules.pendingAdds(changes, nextReset))
    }

    @Test
    fun `같은 사용일에 두 번 추가해도 변경은 하나다`() {
        val changes = ExemptRules.add(ExemptRules.add(base, "b", now, kst), "c", now.plusSeconds(60), kst)
        assertEquals(setOf("a", "b", "c"), changes.at(nextReset))
        assertEquals(2, changes.size)
    }

    @Test
    fun `더 늦은 예약이 있어도 추가한 앱은 계속 예외 앱이다`() {
        // 예약한 뒤 시간대를 동쪽으로 옮기면 다음 초기화 시각이 앞의 예약보다 이르다.
        val changes = ExemptRules.add(ExemptRules.add(base, "b", now, kst), "c", now, ZoneId.of("Pacific/Auckland"))
        val aucklandReset = Instant.parse("2026-12-20T15:00:00Z") // 12-21 04:00 NZDT
        assertEquals(setOf("a", "c"), changes.at(aucklandReset))
        assertEquals(setOf("a", "b", "c"), changes.at(nextReset))
    }

    @Test
    fun `예외제거변경은 즉시 적용되고 그전은 그대로다`() {
        val changes = ExemptRules.remove(base, "a", now)
        assertEquals(emptySet<String>(), changes.at(now))
        assertEquals(setOf("a"), changes.at(now.minusSeconds(1)))
    }

    @Test
    fun `같은 시각에 여러 앱을 제거할 수 있다`() {
        val two = listOf(ExemptChange(Instant.EPOCH, setOf("a", "b", "c")))
        val changes = ExemptRules.remove(ExemptRules.remove(two, "a", now), "b", now)
        assertEquals(setOf("c"), changes.at(now))
    }

    @Test
    fun `예외제거변경은 예약된 추가에도 반영된다`() {
        val changes = ExemptRules.remove(ExemptRules.add(base, "b", now, kst), "a", now)
        assertEquals(setOf("b"), changes.at(nextReset))
    }

    @Test
    fun `예약된 예외추가변경을 취소할 수 있다`() {
        val changes = ExemptRules.cancelPendingAdd(ExemptRules.add(base, "b", now, kst), "b", now)
        assertEquals(setOf("a"), changes.at(nextReset))
        assertEquals(emptySet<String>(), ExemptRules.pendingAdds(changes, now))
    }

    @Test
    fun `이미 예외인 앱은 취소할 예약이 없어 그대로 남는다`() {
        val changes = ExemptRules.cancelPendingAdd(ExemptRules.add(base, "b", now, kst), "a", now)
        assertEquals(setOf("a", "b"), changes.at(nextReset))
    }

    @Test
    fun `prune은 그 시각에 유효한 변경과 그 뒤의 변경만 남긴다`() {
        val t1 = ExemptChange(now, setOf("a", "b"))
        val t2 = ExemptChange(nextReset, setOf("b"))
        assertEquals(listOf(t1, t2), ExemptRules.prune(base + t1 + t2, now.plus(Duration.ofHours(1))))
        assertEquals(listOf(t1, t2), ExemptRules.prune(base + t1 + t2, now))
        assertEquals(listOf(t2), ExemptRules.prune(listOf(t2), now))
    }

    @Test
    fun `예약을 취소해도 지난 시각의 예외 앱은 그대로다`() {
        val removed = ExemptRules.remove(base, "a", now)
        val addedAgain = ExemptRules.add(removed, "a", now.plusSeconds(60), kst)
        val cancelled = ExemptRules.cancelPendingAdd(addedAgain, "a", now.plusSeconds(120))
        assertEquals(setOf("a"), cancelled.at(now.minusSeconds(1)))
        assertEquals(emptySet<String>(), cancelled.at(nextReset))
    }
}
