package com.ms.jhaanko.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ms.jhaanko.R
import com.ms.jhaanko.autoadjust.AutoAdjustState
import com.ms.jhaanko.data.IconPosition
import com.ms.jhaanko.data.PeekSettings
import kotlin.math.roundToInt

enum class SettingsSection { WHEN, POSITION }

/** Everything that is set once and then left alone. Opens scrolled to [section]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsSheet(
    section: SettingsSection,
    settings: PeekSettings,
    tuning: Boolean,
    autoAdjust: AutoAdjustState,
    onDismiss: () -> Unit,
    onAutoAdjust: () -> Unit,
    onTuningChange: (Boolean) -> Unit,
    onPositionChange: ((IconPosition) -> IconPosition) -> Unit,
    onChange: ((PeekSettings) -> PeekSettings) -> Unit,
) {
    val scroll = rememberScrollState()
    var positionTop by remember { mutableIntStateOf(0) }
    LaunchedEffect(section, positionTop) {
        if (section == SettingsSection.POSITION && positionTop > 0) scroll.scrollTo(positionTop)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.verticalScroll(scroll).padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            SheetTitle(stringResource(R.string.section_when))
            LabeledSlider(
                label = stringResource(R.string.repeat_every),
                value = settings.intervalSeconds.toFloat(),
                range = 5f..120f,
                valueText = stringResource(R.string.seconds, settings.intervalSeconds),
            ) { v -> onChange { it.copy(intervalSeconds = v.roundToInt()) } }
            ToggleRow(stringResource(R.string.on_charge), settings.onCharge) { on -> onChange { it.copy(onCharge = on) } }
            ToggleRow(stringResource(R.string.on_low), settings.onLow, stringResource(R.string.on_low_body)) { on -> onChange { it.copy(onLow = on) } }
            ToggleRow(stringResource(R.string.on_unlock), settings.onUnlock) { on -> onChange { it.copy(onUnlock = on) } }
            LabeledSlider(
                label = stringResource(R.string.slider_speed),
                value = settings.speed,
                range = 0.5f..2f,
                valueText = stringResource(R.string.value_percent, (settings.speed * 100).roundToInt()),
            ) { v -> onChange { it.copy(speed = v) } }
            ToggleRow(
                title = stringResource(R.string.festival_looks),
                body = stringResource(R.string.festival_looks_body),
                checked = settings.festivalLooks,
            ) { on -> onChange { it.copy(festivalLooks = on) } }

            SheetTitle(
                stringResource(R.string.section_position),
                Modifier.onGloballyPositioned { positionTop = it.positionInParent().y.roundToInt() },
            )
            AutoAdjustCard(autoAdjust, onAutoAdjust)
            ManualPosition(settings, tuning, startOpen = autoAdjust == AutoAdjustState.FAILED, onTuningChange, onPositionChange, onChange)
        }
    }
}

@Composable
private fun SheetTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        modifier = modifier.padding(top = 8.dp, bottom = 8.dp).semantics { heading() },
    )
}

@Composable
private fun AutoAdjustCard(state: AutoAdjustState, onStart: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                stringResource(
                    when (state) {
                        AutoAdjustState.DONE -> R.string.auto_adjust_done
                        AutoAdjustState.FAILED -> R.string.auto_adjust_failed
                        AutoAdjustState.IDLE, AutoAdjustState.RUNNING -> R.string.auto_adjust_body
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onClick = onStart,
                enabled = state != AutoAdjustState.RUNNING,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                ),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.auto_adjust_button), style = MaterialTheme.typography.titleMedium) }
        }
    }
}

@Composable
private fun ManualPosition(
    settings: PeekSettings,
    tuning: Boolean,
    startOpen: Boolean,
    onTuningChange: (Boolean) -> Unit,
    onPositionChange: ((IconPosition) -> IconPosition) -> Unit,
    onChange: ((PeekSettings) -> PeekSettings) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(startOpen) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) {
                open = !open
                if (!open) onTuningChange(false)
            }
            .heightIn(min = 60.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.adjust_manually), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.adjust_manually_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ChevronIcon(Modifier.rotate(turn))
    }
    AnimatedVisibility(open) {
        Column {
            val position = settings.position
            ToggleRow(
                title = stringResource(R.string.tuning_title),
                body = stringResource(if (settings.enabled) R.string.tuning_body else R.string.tuning_needs_service),
                checked = tuning,
                enabled = settings.enabled,
                onCheckedChange = onTuningChange,
            )
            DpSlider(R.string.slider_right, position.rightMarginDp, 0f..140f) { v -> onPositionChange { it.copy(rightMarginDp = v) } }
            DpSlider(R.string.slider_vertical, position.verticalOffsetDp, -16f..16f) { v -> onPositionChange { it.copy(verticalOffsetDp = v) } }
            DpSlider(R.string.slider_width, position.widthDp, 8f..60f) { v -> onPositionChange { it.copy(widthDp = v) } }
            DpSlider(R.string.slider_height, position.heightDp, 6f..28f) { v -> onPositionChange { it.copy(heightDp = v) } }
            LabeledSlider(
                label = stringResource(R.string.slider_size),
                value = settings.characterScale,
                range = 0.6f..2f,
                valueText = stringResource(R.string.value_percent, (settings.characterScale * 100).roundToInt()),
            ) { v -> onChange { it.copy(characterScale = v) } }
            OutlinedButton(onClick = { onPositionChange { IconPosition() } }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.reset_position))
            }
        }
    }
}

@Composable
private fun DpSlider(label: Int, value: Float, range: ClosedFloatingPointRange<Float>, onValueChange: (Float) -> Unit) =
    LabeledSlider(
        label = stringResource(label),
        value = value,
        range = range,
        valueText = stringResource(R.string.value_dp, String.format(LocalConfiguration.current.locales[0], "%.1f", value)),
        onValueChange = onValueChange,
    )
