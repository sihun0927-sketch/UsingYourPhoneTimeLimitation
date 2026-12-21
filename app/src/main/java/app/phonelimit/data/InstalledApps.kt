package app.phonelimit.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.text.Collator
import java.util.Locale

data class AppInfo(val pkg: String, val label: String)

/** 이 폰에 설치된 앱. */
class InstalledApps(context: Context) {
    private val packages = context.applicationContext.packageManager

    /** 앱 목록에서 열 수 있는 앱을 이름순으로 돌려준다. */
    fun launchable(): List<AppInfo> =
        packages.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            PackageManager.ResolveInfoFlags.of(0),
        ).map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .map { AppInfo(it.packageName, it.loadLabel(packages).toString()) }
            .sortedWith(compareBy(Collator.getInstance(Locale.KOREAN)) { it.label })
}
