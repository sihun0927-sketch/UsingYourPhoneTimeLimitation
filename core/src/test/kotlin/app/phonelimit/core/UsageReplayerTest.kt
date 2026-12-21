package app.phonelimit.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsageReplayerTest {
    private val kst = ZoneId.of("Asia/Seoul")
    private val day = UsageDay.at(t("12:00"), kst)
    private val classifier = AppClassifier(
        SystemRoles(alwaysExempt = setOf("dialer"), home = setOf("launcher"), uncounted = setOf("self", "systemui")),
    )

    /** 2026년 12월 [date]일의 KST 시각. */
    private fun t(time: String, date: Int = 20): Instant =
        LocalDateTime.parse("2026-12-${date}T$time").atZone(kst).toInstant()

    /** 화면을 켜고 잠금을 푼다. */
    private fun on(at: Instant) = listOf(ScreenOn(at), KeyguardHidden(at))

    private fun replayer(vararg exempt: ExemptChange) =
        UsageReplayer(day, ExemptTimeline(exempt.toList()), classifier)

    private fun replay(events: List<UsageEvent>, now: Instant, vararg exempt: ExemptChange): UsageSnapshot =
        replayer(*exempt).apply { feed(events) }.snapshot(now)

    private fun minutes(n: Long) = Duration.ofMinutes(n)

    private val twoApps = on(t("09:00")) + listOf(
        AppResumed(t("09:00"), "a"),
        AppResumed(t("09:10"), "b"),
        AppPaused(t("09:10"), "a"),
        ScreenOff(t("09:30")),
    )

    @Test
    fun `앱 두 개를 이어 쓴 시간을 모두 센다`() {
        assertEquals(minutes(30), replay(twoApps, t("10:00")).usage)
    }

    @Test
    fun `예외 앱은 세지 않는다`() {
        assertEquals(minutes(10), replay(twoApps, t("10:00"), ExemptChange(Instant.EPOCH, setOf("b"))).usage)
    }

    @Test
    fun `홈 화면은 센다`() {
        val events = on(t("09:00")) + AppResumed(t("09:00"), "launcher") + ScreenOff(t("09:10"))
        assertEquals(minutes(10), replay(events, t("10:00")).usage)
    }

    @Test
    fun `이 앱 자신과 시스템 화면은 세지 않는다`() {
        val events = on(t("09:00")) + AppResumed(t("09:00"), "self") + AppResumed(t("09:05"), "systemui") +
            ScreenOff(t("09:10"))
        assertEquals(Duration.ZERO, replay(events, t("10:00")).usage)
    }

    @Test
    fun `잠금화면은 세지 않는다`() {
        val events = on(t("09:00")) + AppResumed(t("09:00"), "a") + KeyguardShown(t("09:05")) + ScreenOff(t("09:20"))
        assertEquals(minutes(5), replay(events, t("10:00")).usage)
    }

    @Test
    fun `화면을 켜기만 하고 잠금을 풀지 않으면 현재 앱이 있어도 세지 않는다`() {
        val events = listOf(
            KeyguardShown(t("08:00")),
            ScreenOn(t("09:00")),
            AppResumed(t("09:00"), "a"),
            ScreenOff(t("09:10")),
        )
        assertEquals(Duration.ZERO, replay(events, t("10:00")).usage)
        assertNull(replay(events.dropLast(1), t("09:05")).foreground)
    }

    @Test
    fun `쓰는 중에는 지금까지 센다`() {
        val snapshot = replay(on(t("09:00")) + AppResumed(t("09:00"), "a"), t("09:20"))
        assertEquals(UsageSnapshot(minutes(20), "a"), snapshot)
    }

    @Test
    fun `앱이 종료되고 다음 앱이 없으면 세지 않는다`() {
        val events = on(t("09:00")) + AppResumed(t("09:00"), "a") + AppPaused(t("09:10"), "a")
        assertEquals(UsageSnapshot(minutes(10), null), replay(events, t("09:20")))
    }

    @Test
    fun `사용일 시작 전 상태를 이어받는다`() {
        val events = on(t("03:50")) + AppResumed(t("03:50"), "a")
        assertEquals(minutes(10), replay(events, t("04:10")).usage)
    }

    @Test
    fun `사용일 끝에서 자른다`() {
        val events = on(t("03:50", date = 21)) + AppResumed(t("03:50", date = 21), "a")
        assertEquals(minutes(10), replay(events, t("04:30", date = 21)).usage)
        assertEquals(minutes(10), replay(events + ScreenOff(t("04:20", date = 21)), t("04:30", date = 21)).usage)
    }

    @Test
    fun `앱 종료 기록 없이 화면이 꺼져도 멈춘다`() {
        val events = on(t("09:00")) + AppResumed(t("09:00"), "a") + ScreenOff(t("09:10"))
        assertEquals(UsageSnapshot(minutes(10), null), replay(events, t("11:00")))
    }

    @Test
    fun `화면이 꺼지면 다시 켜도 앱이 새로 뜨기 전까지 세지 않는다`() {
        val events = on(t("09:00")) + AppResumed(t("09:00"), "a") + ScreenOff(t("09:10")) + on(t("09:20"))
        assertEquals(UsageSnapshot(minutes(10), null), replay(events, t("09:30")))
    }

    @Test
    fun `기기 종료 이벤트로 멈춘다`() {
        val events = on(t("09:00")) + AppResumed(t("09:00"), "a") + DeviceShutdown(t("09:10"))
        assertEquals(minutes(10), replay(events, t("11:00")).usage)
    }

    @Test
    fun `늦게 온 종료 기록은 현재 앱을 지우지 않는다`() {
        val events = on(t("09:00")) + AppResumed(t("09:00"), "a") + AppResumed(t("09:10"), "b") +
            AppPaused(t("09:10"), "a")
        assertEquals(UsageSnapshot(minutes(20), "b"), replay(events, t("09:20")))
    }

    @Test
    fun `예외제거변경은 소급하지 않는다`() {
        val events = on(t("11:00")) + AppResumed(t("11:00"), "b") + ScreenOff(t("13:00"))
        val usage = replay(
            events,
            t("14:00"),
            ExemptChange(Instant.EPOCH, setOf("b")),
            ExemptChange(t("12:00"), emptySet()),
        ).usage
        assertEquals(minutes(60), usage)
    }

    @Test
    fun `시계가 뒤로 가도 예외 없이 0 이상이다`() {
        val events = on(t("09:00")) + AppResumed(t("09:00"), "a")
        assertEquals(Duration.ZERO, replay(events, t("08:00")).usage)
        assertEquals(Duration.ZERO, replay(events, t("03:00")).usage)
    }

    @Test
    fun `이미 받은 이벤트보다 이른 이벤트는 버린다`() {
        val replayer = replayer()
        replayer.feed(twoApps)
        val before = replayer.snapshot(t("10:00"))
        replayer.feed(on(t("09:00")) + AppResumed(t("09:00"), "a"))
        assertEquals(before, replayer.snapshot(t("10:00")))
    }

    @Test
    fun `나눠서 넣고 중간에 읽어도 결과가 같다`() {
        val replayer = replayer()
        replayer.feed(twoApps.take(3))
        assertEquals(minutes(5), replayer.snapshot(t("09:05")).usage)
        replayer.feed(twoApps.drop(3))
        assertEquals(minutes(30), replayer.snapshot(t("10:00")).usage)
    }

    @Test
    fun `잠금화면이 풀리면 다시 센다`() {
        val events = listOf(
            KeyguardShown(t("08:00")),
            ScreenOn(t("09:00")),
            AppResumed(t("09:00"), "a"),
            KeyguardHidden(t("09:10")),
        )
        assertEquals(UsageSnapshot(minutes(10), "a"), replay(events, t("09:20")))
    }

    @Test
    fun `화면이 꺼진 동안 앱이 떠도 세지 않는다`() {
        val beforeScreenOn = listOf(AppResumed(t("09:00"), "a"))
        assertEquals(UsageSnapshot(Duration.ZERO, null), replay(beforeScreenOn, t("09:20")))

        val afterScreenOff = on(t("09:00")) + AppResumed(t("09:00"), "a") + ScreenOff(t("09:10")) +
            AppResumed(t("09:15"), "a")
        assertEquals(UsageSnapshot(minutes(10), null), replay(afterScreenOff, t("09:30")))
    }
}
