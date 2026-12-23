package com.prismforge.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.prismforge.app.model.AdjustSubTab
import com.prismforge.app.model.EditParams
import com.prismforge.app.ui.components.PrecisionSlider
import com.prismforge.app.ui.components.PrismPrimaryButton
import com.prismforge.app.ui.theme.CardBorder
import com.prismforge.app.ui.theme.OnSurface
import com.prismforge.app.ui.theme.OnSurfaceVariant
import com.prismforge.app.ui.theme.VioletAccent
import kotlin.math.roundToInt

/**
 * Manual Adjust Panel matching manual_adjust_panel/screen.png:
 * Sub-tabs (Light, Color, Detail, Effects, Optics) + precision midpoint-tick sliders.
 */
@Composable
fun AdjustPanel(
    params: EditParams,
    activeSubTab: AdjustSubTab,
    onSubTabChange: (AdjustSubTab) -> Unit,
    onParamChange: ((EditParams) -> EditParams) -> Unit,
    onCommitStep: (label: String, previous: EditParams) -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    showFooterButtons: Boolean = true
) {
    var dragSnapshot by remember { mutableStateOf<EditParams?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Sub-tabs bar
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AdjustSubTab.entries.filter { it != AdjustSubTab.OPTICS }.forEach { tab ->
                    val selected = tab == activeSubTab
                    Column(
                        modifier = Modifier
                            .clickable { onSubTabChange(tab) }
                            .padding(horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) OnSurface else OnSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(2.dp)
                                .background(if (selected) VioletAccent else Color.Transparent)
                        )
                    }
                }
            }
            HorizontalDivider(color = CardBorder, thickness = 1.dp)
        }

        // Precision Sliders for active sub-tab
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            fun startDrag() {
                dragSnapshot = params
            }

            fun endDrag(label: String) {
                dragSnapshot?.let { prev -> onCommitStep(label, prev) }
                dragSnapshot = null
            }

            when (activeSubTab) {
                AdjustSubTab.LIGHT -> {
                    PrecisionSlider(
                        label = "Exposure",
                        valueText = "${EditParams.formatEv(params.exposure)} EV",
                        value = params.exposure,
                        valueRange = -2.0f..2.0f,
                        bipolar = true,
                        onDragStart = ::startDrag,
                        onDragEnd = { endDrag("Manual Adjust: Exposure") },
                        onValueChange = { v -> onParamChange { it.copy(exposure = v) } }
                    )
                    PrecisionSlider(
                        label = "Highlights",
                        valueText = EditParams.formatSigned(params.highlights),
                        value = params.highlights.toFloat(),
                        valueRange = -100f..100f,
                        bipolar = true,
                        onDragStart = ::startDrag,
                        onDragEnd = { endDrag("Manual Adjust: Highlights") },
                        onValueChange = { v -> onParamChange { it.copy(highlights = v.roundToInt()) } }
                    )
                    PrecisionSlider(
                        label = "Shadows",
                        valueText = EditParams.formatSigned(params.shadows),
                        value = params.shadows.toFloat(),
                        valueRange = -100f..100f,
                        bipolar = true,
                        onDragStart = ::startDrag,
                        onDragEnd = { endDrag("Manual Adjust: Shadows") },
                        onValueChange = { v -> onParamChange { it.copy(shadows = v.roundToInt()) } }
                    )
                    PrecisionSlider(
                        label = "Contrast",
                        valueText = EditParams.formatSigned(params.contrast),
                        value = params.contrast.toFloat(),
                        valueRange = -100f..100f,
                        bipolar = true,
                        onDragStart = ::startDrag,
                        onDragEnd = { endDrag("Manual Adjust: Contrast") },
                        onValueChange = { v -> onParamChange { it.copy(contrast = v.roundToInt()) } }
                    )
                    PrecisionSlider(
                        label = "Clarity",
                        valueText = EditParams.formatSigned(params.clarity),
                        value = params.clarity.toFloat(),
                        valueRange = -100f..100f,
                        bipolar = true,
                        onDragStart = ::startDrag,
                        onDragEnd = { endDrag("Manual Adjust: Clarity") },
                        onValueChange = { v -> onParamChange { it.copy(clarity = v.roundToInt()) } }
                    )
                }

                AdjustSubTab.COLOR -> {
                    PrecisionSlider(
                        label = "Warmth",
                        valueText = EditParams.formatSigned(params.warmth),
                        value = params.warmth.toFloat(),
                        valueRange = -100f..100f,
                        bipolar = true,
                        onDragStart = ::startDrag,
                        onDragEnd = { endDrag("Manual Adjust: Warmth") },
                        onValueChange = { v -> onParamChange { it.copy(warmth = v.roundToInt()) } }
                    )
                    PrecisionSlider(
                        label = "Tint",
                        valueText = EditParams.formatSigned(params.tint),
                        value = params.tint.toFloat(),
                        valueRange = -100f..100f,
                        bipolar = true,
                        onDragStart = ::startDrag,
                        onDragEnd = { endDrag("Manual Adjust: Tint") },
                        onValueChange = { v -> onParamChange { it.copy(tint = v.roundToInt()) } }
                    )
                    PrecisionSlider(
                        label = "Vibrance",
                        valueText = EditParams.formatSigned(params.vibrance),
                        value = params.vibrance.toFloat(),
                        valueRange = -100f..100f,
                        bipolar = true,
                        onDragStart = ::startDrag,
                        onDragEnd = { endDrag("Manual Adjust: Vibrance") },
                        onValueChange = { v -> onParamChange { it.copy(vibrance = v.roundToInt()) } }
                    )
                    PrecisionSlider(
                        label = "Saturation",
                        valueText = EditParams.formatSigned(params.saturation),
                        value = params.saturation.toFloat(),
                        valueRange = -100f..100f,
                        bipolar = true,
                        onDragStart = ::startDrag,
                        onDragEnd = { endDrag("Manual Adjust: Saturation") },
                        onValueChange = { v -> onParamChange { it.copy(saturation = v.roundToInt()) } }
                    )
                }

                AdjustSubTab.DETAIL -> {
                    PrecisionSlider(
                        label = "Denoise",
                        valueText = "${params.denoise}",
                        value = params.denoise.toFloat(),
                        valueRange = 0f..100f,
                        bipolar = false,
                        onDragStart = ::startDrag,
                        onDragEnd = { endDrag("Manual Adjust: Denoise") },
                        onValueChange = { v -> onParamChange { it.copy(denoise = v.roundToInt()) } }
                    )
                    PrecisionSlider(
                        label = "Sharpen",
                        valueText = "${params.sharpen}",
                        value = params.sharpen.toFloat(),
                        valueRange = 0f..100f,
                        bipolar = false,
                        onDragStart = ::startDrag,
                        onDragEnd = { endDrag("Manual Adjust: Sharpen") },
                        onValueChange = { v -> onParamChange { it.copy(sharpen = v.roundToInt()) } }
                    )
                    PrecisionSlider(
                        label = "Dehaze",
                        valueText = "${params.dehaze}",
                        value = params.dehaze.toFloat(),
                        valueRange = 0f..100f,
                        bipolar = false,
                        onDragStart = ::startDrag,
                        onDragEnd = { endDrag("Manual Adjust: Dehaze") },
                        onValueChange = { v -> onParamChange { it.copy(dehaze = v.roundToInt()) } }
                    )
                }

                AdjustSubTab.EFFECTS -> {
                    PrecisionSlider(
                        label = "Vignette",
                        valueText = EditParams.formatSigned(params.vignette),
                        value = params.vignette.toFloat(),
                        valueRange = -100f..100f,
                        bipolar = true,
                        onDragStart = ::startDrag,
                        onDragEnd = { endDrag("Manual Adjust: Vignette") },
                        onValueChange = { v -> onParamChange { it.copy(vignette = v.roundToInt()) } }
                    )
                    PrecisionSlider(
                        label = "Film Grain",
                        valueText = "${params.grain}",
                        value = params.grain.toFloat(),
                        valueRange = 0f..100f,
                        bipolar = false,
                        onDragStart = ::startDrag,
                        onDragEnd = { endDrag("Manual Adjust: Film Grain") },
                        onValueChange = { v -> onParamChange { it.copy(grain = v.roundToInt()) } }
                    )
                }

                AdjustSubTab.OPTICS -> {
                    PrecisionSlider(
                        label = "Chromatic Aberration",
                        valueText = "${params.chromaticAberration}",
                        value = params.chromaticAberration.toFloat(),
                        valueRange = 0f..100f,
                        bipolar = false,
                        onDragStart = ::startDrag,
                        onDragEnd = { endDrag("Manual Adjust: Chromatic Fix") },
                        onValueChange = { v -> onParamChange { it.copy(chromaticAberration = v.roundToInt()) } }
                    )
                    PrecisionSlider(
                        label = "Lens Distortion",
                        valueText = EditParams.formatSigned(params.distortion),
                        value = params.distortion.toFloat(),
                        valueRange = -100f..100f,
                        bipolar = true,
                        onDragStart = ::startDrag,
                        onDragEnd = { endDrag("Manual Adjust: Distortion") },
                        onValueChange = { v -> onParamChange { it.copy(distortion = v.roundToInt()) } }
                    )
                }
            }
        }

        if (showFooterButtons) {
            HorizontalDivider(color = CardBorder, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onReset) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelLarge,
                        color = OnSurfaceVariant
                    )
                }
                PrismPrimaryButton(
                    text = "Done",
                    onClick = onDone,
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp)
                )
            }
        }
    }
}
