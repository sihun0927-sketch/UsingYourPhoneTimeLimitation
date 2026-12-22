package app.phonelimit.core

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockRulesTest {
    private val classifier = AppClassifier(
        SystemRoles(alwaysExempt = setOf("dialer"), home = setOf("launcher"), uncounted = setOf("self", "systemui")),
    )

    private val now = Instant.parse("2026-12-20T03:00:00Z")

    private fun open(pkg: String) = VisibleApp(pkg, null)

    /** 일시정지된 지 [millis]밀리초 된 앱. */
    private fun pausedFor(millis: Long, pkg: String) = VisibleApp(pkg, now.minusMillis(millis))

    private fun covers(vararg visible: VisibleApp, blocked: Boolean = true, exempt: Set<String> = emptySet()) =
        BlockRules.shouldCover(blocked, visible.toSet(), exempt, classifier)

    private fun pushes(vararg visible: VisibleApp, blocked: Boolean = true, exempt: Set<String> = emptySet()) =
        BlockRules.appsToPushOut(blocked, visible.toSet(), exempt, classifier, now).map { it.pkg }

    private fun due(remainingMinutes: Long, fired: Set<Int>) =
        BlockRules.dueWarning(Duration.ofMinutes(remainingMinutes), fired)

    @Test
    fun `사용 시간이 일일 한도 이상이면 차단이다`() {
        val limit = Duration.ofHours(3)
        assertFalse(BlockRules.isBlocked(limit.minusSeconds(1), limit))
        assertTrue(BlockRules.isBlocked(limit, limit))
        assertTrue(BlockRules.isBlocked(limit.plusSeconds(1), limit))
    }

    @Test
    fun `차단 중에는 일반 앱만 덮는다`() {
        assertTrue(covers(open("game")))
        assertFalse(covers(open("maps"), exempt = setOf("maps")))
        assertFalse(covers(open("dialer")))
        assertFalse(covers(open("launcher")))
        assertFalse(covers(open("self")))
        assertFalse(covers(open("systemui")))
    }

    @Test
    fun `보이는 앱이 없거나 차단이 아니면 덮지 않는다`() {
        assertFalse(covers())
        assertFalse(covers(open("game"), blocked = false))
    }

    @Test
    fun `차단 중에 일반 앱이 재개되어 있으면 다른 앱이 함께 보여도 덮고 밀어내지 않는다`() {
        assertTrue(covers(open("maps"), open("game"), exempt = setOf("maps")))
        assertTrue(covers(open("game"), pausedFor(60_000, "youtube")))
        assertEquals(emptyList<String>(), pushes(open("game"), pausedFor(60_000, "youtube")))
    }

    @Test
    fun `차단 중에 일반 앱이 일시정지된 화면으로만 보이면 덮지 않고 밀어낸다`() {
        assertFalse(covers(open("launcher"), pausedFor(3_000, "youtube")))
        assertEquals(listOf("youtube"), pushes(open("launcher"), pausedFor(3_000, "youtube")))
        assertFalse(covers(open("dialer"), pausedFor(3_000, "youtube")))
        assertEquals(listOf("youtube"), pushes(open("dialer"), pausedFor(3_000, "youtube")))
    }

    @Test
    fun `일시정지된 지 3초가 되기 전에는 밀어내지 않는다`() {
        assertEquals(emptyList<String>(), pushes(open("launcher"), pausedFor(2_999, "youtube")))
    }

    @Test
    fun `차단 중에 예외 앱과 홈 화면만 보이면 덮지도 밀어내지도 않는다`() {
        val visible = arrayOf(open("launcher"), pausedFor(60_000, "maps"), pausedFor(60_000, "dialer"), pausedFor(60_000, "self"))
        assertFalse(covers(*visible, exempt = setOf("maps")))
        assertEquals(emptyList<String>(), pushes(*visible, exempt = setOf("maps")))
        assertEquals(emptyList<String>(), pushes(open("dialer"), pausedFor(60_000, "launcher")))
    }

    @Test
    fun `차단이 아니면 밀어내지 않는다`() {
        assertEquals(emptyList<String>(), pushes(open("launcher"), pausedFor(60_000, "youtube"), blocked = false))
    }

    @Test
    fun `사전 경고는 30분과 5분에 한 번씩 낸다`() {
        assertNull(due(31, emptySet()))
        assertEquals(WarningDue(30, setOf(30)), due(30, emptySet()))
        assertNull(due(29, setOf(30)))
        assertEquals(WarningDue(5, setOf(30, 5)), due(5, setOf(30)))
        assertNull(due(4, setOf(30, 5)))
    }

    @Test
    fun `이미 더 적게 남았으면 가장 가까운 사전 경고 하나만 낸다`() {
        assertEquals(WarningDue(5, setOf(30, 5)), due(3, emptySet()))
        assertNull(due(3, setOf(30, 5)))
    }

    @Test
    fun `남은 시간이 없으면 사전 경고를 내지 않는다`() {
        assertNull(due(0, emptySet()))
        assertNull(due(-1, emptySet()))
    }

    @Test
    fun `사전 경고는 남은 시간이 시점보다 1초라도 많으면 내지 않는다`() {
        assertNull(BlockRules.dueWarning(Duration.ofMinutes(30).plusSeconds(1), emptySet()))
        assertNull(BlockRules.dueWarning(Duration.ofMinutes(5).plusSeconds(1), setOf(30)))
    }
}
