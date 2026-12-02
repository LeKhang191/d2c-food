package vn.edu.d2cfb.customer

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

private val Context.settingsStore by preferencesDataStore(name = "app_settings")
private val darkKey = booleanPreferencesKey("dark_mode")
private val notificationsKey = booleanPreferencesKey("demo_notifications")
private val languageKey = stringPreferencesKey("language")
private val lateDeliveryKey = intPreferencesKey("late_delivery_minutes")

internal data class AppSettings(
    val darkMode: Boolean = false,
    val notifications: Boolean = true,
    val language: String = "VN",
    val lateDeliveryMinutes: Int = 45
)

internal class AppSettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val store = application.settingsStore
    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()
    val state = store.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }.map { preferences ->
        AppSettings(
            darkMode = preferences[darkKey] ?: false,
            notifications = preferences[notificationsKey] ?: true,
            language = preferences[languageKey]?.takeIf { it == "EN" } ?: "VN",
            lateDeliveryMinutes = preferences[lateDeliveryKey]?.takeIf { it in listOf(30, 45, 60) } ?: 45
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    fun setDarkMode(enabled: Boolean) {
        save { store.edit { it[darkKey] = enabled } }
    }

    fun setNotifications(enabled: Boolean) {
        save { store.edit { it[notificationsKey] = enabled } }
    }

    fun setLanguage(language: String) {
        if (language !in listOf("VN", "EN")) return
        save { store.edit { it[languageKey] = language } }
    }

    fun setLateDeliveryMinutes(minutes: Int) {
        if (minutes !in listOf(30, 45, 60)) return
        save { store.edit { it[lateDeliveryKey] = minutes } }
    }

    private fun save(change: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                change()
                _error.value = null
            } catch (_: IOException) {
                _error.value = "Không lưu được cài đặt. Hãy thử lại."
            }
        }
    }
}
