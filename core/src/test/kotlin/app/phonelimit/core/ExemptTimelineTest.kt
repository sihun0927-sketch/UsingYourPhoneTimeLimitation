package app.phonelimit.core

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class ExemptTimelineTest {
    private fun t(time: String): Instant = Instant.parse("2026-12-20T$time:00Z")

    private val timeline = ExemptTimeline(
        listOf(ExemptChange(Instant.EPOCH, setOf("a")), ExemptChange(t("12:00"), setOf("a", "b"))),
    )

    @Test
    fun `그 시각에 유효한 가장 늦은 변경의 집합을 돌려준다`() {
        assertEquals(setOf("a"), timeline.at(t("11:59")))
        assertEquals(setOf("a", "b"), timeline.at(t("12:00")))
    }

    @Test
    fun `변경이 없으면 빈 집합이다`() {
        assertEquals(emptySet<String>(), ExemptTimeline(emptyList()).at(t("12:00")))
    }

    @Test
    fun `변경 시각은 구간의 시작을 빼고 끝을 넣어 찾는다`() {
        assertEquals(listOf(t("12:00")), timeline.changeTimesIn(t("11:00"), t("13:00")))
        assertEquals(emptyList<Instant>(), timeline.changeTimesIn(t("12:00"), t("13:00")))
        assertEquals(listOf(t("12:00")), timeline.changeTimesIn(t("11:00"), t("12:00")))
    }

    @Test
    fun `변경 목록의 순서와 상관없이 변경 시각은 이른 것부터 돌려준다`() {
        val unordered = ExemptTimeline(listOf(ExemptChange(t("13:00"), emptySet()), ExemptChange(t("12:00"), setOf("a"))))
        assertEquals(listOf(t("12:00"), t("13:00")), unordered.changeTimesIn(t("11:00"), t("14:00")))
    }
}
