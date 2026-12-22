package app.phonelimit.core

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LimitLoopTest {
    private val day = UsageDay.at(Instant.parse("2026-12-20T03:00:00Z"), ZoneId.of("Asia/Seoul"))
    private val normal = EngineState(
        day = day,
        usage = Duration.ofHours(1),
        limit = Duration.ofHours(3),
        remaining = Duration.ofHours(2),
        blocked = false,
        cover = false,
        pushOut = false,
        warningMinutes = null,
        measuring = true,
    )
    // 한도감소변경 직후에는 남은 시간이 시점보다 짧을 수 있다.
    private val warning = normal.copy(remaining = Duration.ofMinutes(20), warningMinutes = 30)
    private val covering = normal.copy(remaining = Duration.ZERO, blocked = true, cover = true)

    private val screenOn = MutableStateFlow(true)
    private val effects = RecordingEffects()

    private fun TestScope.start(judge: FakeJudge, scope: CoroutineScope = backgroundScope): LimitLoop =
        LimitLoop(scope, StandardTestDispatcher(testScheduler), effects, null, judge::judge).also {
            it.start(screenOn)
            runCurrent()
        }

    /** 다음 판단까지 시간을 보낸다. */
    private fun TestScope.nextJudgement() {
        advanceTimeBy(Config.POLL_INTERVAL_MS)
        runCurrent()
    }

    @Test
    fun `화면이 켜진 동안 정해진 주기마다 판단한다`() = runTest {
        val judge = FakeJudge(normal)
        start(judge)
        assertEquals(1, judge.calls)
        advanceTimeBy(Config.POLL_INTERVAL_MS)
        assertEquals(1, judge.calls)
        runCurrent()
        assertEquals(2, judge.calls)
        nextJudgement()
        assertEquals(3, judge.calls)
    }

    @Test
    fun `화면이 꺼지면 반복을 멈추고 차단 화면을 내린다`() = runTest {
        val judge = FakeJudge(covering)
        start(judge)
        effects.log.clear()
        screenOn.value = false
        runCurrent()
        assertEquals(listOf("내리기"), effects.log)
        advanceTimeBy(10 * Config.POLL_INTERVAL_MS)
        assertEquals(1, judge.calls)
        assertEquals(listOf("내리기"), effects.log)
    }

    @Test
    fun `화면이 다시 켜지면 바로 판단한다`() = runTest {
        screenOn.value = false
        val judge = FakeJudge(normal)
        start(judge)
        assertEquals(0, judge.calls)
        screenOn.value = true
        runCurrent()
        assertEquals(1, judge.calls)
    }

    @Test
    fun `판단 도중에 화면이 꺼져도 그 결과의 사전 경고까지 낸다`() = runTest {
        val judge = FakeJudge(warning, takesMillis = 500)
        val loop = start(judge)
        screenOn.value = false
        runCurrent()
        assertEquals(emptyList<String>(), effects.log)
        advanceTimeBy(10 * Config.POLL_INTERVAL_MS)
        assertEquals(listOf("상시 알림 PT20M", "내리기", "사전 경고 PT20M", "안내 거두기", "내리기"), effects.log)
        assertEquals(warning, loop.state.value)
        assertEquals(1, judge.calls)
    }

    @Test
    fun `사전 경고는 결과에 있을 때만 결과 하나에 한 번 낸다`() = runTest {
        start(FakeJudge(normal, warning, normal))
        assertEquals(emptyList<String>(), effects.warnings())
        nextJudgement()
        assertEquals(listOf("사전 경고 PT20M"), effects.warnings())
        nextJudgement()
        assertEquals(listOf("사전 경고 PT20M"), effects.warnings())
    }

    @Test
    fun `덮어야 하고 덮을 권한이 있으면 차단 화면을 올린다`() = runTest {
        start(FakeJudge(covering))
        // 사용일은 다음 날 현지 시각 4시에 끝난다.
        assertEquals(listOf("올리기 2026-12-20T19:00:00Z"), effects.overlay())
    }

    @Test
    fun `덮을 필요가 없거나 덮을 권한이 없으면 차단 화면을 내린다`() = runTest {
        start(FakeJudge(covering.copy(cover = false), covering))
        assertEquals(listOf("내리기"), effects.overlay())
        effects.canOverlay = false
        nextJudgement()
        assertEquals(listOf("내리기", "내리기"), effects.overlay())
    }

    @Test
    fun `밀어내라는 결과마다 한 번 밀어내고 차단 화면은 올리지 않는다`() = runTest {
        val pushing = covering.copy(cover = false, pushOut = true)
        start(FakeJudge(pushing, covering.copy(cover = false), pushing))
        assertEquals(1, effects.log.count { it == "밀어내기" })
        nextJudgement()
        assertEquals(1, effects.log.count { it == "밀어내기" })
        nextJudgement()
        assertEquals(2, effects.log.count { it == "밀어내기" })
        assertEquals(List(3) { "내리기" }, effects.overlay())
    }

    @Test
    fun `다른 앱 위에 표시할 권한이 없으면 밀어내지 않는다`() = runTest {
        effects.canOverlay = false
        start(FakeJudge(covering.copy(cover = false, pushOut = true)))
        assertEquals(0, effects.log.count { it == "밀어내기" })
    }

    @Test
    fun `PiP 허용이 꺼져 있으면 밀어내지 않고 덮지도 않으며 다시 켜지면 밀어낸다`() = runTest {
        effects.canPip = false
        start(FakeJudge(covering.copy(cover = false, pushOut = true)))
        assertEquals(0, effects.log.count { it == "밀어내기" })
        assertEquals(listOf("내리기"), effects.overlay())
        effects.canPip = true
        nextJudgement()
        assertEquals(1, effects.log.count { it == "밀어내기" })
    }

    @Test
    fun `PiP 허용이 꺼져 있어도 덮어야 하면 차단 화면을 올린다`() = runTest {
        effects.canPip = false
        start(FakeJudge(covering))
        assertEquals(listOf("올리기 2026-12-20T19:00:00Z"), effects.overlay())
    }

    @Test
    fun `PiP 허용이 꺼진 순간에도 권한 안내를 한 번 띄우고 돌아오면 거둔다`() = runTest {
        start(FakeJudge(normal))
        effects.canPip = false
        nextJudgement()
        nextJudgement()
        assertEquals(listOf("안내 거두기", "안내 띄우기 PIP"), effects.guides())
        effects.canPip = true
        nextJudgement()
        nextJudgement()
        assertEquals(listOf("안내 거두기", "안내 띄우기 PIP", "안내 거두기"), effects.guides())
    }

    @Test
    fun `기기 관리자가 꺼진 순간에도 권한 안내를 한 번 띄우고 돌아오면 거둔다`() = runTest {
        start(FakeJudge(normal))
        effects.deviceAdmin = false
        nextJudgement()
        nextJudgement()
        assertEquals(listOf("안내 거두기", "안내 띄우기 DEVICE_ADMIN"), effects.guides())
        effects.deviceAdmin = true
        nextJudgement()
        nextJudgement()
        assertEquals(listOf("안내 거두기", "안내 띄우기 DEVICE_ADMIN", "안내 거두기"), effects.guides())
    }

    @Test
    fun `기기 관리자가 꺼져 있어도 덮고 밀어낸다`() = runTest {
        effects.deviceAdmin = false
        start(FakeJudge(covering, covering.copy(cover = false, pushOut = true)))
        assertEquals(listOf("올리기 2026-12-20T19:00:00Z"), effects.overlay())
        nextJudgement()
        assertEquals(1, effects.log.count { it == "밀어내기" })
    }

    @Test
    fun `측정이 멈춘 순간 권한 안내를 한 번 띄우고 돌아오면 거둔다`() = runTest {
        val stopped = normal.copy(measuring = false)
        start(FakeJudge(normal, stopped, stopped, normal, normal))
        // 앞서 떠 있던 안내가 남아 있을 수 있어 첫 판단에서도 거둔다.
        assertEquals(listOf("안내 거두기"), effects.guides())
        nextJudgement()
        assertEquals(listOf("안내 거두기", "안내 띄우기 USAGE_ACCESS"), effects.guides())
        nextJudgement()
        assertEquals(listOf("안내 거두기", "안내 띄우기 USAGE_ACCESS"), effects.guides())
        nextJudgement()
        nextJudgement()
        assertEquals(listOf("안내 거두기", "안내 띄우기 USAGE_ACCESS", "안내 거두기"), effects.guides())
    }

    @Test
    fun `덮을 권한이 꺼진 순간에도 권한 안내를 한 번 띄우고 돌아오면 거둔다`() = runTest {
        effects.canOverlay = false
        start(FakeJudge(normal))
        nextJudgement()
        assertEquals(listOf("안내 띄우기 OVERLAY"), effects.guides())
        effects.canOverlay = true
        nextJudgement()
        nextJudgement()
        assertEquals(listOf("안내 띄우기 OVERLAY", "안내 거두기"), effects.guides())
    }

    @Test
    fun `문제의 종류가 바뀌면 권한 안내를 거두지 않고 한 번 다시 띄운다`() = runTest {
        val stopped = normal.copy(measuring = false)
        effects.canOverlay = false
        // 두 권한이 꺼져 있다가 사용 정보 접근만 돌아오고, 다시 꺼진다.
        start(FakeJudge(stopped, normal, normal, stopped, stopped))
        assertEquals(listOf("안내 띄우기 USAGE_ACCESS"), effects.guides())
        nextJudgement()
        nextJudgement()
        assertEquals(listOf("안내 띄우기 USAGE_ACCESS", "안내 띄우기 OVERLAY"), effects.guides())
        nextJudgement()
        nextJudgement()
        assertEquals(
            listOf("안내 띄우기 USAGE_ACCESS", "안내 띄우기 OVERLAY", "안내 띄우기 USAGE_ACCESS"),
            effects.guides(),
        )
    }

    @Test
    fun `첫 설정 전이면 차단 화면을 내리고 마지막 판단은 null이다`() = runTest {
        val loop = start(FakeJudge(covering, null))
        assertEquals(covering, loop.state.value)
        effects.log.clear()
        nextJudgement()
        assertNull(loop.state.value)
        assertEquals(listOf("상시 알림 null", "내리기"), effects.log)
    }

    @Test
    fun `첫 판단이 나오기 전의 마지막 판단은 넘겨받은 것이다`() = runTest {
        val loop = LimitLoop(backgroundScope, StandardTestDispatcher(testScheduler), effects, covering) { normal }
        loop.start(screenOn)
        assertEquals(covering, loop.state.value)
        runCurrent()
        assertEquals(normal, loop.state.value)
    }

    @Test
    fun `판단할 때마다 그때의 시각을 준다`() = runTest {
        val judge = FakeJudge(normal)
        val beforeFirst = Instant.now()
        start(judge)
        val afterFirst = Instant.now()
        while (Instant.now() <= afterFirst) Thread.onSpinWait()
        nextJudgement()
        assertEquals(2, judge.times.size)
        assertTrue(judge.times[0] in beforeFirst..afterFirst)
        assertTrue(judge.times[1] in afterFirst..Instant.now())
        assertTrue(judge.times[1] > afterFirst)
    }

    @Test
    fun `덮어야 하는 동안 판단마다 차단 화면을 올리고 화면을 껐다 켜도 다시 올린다`() = runTest {
        val show = "올리기 2026-12-20T19:00:00Z"
        start(FakeJudge(covering))
        nextJudgement()
        assertEquals(listOf(show, show), effects.overlay())
        screenOn.value = false
        runCurrent()
        screenOn.value = true
        runCurrent()
        assertEquals(listOf(show, show, "내리기", show), effects.overlay())
    }

    @Test
    fun `권한이 모자란 채 화면을 껐다 켜도 권한 안내를 다시 띄우지 않는다`() = runTest {
        start(FakeJudge(normal.copy(measuring = false)))
        screenOn.value = false
        runCurrent()
        screenOn.value = true
        runCurrent()
        assertEquals(listOf("안내 띄우기 USAGE_ACCESS"), effects.guides())
    }

    @Test
    fun `범위가 끝난 뒤에는 효과를 내지 않는다`() = runTest {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val judge = FakeJudge(warning, takesMillis = 500)
        val loop = start(judge, scope)
        scope.cancel()
        advanceTimeBy(10 * Config.POLL_INTERVAL_MS)
        assertEquals(emptyList<String>(), effects.log)
        assertNull(loop.state.value)
        assertEquals(1, judge.calls)
    }

    @Test
    fun `판단 도중에 화면이 꺼졌다 켜져도 판단이 겹쳐 돌지 않는다`() = runTest {
        val judge = FakeJudge(normal, takesMillis = 500)
        start(judge)
        screenOn.value = false
        runCurrent()
        screenOn.value = true
        runCurrent()
        assertEquals(1, judge.calls)
        advanceTimeBy(501)
        assertEquals(2, judge.calls)
        assertEquals(1, judge.maxRunning)
    }

    @Test
    fun `판단은 받은 디스패처에서 하고 효과는 받은 범위에서 낸다`() = runTest {
        val dispatcher = MarkingDispatcher(StandardTestDispatcher(testScheduler))
        val judgedOnDispatcher = mutableListOf<Boolean>()
        val effectsOnDispatcher = mutableListOf<Boolean>()
        effects.onEffect = { effectsOnDispatcher += dispatcher.running }
        val loop = LimitLoop(backgroundScope, dispatcher, effects, null) {
            judgedOnDispatcher += dispatcher.running
            warning
        }
        loop.start(screenOn)
        runCurrent()
        assertEquals(listOf(true), judgedOnDispatcher)
        assertEquals(List(4) { false }, effectsOnDispatcher)
    }
}

