package app.phonelimit.core

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CurrentSettingsTest {
    private val kst = ZoneId.of("Asia/Seoul")
    private val now = Instant.parse("2026-12-20T06:00:00Z") // 12-20 15:00 KST
    private val nextReset = Instant.parse("2026-12-20T19:00:00Z") // 12-21 04:00 KST
    private val secondReset = Instant.parse("2026-12-21T19:00:00Z") // 12-22 04:00 KST

    private fun hours(n: Long) = Duration.ofHours(n)

    private fun minutes(n: Long) = Duration.ofMinutes(n)

    /** 일일 한도 4시간과 예외 앱 bank를 다음 사용일로 예약한 상태. */
    private val reserved = Persisted(
        onboarded = true,
        limit = LimitState(hours(3), PendingLimit(hours(4), nextReset)),
        exemptChanges = listOf(
            ExemptChange(Instant.EPOCH, setOf("maps")),
            ExemptChange(nextReset, setOf("maps", "bank")),
        ),
    )

    private fun current(saved: Persisted, at: Instant = now) = SettingsRepository.current(saved, at, kst)

    @Test
    fun `예약의 적용 시각 직전에는 지금 값과 예약이 따로 있다`() {
        val expected = CurrentSettings(
            limit = hours(3),
            pendingLimit = PendingLimit(hours(4), nextReset),
            exempt = setOf("maps"),
            pendingExempt = setOf("bank"),
            nextDayStart = nextReset,
        )
        assertEquals(expected, current(reserved, nextReset.minusMillis(1)))
    }

    @Test
    fun `예약의 적용 시각부터는 저장값이 그대로여도 예약이 지금 값이다`() {
        val expected = CurrentSettings(
            limit = hours(4),
            pendingLimit = null,
            exempt = setOf("maps", "bank"),
            pendingExempt = emptySet(),
            nextDayStart = secondReset,
        )
        assertEquals(expected, current(reserved, nextReset))
    }

    @Test
    fun `첫 설정 전에는 지금의 설정이 없다`() {
        assertNull(current(Persisted()))
        assertNull(current(reserved.copy(onboarded = false)))
        assertNull(current(reserved.copy(limit = null)))
    }

    /** 일일 한도 3시간에 예약이 없는 상태. */
    private val notReserved = reserved.copy(limit = LimitState(hours(3), null))

    private fun checkPreview(saved: Persisted, requested: Duration, change: LimitChange, cancelsPending: Boolean) =
        assertEquals(LimitPreview(change, cancelsPending), current(saved)?.limitChange(requested))

    @Test
    fun `예약이 있으면 줄이거나 지금 값으로 되돌릴 때만 예약이 취소된다`() {
        checkPreview(reserved, hours(5), LimitChange.FROM_NEXT_DAY, cancelsPending = false)
        checkPreview(reserved, minutes(210), LimitChange.FROM_NEXT_DAY, cancelsPending = false)
        checkPreview(reserved, hours(2), LimitChange.IMMEDIATE, cancelsPending = true)
        checkPreview(reserved, hours(3), LimitChange.CANCEL_PENDING_ONLY, cancelsPending = true)
        checkPreview(reserved, hours(4), LimitChange.NONE, cancelsPending = false)
    }

    @Test
    fun `예약이 없으면 취소될 예약도 없다`() {
        checkPreview(notReserved, hours(4), LimitChange.FROM_NEXT_DAY, cancelsPending = false)
        checkPreview(notReserved, hours(2), LimitChange.IMMEDIATE, cancelsPending = false)
        checkPreview(notReserved, hours(3), LimitChange.NONE, cancelsPending = false)
    }

    @Test
    fun `조절 칸의 처음 값은 예약된 값이고 예약이 없으면 지금의 일일 한도다`() {
        assertEquals(hours(4), current(reserved)?.initialRequest)
        assertEquals(hours(3), current(notReserved)?.initialRequest)
    }

    @Test
    fun `받을 수 없는 값은 분류하지 않는다`() {
        assertNull(current(reserved)?.limitChange(minutes(14)))
        assertNull(current(reserved)?.limitChange(minutes(1441)))
    }
}
