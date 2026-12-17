package be.marche.travaux.data.settings

import android.app.UiModeManager
import android.content.Context
import androidx.annotation.StringRes
import androidx.core.content.edit
import be.marche.travaux.R
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** [nightMode] AUTO removes the override: the app follows the phone. */
enum class ThemeMode(@param:StringRes val label: Int, val nightMode: Int) {
    AUTO(R.string.theme_auto, UiModeManager.MODE_NIGHT_AUTO),
    LIGHT(R.string.theme_light, UiModeManager.MODE_NIGHT_NO),
    DARK(R.string.theme_dark, UiModeManager.MODE_NIGHT_YES),
}

/**
 * Android applies and remembers the mode for the whole app, launch screen and system bars included, so
 * `isSystemInDarkTheme()` already gives the right answer. It cannot be read back: the choice is also stored
 * here, only to show it.
 */
@Singleton
class ThemePreferences @Inject constructor(@ApplicationContext context: Context) {

    private val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val uiModeManager = context.getSystemService(UiModeManager::class.java)

    private val _mode = MutableStateFlow(
        ThemeMode.entries.find { it.name == preferences.getString(KEY, null) } ?: ThemeMode.AUTO,
    )
    val mode: StateFlow<ThemeMode> = _mode.asStateFlow()

    fun setMode(mode: ThemeMode) {
        preferences.edit { putString(KEY, mode.name) }
        _mode.value = mode
        uiModeManager.setApplicationNightMode(mode.nightMode)
    }

    private companion object {
        const val KEY = "theme"
    }
}
