package app.phonelimit.core

import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockRulesTest {
    private val classifier = AppClassifier(
        SystemRoles(alwaysExempt = setOf("dialer"), home = setOf("launcher"), uncounted = setOf("self", "systemui")),
    )

    private fun covers(foreground: String?, blocked: Boolean = true, exempt: Set<String> = emptySet()) =
        BlockRules.shouldCover(blocked, foreground, exempt, classifier)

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
        assertTrue(covers("game"))
        assertFalse(covers("maps", exempt = setOf("maps")))
        assertFalse(covers("dialer"))
        assertFalse(covers("launcher"))
        assertFalse(covers("self"))
        assertFalse(covers("systemui"))
    }

    @Test
    fun `현재 앱이 없거나 차단이 아니면 덮지 않는다`() {
        assertFalse(covers(null))
        assertFalse(covers("game", blocked = false))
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
