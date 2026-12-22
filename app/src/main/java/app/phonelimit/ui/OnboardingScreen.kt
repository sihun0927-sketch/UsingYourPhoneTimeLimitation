package app.phonelimit.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.phonelimit.core.Config
import app.phonelimit.core.PermissionProblem
import app.phonelimit.data.Permissions
import app.phonelimit.text.DEVICE_ADMIN_REASON
import app.phonelimit.text.formatDuration

/** 첫 설정. 권한 켜기, 예외 앱 고르기, 일일 한도 정하기를 차례로 거친다. */
@Composable
fun OnboardingScreen(model: AppViewModel) {
    val requiredGranted = model.permissions.requiredGranted
    val previous = model.draft.previousStep(requiredGranted)
    BackHandler(enabled = previous != null) { previous?.let(model::goTo) }
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        when (model.draft.shownStep(requiredGranted)) {
            OnboardingStep.PERMISSIONS -> PermissionStep(model, Modifier.weight(1f))
            OnboardingStep.EXEMPT_APPS -> ExemptStep(model, Modifier.weight(1f))
            OnboardingStep.LIMIT -> LimitStep(model, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PermissionStep(model: AppViewModel, modifier: Modifier) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val status = model.permissions
    val open = { problem: PermissionProblem ->
        context.startActivity(Permissions.permissionIntent(context, problem))
    }
    val askable = { activity != null && activity.shouldShowRequestPermissionRationale(NOTIFICATIONS) }
    var askableBefore by rememberSaveable { mutableStateOf(false) }
    val requestNotifications =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            model.refresh()
            // 두 번 거부하면 시스템이 권한 창을 띄우지 않고 바로 거부로 답한다. 그때는 설정 화면에서 켜야 한다.
            if (!granted && !askableBefore && !askable()) {
                open(PermissionProblem.NOTIFICATIONS)
            }
        }

    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("권한 켜기", style = MaterialTheme.typography.headlineMedium)
        PermissionRow("사용 정보 접근", "사용 시간을 재는 데 씁니다.", status.usageAccess) {
            open(PermissionProblem.USAGE_ACCESS)
        }
        PermissionRow(
            "다른 앱 위에 표시",
            "차단 화면을 띄우는 데 씁니다. 앱 목록이 열리면 폰 사용 한도를 찾아 켜 주세요.",
            status.overlay,
        ) { open(PermissionProblem.OVERLAY) }
        PermissionRow("PiP 허용", "차단 중에 다른 앱의 PiP 화면을 밀어내는 데 씁니다.", status.pip) {
            open(PermissionProblem.PIP)
        }
        PermissionRow("알림", "남은 사용 시간과 사전 경고를 보여 주는 데 씁니다.", status.notifications) {
            askableBefore = askable()
            requestNotifications.launch(NOTIFICATIONS)
        }
        PermissionRow("기기 관리자", DEVICE_ADMIN_REASON, status.deviceAdmin) {
            open(PermissionProblem.DEVICE_ADMIN)
        }
        PermissionRow(
            "배터리 최적화 제외 (권장)",
            "폰이 이 앱을 끄지 않게 합니다. 건너뛸 수 있습니다. 삼성 폰에서는 설정 > 배터리 및 디바이스 케어 > 배터리 > " +
                "백그라운드 앱 사용 제한 > 자동 절전 예외 앱에 폰 사용 한도를 추가해 주세요.",
            status.battery,
        ) { context.startActivity(Permissions.batteryIntent(context)) }
    }
    Button(
        onClick = { model.goTo(OnboardingStep.EXEMPT_APPS) },
        enabled = status.requiredGranted,
        modifier = Modifier.fillMaxWidth(),
    ) { Text("다음") }
}

private const val NOTIFICATIONS = Manifest.permission.POST_NOTIFICATIONS

@Composable
private fun PermissionRow(name: String, reason: String, granted: Boolean, open: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(reason, style = MaterialTheme.typography.bodyMedium)
        }
        if (granted) Text("켜짐") else OutlinedButton(onClick = open) { Text("켜기") }
    }
}

@Composable
private fun ExemptStep(model: AppViewModel, modifier: Modifier) {
    val apps = model.apps
    var query by rememberSaveable { mutableStateOf("") }
    val alwaysExempt = searchApps(apps?.alwaysExempt.orEmpty(), query)
    val selectable = searchApps(apps?.selectable.orEmpty(), query)
    Text("예외 앱 고르기", style = MaterialTheme.typography.headlineMedium)
    Text(
        "차단 중에는 여기서 고른 앱만 쓸 수 있습니다. 연장은 없고, 나중에 추가한 앱은 다음 날부터 적용됩니다. " +
            "메신저, 인증 앱, 지도, 은행 앱이 필요한지 확인하세요.",
    )
    AppSearchField(query) { query = it }
    val list = rememberLazyListState()
    // 목록을 내려 둔 채 검색해도 맨 위의 결과부터 보이게 한다.
    LaunchedEffect(query) { if (query.isNotBlank()) list.scrollToItem(0) }
    LazyColumn(modifier, state = list) {
        if (apps != null && query.isNotBlank() && alwaysExempt.isEmpty() && selectable.isEmpty()) {
            item { NoAppFound() }
        }
        items(alwaysExempt, key = { it.pkg }) { AppRow(it.label) { Text("항상 예외") } }
        items(selectable, key = { it.pkg }) { app ->
            val chosen = app.pkg in model.draft.exempt
            AppRow(
                app.label,
                Modifier.toggleable(chosen, role = Role.Checkbox) { model.toggleDraftExempt(app.pkg) },
            ) { Checkbox(checked = chosen, onCheckedChange = null) }
        }
    }
    Button(
        onClick = { model.goTo(OnboardingStep.LIMIT) },
        enabled = apps != null,
        modifier = Modifier.fillMaxWidth(),
    ) { Text("다음") }
}

@Composable
private fun LimitStep(model: AppViewModel, modifier: Modifier) {
    val draft = model.draft
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("일일 한도 정하기", style = MaterialTheme.typography.headlineMedium)
        draft.average?.let { Text("지난 ${Config.HISTORY_DAYS}일 하루 평균 약 ${formatDuration(it)}") }
        draft.limitInput?.let { input ->
            draft.suggested?.let { Text("제안하는 일일 한도 ${formatDuration(it)}") }
            LimitEditor(input, model::setDraftLimit)
        }
        Text("일일 한도를 나중에 늘리면 다음 사용일부터 적용됩니다.")
    }
    Button(
        onClick = model::completeOnboarding,
        enabled = draft.limitInput?.limit != null,
        modifier = Modifier.fillMaxWidth(),
    ) { Text("시작") }
}
