package app.phonelimit.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import app.phonelimit.core.Config
import app.phonelimit.core.EngineState
import app.phonelimit.core.LimitEngine
import app.phonelimit.core.SystemRoles
import app.phonelimit.data.DataStoreSettings
import app.phonelimit.data.SystemRolesResolver
import app.phonelimit.data.UsageEventSource
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 화면이 켜져 있는 동안 [LimitEngine]의 판단을 되풀이하고, 그 결과대로 알림과 차단 화면을 그린다. */
class LimitService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val screenOn = MutableStateFlow(false)
    private val resolver by lazy { SystemRolesResolver(this) }
    private val overlay by lazy { BlockOverlay(this) }

    @Volatile
    private lateinit var roles: SystemRoles

    private var ongoingText: String? = null

    /** 권한이 모자란 상태인지. 아직 확인하지 않았으면 `null`이다. */
    private var permissionMissing: Boolean? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // 설치된 앱으로 기본 전화 앱이나 홈 앱만 바꾸면 패키지 변경이 오지 않으므로 화면이 켜질 때도 다시 알아낸다.
            if (intent.action == Intent.ACTION_SCREEN_ON) roles = resolver.resolve()
            screenOn.value = intent.action != Intent.ACTION_SCREEN_OFF
        }
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            roles = resolver.resolve()
        }
    }

    override fun onCreate() {
        super.onCreate()
        Notifications.ensureChannels(this)
        roles = resolver.resolve()
        registerReceivers()
        screenOn.value = getSystemService(PowerManager::class.java).isInteractive

        val engine = LimitEngine(DataStoreSettings(this), UsageEventSource(this), { roles }, ZoneId::systemDefault)
        scope.launch {
            // 화면 상태가 바뀌면 앞의 반복이 끝난 뒤에 다음 것을 시작하므로 tick이 겹치지 않는다.
            screenOn.collectLatest { on -> if (on) poll(engine) else overlay.hide() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(Notifications.ONGOING_ID, Notifications.ongoing(this, state.value))
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterReceiver(screenReceiver)
        unregisterReceiver(packageReceiver)
        scope.cancel()
        overlay.hide()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun registerReceivers() {
        val screen = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenReceiver, screen, RECEIVER_NOT_EXPORTED)
        val packages = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        registerReceiver(packageReceiver, packages, RECEIVER_NOT_EXPORTED)
    }

    private suspend fun poll(engine: LimitEngine) {
        while (true) {
            // tick은 낸 사전 경고를 저장하고 끝난다. 그 사이 화면이 꺼져도 결과를 버리지 않고 알림까지 마친다.
            withContext(NonCancellable) {
                // 사용 기록을 읽는 일이 오래 걸릴 수 있어 메인 스레드에서 하지 않는다.
                val result = withContext(Dispatchers.Default) { engine.tick(Instant.now()) }
                // 서비스가 끝난 뒤에 차단 화면이나 알림을 다시 띄우지 않는다.
                if (scope.isActive) render(result)
            }
            delay(Config.POLL_INTERVAL_MS)
        }
    }

    private fun render(result: EngineState?) {
        mutableState.value = result
        val text = Notifications.ongoingText(result)
        if (text != ongoingText) {
            Notifications.updateOngoing(this, result)
            ongoingText = text
        }
        if (result == null) {
            overlay.hide()
            return
        }
        Log.d(TAG, "사용 시간 ${result.usage}, 현재 앱 ${result.foreground}")

        val canOverlay = Permissions.canOverlay(this)
        if (result.cover && canOverlay) overlay.show(result.day.end) else overlay.hide()
        if (result.warningMinutes != null) Notifications.warn(this, result.remaining)
        guidePermission(missing = !result.measuring || !canOverlay)
    }

    /** 권한이 꺼진 순간 한 번만 안내하고, 돌아오면 거둔다. */
    private fun guidePermission(missing: Boolean) {
        if (missing == permissionMissing) return
        if (missing) Notifications.permissionNeeded(this) else Notifications.cancelPermissionNeeded(this)
        permissionMissing = missing
    }

    companion object {
        private const val TAG = "LimitService"
        private val mutableState = MutableStateFlow<EngineState?>(null)

        /** 마지막 판단. 아직 판단한 적이 없거나 첫 설정 전이면 `null`이다. */
        val state: StateFlow<EngineState?> = mutableState.asStateFlow()

        fun start(context: Context) {
            context.startForegroundService(Intent(context, LimitService::class.java))
        }
    }
}