/** 정해 둔 결과를 차례로 돌려주고, 다 쓰면 마지막 것을 되풀이한다. */
private class FakeJudge(private vararg val results: EngineState?, private val takesMillis: Long = 0) {
    val times = mutableListOf<Instant>()
    val calls get() = times.size
    var maxRunning = 0
        private set
    private var running = 0

    suspend fun judge(now: Instant): EngineState? {
        val result = results[minOf(calls, results.lastIndex)]
        times += now
        running++
        maxRunning = maxOf(maxRunning, running)
        try {
            delay(takesMillis)
        } finally {
            running--
        }
        return result
    }
}

/** 맡은 일을 돌리는 동안 [running]이 참이다. */
private class MarkingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
    var running = false
        private set

    override fun dispatch(context: CoroutineContext, block: Runnable) = delegate.dispatch(context) {
        running = true
        try {
            block.run()
        } finally {
            running = false
        }
    }
}

/** 받은 효과를 순서대로 적는다. */
private class RecordingEffects : Effects {
    val log = mutableListOf<String>()
    var canOverlay = true
    var canPip = true
    var deviceAdmin = true
    var onEffect: () -> Unit = {}

    fun warnings() = log.filter { it.startsWith("사전 경고") }
    fun overlay() = log.filter { it.startsWith("올리기") || it == "내리기" }
    fun guides() = log.filter { it.startsWith("안내") }

    override fun updateOngoing(state: EngineState?) = record("상시 알림 ${state?.remaining}")
    override fun warn(remaining: Duration) = record("사전 경고 $remaining")
    override fun showOverlay(resetAt: Instant) = record("올리기 $resetAt")
    override fun hideOverlay() = record("내리기")
    override fun pushOutPip() = record("밀어내기")
    override fun showPermissionGuide(problem: PermissionProblem) = record("안내 띄우기 $problem")
    override fun hidePermissionGuide() = record("안내 거두기")
    override fun canOverlay(): Boolean = canOverlay
    override fun canPip(): Boolean = canPip
    override fun isDeviceAdmin(): Boolean = deviceAdmin

    private fun record(effect: String) {
        onEffect()
        log += effect
    }
}
