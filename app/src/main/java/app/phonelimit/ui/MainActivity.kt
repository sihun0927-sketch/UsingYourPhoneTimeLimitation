package app.phonelimit.ui

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.phonelimit.core.AppClassifier
import app.phonelimit.core.AppPaused
import app.phonelimit.core.AppResumed
import app.phonelimit.core.Config
import app.phonelimit.core.ExemptTimeline
import app.phonelimit.core.LimitState
import app.phonelimit.core.UsageDay
import app.phonelimit.core.UsageEvent
import app.phonelimit.core.UsageReplayer
import app.phonelimit.core.UsageSnapshot
import app.phonelimit.data.DataStoreSettings
import app.phonelimit.data.SystemRolesResolver
import app.phonelimit.data.UsageEventSource
import app.phonelimit.service.LimitService
import app.phonelimit.service.Permissions
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 임시 기기 확인 화면(이슈 #8, #11). 첫 설정과 첫 화면을 만들 때 지운다. */
class MainActivity : ComponentActivity() {
    private var usageAccess by mutableStateOf(false)
    private var overlay by mutableStateOf(false)
    private var notifications by mutableStateOf(false)
    private var output by mutableStateOf("")
    private var engineOutput by mutableStateOf("")

    private val requestNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refreshPermissions() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    engineOutput = withContext(Dispatchers.Default) { describeEngine() }
                    delay(Config.POLL_INTERVAL_MS)
                }
            }
        }
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) { DebugScreen() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
    }

    private fun refreshPermissions() {
        usageAccess = Permissions.hasUsageAccess(this)
        overlay = Permissions.canOverlay(this)
        notifications = Permissions.canNotify(this)
    }

    @Composable
    private fun DebugScreen() {
        Column(
            modifier = Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            PermissionRow("사용 정보 접근", usageAccess) { startActivity(Permissions.usageAccessIntent(this@MainActivity)) }
            PermissionRow("다른 앱 위에 표시", overlay) { startActivity(Permissions.overlayIntent(this@MainActivity)) }
            PermissionRow("알림", notifications) {
                requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            Button(onClick = { output = describeRoles() }) { Text("역할 보기") }
            Button(onClick = { output = describeRecentEvents() }) { Text("최근 이벤트") }
            Button(onClick = ::startWithTestLimit) { Text("한도 1분으로 시작") }
            Text(engineOutput, style = MaterialTheme.typography.bodySmall)
            Text(output, style = MaterialTheme.typography.bodySmall)
        }
    }

    @Composable
    private fun PermissionRow(name: String, granted: Boolean, open: () -> Unit) {
        Text("$name: ${if (granted) "켜짐" else "꺼짐"}")
        Button(onClick = open) { Text("$name 열기") }
    }

    private fun describeRoles(): String {
        val roles = SystemRolesResolver(this).resolve()
        fun section(name: String, packages: Set<String>) = "$name\n" + packages.sorted().joinToString("\n") { "  $it" }
        return listOf(
            section("alwaysExempt", roles.alwaysExempt),
            section("home", roles.home),
            section("uncounted", roles.uncounted),
        ).joinToString("\n")
    }

    private fun describeRecentEvents(): String {
        val now = Instant.now()
        val events = UsageEventSource(this).events(now.minus(RECENT), now)
            ?: return "사용 정보 접근이 꺼져 있어 읽지 못했다"
        if (events.isEmpty()) return "이벤트가 없다"
        return events.joinToString("\n", transform = ::describe)
    }

    private fun describe(event: UsageEvent): String {
        val pkg = when (event) {
            is AppResumed -> " ${event.pkg}"
            is AppPaused -> " ${event.pkg}"
            else -> ""
        }
        return "${TIME_FORMAT.format(event.time.atZone(ZoneId.systemDefault()))} ${event::class.simpleName}$pkg"
    }

    /** 이미 정한 예외 앱과 기록은 두고 일일 한도만 바꾼다. */
    private fun startWithTestLimit() {
        val app = applicationContext
        lifecycleScope.launch {
            DataStoreSettings(app).update { it.copy(onboarded = true, limit = LimitState(TEST_LIMIT, null)) }
            LimitService.start(app)
        }
    }

    /** 엔진의 값 옆에, 처음부터 다시 재생한 값을 보여 준다. 늦게 기록된 이벤트를 엔진이 놓쳤으면 둘이 다르다. */
    private suspend fun describeEngine(): String {
        val state = LimitService.state.value ?: return "EngineState: 없음"
        val replayed = replayFromStart()
        return listOf(
            "사용 시간: 엔진 ${state.usage} / 다시 재생 ${replayed?.usage}",
            "현재 앱: 엔진 ${state.foreground} / 다시 재생 ${replayed?.foreground}",
            "사용일: ${state.day.key}",
            "limit: ${state.limit}",
            "remaining: ${state.remaining}",
            "blocked: ${state.blocked}",
            "cover: ${state.cover}",
            "warningMinutes: ${state.warningMinutes}",
            "measuring: ${state.measuring}",
        ).joinToString("\n")
    }

    /** 사용 기록을 읽지 못하면 `null`이다. */
    private suspend fun replayFromStart(): UsageSnapshot? {
        val now = Instant.now()
        val day = UsageDay.at(now, ZoneId.systemDefault())
        val events = UsageEventSource(this).events(day.start - Config.STATE_LOOKBACK, now) ?: return null
        val exempt = ExemptTimeline(DataStoreSettings(this).load().exemptChanges)
        val replayer = UsageReplayer(day, exempt, AppClassifier(SystemRolesResolver(this).resolve()))
        replayer.feed(events)
        return replayer.snapshot(now)
    }

    private companion object {
        val TEST_LIMIT: Duration = Duration.ofMinutes(1)
        val RECENT: Duration = Duration.ofMinutes(10)
        val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
    }
}
