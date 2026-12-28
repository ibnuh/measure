package com.ibnuh.measure.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ibnuh.measure.R
import com.ibnuh.measure.core.Units

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(store: SettingsStore, onBack: () -> Unit) {
    val settings by store.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }

    Scaffold(
        containerColor = Color.Black,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) }
                },
                windowInsets = TopAppBarDefaults.windowInsets,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black, scrolledContainerColor = Color.Black,
                ),
            )
        },
    ) { insets ->
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(insets), Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 640.dp).padding(bottom = 24.dp)) {
                Header(R.string.settings_units)
                UnitChoice(settings.units) { store.update { copy(units = it) } }

                Header(R.string.settings_rotation)
                Toggle(R.string.settings_rotate_measure, R.string.settings_rotate_measure_info, settings.rotateMeasure) {
                    store.update { copy(rotateMeasure = it) }
                }
                Toggle(R.string.settings_rotate_level, R.string.settings_rotate_level_info, settings.rotateLevel) {
                    store.update { copy(rotateLevel = it) }
                }

                Header(R.string.tab_level)
                Toggle(R.string.settings_tenths, R.string.settings_tenths_info, settings.levelTenths) {
                    store.update { copy(levelTenths = it) }
                }

                Header(R.string.settings_feedback)
                Toggle(R.string.settings_vibrate, R.string.settings_vibrate_info, settings.vibrate) {
                    store.update { copy(vibrate = it) }
                }

                Header(R.string.settings_about)
                Entry(stringResource(R.string.settings_version), version)
            }
        }
    }
}

@Composable
private fun Header(@StringRes text: Int) = Text(
    stringResource(text),
    Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp).semantics { heading() },
    color = MaterialTheme.colorScheme.primary,
    style = MaterialTheme.typography.titleSmall,
)

@Composable
private fun UnitChoice(current: Units, onChoose: (Units) -> Unit) {
    val labels = mapOf(Units.METRIC to R.string.settings_metric, Units.IMPERIAL to R.string.settings_imperial)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Units.entries.forEachIndexed { i, units ->
            SegmentedButton(
                selected = units == current,
                onClick = { onChoose(units) },
                shape = SegmentedButtonDefaults.itemShape(i, Units.entries.size),
            ) { Text(stringResource(labels.getValue(units))) }
        }
    }
}

@Composable
private fun Toggle(@StringRes title: Int, @StringRes info: Int, on: Boolean, onChange: (Boolean) -> Unit) = Entry(
    stringResource(title), stringResource(info),
    // The whole row is the switch, so there is one large target.
    Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange),
) { Switch(on, onCheckedChange = null) }

@Composable
private fun Entry(
    title: String,
    info: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) = ListItem(
    supportingContent = { Text(info) },
    trailingContent = trailing,
    modifier = modifier,
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
) { Text(title) }
