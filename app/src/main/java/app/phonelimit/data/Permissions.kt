package app.phonelimit.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import app.phonelimit.core.PermissionProblem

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

    fun canNotify(c: Context): Boolean =
        c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun ignoresBatteryOptimizations(c: Context): Boolean =
        c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    /** 네 권한이 지금 켜져 있는지 한 번에 읽는다. */
    fun status(c: Context): PermissionStatus = PermissionStatus(
        usageAccess = hasUsageAccess(c),
        overlay = canOverlay(c),
        notifications = canNotify(c),
        battery = ignoresBatteryOptimizations(c),
    )

    /** 꺼진 권한을 켜는 설정 화면. */
    fun permissionIntent(c: Context, problem: PermissionProblem): Intent = when (problem) {
        PermissionProblem.USAGE_ACCESS -> usageAccessIntent(c)
        PermissionProblem.OVERLAY -> overlayIntent(c)
        PermissionProblem.NOTIFICATIONS -> notificationSettingsIntent(c)
    }

    /** 이 앱의 항목을 바로 연다. 그 화면이 없는 기기에서는 전체 목록을 연다. */
    fun usageAccessIntent(c: Context): Intent {
        val direct = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, packageUri(c))
        return if (direct.resolveActivity(c.packageManager) != null) {
            direct
        } else {
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        }
    }

    fun overlayIntent(c: Context): Intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri(c))

    fun notificationSettingsIntent(c: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)

    // 스토어에 올리지 않으므로 스토어 정책 경고는 해당하지 않는다.
    @SuppressLint("BatteryLife")
    fun batteryIntent(c: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri(c))

    private fun packageUri(c: Context): Uri = Uri.fromParts("package", c.packageName, null)
}
