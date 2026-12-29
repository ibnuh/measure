package com.ibnuh.measure.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.ibnuh.measure.R

/** A page over the whole screen with a title and a back arrow. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullPage(@StringRes title: Int, onBack: () -> Unit, content: @Composable () -> Unit) = Scaffold(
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

/** A row with a title and something small below it. */
@Composable
fun Entry(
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
