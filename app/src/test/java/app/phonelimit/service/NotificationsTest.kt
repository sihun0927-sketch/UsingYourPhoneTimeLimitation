package app.phonelimit.service

import app.phonelimit.core.EngineState
import app.phonelimit.core.PermissionProblem
import app.phonelimit.core.UsageDay
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationsTest {
    private val kst = ZoneId.of("Asia/Seoul")
    private val newYork = ZoneId.of("America/New_York")
    private val limit = Duration.ofHours(3)

    private fun state(remaining: Duration?, blocked: Boolean = false, measuring: Boolean = true) = EngineState(
        day = UsageDay.at(Instant.parse("2026-12-20T06:00:00Z"), kst), // 12-21 04:00 KST에 끝난다
        usage = remaining?.let { limit - it },
        limit = limit,
        remaining = remaining,
        blocked = blocked,
        cover = false,
        warningMinutes = null,
        measuring = measuring,
        foreground = null,
    )

    @Test
    fun `상시 알림은 판단하기 전이면 확인하고 있다고 알린다`() {
        assertEquals("사용 시간을 확인하고 있습니다", Notifications.ongoingText(null, kst))
    }

    @Test
    fun `상시 알림은 차단 전이면 남은 사용 시간을 분으로 올림해 알린다`() {
        fun text(remaining: Duration) = Notifications.ongoingText(state(remaining), kst)
        assertEquals("남은 사용 시간 0시간 30분", text(Duration.ofMinutes(29).plusSeconds(59)))
        assertEquals("남은 사용 시간 2시간 0분", text(Duration.ofMinutes(119).plusSeconds(30)))
    }

    @Test
    fun `상시 알림은 차단 중이면 풀리는 시각을 정한 시간대로 알린다`() {
        val blocked = state(Duration.ZERO, blocked = true)
        assertEquals("차단 중 · 04:00에 풀립니다", Notifications.ongoingText(blocked, kst))
        assertEquals("차단 중 · 14:00에 풀립니다", Notifications.ongoingText(blocked, newYork))
    }

    @Test
    fun `상시 알림은 측정하지 못해도 마지막으로 계산한 남은 사용 시간과 차단을 측정 중일 때처럼 알린다`() {
        val lastKnown = state(Duration.ofMinutes(90), measuring = false)
        assertEquals("남은 사용 시간 1시간 30분", Notifications.ongoingText(lastKnown, kst))
        val blocked = state(Duration.ZERO, blocked = true, measuring = false)
        assertEquals("차단 중 · 04:00에 풀립니다", Notifications.ongoingText(blocked, kst))
    }

    @Test
    fun `상시 알림은 사용 시간을 모르면 알 수 없다고 알린다`() {
        val unknown = state(remaining = null, measuring = false)
        assertEquals("사용 시간을 알 수 없습니다", Notifications.ongoingText(unknown, kst))
    }

    @Test
    fun `사전 경고는 남은 사용 시간을 분으로 올림해 알린다`() {
        assertEquals("사용 시간이 30분 남았습니다", Notifications.warningText(Duration.ofMinutes(29).plusSeconds(59)))
        assertEquals("사용 시간이 1분 남았습니다", Notifications.warningText(Duration.ofSeconds(59)))
        assertEquals("사용 시간이 1분 남았습니다", Notifications.warningText(Duration.ofSeconds(1)))
    }

    @Test
    fun `권한 안내 알림은 문제의 종류를 알리고 권한을 켜 달라고 한다`() {
        assertEquals(
            "측정이 멈췄습니다. 눌러서 권한을 다시 켜 주세요",
            Notifications.permissionText(PermissionProblem.USAGE_ACCESS),
        )
        assertEquals(
            "차단 화면을 띄울 수 없습니다. 눌러서 권한을 다시 켜 주세요",
            Notifications.permissionText(PermissionProblem.OVERLAY),
        )
    }
}
