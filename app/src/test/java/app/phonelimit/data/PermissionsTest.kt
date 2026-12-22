package app.phonelimit.data

import app.phonelimit.core.PermissionProblem
import org.junit.Assert.assertEquals
import org.junit.Test

class PermissionsTest {
    @Test
    fun `꺼진 권한마다 그 권한을 켜는 설정 화면을 연다`() {
        assertEquals("android.settings.USAGE_ACCESS_SETTINGS", PermissionProblem.USAGE_ACCESS.settingsAction)
        assertEquals("android.settings.action.MANAGE_OVERLAY_PERMISSION", PermissionProblem.OVERLAY.settingsAction)
        assertEquals("android.settings.PICTURE_IN_PICTURE_SETTINGS", PermissionProblem.PIP.settingsAction)
        assertEquals("android.settings.APP_NOTIFICATION_SETTINGS", PermissionProblem.NOTIFICATIONS.settingsAction)
        assertEquals("android.app.action.ADD_DEVICE_ADMIN", PermissionProblem.DEVICE_ADMIN.settingsAction)
    }
}
