package app.phonelimit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.phonelimit.core.Config
import app.phonelimit.core.LimitChange
import app.phonelimit.core.LimitInput
import app.phonelimit.text.formatDayAndTime
import app.phonelimit.text.formatDuration
import app.phonelimit.text.formatTime
import app.phonelimit.text.limitRejectionText
import java.time.ZoneId

/** 일일 한도와 예외 앱을 바꾸는 화면. */
@Composable
fun SettingsScreen(state: AppState.Settings, model: AppViewModel) {
    var adding by rememberSaveable { mutableStateOf(false) }
    val apps = model.apps
    val alwaysExempt = apps?.alwaysExempt.orEmpty()
    val selectable = apps?.selectable.orEmpty()
    val exempt = selectable.filter { it.pkg in state.current.exempt }
    val pendingExempt = selectable.filter { it.pkg in state.current.pendingExempt }
    val addable = selectable.filter { it.pkg !in state.current.exempt && it.pkg !in state.current.pendingExempt }
    var query by rememberSaveable { mutableStateOf("") }
    val found = searchApps(addable, query)
    val list = rememberLazyListState()
    // 검색상자를 위로 올려 결과가 자판에 가리지 않게 한다. 그 위에는 일일 한도, 예외 앱 제목, 예외 앱의 줄이 있다.
    val addSectionIndex = 2 + alwaysExempt.size + exempt.size + pendingExempt.size
    LaunchedEffect(query) { if (query.isNotBlank()) list.scrollToItem(addSectionIndex) }
    val nextDay = "다음 사용일(${formatTime(state.current.nextDayStart, ZoneId.systemDefault())})부터 적용됩니다"

    LazyColumn(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp), state = list) {
        item { LimitSection(state, nextDay, model) }
        item {
            SectionTitle("예외 앱")
            Text("빼면 바로 적용됩니다. 다시 추가하면 다음 사용일부터 적용됩니다.")
        }
        items(alwaysExempt, key = { it.pkg }) { AppRow(it.label) { Text("항상 예외") } }
        items(exempt, key = { it.pkg }) { app ->
            AppRow(app.label) { TextButton(onClick = { model.removeExempt(app.pkg) }) { Text("빼기") } }
        }
        items(pendingExempt, key = { it.pkg }) { app ->
            AppRow(app.label) {
                Text("다음 사용일부터")
                TextButton(onClick = { model.cancelPendingExempt(app.pkg) }) { Text("취소") }
            }
        }
        // 예외 앱을 추가하면 위의 줄 수가 바뀐다. 그래도 검색상자가 새로 만들어져 자판이 닫히지 않게 키를 고정한다.
        item(key = ADD_SECTION_KEY) {
            OutlinedButton(
                onClick = {
                    adding = !adding
                    query = ""
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (adding) "추가할 앱 닫기" else "앱 추가")
            }
            if (adding) {
                Text("추가한 앱은 $nextDay")
                AppSearchField(query) { query = it }
            }
        }
        if (adding) {
            if (apps != null && query.isNotBlank() && found.isEmpty()) item { NoAppFound() }
            items(found, key = { it.pkg }) { app ->
                AppRow(app.label) { TextButton(onClick = { model.addExempt(app.pkg) }) { Text("추가") } }
            }
        }
    }
}

private const val ADD_SECTION_KEY = "앱 추가"

@Composable
private fun LimitSection(state: AppState.Settings, nextDay: String, model: AppViewModel) {
    val current = state.current
    var input by rememberSaveable(current.limit, current.pendingLimit, stateSaver = LimitInputSaver) {
        mutableStateOf(LimitInput.of(current.initialRequest))
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("일일 한도")
        Text("지금 ${formatDuration(current.limit)}", style = MaterialTheme.typography.titleLarge)
        current.pendingLimit?.let { pending ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${formatDayAndTime(pending.effectiveFrom, state.today, ZoneId.systemDefault())}부터 " +
                        "${formatDuration(pending.value)}",
                    Modifier.weight(1f),
                )
                TextButton(onClick = model::cancelPendingLimit) { Text("예약 취소") }
            }
        }
        LimitEditor(input) { input = it }
        val requested = input.limit
        val preview = requested?.let(current::limitChange)
        if (preview?.change == LimitChange.FROM_NEXT_DAY) Text(nextDay)
        if (preview?.change == LimitChange.IMMEDIATE) Text("바로 적용됩니다. 다시 늘리면 다음 사용일부터 적용됩니다.")
        if (preview?.cancelsPending == true) Text("예약된 변경은 취소됩니다.")
        Button(
            onClick = { requested?.let(model::changeLimit) },
            enabled = preview != null && preview.change != LimitChange.NONE,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("일일 한도 바꾸기") }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, Modifier.padding(top = 24.dp, bottom = 8.dp), style = MaterialTheme.typography.headlineSmall)
}

/** 일일 한도를 두 칸에 직접 입력하거나 [Config.LIMIT_STEP_MINUTES]분씩 조절한다. 받을 수 없는 값이면 이유를 보여 준다. */
@Composable
internal fun LimitEditor(input: LimitInput, onChange: (LimitInput) -> Unit) {
    val rejection = input.rejection
    val decreased = input.decreased()
    val increased = input.increased()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(input.hours, "시간", isError = rejection != null) { onChange(input.withHours(it)) }
            NumberField(input.minutes, "분", isError = rejection != null) { onChange(input.withMinutes(it)) }
        }
        rejection?.let { Text(limitRejectionText(it), color = MaterialTheme.colorScheme.error) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            OutlinedButton(onClick = { decreased?.let(onChange) }, enabled = decreased != null) {
                Text("${Config.LIMIT_STEP_MINUTES}분 줄이기")
            }
            OutlinedButton(onClick = { increased?.let(onChange) }, enabled = increased != null) {
                Text("${Config.LIMIT_STEP_MINUTES}분 늘리기")
            }
        }
    }
}

/** 숫자 자판으로 입력하는 칸과 그 뒤의 [unit]. */
@Composable
private fun NumberField(text: String, unit: String, isError: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        modifier = Modifier.width(80.dp),
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
    )
    Text(unit, style = MaterialTheme.typography.titleLarge)
}

/** 화면이 다시 만들어져도 입력하던 글자를 잃지 않게 한다. */
private val LimitInputSaver =
    listSaver<LimitInput, String>(save = { listOf(it.hours, it.minutes) }, restore = { LimitInput(it[0], it[1]) })

@Composable
internal fun AppRow(label: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        trailing()
    }
}
