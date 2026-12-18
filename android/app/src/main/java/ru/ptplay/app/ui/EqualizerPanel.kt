package ru.ptplay.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.ptplay.app.eq.EqLayout
import ru.ptplay.app.eq.parseGains
import ru.ptplay.app.ui.theme.Gold
import ru.ptplay.app.ui.theme.Ink
import ru.ptplay.app.ui.theme.Mute
import ru.ptplay.app.ui.theme.Panel

@Composable
fun EqualizerPanel(state: PlayerUiState, vm: PlayerViewModel) {
    val settings = state.settings
    val layout = EqLayout.fromBands(settings.eqBands)
    val gains = parseGains(settings.eqGains, layout)
    Column(
        Modifier
            .fillMaxSize()
            .background(Ink.copy(alpha = 0.96f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Эквалайзер", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(if (settings.eqEnabled) "Вкл" else "Выкл", color = Mute, fontSize = 13.sp, modifier = Modifier.padding(end = 6.dp))
            Switch(checked = settings.eqEnabled, onCheckedChange = vm::setEqEnabled)
            Text("Закрыть", color = Gold, modifier = Modifier.clickable { vm.setEqOpen(false) }.padding(start = 8.dp, top = 8.dp, bottom = 8.dp))
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(10, 12, 20).forEach { bands ->
                val selected = layout.bands == bands
                Text(
                    "$bands",
                    color = if (selected) Ink else Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) Gold else Panel)
                        .clickable { vm.setEqLayout(bands) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    fontSize = 13.sp,
                )
            }
            Preset("Ровно") { vm.applyEqPreset("flat") }
            Preset("Бас") { vm.applyEqPreset("bass") }
            Preset("Вокал") { vm.applyEqPreset("vocal") }
            Preset("Верх") { vm.applyEqPreset("treble") }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Предусиление ${"%.1f".format(settings.eqPreampDb)} дБ", color = Mute, fontSize = 12.sp)
            Slider(
                value = settings.eqPreampDb,
                onValueChange = vm::setEqPreamp,
                valueRange = -12f..6f,
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp)
                    .padding(start = 8.dp),
            )
        }
        Row(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            gains.forEachIndexed { index, gain ->
                BandSlider(
                    freq = layout.frequencies[index],
                    gain = gain,
                    onGain = { vm.setEqBand(index, it) },
                )
            }
        }
    }
}

@Composable
private fun Preset(title: String, onClick: () -> Unit) {
    Text(
        title,
        color = Color.White,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Panel)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        fontSize = 12.sp,
    )
}

@Composable
private fun BandSlider(freq: Float, gain: Float, onGain: (Float) -> Unit) {
    Column(
        Modifier
            .width(52.dp)
            .fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("%+.0f".format(gain), color = Gold, fontSize = 11.sp)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.5f),
                contentAlignment = Alignment.Center,
            ) {
                val track = maxHeight.coerceAtLeast(1.dp)
                Slider(
                    value = gain,
                    onValueChange = onGain,
                    valueRange = -12f..12f,
                    modifier = Modifier
                        .verticalEqTrack()
                        .requiredWidth(track)
                        .requiredHeight(42.dp),
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(Gold),
                )
                Text(
                    "0",
                    color = Gold,
                    fontSize = 9.sp,
                    modifier = Modifier.align(Alignment.CenterStart),
                )
            }
        }
        Text(labelOf(freq), color = Color.White, fontSize = 11.sp, maxLines = 1)
        Text(if (freq >= 1000f) "кГц" else "Гц", color = Mute, fontSize = 10.sp)
    }
}

private fun Modifier.verticalEqTrack(): Modifier = layout { measurable, constraints ->
    val swapped = Constraints(
        minWidth = constraints.minHeight,
        maxWidth = constraints.maxHeight,
        minHeight = constraints.minWidth,
        maxHeight = constraints.maxWidth,
    )
    val placeable = measurable.measure(swapped)
    layout(placeable.height, placeable.width) {
        placeable.placeRelative(
            x = (placeable.height - placeable.width) / 2,
            y = (placeable.width - placeable.height) / 2,
        )
    }
}.graphicsLayer {
    rotationZ = 270f
}

private fun labelOf(freq: Float): String =
    if (freq >= 1000f) {
        val khz = freq / 1000f
        if (khz >= 10f || khz == khz.toInt().toFloat()) "%.0f".format(java.util.Locale.US, khz) else "%.1f".format(java.util.Locale.US, khz)
    } else if (freq < 100f && freq != freq.toInt().toFloat()) {
        "%.1f".format(java.util.Locale.US, freq)
    } else {
        "%.0f".format(java.util.Locale.US, freq)
    }

