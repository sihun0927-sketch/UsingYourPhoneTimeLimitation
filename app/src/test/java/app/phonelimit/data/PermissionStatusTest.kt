package app.phonelimit.data

import app.phonelimit.core.PermissionProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PermissionStatusTest {
    private val allOn =
        PermissionStatus(
            usageAccess = true,
            overlay = true,
            pip = true,
            notifications = true,
            deviceAdmin = true,
            battery = true,
        )

    @Test
    fun `필수 권한이 꺼지면 그 권한의 문제가 된다`() {
        assertEquals(PermissionProblem.USAGE_ACCESS, allOn.copy(usageAccess = false).problem)
        assertEquals(PermissionProblem.OVERLAY, allOn.copy(overlay = false).problem)
        assertEquals(PermissionProblem.PIP, allOn.copy(pip = false).problem)
        assertEquals(PermissionProblem.NOTIFICATIONS, allOn.copy(notifications = false).problem)
        assertEquals(PermissionProblem.DEVICE_ADMIN, allOn.copy(deviceAdmin = false).problem)
    }

    @Test
    fun `필수 권한이 모두 켜져 있으면 배터리 최적화 제외가 꺼져 있어도 문제가 없다`() {
        assertNull(allOn.copy(battery = false).problem)
    }
}
