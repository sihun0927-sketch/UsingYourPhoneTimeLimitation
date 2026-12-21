package app.phonelimit.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** 설계 6.4의 표를 그대로 단언한다. */
class AppClassifierTest {
    private val classifier = AppClassifier(
        SystemRoles(alwaysExempt = setOf("dialer"), home = setOf("launcher"), uncounted = setOf("self", "systemui")),
    )

    private fun check(pkg: String, exempt: Set<String>, counts: Boolean, blocks: Boolean) {
        assertEquals("$pkg counts", counts, classifier.counts(pkg, exempt))
        assertEquals("$pkg blocks", blocks, classifier.blocks(pkg, exempt))
    }

    @Test
    fun `일반 앱은 세고 막는다`() = check("game", emptySet(), counts = true, blocks = true)

    @Test
    fun `예외 앱은 세지도 막지도 않는다`() = check("maps", setOf("maps"), counts = false, blocks = false)

    @Test
    fun `전화는 고르지 않아도 예외 앱이다`() = check("dialer", emptySet(), counts = false, blocks = false)

    @Test
    fun `홈 화면은 세지만 막지 않는다`() = check("launcher", emptySet(), counts = true, blocks = false)

    @Test
    fun `이 앱 자신과 시스템 화면은 세지도 막지도 않는다`() {
        check("self", emptySet(), counts = false, blocks = false)
        check("systemui", emptySet(), counts = false, blocks = false)
    }

    @Test
    fun `설치되지 않은 패키지가 예외 앱에 있어도 동작한다`() {
        check("gone", setOf("gone"), counts = false, blocks = false)
        check("game", setOf("gone"), counts = true, blocks = true)
    }
}
