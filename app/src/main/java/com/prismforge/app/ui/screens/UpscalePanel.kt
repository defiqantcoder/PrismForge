package com.prismforge.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prismforge.app.R
import com.prismforge.app.model.PhotoMetadata
import com.prismforge.app.model.UpscaleEngine
import com.prismforge.app.ui.components.BeforeAfterCanvas
import com.prismforge.app.ui.components.PrismPrimaryButton
import com.prismforge.app.ui.components.StatusPill
import com.prismforge.app.ui.theme.CardBorder
import com.prismforge.app.ui.theme.CardSurface
import com.prismforge.app.ui.theme.MonoSm
import com.prismforge.app.ui.theme.ObsidianBg
import com.prismforge.app.ui.theme.OnSurface
import com.prismforge.app.ui.theme.OnSurfaceVariant
import com.prismforge.app.ui.theme.OutlineColor
import com.prismforge.app.ui.theme.Primary
import com.prismforge.app.ui.theme.VioletAccent

@Composable
fun UpscalePanel(
    metadata: PhotoMetadata,
    originalBitmap: Bitmap?,
    adjustedBitmap: Bitmap?,
    selectedEngine: UpscaleEngine,
    onSelectEngine: (UpscaleEngine) -> Unit,
    onProcessClick: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    embeddedInEditor: Boolean = false
) {
    val context = LocalContext.current
    var cropSplit by remember { mutableFloatStateOf(0.5f) }

    // Fallback to the crisp macro crop sample only when no preview bitmap is available
    val fallbackCrop = remember(context, originalBitmap, adjustedBitmap) {
        if (originalBitmap == null && adjustedBitmap == null) {
            BitmapFactory.decodeResource(context.resources, R.drawable.sample_macro)
        } else {
            null
        }
    }

    val targetW = metadata.width * selectedEngine.scaleFactor
    val targetH = metadata.height * selectedEngine.scaleFactor

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .then(if (!embeddedInEditor) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (embeddedInEditor) 0.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (!embeddedInEditor) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Back to editor",
                                tint = OnSurface
                            )
                        }
                        Column(modifier = Modifier.padding(end = 8.dp)) {
                            Text(
                                text = "Upscale & Detail",
                                style = MaterialTheme.typography.titleMedium,
                                color = OnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = metadata.fileName,
                                style = MonoSm,
                                color = OnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    StatusPill(label = "Offline NPU")
                }
            }

            // 100% Detail Crop Preview
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "100% Detail Crop Preview",
                        style = MaterialTheme.typography.labelMedium,
                        color = OnSurfaceVariant
                    )
                    Text(
                        text = "${metadata.width}×${metadata.height} → ${targetW}×${targetH}",
                        style = MonoSm,
                        color = Primary
                    )
                }

                BeforeAfterCanvas(
                    originalBitmap = originalBitmap ?: fallbackCrop,
                    adjustedBitmap = adjustedBitmap ?: fallbackCrop,
                    splitPosition = cropSplit,
                    compareEnabled = true,
                    onSplitChange = { cropSplit = it },
                    beforeLabel = "1x Original",
                    afterLabel = if (selectedEngine == UpscaleEngine.OPENCV_FAST) {
                        "Sharpened"
                    } else {
                        "${selectedEngine.scaleFactor}x Enhanced"
                    },
                    afterLabelBorderColor = VioletAccent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                )
            }

            // Engine Selector Cards
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Select Enhancement Model",
                    style = MaterialTheme.typography.titleSmall,
                    color = OnSurface
                )

                UpscaleEngine.entries.forEach { engine ->
                    val isSelected = engine == selectedEngine
                    Surface(
                        onClick = { onSelectEngine(engine) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) VioletAccent else CardBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = engine.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = OnSurface
                                )
                                Text(
                                    text = engine.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OnSurfaceVariant
                                )
                                Text(
                                    text = engine.metaLine,
                                    style = MonoSm,
                                    color = if (isSelected) Primary else OnSurfaceVariant
                                )
                            }

                            Icon(
                                imageVector = if (isSelected) {
                                    Icons.Outlined.CheckCircle
                                } else {
                                    Icons.Outlined.RadioButtonUnchecked
                                },
                                contentDescription = null,
                                tint = if (isSelected) Primary else OutlineColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
        }

        // Bottom Processing Note + CTA
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (embeddedInEditor) 0.dp else 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Memory,
                    contentDescription = null,
                    tint = OnSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Model weights stored locally. Processing uses device NPU/GPU.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            PrismPrimaryButton(
                text = selectedEngine.buttonLabel,
                onClick = onProcessClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            )
        }
    }
}
