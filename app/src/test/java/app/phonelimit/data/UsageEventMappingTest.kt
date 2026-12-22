package app.phonelimit.data

import app.phonelimit.core.AppPaused
import app.phonelimit.core.AppResumed
import app.phonelimit.core.AppStopped
import app.phonelimit.core.DeviceShutdown
import app.phonelimit.core.KeyguardHidden
import app.phonelimit.core.KeyguardShown
import app.phonelimit.core.ScreenOff
import app.phonelimit.core.ScreenOn
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsageEventMappingTest {
    private val t = 1_766_200_000_000L
    private val at = Instant.ofEpochMilli(t)

    @Test
    fun `앱 전환 이벤트는 패키지와 클래스 이름과 함께 옮긴다`() {
        assertEquals(AppResumed(at, "a", "a.Main"), UsageEventMapping.map(1, t, "a", "a.Main"))
        assertEquals(AppPaused(at, "a", "a.Main"), UsageEventMapping.map(2, t, "a", "a.Main"))
        assertEquals(AppStopped(at, "a", "a.Main"), UsageEventMapping.map(23, t, "a", "a.Main"))
    }

    @Test
    fun `화면 켜짐과 꺼짐은 패키지 이름 없이 옮긴다`() {
        assertEquals(ScreenOn(at), UsageEventMapping.map(15, t, null, null))
        assertEquals(ScreenOff(at), UsageEventMapping.map(16, t, null, null))
    }

    @Test
    fun `잠금화면 표시와 해제를 옮긴다`() {
        assertEquals(KeyguardShown(at), UsageEventMapping.map(17, t, null, null))
        assertEquals(KeyguardHidden(at), UsageEventMapping.map(18, t, null, null))
    }

    @Test
    fun `기기 종료를 옮긴다`() {
        assertEquals(DeviceShutdown(at), UsageEventMapping.map(26, t, null, null))
    }

    @Test
    fun `쓰지 않는 종류의 이벤트는 버린다`() {
        assertNull(UsageEventMapping.map(7, t, "a", "a.Main"))
    }

    @Test
    fun `앱 이벤트의 클래스 이름이 없어도 버리지 않는다`() {
        assertEquals(AppResumed(at, "a", ""), UsageEventMapping.map(1, t, "a", null))
    }

    @Test
    fun `앱 이벤트인데 패키지 이름이 없으면 버린다`() {
        assertNull(UsageEventMapping.map(1, t, null, null))
        assertNull(UsageEventMapping.map(2, t, null, null))
        assertNull(UsageEventMapping.map(23, t, null, null))
    }
}
