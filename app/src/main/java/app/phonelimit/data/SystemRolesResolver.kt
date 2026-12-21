package app.phonelimit.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Process
import android.provider.AlarmClock
import android.provider.Settings
import android.telecom.InCallService
import android.telecom.TelecomManager
import app.phonelimit.core.SystemRoles

/** 역할별 패키지 이름을 실행 시점에 기기에서 알아낸다. */
class SystemRolesResolver(context: Context) {
    private val context = context.applicationContext
    private val packages = this.context.packageManager

    fun resolve(): SystemRoles = SystemRoles(
        alwaysExempt = buildSet {
            context.getSystemService(TelecomManager::class.java).defaultDialerPackage?.let(::add)
            addAll(inCallApps())
            addAll(defaultHandlers(Intent(Settings.ACTION_SETTINGS)))
            EMERGENCY_ACTIONS.forEach { addAll(systemHandlers(Intent(it))) }
        },
        home = defaultHandlers(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)),
        uncounted = buildSet {
            add(context.packageName)
            add(SYSTEM_UI)
            addAll(systemHandlers(installIntent()))
            addAll(systemHandlers(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", context.packageName, null))))
            addAll(systemHandlers(Intent(REQUEST_PERMISSIONS)))
            addAll(handlers(Intent(AlarmClock.ACTION_SHOW_ALARMS)))
        },
    )

    /**
     * 통화 화면을 가진 시스템 앱. 통화 화면이 기본 전화 앱과 다른 패키지인 기기가 있다.
     * 통화 상태만 듣는 앱(비서, 검색 등)도 같은 서비스를 구현하므로, 화면이 있다고 선언한 것만 고른다.
     * 블루투스는 화면이 없지만 항상 예외로 둔다(이슈 #8에서 본인이 정했다).
     */
    private fun inCallApps(): Set<String> =
        packages.queryIntentServices(
            Intent(InCallService.SERVICE_INTERFACE),
            PackageManager.ResolveInfoFlags.of(
                (PackageManager.MATCH_SYSTEM_ONLY or PackageManager.GET_META_DATA).toLong(),
            ),
        ).map { it.serviceInfo }
            .filter { hasCallUi(it) || it.applicationInfo.uid == Process.BLUETOOTH_UID }
            .mapTo(mutableSetOf()) { it.packageName }

    private fun hasCallUi(service: ServiceInfo): Boolean =
        service.metaData?.getBoolean(TelecomManager.METADATA_IN_CALL_SERVICE_UI) == true

    /** 기본으로 정해진 대상. 기본이 정해져 있지 않으면 선택 창 대신 후보 전부를 돌려준다. */
    private fun defaultHandlers(intent: Intent): Set<String> {
        val candidates = handlers(intent)
        val default = packages.resolveActivity(
            intent,
            PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
        )?.activityInfo?.packageName
        return if (default in candidates) setOfNotNull(default) else candidates
    }

    private fun systemHandlers(intent: Intent): Set<String> = handlers(intent, PackageManager.MATCH_SYSTEM_ONLY)

    private fun handlers(intent: Intent, extraFlags: Int = 0): Set<String> =
        packages.queryIntentActivities(
            intent,
            PackageManager.ResolveInfoFlags.of((PackageManager.MATCH_DEFAULT_ONLY or extraFlags).toLong()),
        ).mapTo(mutableSetOf()) { it.activityInfo.packageName }

    /** 설치 화면은 APK 형식의 content 주소가 있어야 대상이 잡힌다. 주소의 내용은 읽지 않는다. */
    @Suppress("DEPRECATION")
    private fun installIntent(): Intent =
        Intent(Intent.ACTION_INSTALL_PACKAGE)
            .setDataAndType(Uri.parse("content://${context.packageName}/app.apk"), APK_MIME_TYPE)

    private companion object {
        const val SYSTEM_UI = "com.android.systemui"
        const val APK_MIME_TYPE = "application/vnd.android.package-archive"

        /** 권한 창을 띄우는 플랫폼 인텐트. SDK에 공개된 상수가 없다. */
        const val REQUEST_PERMISSIONS = "android.content.pm.action.REQUEST_PERMISSIONS"

        /** 긴급 통화 다이얼러와 긴급 정보 화면을 여는 플랫폼 인텐트. SDK에 공개된 상수가 없다. */
        val EMERGENCY_ACTIONS = listOf(
            "com.android.phone.EmergencyDialer.DIAL",
            "android.telephony.action.EMERGENCY_ASSISTANCE",
        )
    }
}
