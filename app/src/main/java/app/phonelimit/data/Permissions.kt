package app.phonelimit.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import app.phonelimit.core.PermissionProblem
import app.phonelimit.text.DEVICE_ADMIN_REASON

// 시스템 설정이 받는 동작이지만 `Settings`가 상수로 공개하지 않는다.
private const val ACTION_PICTURE_IN_PICTURE_SETTINGS = "android.settings.PICTURE_IN_PICTURE_SETTINGS"

/** 꺼진 권한을 켜는 설정 화면의 동작. */
internal val PermissionProblem.settingsAction: String
    get() = when (this) {
        PermissionProblem.USAGE_ACCESS -> Settings.ACTION_USAGE_ACCESS_SETTINGS
        PermissionProblem.OVERLAY -> Settings.ACTION_MANAGE_OVERLAY_PERMISSION
        PermissionProblem.PIP -> ACTION_PICTURE_IN_PICTURE_SETTINGS
        PermissionProblem.NOTIFICATIONS -> Settings.ACTION_APP_NOTIFICATION_SETTINGS
        PermissionProblem.DEVICE_ADMIN -> DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN
    }

object Permissions {
    fun hasUsageAccess(c: Context): Boolean {
        val mode = c.getSystemService(AppOpsManager::class.java).checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            c.packageName,
        )
        // 설정에서 한 번도 바꾸지 않았으면 MODE_DEFAULT이고, 그때는 권한 자체의 허용 여부를 따른다.
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            c.checkSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    fun canOverlay(c: Context): Boolean = Settings.canDrawOverlays(c)

    /**
     * 이 앱이 PiP 화면이 될 수 있는지. 설정에서 한 번도 바꾸지 않았으면 `MODE_ALLOWED`로 읽힌다.
     * `MODE_DEFAULT`로 바뀌어 있으면 PiP 화면이 되지 못하므로 꺼진 것으로 본다.
     */
    fun canPip(c: Context): Boolean =
        c.getSystemService(AppOpsManager::class.java).checkOpNoThrow(
            AppOpsManager.OPSTR_PICTURE_IN_PICTURE,
            Process.myUid(),
            c.packageName,
        ) == AppOpsManager.MODE_ALLOWED

    fun canNotify(c: Context): Boolean =
        c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun isDeviceAdmin(c: Context): Boolean =
        c.getSystemService(DevicePolicyManager::class.java).isAdminActive(deviceAdmin(c))

    fun ignoresBatteryOptimizations(c: Context): Boolean =
        c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    /** 권한들이 지금 켜져 있는지 한 번에 읽는다. */
    fun status(c: Context): PermissionStatus = PermissionStatus(
        usageAccess = hasUsageAccess(c),
        overlay = canOverlay(c),
        pip = canPip(c),
        notifications = canNotify(c),
        deviceAdmin = isDeviceAdmin(c),
        battery = ignoresBatteryOptimizations(c),
    )

    /** 꺼진 권한을 켜는 설정 화면. 기기 관리자의 화면은 액티비티에서만 열 수 있다. */
    fun permissionIntent(c: Context, problem: PermissionProblem): Intent {
        val action = problem.settingsAction
        return when (problem) {
            PermissionProblem.USAGE_ACCESS, PermissionProblem.PIP -> appOrListIntent(c, action)
            PermissionProblem.OVERLAY -> Intent(action, packageUri(c))
            PermissionProblem.NOTIFICATIONS -> Intent(action).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
            PermissionProblem.DEVICE_ADMIN -> Intent(action)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, deviceAdmin(c))
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, DEVICE_ADMIN_REASON)
        }
    }

    /** 이 앱의 항목을 바로 연다. 그 화면이 없는 기기에서는 전체 목록을 연다. */
    private fun appOrListIntent(c: Context, action: String): Intent {
        val direct = Intent(action, packageUri(c))
        return if (direct.resolveActivity(c.packageManager) != null) direct else Intent(action)
    }

    // 스토어에 올리지 않으므로 스토어 정책 경고는 해당하지 않는다.
    @SuppressLint("BatteryLife")
    fun batteryIntent(c: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri(c))

    private fun deviceAdmin(c: Context) = ComponentName(c, DeviceAdmin::class.java)

    private fun packageUri(c: Context): Uri = Uri.fromParts("package", c.packageName, null)
}
