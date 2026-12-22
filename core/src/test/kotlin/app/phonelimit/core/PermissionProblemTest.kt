package app.phonelimit.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PermissionProblemTest {
    private fun problem(
        usageAccess: Boolean = true,
        overlay: Boolean = true,
        pip: Boolean = true,
        notifications: Boolean = true,
    ) = PermissionProblem.of(usageAccess, overlay, pip, notifications)

    @Test
    fun `필수 권한이 모두 켜져 있으면 문제가 없다`() {
        assertNull(problem())
    }

    @Test
    fun `하나만 꺼지면 그 권한의 문제다`() {
        assertEquals(PermissionProblem.USAGE_ACCESS, problem(usageAccess = false))
        assertEquals(PermissionProblem.OVERLAY, problem(overlay = false))
        assertEquals(PermissionProblem.PIP, problem(pip = false))
        assertEquals(PermissionProblem.NOTIFICATIONS, problem(notifications = false))
    }

    @Test
    fun `여러 개가 꺼지면 사용 정보 접근, 다른 앱 위에 표시, PiP 허용, 알림 순으로 앞선 하나만 고른다`() {
        assertEquals(
            PermissionProblem.USAGE_ACCESS,
            problem(usageAccess = false, overlay = false, pip = false, notifications = false),
        )
        assertEquals(PermissionProblem.USAGE_ACCESS, problem(usageAccess = false, overlay = false))
        assertEquals(PermissionProblem.USAGE_ACCESS, problem(usageAccess = false, pip = false))
        assertEquals(PermissionProblem.USAGE_ACCESS, problem(usageAccess = false, notifications = false))
        assertEquals(PermissionProblem.OVERLAY, problem(overlay = false, pip = false))
        assertEquals(PermissionProblem.OVERLAY, problem(overlay = false, notifications = false))
        assertEquals(PermissionProblem.PIP, problem(pip = false, notifications = false))
    }
}
