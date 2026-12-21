package app.phonelimit.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.phonelimit.core.Persisted
import app.phonelimit.core.SettingsStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** 파일 하나에 DataStore는 프로세스에 하나만 있어야 한다. */
private val Context.dataStore by preferencesDataStore(
    name = "settings",
    // 파일 자체가 깨졌을 때도 깨진 문자열처럼 초기 상태로 읽는다.
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** 저장값 전부를 JSON 문자열 하나로 저장한다. */
class DataStoreSettings(context: Context) : SettingsStore {
    private val store = context.applicationContext.dataStore

    val flow: Flow<Persisted> = store.data.map { PersistedJson.decode(it[PERSISTED]) }

    override suspend fun load(): Persisted = flow.first()

    override suspend fun update(transform: (Persisted) -> Persisted) {
        store.edit { it[PERSISTED] = PersistedJson.encode(transform(PersistedJson.decode(it[PERSISTED]))) }
    }

    private companion object {
        val PERSISTED = stringPreferencesKey("persisted")
    }
}
