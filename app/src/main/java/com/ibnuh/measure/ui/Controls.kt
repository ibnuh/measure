package com.ibnuh.measure.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A round button that stays readable over the camera image. */
@Composable
fun RoundButton(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    prominent: Boolean = false,
    size: Dp = 52.dp,
    /** Runs as soon as the finger comes down, before [onClick]. */
    onPress: () -> Unit = {},
) {
    val interactions = remember { MutableInteractionSource() }
    val currentOnPress by rememberUpdatedState(onPress)
    LaunchedEffect(interactions) {
        interactions.interactions.collect { if (it is PressInteraction.Press) currentOnPress() }
    }
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactions,
        modifier = modifier.size(size),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (prominent) Color.White else Ink.copy(alpha = 0.7f),
            contentColor = if (prominent) Ink else Color.White,
            disabledContainerColor = if (prominent) Color.White.copy(alpha = 0.35f) else Ink.copy(alpha = 0.4f),
            disabledContentColor = if (prominent) Ink.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.4f),
        ),
    ) {
        Icon(painterResource(icon), stringResource(label), Modifier.size(size * 0.46f))
    }
}

/** Short text over the camera or the level. */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = CircleShape, color = Ink.copy(alpha = 0.7f), contentColor = Color.White) {
        Text(
            text,
            Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
}

/** Fills the screen when the AR view cannot be shown. */
@Composable
fun Notice(
    @StringRes title: Int,
    @StringRes body: Int,
    @StringRes action: Int? = null,
    onAction: () -> Unit = {},
) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(title),
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(body),
            color = Color.White.copy(alpha = 0.75f),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        if (action != null) {
            Button(onAction, Modifier.padding(top = 12.dp)) { Text(stringResource(action)) }
        }
    }
}
