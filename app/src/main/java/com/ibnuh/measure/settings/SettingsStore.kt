package com.ibnuh.measure.settings

import android.content.Context
import androidx.core.content.edit
import com.ibnuh.measure.core.Units
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Settings(
    val units: Units = Units.METRIC,
    val rotateMeasure: Boolean = false,
    val rotateLevel: Boolean = true,
    val levelTenths: Boolean = false,
    val vibrate: Boolean = true,
)

/** What the user chose, kept across restarts. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(
        Settings().let { default ->
            Settings(
                units = if (prefs.getBoolean(IMPERIAL, false)) Units.IMPERIAL else Units.METRIC,
                rotateMeasure = prefs.getBoolean(ROTATE_MEASURE, default.rotateMeasure),
                rotateLevel = prefs.getBoolean(ROTATE_LEVEL, default.rotateLevel),
                levelTenths = prefs.getBoolean(LEVEL_TENTHS, default.levelTenths),
                vibrate = prefs.getBoolean(VIBRATE, default.vibrate),
            )
        },
    )
    val settings = _settings.asStateFlow()

    fun update(change: Settings.() -> Settings) {
        val new = _settings.value.change()
        _settings.value = new
        prefs.edit {
            putBoolean(IMPERIAL, new.units == Units.IMPERIAL)
            putBoolean(ROTATE_MEASURE, new.rotateMeasure)
            putBoolean(ROTATE_LEVEL, new.rotateLevel)
            putBoolean(LEVEL_TENTHS, new.levelTenths)
            putBoolean(VIBRATE, new.vibrate)
        }
    }

    private companion object {
        const val IMPERIAL = "imperial"
        const val ROTATE_MEASURE = "rotate_measure"
        const val ROTATE_LEVEL = "rotate_level"
        const val LEVEL_TENTHS = "level_tenths"
        const val VIBRATE = "vibrate"
    }
}
