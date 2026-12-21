package app.phonelimit.ui

import android.Manifest
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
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
import app.phonelimit.core.AppPaused
import app.phonelimit.core.AppResumed
import app.phonelimit.core.UsageEvent
import app.phonelimit.data.SystemRolesResolver
import app.phonelimit.data.UsageEventSource
import app.phonelimit.service.Permissions
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 임시 기기 확인 화면(이슈 #8). 첫 설정과 첫 화면을 만들 때 지운다. */
class MainActivity : ComponentActivity() {
    private var usageAccess by mutableStateOf(false)
    private var overlay by mutableStateOf(false)
    private var notifications by mutableStateOf(false)
    private var output by mutableStateOf("")

    private val requestNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refreshPermissions() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
            Button(onClick = { output = scheduleOverlayTest() }) { Text("오버레이 시험") }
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

    private fun scheduleOverlayTest(): String {
        if (!Permissions.canOverlay(this)) return "다른 앱 위에 표시가 꺼져 있다"
        // 다른 앱으로 옮겨 가 이 화면이 사라져도 이어지도록 액티비티에 묶지 않는다.
        val app = applicationContext
        Handler(Looper.getMainLooper()).postDelayed({ showOverlay(app) }, OVERLAY_DELAY.toMillis())
        return "${OVERLAY_DELAY.seconds}초 뒤 ${OVERLAY_LENGTH.seconds}초 동안 덮는다. 다른 앱으로 간다."
    }

    private companion object {
        val RECENT: Duration = Duration.ofMinutes(10)
        val OVERLAY_DELAY: Duration = Duration.ofSeconds(5)
        val OVERLAY_LENGTH: Duration = Duration.ofSeconds(10)
        val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")

        fun showOverlay(app: Context) {
            val windows = app.getSystemService(WindowManager::class.java)
            val view = TextView(app).apply {
                text = "오버레이 시험"
                textSize = 24f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.BLACK)
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                // 포커스를 받지 않아 뒤로 동작을 가로채지 않는다. 터치는 전체 화면이라 모두 받는다.
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE,
            ).apply {
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
            windows.addView(view, params)
            Handler(Looper.getMainLooper()).postDelayed({ windows.removeView(view) }, OVERLAY_LENGTH.toMillis())
        }
    }
}
