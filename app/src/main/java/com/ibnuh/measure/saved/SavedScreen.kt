package com.ibnuh.measure.saved

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ibnuh.measure.R
import com.ibnuh.measure.core.Saved
import com.ibnuh.measure.core.Units
import com.ibnuh.measure.ui.Entry
import com.ibnuh.measure.ui.FullPage
import java.text.DateFormat
import java.util.Date

private const val LONGEST_NAME = 60

@Composable
fun SavedScreen(store: SavedStore, units: Units, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val items by store.items.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Saved?>(null) }
    val locale = LocalConfiguration.current.locales[0]
    val dates = remember(locale) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale) }

    FullPage(R.string.saved, onBack) {
        if (items.isEmpty()) Text(stringResource(R.string.saved_empty), Modifier.padding(16.dp))
        for (item in items) {
            Entry(
                item.name.ifEmpty { stringResource(if (item.isArea) R.string.area else R.string.length) },
                dates.format(Date(item.time)),
                Modifier.clickable(onClickLabel = stringResource(R.string.saved_edit)) { editing = item },
            ) { Text(units.format(item.value, item.isArea), style = MaterialTheme.typography.titleMedium) }
        }
    }
    editing?.let { item ->
        NameDialog(
            R.string.saved_edit, item.name,
            onSave = { store.rename(item, it) },
            onDelete = { store.delete(item) },
            onClose = { editing = null },
        )
    }
}

/** Asks what a measurement is called. The name may stay empty. */
@Composable
fun NameDialog(
    @StringRes title: Int,
    current: String,
    onSave: (String) -> Unit,
    onClose: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var name by remember { mutableStateOf(TextFieldValue(current, TextRange(current.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }
    fun save() {
        onSave(name.text.trim())
        onClose()
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                name, { if (it.text.length <= LONGEST_NAME) name = it },
                Modifier.focusRequester(focus),
                label = { Text(stringResource(R.string.saved_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                keyboardActions = KeyboardActions { save() },
            )
        },
        confirmButton = { TextButton(::save) { Text(stringResource(R.string.save)) } },
        dismissButton = {
            if (onDelete != null) {
                TextButton({ onDelete(); onClose() }) { Text(stringResource(R.string.delete)) }
            }
            TextButton(onClose) { Text(stringResource(R.string.cancel)) }
        },
    )
}
