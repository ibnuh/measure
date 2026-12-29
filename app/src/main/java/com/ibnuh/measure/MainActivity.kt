package com.ibnuh.measure

import android.content.pm.ActivityInfo
import android.graphics.Color.TRANSPARENT
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ibnuh.measure.core.Tilt
import com.ibnuh.measure.level.LevelScreen
import com.ibnuh.measure.measure.MeasureScreen
import com.ibnuh.measure.measure.MeasureViewModel
import com.ibnuh.measure.saved.SavedScreen
import com.ibnuh.measure.settings.SettingsScreen
import com.ibnuh.measure.ui.Ink
import com.ibnuh.measure.ui.MeasureTheme
import com.ibnuh.measure.ui.RoundButton

class MainActivity : ComponentActivity() {
    private val measureModel: MeasureViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(TRANSPARENT), SystemBarStyle.dark(TRANSPARENT))
        setContent { MeasureTheme { App(measureModel) } }
    }
}

private enum class Tab(@param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    MEASURE(R.string.tab_measure, R.drawable.ic_ruler),
    LEVEL(R.string.tab_level, R.drawable.ic_level),
}

/** What covers the tabs. */
private enum class Cover { NONE, SETTINGS, SAVED }

@Composable
private fun App(model: MeasureViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.MEASURE) }
    var cover by rememberSaveable { mutableStateOf(Cover.NONE) }
    val settings by model.settings.settings.collectAsStateWithLifecycle()

    // Kept here so that a look at the settings does not lose it.
    val levelZero = remember { mutableStateOf<Tilt?>(null) }

    // The pages over a tab keep its orientation.
    val rotates = if (tab == Tab.MEASURE) settings.rotateMeasure else settings.rotateLevel
    val activity = LocalActivity.current
    LaunchedEffect(activity, rotates) {
        activity?.requestedOrientation =
            if (rotates) ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    val haptics = LocalHapticFeedback.current
    CompositionLocalProvider(LocalHapticFeedback provides if (settings.vibrate) haptics else NoHaptics) {
        val uncover = { cover = Cover.NONE }
        when (cover) {
            Cover.SETTINGS -> return@CompositionLocalProvider SettingsScreen(model.settings, uncover)
            Cover.SAVED -> return@CompositionLocalProvider SavedScreen(model.saved, settings.units, uncover)
            Cover.NONE -> {}
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            when (tab) {
                Tab.MEASURE -> MeasureScreen(model, onOpenSaved = { cover = Cover.SAVED })
                Tab.LEVEL -> LevelScreen(settings.levelTenths, levelZero)
            }
            Row(
                Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 12.dp),
                Arrangement.spacedBy(8.dp),
                Alignment.CenterVertically,
            ) {
                TabBar(tab, { tab = it })
                RoundButton(R.drawable.ic_settings, R.string.settings, { cover = Cover.SETTINGS })
            }
        }
    }
}

private object NoHaptics : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

@Composable
private fun TabBar(current: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(CircleShape).background(Ink.copy(alpha = 0.85f)).padding(4.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (tab in Tab.entries) {
            val selected = tab == current
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(if (selected) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                    .selectable(selected, role = Role.Tab) { onSelect(tab) }
                    .heightIn(min = 48.dp).padding(horizontal = 18.dp),
                Arrangement.spacedBy(8.dp),
                Alignment.CenterVertically,
            ) {
                Icon(painterResource(tab.icon), null, Modifier.size(20.dp), tint = Color.White)
                Text(stringResource(tab.label), color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
