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
import app.phonelimit.core.PermissionProblem
import app.phonelimit.core.UsageDayStatus
import app.phonelimit.data.Permissions
import app.phonelimit.service.LimitService
import app.phonelimit.text.CHECKING_TEXT
import app.phonelimit.text.UNKNOWN_TEXT
import app.phonelimit.text.blockedText
import app.phonelimit.text.formatDuration
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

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
        TodaySection(UsageDayStatus.of(engine))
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

/** 이번 사용일을 보여 주는 첫 화면의 줄 하나. */
internal data class TodayLine(val text: String, val style: Style) {
    enum class Style { LARGE, MEDIUM, ALERT }
}

/** 이번 사용일의 줄. 위에서부터. 차단이 풀리는 시각은 [zone]의 현지 시각으로 적는다. */
internal fun todayLines(status: UsageDayStatus, zone: ZoneId): List<TodayLine> = when (status) {
    UsageDayStatus.Checking -> listOf(TodayLine(CHECKING_TEXT, TodayLine.Style.MEDIUM))
    UsageDayStatus.Unknown -> listOf(TodayLine(UNKNOWN_TEXT, TodayLine.Style.LARGE))
    is UsageDayStatus.Counting -> timeLines(status.usage, status.remaining)
    is UsageDayStatus.Blocked ->
        timeLines(status.usage, Duration.ZERO) + TodayLine(blockedText(status.until, zone), TodayLine.Style.ALERT)
}

private fun timeLines(usage: Duration, remaining: Duration) = listOf(
    TodayLine("사용 시간 ${formatDuration(usage)}", TodayLine.Style.LARGE),
    TodayLine("남은 시간 ${formatDuration(remaining)}", TodayLine.Style.LARGE),
)

@Composable
private fun TodaySection(status: UsageDayStatus) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        todayLines(status, ZoneId.systemDefault()).forEach { line ->
            when (line.style) {
                TodayLine.Style.LARGE -> Text(line.text, style = MaterialTheme.typography.headlineLarge)
                TodayLine.Style.MEDIUM -> Text(line.text, style = MaterialTheme.typography.titleLarge)
                TodayLine.Style.ALERT -> Text(
                    line.text,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.titleLarge,
                )
            }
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
