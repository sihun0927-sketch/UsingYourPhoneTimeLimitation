package app.phonelimit.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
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
        resumed(t("09:00"), "a"),
        resumed(t("09:10"), "b"),
        paused(t("09:10"), "a"),
        stopped(t("09:10"), "a"),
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
        val events = on(t("09:00")) + resumed(t("09:00"), "launcher") + ScreenOff(t("09:10"))
        assertEquals(minutes(10), replay(events, t("10:00")).usage)
    }

    @Test
    fun `이 앱 자신과 시스템 화면은 세지 않는다`() {
        val events = on(t("09:00")) + resumed(t("09:00"), "self") + resumed(t("09:05"), "systemui") +
            ScreenOff(t("09:10"))
        assertEquals(Duration.ZERO, replay(events, t("10:00")).usage)
    }

    @Test
    fun `잠금화면은 세지 않는다`() {
        val events = on(t("09:00")) + resumed(t("09:00"), "a") + KeyguardShown(t("09:05")) + ScreenOff(t("09:20"))
        assertEquals(minutes(5), replay(events, t("10:00")).usage)
    }

    @Test
    fun `화면을 켜기만 하고 잠금을 풀지 않으면 보이는 앱이 있어도 세지 않는다`() {
        val events = listOf(
            KeyguardShown(t("08:00")),
            ScreenOn(t("09:00")),
            resumed(t("09:00"), "a"),
            ScreenOff(t("09:10")),
        )
        assertEquals(Duration.ZERO, replay(events, t("10:00")).usage)
        assertEquals(emptySet<VisibleApp>(), replay(events.dropLast(1), t("09:05")).visible)
    }

    @Test
    fun `쓰는 중에는 지금까지 센다`() {
        val snapshot = replay(on(t("09:00")) + resumed(t("09:00"), "a"), t("09:20"))
        assertEquals(UsageSnapshot(minutes(20), setOf(VisibleApp("a", null))), snapshot)
    }

    @Test
    fun `앱이 종료되고 다음 앱이 없으면 세지 않는다`() {
        val events = on(t("09:00")) + resumed(t("09:00"), "a") + paused(t("09:10"), "a") +
            stopped(t("09:10"), "a")
        assertEquals(UsageSnapshot(minutes(10), emptySet()), replay(events, t("09:20")))
    }

    @Test
    fun `사용일 시작 전 상태를 이어받는다`() {
        val events = on(t("03:50")) + resumed(t("03:50"), "a")
        assertEquals(minutes(10), replay(events, t("04:10")).usage)
    }

    @Test
    fun `사용일 끝에서 자른다`() {
        val events = on(t("03:50", date = 21)) + resumed(t("03:50", date = 21), "a")
        assertEquals(minutes(10), replay(events, t("04:30", date = 21)).usage)
        assertEquals(minutes(10), replay(events + ScreenOff(t("04:20", date = 21)), t("04:30", date = 21)).usage)
    }

    @Test
    fun `앱 종료 기록 없이 화면이 꺼져도 멈춘다`() {
        val events = on(t("09:00")) + resumed(t("09:00"), "a") + ScreenOff(t("09:10"))
        assertEquals(UsageSnapshot(minutes(10), emptySet()), replay(events, t("11:00")))
    }

    @Test
    fun `화면이 꺼지면 다시 켜도 앱이 새로 뜨기 전까지 세지 않는다`() {
        val events = on(t("09:00")) + resumed(t("09:00"), "a") + ScreenOff(t("09:10")) + on(t("09:20"))
        assertEquals(UsageSnapshot(minutes(10), emptySet()), replay(events, t("09:30")))
    }

    @Test
    fun `기기 종료 이벤트로 멈춘다`() {
        val events = on(t("09:00")) + resumed(t("09:00"), "a") + DeviceShutdown(t("09:10"))
        assertEquals(minutes(10), replay(events, t("11:00")).usage)
    }

    @Test
    fun `다음 앱보다 늦게 온 종료 기록은 다음 앱을 지우지 않는다`() {
        val events = on(t("09:00")) + resumed(t("09:00"), "a") + resumed(t("09:10"), "b") +
            paused(t("09:10"), "a") + stopped(t("09:10"), "a")
        assertEquals(UsageSnapshot(minutes(20), setOf(VisibleApp("b", null))), replay(events, t("09:20")))
    }

    @Test
    fun `예외제거변경은 소급하지 않는다`() {
        val events = on(t("11:00")) + resumed(t("11:00"), "b") + ScreenOff(t("13:00"))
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
        val events = on(t("09:00")) + resumed(t("09:00"), "a")
        assertEquals(Duration.ZERO, replay(events, t("08:00")).usage)
        assertEquals(Duration.ZERO, replay(events, t("03:00")).usage)
    }

    @Test
    fun `이미 받은 이벤트보다 이른 이벤트는 버린다`() {
        val replayer = replayer()
        replayer.feed(twoApps)
        val before = replayer.snapshot(t("10:00"))
        replayer.feed(on(t("09:00")) + resumed(t("09:00"), "a"))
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
            resumed(t("09:00"), "a"),
            KeyguardHidden(t("09:10")),
        )
        assertEquals(UsageSnapshot(minutes(10), setOf(VisibleApp("a", null))), replay(events, t("09:20")))
    }

    @Test
    fun `화면이 꺼진 동안 앱이 떠도 세지 않는다`() {
        val beforeScreenOn = listOf(resumed(t("09:00"), "a"))
        assertEquals(UsageSnapshot(Duration.ZERO, emptySet()), replay(beforeScreenOn, t("09:20")))

        val afterScreenOff = on(t("09:00")) + resumed(t("09:00"), "a") + ScreenOff(t("09:10")) +
            resumed(t("09:15"), "a")
        assertEquals(UsageSnapshot(minutes(10), emptySet()), replay(afterScreenOff, t("09:30")))
    }

    @Test
    fun `일시정지만 되고 멈추지 않은 앱은 보이는 것으로 남는다`() {
        // 2026-12-22 SM-S948N: 유튜브를 홈 화면 위의 PiP 화면으로 만들었다가 키우고 나갔다.
        val events = on(t("16:55:48")) + listOf(
            resumed(t("16:55:53"), "youtube"),
            paused(t("16:56:06"), "youtube"),
            resumed(t("16:56:06"), "launcher"),
            paused(t("16:56:22"), "launcher"),
            resumed(t("16:56:22"), "youtube"),
            stopped(t("16:56:23"), "launcher"),
            paused(t("16:56:37"), "youtube"),
            stopped(t("16:56:39"), "youtube"),
        )
        fun visibleAt(time: String) = replay(events.filter { it.time <= t(time) }, t(time)).visible
        assertEquals(
            setOf(VisibleApp("youtube", t("16:56:06")), VisibleApp("launcher", null)),
            visibleAt("16:56:20"),
        )
        assertEquals(setOf(VisibleApp("youtube", null)), visibleAt("16:56:30"))
        assertEquals(setOf(VisibleApp("youtube", t("16:56:37"))), visibleAt("16:56:38"))
        assertEquals(emptySet<VisibleApp>(), visibleAt("16:56:39"))
    }

    @Test
    fun `다른 앱의 화면이 뒤따라 재개됐다가 일시정지돼도 먼저 재개된 앱은 보이는 것으로 남는다`() {
        // 2026-12-22 SM-S948N: PiP 화면을 키울 때 홈 앱의 전환용 화면이 끼어들었다.
        val events = on(t("16:59:00")) + listOf(
            resumed(t("17:00:04"), "youtube"),
            resumed(t("17:00:04"), "launcher", "FromRecentActivity"),
            paused(t("17:00:16"), "launcher", "FromRecentActivity"),
        )
        assertEquals(
            setOf(VisibleApp("youtube", null), VisibleApp("launcher", t("17:00:16"))),
            replay(events, t("17:00:30")).visible,
        )
    }

    @Test
    fun `같은 앱의 뒤 화면이 재개된 뒤 앞 화면이 멈춰도 그 앱은 보이는 것으로 남는다`() {
        val events = on(t("09:00")) + listOf(
            resumed(t("09:00"), "a", "First"),
            paused(t("09:10"), "a", "First"),
            resumed(t("09:10"), "a", "Second"),
            stopped(t("09:11"), "a", "First"),
        )
        assertEquals(UsageSnapshot(minutes(20), setOf(VisibleApp("a", null))), replay(events, t("09:20")))
    }

    @Test
    fun `앞뒤 화면의 클래스가 같아도 앞 화면의 멈춤이 뒤 화면을 지우지 않는다`() {
        val events = on(t("09:00")) + listOf(
            resumed(t("09:00"), "a"),
            paused(t("09:10"), "a"),
            resumed(t("09:10"), "a"),
            paused(t("09:11"), "a"),
            resumed(t("09:11"), "a"),
            stopped(t("09:12"), "a"),
            stopped(t("09:12"), "a"),
        )
        assertEquals(UsageSnapshot(minutes(20), setOf(VisibleApp("a", null))), replay(events, t("09:20")))

        val left = events + paused(t("09:20"), "a") + stopped(t("09:21"), "a")
        assertEquals(UsageSnapshot(minutes(21), emptySet()), replay(left, t("09:30")))
    }

    @Test
    fun `앞 화면의 것으로 보고 무시하는 멈춤은 다시 재개될 때마다 하나뿐이다`() {
        val events = on(t("09:00")) + listOf(
            resumed(t("09:00"), "a"),
            paused(t("09:05"), "a"),
            resumed(t("09:05"), "a"),
            stopped(t("09:06"), "a"),
            stopped(t("09:10"), "a"),
        )
        assertEquals(UsageSnapshot(minutes(10), emptySet()), replay(events, t("09:20")))
    }

    @Test
    fun `일시정지됐다 다시 재개된 화면이 다시 일시정지된 뒤 멈추면 보이지 않는다`() {
        val events = on(t("09:00")) + listOf(
            resumed(t("09:00"), "a"),
            paused(t("09:05"), "a"),
            resumed(t("09:06"), "a"),
            paused(t("09:10"), "a"),
            stopped(t("09:10"), "a"),
        )
        assertEquals(UsageSnapshot(minutes(10), emptySet()), replay(events, t("09:20")))
    }

    @Test
    fun `일시정지 기록 없이 멈춘 앱은 보이지 않는다`() {
        val events = on(t("09:00")) + resumed(t("09:00"), "a") + stopped(t("09:10"), "a")
        assertEquals(UsageSnapshot(minutes(10), emptySet()), replay(events, t("09:20")))
    }

    @Test
    fun `앱이 일시정지된 시각은 그 앱의 화면 가운데 마지막으로 일시정지된 때다`() {
        val events = on(t("09:00")) + listOf(
            resumed(t("09:00"), "a", "Under"),
            paused(t("09:05"), "a", "Under"),
            resumed(t("09:05"), "a", "Dialog"),
            paused(t("09:10"), "a", "Dialog"),
            stopped(t("09:11"), "a", "Dialog"),
        )
        assertEquals(setOf(VisibleApp("a", t("09:10"))), replay(events, t("09:12")).visible)
    }

    @Test
    fun `앞 화면이 일시정지 기록 없이 멈추면 그때부터 일시정지된 화면으로만 보이는 것이다`() {
        val events = on(t("09:00")) + listOf(
            resumed(t("09:00"), "a", "Under"),
            paused(t("09:05"), "a", "Under"),
            resumed(t("09:05"), "a", "Dialog"),
            stopped(t("09:10"), "a", "Dialog"),
        )
        assertEquals(setOf(VisibleApp("a", t("09:10"))), replay(events, t("09:12")).visible)
    }

    @Test
    fun `예외 앱 위에 다른 앱이 일시정지된 채 보이는 시간은 센다`() {
        val events = on(t("09:00")) + listOf(
            resumed(t("09:00"), "youtube"),
            paused(t("09:10"), "youtube"),
            resumed(t("09:10"), "maps"),
            stopped(t("09:30"), "youtube"),
        )
        assertEquals(minutes(30), replay(events, t("10:00"), ExemptChange(Instant.EPOCH, setOf("maps"))).usage)
    }

    /** 2026-12-22 SM-S948N에서 유튜브의 PiP 화면을 띄운 채 화면을 껐다 켜고 잠금을 풀었을 때의 순서. */
    @Test
    fun `화면이 켜진 동안 재개 기록 없이 일시정지만 온 앱은 그때부터 보인다`() {
        val events = on(t("18:44")) + listOf(
            resumed(t("18:45:57"), "youtube"),
            paused(t("18:46:02"), "youtube"),
            resumed(t("18:46:02"), "launcher"),
            ScreenOff(t("18:46:03")),
            paused(t("18:46:04"), "launcher"),
            stopped(t("18:46:04"), "youtube"),
            stopped(t("18:46:04"), "launcher"),
            KeyguardShown(t("18:46:04")),
            ScreenOn(t("20:06:01")),
            paused(t("20:06:05"), "youtube"),
            resumed(t("20:06:05"), "launcher"),
            KeyguardHidden(t("20:06:05")),
        )
        val visible = replay(events, t("20:06:10")).visible
        assertEquals(setOf(VisibleApp("youtube", t("20:06:05")), VisibleApp("launcher", null)), visible)

        val afterStop = replay(events + stopped(t("20:06:11"), "youtube"), t("20:06:12")).visible
        assertEquals(setOf(VisibleApp("launcher", null)), afterStop)
    }

    @Test
    fun `화면이 꺼진 동안 재개 기록 없이 온 일시정지는 다시 켜도 보이지 않는다`() {
        val events = on(t("09:00")) + listOf(
            resumed(t("09:00"), "a"),
            ScreenOff(t("09:10")),
            paused(t("09:10"), "a"),
            resumed(t("09:11"), "b", "First"),
            paused(t("09:11"), "b", "Second"),
            stopped(t("09:11"), "b", "First"),
            ScreenOn(t("09:20")),
        )
        assertEquals(UsageSnapshot(minutes(10), emptySet()), replay(events, t("09:30")))
    }
}
