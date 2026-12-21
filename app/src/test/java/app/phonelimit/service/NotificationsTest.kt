package app.phonelimit.service

import app.phonelimit.core.PermissionProblem
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationsTest {
    @Test
    fun `권한 안내 알림은 문제의 종류를 알리고 권한을 켜 달라고 한다`() {
        assertEquals(
            "측정이 멈췄습니다. 눌러서 권한을 다시 켜 주세요",
            Notifications.permissionText(PermissionProblem.USAGE_ACCESS),
        )
        assertEquals(
            "차단 화면을 띄울 수 없습니다. 눌러서 권한을 다시 켜 주세요",
            Notifications.permissionText(PermissionProblem.OVERLAY),
        )
    }
}
