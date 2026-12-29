package com.ibnuh.measure.settings

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ibnuh.measure.R
import com.ibnuh.measure.core.Units
import com.ibnuh.measure.ui.LinkText

private const val AUTHOR_URL = "https://ibnuhx.com"

private enum class Page { MAIN, PRIVACY, LICENSES }

@Composable
fun SettingsScreen(store: SettingsStore, onBack: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(Page.MAIN) }
    BackHandler(page != Page.MAIN) { page = Page.MAIN }
    when (page) {
        Page.MAIN -> MainPage(store, onBack) { page = it }
        Page.PRIVACY -> Frame(R.string.privacy, { page = Page.MAIN }) {
            LinkText(R.string.arcore_notice, Modifier.padding(16.dp))
            LinkText(R.string.privacy_text, Modifier.padding(16.dp))
        }
        Page.LICENSES -> Frame(R.string.licenses, { page = Page.MAIN }) {
            val resources = LocalResources.current
            val license = remember { resources.openRawResource(R.raw.apache_license).bufferedReader().use { it.readText() } }
            LinkText(R.string.licenses_text, Modifier.padding(16.dp))
            Text(license, Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun MainPage(store: SettingsStore, onBack: () -> Unit, onOpen: (Page) -> Unit) {
    val settings by store.settings.collectAsStateWithLifecycle()
    val links = LocalUriHandler.current
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }

    Frame(R.string.settings, onBack) {
        Header(R.string.settings_units)
        UnitChoice(settings.units) { store.update { copy(units = it) } }

        Header(R.string.tab_measure)
        Toggle(R.string.settings_magnifier, R.string.settings_magnifier_info, settings.magnifier) {
            store.update { copy(magnifier = it) }
        }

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
        Entry(
            stringResource(R.string.made_by), stringResource(R.string.author_site),
            Modifier.clickable(onClickLabel = stringResource(R.string.open_site), role = Role.Button) {
                try {
                    links.openUri(AUTHOR_URL)
                } catch (e: IllegalArgumentException) {
                    Log.w("SettingsScreen", "No browser to open the link", e)
                }
            },
            infoStyle = TextStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline),
        )
        Entry(stringResource(R.string.settings_version), version)
        Entry(
            stringResource(R.string.privacy), stringResource(R.string.privacy_info),
            Modifier.clickable { onOpen(Page.PRIVACY) },
        )
        Entry(
            stringResource(R.string.licenses), stringResource(R.string.licenses_info),
            Modifier.clickable { onOpen(Page.LICENSES) },
        )
        LinkText(R.string.arcore_notice, Modifier.padding(16.dp))
        LinkText(R.string.estimate_notice, Modifier.padding(horizontal = 16.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Frame(@StringRes title: Int, onBack: () -> Unit, content: @Composable () -> Unit) = Scaffold(
    containerColor = Color.Black,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
        TopAppBar(
            title = { Text(stringResource(title)) },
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
        Column(Modifier.widthIn(max = 640.dp).padding(bottom = 24.dp)) { content() }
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
    infoStyle: TextStyle = TextStyle.Default,
    trailing: (@Composable () -> Unit)? = null,
) = ListItem(
    supportingContent = { Text(info, style = LocalTextStyle.current.merge(infoStyle)) },
    trailingContent = trailing,
    modifier = modifier,
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
) { Text(title) }
