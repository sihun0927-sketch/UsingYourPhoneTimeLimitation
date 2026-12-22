package app.phonelimit.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.phonelimit.data.AppInfo

/** [apps]에서 이름에 [query]가 들어 있는 앱을 순서대로 돌려준다. 대소문자와 띄어쓰기는 무시한다. */
internal fun searchApps(apps: List<AppInfo>, query: String): List<AppInfo> {
    val wanted = searchKey(query)
    return apps.filter { wanted in searchKey(it.label) }
}

private fun searchKey(text: String): String = text.filterNot(Char::isWhitespace).lowercase()

@Composable
internal fun AppSearchField(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("앱 이름 검색") },
        singleLine = true,
    )
}

/** 검색어에 맞는 앱이 없을 때 목록 자리에 보여 준다. */
@Composable
internal fun NoAppFound() {
    Text("맞는 앱이 없습니다")
}
