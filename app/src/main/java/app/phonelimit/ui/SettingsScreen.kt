package app.phonelimit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.phonelimit.core.Config
import app.phonelimit.core.LimitChange
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 일일 한도와 예외 앱을 바꾸는 화면. */
@Composable
fun SettingsScreen(state: AppState.Settings, model: AppViewModel) {
    var adding by rememberSaveable { mutableStateOf(false) }
    val apps = model.apps
    val selectable = apps?.selectable.orEmpty()
    val nextDay = "다음 사용일(${formatTime(state.current.nextDayStart)})부터 적용됩니다"

    LazyColumn(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
        item { LimitSection(state, nextDay, model) }
        item {
            SectionTitle("예외 앱")
            Text("빼면 바로 적용됩니다. 다시 추가하면 다음 사용일부터 적용됩니다.")
        }
        items(apps?.alwaysExempt.orEmpty(), key = { it.pkg }) { AppRow(it.label) { Text("항상 예외") } }
        items(selectable.filter { it.pkg in state.current.exempt }, key = { it.pkg }) { app ->
            AppRow(app.label) { TextButton(onClick = { model.removeExempt(app.pkg) }) { Text("빼기") } }
        }
        items(selectable.filter { it.pkg in state.current.pendingExempt }, key = { it.pkg }) { app ->
            AppRow(app.label) {
                Text("다음 사용일부터")
                TextButton(onClick = { model.cancelPendingExempt(app.pkg) }) { Text("취소") }
            }
        }
        item {
            OutlinedButton(onClick = { adding = !adding }, modifier = Modifier.fillMaxWidth()) {
                Text(if (adding) "추가할 앱 닫기" else "앱 추가")
            }
            if (adding) Text("추가한 앱은 $nextDay")
        }
        if (adding) {
            items(
                selectable.filter { it.pkg !in state.current.exempt && it.pkg !in state.current.pendingExempt },
                key = { it.pkg },
            ) { app ->
                AppRow(app.label) { TextButton(onClick = { model.addExempt(app.pkg) }) { Text("추가") } }
            }
        }
    }
}

@Composable
private fun LimitSection(state: AppState.Settings, nextDay: String, model: AppViewModel) {
    val current = state.current
    val saved = current.pendingLimit?.value ?: current.limit
    var requested by rememberSaveable(current.limit, current.pendingLimit) { mutableStateOf(saved) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("일일 한도")
        Text("지금 ${formatDuration(current.limit)}", style = MaterialTheme.typography.titleLarge)
        current.pendingLimit?.let { pending ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${formatDayAndTime(pending.effectiveFrom, state.today)}부터 ${formatDuration(pending.value)}",
                    Modifier.weight(1f),
                )
                TextButton(onClick = model::cancelPendingLimit) { Text("예약 취소") }
            }
        }
        LimitStepper(requested) { requested = it }
        val change = current.limitChange(requested)
        if (change == LimitChange.FROM_NEXT_DAY) Text(nextDay)
        if (change == LimitChange.IMMEDIATE) Text("바로 적용됩니다. 다시 늘리면 다음 사용일부터 적용됩니다.")
        if (change != LimitChange.FROM_NEXT_DAY && current.pendingLimit != null) Text("예약된 변경은 취소됩니다.")
        Button(
            onClick = { model.changeLimit(requested) },
            enabled = requested != saved,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("일일 한도 바꾸기") }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, Modifier.padding(top = 24.dp, bottom = 8.dp), style = MaterialTheme.typography.headlineSmall)
}

/** 일일 한도를 [Config.LIMIT_STEP_MINUTES] 단위로, 허용 범위 안에서 조절한다. */
@Composable
internal fun LimitStepper(limit: Duration, onChange: (Duration) -> Unit) {
    val step = Duration.ofMinutes(Config.LIMIT_STEP_MINUTES.toLong())
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        OutlinedButton(onClick = { onChange(limit - step) }, enabled = limit - step >= Config.MIN_LIMIT) {
            Text("${Config.LIMIT_STEP_MINUTES}분 줄이기")
        }
        Text(formatDuration(limit), style = MaterialTheme.typography.titleLarge)
        OutlinedButton(onClick = { onChange(limit + step) }, enabled = limit + step <= Config.MAX_LIMIT) {
            Text("${Config.LIMIT_STEP_MINUTES}분 늘리기")
        }
    }
}

@Composable
internal fun AppRow(label: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        trailing()
    }
}

internal fun formatDuration(d: Duration): String = "${d.toHours()}시간 ${d.toMinutesPart()}분"

/** 예약은 다음 사용일의 시작에 적용되므로 오늘 아니면 내일이다. */
private fun formatDayAndTime(t: Instant, today: LocalDate): String {
    val day = if (t.atZone(ZoneId.systemDefault()).toLocalDate() == today) "오늘" else "내일"
    return "$day ${formatTime(t)}"
}

internal fun formatTime(t: Instant): String = TIME_FORMAT.format(t.atZone(ZoneId.systemDefault()))

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
