package com.ibnuh.measure

import android.graphics.Color.TRANSPARENT
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ibnuh.measure.level.LevelScreen
import com.ibnuh.measure.measure.MeasureScreen
import com.ibnuh.measure.measure.MeasureViewModel
import com.ibnuh.measure.ui.Ink
import com.ibnuh.measure.ui.MeasureTheme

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

@Composable
private fun App(model: MeasureViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.MEASURE) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when (tab) {
            Tab.MEASURE -> MeasureScreen(model)
            Tab.LEVEL -> LevelScreen()
        }
        TabBar(
            tab, { tab = it },
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 12.dp),
        )
    }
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
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                Arrangement.spacedBy(8.dp),
                Alignment.CenterVertically,
            ) {
                Icon(painterResource(tab.icon), null, Modifier.size(20.dp), tint = Color.White)
                Text(stringResource(tab.label), color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
