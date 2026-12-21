package app.phonelimit.data

import app.phonelimit.core.DayRecord
import app.phonelimit.core.ExemptChange
import app.phonelimit.core.LimitState
import app.phonelimit.core.PendingLimit
import app.phonelimit.core.Persisted
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PersistedJsonTest {
    private val filled = Persisted(
        onboarded = true,
        limit = LimitState(
            current = Duration.ofMinutes(150),
            pending = PendingLimit(Duration.ofHours(3), Instant.parse("2026-12-21T19:00:00Z")),
        ),
        exemptChanges = listOf(
            ExemptChange(Instant.EPOCH, setOf("maps", "bank")),
            ExemptChange(Instant.parse("2026-12-20T03:04:05.678Z"), setOf("maps")),
        ),
        history = listOf(
            DayRecord(LocalDate.of(2026, 12, 18), Duration.ofMillis(7_265_432)),
            DayRecord(LocalDate.of(2026, 12, 19), Duration.ZERO),
        ),
        firedWarnings = setOf(30),
        firedDay = Instant.parse("2026-12-20T19:00:00Z"),
        lastBlockedDay = Instant.parse("2026-12-19T19:00:00Z"),
    )

    @Test
    fun `모든 필드를 채운 저장값이 그대로 돌아온다`() {
        assertEquals(filled, PersistedJson.decode(PersistedJson.encode(filled)))
    }

    @Test
    fun `저장된 적이 없으면 초기 상태다`() {
        assertEquals(Persisted(), PersistedJson.decode(null))
    }

    @Test
    fun `해석할 수 없는 문자열은 초기 상태로 읽는다`() {
        assertEquals(Persisted(), PersistedJson.decode("깨진 문자열"))
    }

    @Test
    fun `JSON이지만 시각을 해석할 수 없어도 초기 상태로 읽는다`() {
        assertEquals(Persisted(), PersistedJson.decode("""{"onboarded":true,"firedDay":"깨진 시각"}"""))
    }
}
