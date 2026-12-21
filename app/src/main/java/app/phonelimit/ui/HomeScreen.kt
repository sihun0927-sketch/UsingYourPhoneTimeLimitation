package app.phonelimit.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.phonelimit.core.Config
import app.phonelimit.core.DayRecord
import app.phonelimit.core.EngineState
import app.phonelimit.core.PermissionProblem
import app.phonelimit.data.Permissions
import app.phonelimit.service.LimitService
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** 막대 하나로 보여 줄 지난 사용일. 기록이 없거나 0분이면 [usage]가 `null`이고 빈 칸으로 보인다. */
data class PastDay(val key: LocalDate, val usage: Duration?)

/** [today] 사용일의 앞 [Config.HISTORY_DAYS] 사용일. 오래된 것부터. */
internal fun pastDays(today: LocalDate, history: List<DayRecord>): List<PastDay> {
    val usageByDay = history.filter { it.usage > Duration.ZERO }.associate { it.key to it.usage }
    return (Config.HISTORY_DAYS downTo 1).map { ago ->
        val key = today.minusDays(ago.toLong())
        PastDay(key, usageByDay[key])
    }
}

/** 사용 시간은 분으로 내려 보여 주므로, 남은 시간은 올려야 둘의 합이 일일 한도와 맞는다. */
internal fun shownRemaining(remaining: Duration): Duration {
    val minutes = remaining.truncatedTo(ChronoUnit.MINUTES)
    return if (remaining > minutes) minutes.plusMinutes(1) else minutes
}

/** 꺼진 권한 때문에 무엇이 안 되는지. 첫 화면의 띠와 권한 안내 알림이 함께 쓴다. */
internal val PermissionProblem.message: String
    get() = when (this) {
        PermissionProblem.USAGE_ACCESS -> "측정이 멈췄습니다"
        PermissionProblem.OVERLAY -> "차단 화면을 띄울 수 없습니다"
        PermissionProblem.NOTIFICATIONS -> "사전 경고를 보낼 수 없습니다"
    }

/** 첫 화면. 이번 사용일의 사용 시간과 남은 시간, 지난 사용일들의 기록을 보여 준다. */
@Composable
fun HomeScreen(state: AppState.Settings, permissions: PermissionStatus, openSettings: () -> Unit) {
    val engine by LimitService.state.collectAsState()
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        permissions.problem?.let { PermissionBanner(it) }
        TodaySection(engine)
        HistorySection(state.pastDays, state.current.limit)
        OutlinedButton(onClick = openSettings, modifier = Modifier.fillMaxWidth()) { Text("설정") }
    }
}

@Composable
private fun PermissionBanner(problem: PermissionProblem) {
    val context = LocalContext.current
    Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(problem.message, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Button(onClick = { context.startActivity(permissionIntent(context, problem)) }) {
                Text("권한 열기")
            }
        }
    }
}

/** 꺼진 권한을 켜는 설정 화면. */
private fun permissionIntent(context: Context, problem: PermissionProblem): Intent = when (problem) {
    PermissionProblem.USAGE_ACCESS -> Permissions.usageAccessIntent(context)
    PermissionProblem.OVERLAY -> Permissions.overlayIntent(context)
    PermissionProblem.NOTIFICATIONS -> notificationSettingsIntent(context)
}

@Composable
private fun TodaySection(engine: EngineState?) {
    if (engine == null) {
        Text("사용 시간을 확인하고 있습니다", style = MaterialTheme.typography.titleLarge)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("사용 시간 ${formatDuration(engine.usage)}", style = MaterialTheme.typography.headlineLarge)
        Text(
            "남은 시간 ${formatDuration(shownRemaining(engine.remaining))}",
            style = MaterialTheme.typography.headlineLarge,
        )
        if (engine.blocked) {
            Text(
                "차단 중 · ${formatTime(engine.day.end)}에 풀립니다",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
}

@Composable
private fun HistorySection(days: List<PastDay>, limit: Duration) {
    val top = (days.mapNotNull { it.usage } + limit).max()
    val lineColor = MaterialTheme.colorScheme.error
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("지난 ${Config.HISTORY_DAYS} 사용일", style = MaterialTheme.typography.titleLarge)
        Text("선은 일일 한도 ${formatDuration(limit)}", color = lineColor)
        Row(
            Modifier.fillMaxWidth().height(160.dp).drawWithContent {
                drawContent()
                val y = size.height * (1 - limit.fractionOf(top))
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
            },
        ) {
            days.forEach { Bar(it, top, Modifier.weight(1f)) }
        }
        Row(Modifier.fillMaxWidth()) {
            days.forEach {
                Text(
                    DATE_FORMAT.format(it.key),
                    // 막대의 설명에 날짜가 들어 있다.
                    Modifier.weight(1f).clearAndSetSemantics {},
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun Bar(day: PastDay, top: Duration, modifier: Modifier) {
    val description = "${DATE_FORMAT.format(day.key)} ${day.usage?.let(::formatDuration) ?: "기록 없음"}"
    Box(
        modifier.fillMaxHeight().padding(horizontal = 6.dp).clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (day.usage != null) {
            Box(
                Modifier.fillMaxWidth()
                    .fillMaxHeight(day.usage.fractionOf(top))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

private fun Duration.fractionOf(whole: Duration): Float = toMillis().toFloat() / whole.toMillis()

private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("M/d")
