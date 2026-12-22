package app.phonelimit.text

import app.phonelimit.core.PermissionProblem
import org.junit.Assert.assertEquals
import org.junit.Test

class PermissionTextTest {
    @Test
    fun `꺼진 권한에 따라 다른 문구를 보여 준다`() {
        assertEquals("측정이 멈췄습니다", PermissionProblem.USAGE_ACCESS.message)
        assertEquals("차단 화면을 띄울 수 없습니다", PermissionProblem.OVERLAY.message)
        assertEquals("PiP 화면을 밀어낼 수 없습니다", PermissionProblem.PIP.message)
        assertEquals("사전 경고를 보낼 수 없습니다", PermissionProblem.NOTIFICATIONS.message)
        assertEquals("강제 중지를 막을 수 없습니다", PermissionProblem.DEVICE_ADMIN.message)
    }
}
