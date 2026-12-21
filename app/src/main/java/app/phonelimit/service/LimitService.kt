package app.phonelimit.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import android.os.PowerManager
import app.phonelimit.core.EngineState
import app.phonelimit.core.LimitEngine
import app.phonelimit.core.LimitLoop
import app.phonelimit.core.SystemRoles
import app.phonelimit.core.UsageDayStatus
import app.phonelimit.data.DataStoreSettings
import app.phonelimit.data.SystemRolesResolver
import app.phonelimit.data.UsageEventSource
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** [LimitLoop]를 앱이 닫혀 있어도 돌게 하고, 화면이 켜졌는지와 시스템 역할을 알려 준다. */
class LimitService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val screenOn = MutableStateFlow(false)
    private val resolver by lazy { SystemRolesResolver(this) }
    private val effects by lazy { AndroidEffects(this) }

    @Volatile
    private lateinit var roles: SystemRoles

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
        // 사용 기록을 읽는 일이 오래 걸릴 수 있어 판단은 메인 스레드에서 하지 않는다.
        val loop = LimitLoop(scope, Dispatchers.Default, effects, state.value, engine::tick)
        scope.launch { loop.state.collect { mutableState.value = it } }
        loop.start(screenOn)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(Notifications.ONGOING_ID, Notifications.ongoing(this, UsageDayStatus.of(state.value)))
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterReceiver(screenReceiver)
        unregisterReceiver(packageReceiver)
        scope.cancel()
        effects.hideOverlay()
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

    companion object {
        private val mutableState = MutableStateFlow<EngineState?>(null)

        /** 마지막 판단. 아직 판단한 적이 없거나 첫 설정 전이면 `null`이다. */
        val state: StateFlow<EngineState?> = mutableState.asStateFlow()

        fun start(context: Context) {
            context.startForegroundService(Intent(context, LimitService::class.java))
        }
    }
}
