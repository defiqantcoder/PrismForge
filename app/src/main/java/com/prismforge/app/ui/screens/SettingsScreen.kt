package com.prismforge.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import com.prismforge.app.R
import com.prismforge.app.model.LocalModelInfo
import com.prismforge.app.model.PocketPalConnectionStatus
import com.prismforge.app.model.PocketPalState
import com.prismforge.app.pipeline.LocalModelRegistry
import com.prismforge.app.ui.components.ConnectedStatusPill
import com.prismforge.app.ui.components.ObsidianToggle
import com.prismforge.app.ui.components.PrismPrimaryButton
import com.prismforge.app.ui.components.StatusPill
import com.prismforge.app.ui.theme.CardBorder
import com.prismforge.app.ui.theme.CardSurface
import com.prismforge.app.ui.theme.ErrorColor
import com.prismforge.app.ui.theme.MonoSm
import com.prismforge.app.ui.theme.ObsidianBg
import com.prismforge.app.ui.theme.OfflineDot
import com.prismforge.app.ui.theme.OnSurface
import com.prismforge.app.ui.theme.OnSurfaceVariant
import com.prismforge.app.ui.theme.Primary
import com.prismforge.app.ui.theme.SurfaceHigh
import com.prismforge.app.ui.theme.SurfaceHighest
import com.prismforge.app.ui.theme.VioletAccent

@Composable
fun SettingsScreen(
    pocketPalState: PocketPalState,
    localModels: List<LocalModelInfo>,
    modelImportFeedback: String?,
    gpuAccelerationEnabled: Boolean,
    tiledInferenceEnabled: Boolean,
    stripExifByDefault: Boolean,
    previewUnfoldedLayout: Boolean,
    hfTokenSet: Boolean,
    hfTokenMasked: String,
    hfTokenStatus: String,
    hfTokenVerified: Boolean,
    hfTokenError: Boolean,
    hfTokenBusy: Boolean,
    hfDownloadProgress: Float,
    hfDownloadBytesLabel: String,
    activeDownloadModelId: String?,
    lastModelError: String?,
    lastCrashLog: String?,
    onEndpointChange: (String) -> Unit,
    onTestConnection: () -> Unit,
    onPreviewFallbackDialog: () -> Unit,
    onSaveHfToken: (String) -> Unit,
    onVerifyHfToken: (String?) -> Unit,
    onClearHfToken: () -> Unit,
    onBrowseHfModel: (modelId: String, defaultQuery: String) -> Unit,
    onCancelModelDownload: () -> Unit,
    onVerifyModel: (String) -> Unit,
    onImportModel: (String) -> Unit,
    onRemoveModel: (String) -> Unit,
    onClearCrashLog: () -> Unit,
    onGpuToggle: (Boolean) -> Unit,
    onTiledToggle: (Boolean) -> Unit,
    onStripExifToggle: (Boolean) -> Unit,
    onPreviewUnfoldedToggle: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var hfTokenInput by remember { mutableStateOf("") }
    var showHfToken by remember { mutableStateOf(false) }
    var copiedFeedback by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = OnSurface
                    )
                }
                Text(
                    text = "Settings & Local AI",
                    style = MaterialTheme.typography.titleLarge,
                    color = OnSurface
                )
            }

            StatusPill(
                label = stringResource(R.string.loopback_only),
                modifier = Modifier.padding(end = 8.dp)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Section 1: PocketPal Local LLM Bridge
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "PocketPal Local LLM Bridge",
                    style = MaterialTheme.typography.titleSmall,
                    color = OnSurfaceVariant
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Local Server Endpoint",
                                style = MaterialTheme.typography.titleSmall,
                                color = OnSurface
                            )
                            val connected = pocketPalState.status == PocketPalConnectionStatus.CONNECTED
                            val statusText = when (pocketPalState.status) {
                                PocketPalConnectionStatus.CONNECTED -> "Connected"
                                PocketPalConnectionStatus.CHECKING -> "Checking…"
                                PocketPalConnectionStatus.OFFLINE -> "Offline"
                            }
                            ConnectedStatusPill(label = statusText, isConnected = connected)
                        }

                        OutlinedTextField(
                            value = pocketPalState.endpointUrl,
                            onValueChange = onEndpointChange,
                            singleLine = true,
                            textStyle = MonoSm.copy(color = OnSurface),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ObsidianBg,
                                unfocusedContainerColor = ObsidianBg,
                                focusedBorderColor = VioletAccent,
                                unfocusedBorderColor = CardBorder,
                                focusedTextColor = OnSurface,
                                unfocusedTextColor = OnSurface
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = pocketPalState.activeModelName,
                                style = MonoSm,
                                color = OnSurfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            OutlinedButton(
                                onClick = onTestConnection,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, CardBorder),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "Test Connection",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = OnSurface
                                )
                            }
                        }

                        if (!pocketPalState.lastError.isNullOrBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = pocketPalState.lastError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ErrorColor,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onPreviewFallbackDialog) {
                                    Text("Fallback UI", color = Primary)
                                }
                            }
                        }
                    }
                }
            }

            // Section 2: Hugging Face Hub (Optional BYOK)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Hugging Face Hub (Optional BYOK)",
                    style = MaterialTheme.typography.titleSmall,
                    color = OnSurfaceVariant
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Access Token",
                                style = MaterialTheme.typography.titleSmall,
                                color = OnSurface
                            )
                            val dotColor = when {
                                hfTokenVerified -> OfflineDot
                                hfTokenError -> ErrorColor
                                hfTokenSet -> Primary
                                else -> OnSurfaceVariant
                            }
                            StatusPill(
                                label = hfTokenStatus,
                                dotColor = dotColor,
                                contentColor = if (hfTokenError) ErrorColor else OnSurface
                            )
                        }

                        OutlinedTextField(
                            value = hfTokenInput,
                            onValueChange = { hfTokenInput = it },
                            singleLine = true,
                            placeholder = {
                                Text(
                                    text = if (hfTokenSet && hfTokenMasked.isNotEmpty()) {
                                        hfTokenMasked
                                    } else {
                                        "hf_••••••••••••••••"
                                    },
                                    style = MonoSm,
                                    color = OnSurfaceVariant
                                )
                            },
                            textStyle = MonoSm.copy(color = OnSurface),
                            visualTransformation = if (showHfToken) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { showHfToken = !showHfToken }) {
                                    Icon(
                                        imageVector = if (showHfToken) {
                                            Icons.Outlined.VisibilityOff
                                        } else {
                                            Icons.Outlined.Visibility
                                        },
                                        contentDescription = if (showHfToken) "Hide token" else "Show token",
                                        tint = OnSurfaceVariant
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ObsidianBg,
                                unfocusedContainerColor = ObsidianBg,
                                focusedBorderColor = VioletAccent,
                                unfocusedBorderColor = CardBorder,
                                focusedTextColor = OnSurface,
                                unfocusedTextColor = OnSurface
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PrismPrimaryButton(
                                text = "Save Key",
                                onClick = {
                                    onSaveHfToken(hfTokenInput)
                                    hfTokenInput = ""
                                },
                                enabled = hfTokenInput.isNotBlank() && !hfTokenBusy,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { onVerifyHfToken(hfTokenInput.ifBlank { null }) },
                                enabled = (hfTokenInput.isNotBlank() || hfTokenSet) && !hfTokenBusy,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, CardBorder),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Verify Token",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = OnSurface
                                )
                            }
                            TextButton(
                                onClick = {
                                    hfTokenInput = ""
                                    onClearHfToken()
                                },
                                enabled = hfTokenSet && !hfTokenBusy,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "Clear Key",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (hfTokenSet) ErrorColor else OnSurfaceVariant
                                )
                            }
                        }

                        Text(
                            text = "Stored encrypted via Android Keystore. Used only when you manually download models—never during photo editing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OnSurfaceVariant
                        )
                    }
                }
            }

            // Section 3: On-Device Vision Models
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "On-Device Vision Models (ONNX / LiteRT)",
                    style = MaterialTheme.typography.titleSmall,
                    color = OnSurfaceVariant
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Column {
                        localModels.forEachIndexed { idx, model ->
                            val isDownloading = activeDownloadModelId == model.id
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = model.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = OnSurface
                                        )
                                        Text(
                                            text = model.metaLine,
                                            style = MonoSm,
                                            color = OnSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = model.statusLabel,
                                        style = com.prismforge.app.ui.theme.MonoXs,
                                        color = if (model.isReady) OfflineDot else Primary
                                    )
                                }

                                if (!model.verifyStatus.isNullOrBlank()) {
                                    Text(
                                        text = model.verifyStatus,
                                        style = com.prismforge.app.ui.theme.MonoXs,
                                        color = if (model.verifyStatus.startsWith("Valid")) OfflineDot else ErrorColor
                                    )
                                }

                                if (isDownloading) {
                                    LinearProgressIndicator(
                                        progress = { hfDownloadProgress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(CircleShape),
                                        color = VioletAccent,
                                        trackColor = SurfaceHighest
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = hfDownloadBytesLabel,
                                            style = MonoSm,
                                            color = OnSurfaceVariant
                                        )
                                        TextButton(
                                            onClick = onCancelModelDownload,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "Cancel",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ErrorColor
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val spec = LocalModelRegistry.supportedModels.firstOrNull { it.id == model.id }
                                        OutlinedButton(
                                            onClick = {
                                                onBrowseHfModel(model.id, spec?.defaultHfQuery ?: model.name)
                                            },
                                            enabled = activeDownloadModelId == null,
                                            shape = CircleShape,
                                            border = BorderStroke(1.dp, CardBorder),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "Browse HF",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = OnSurface
                                            )
                                        }

                                        if (model.statusLabel.startsWith("Installed")) {
                                            TextButton(
                                                onClick = { onVerifyModel(model.id) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = "Verify",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Primary
                                                )
                                            }
                                        }

                                        TextButton(
                                            onClick = {
                                                if (model.statusLabel.startsWith("Installed")) {
                                                    onRemoveModel(model.id)
                                                } else {
                                                    onImportModel(model.id)
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = if (model.statusLabel.startsWith("Installed")) "Remove" else "Import",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (model.statusLabel.startsWith("Installed")) ErrorColor else Primary
                                            )
                                        }
                                    }
                                }
                            }
                            if (idx < localModels.lastIndex) {
                                HorizontalDivider(color = CardBorder, thickness = 1.dp)
                            }
                        }
                    }
                }

                if (!modelImportFeedback.isNullOrBlank()) {
                    Text(
                        text = modelImportFeedback,
                        style = MonoSm,
                        color = if (modelImportFeedback.startsWith("Downloaded") || modelImportFeedback.startsWith("Installed")) {
                            OfflineDot
                        } else {
                            OnSurfaceVariant
                        }
                    )
                }
            }

            // Section 3: Hardware & Privacy Defaults
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Hardware & Privacy Defaults",
                    style = MaterialTheme.typography.titleSmall,
                    color = OnSurfaceVariant
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Column {
                        SettingsToggleRow(
                            title = "Vulkan NPU / GPU Acceleration",
                            subtitle = "Hardware delegate for ONNX & LiteRT",
                            checked = gpuAccelerationEnabled,
                            onCheckedChange = onGpuToggle
                        )
                        HorizontalDivider(color = CardBorder, thickness = 1.dp)
                        SettingsToggleRow(
                            title = "Tiled Inference (4000×3000+)",
                            subtitle = "Prevents GPU out-of-memory crashes",
                            checked = tiledInferenceEnabled,
                            onCheckedChange = onTiledToggle
                        )
                        HorizontalDivider(color = CardBorder, thickness = 1.dp)
                        SettingsToggleRow(
                            title = "Strip EXIF on Export by Default",
                            subtitle = "Removes GPS, serial, and timestamps",
                            checked = stripExifByDefault,
                            onCheckedChange = onStripExifToggle
                        )
                        HorizontalDivider(color = CardBorder, thickness = 1.dp)
                        SettingsToggleRow(
                            title = "Preview Unfolded Foldable Layout",
                            subtitle = "Force two-pane editor for layout testing",
                            checked = previewUnfoldedLayout,
                            onCheckedChange = onPreviewUnfoldedToggle
                        )
                    }
                }
            }

            // Section 4: Diagnostics & Crash Log
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Diagnostics & Crash Log",
                    style = MaterialTheme.typography.titleSmall,
                    color = OnSurfaceVariant
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val displayError = lastCrashLog ?: lastModelError
                        Text(
                            text = displayError?.take(280)
                                ?: "No crashes or native model fallback errors recorded.",
                            style = com.prismforge.app.ui.theme.MonoXs,
                            color = if (displayError != null) ErrorColor else OnSurfaceVariant
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val textToCopy = lastCrashLog ?: lastModelError ?: return@OutlinedButton
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("PrismForge Error Log", textToCopy))
                                    copiedFeedback = true
                                },
                                enabled = displayError != null,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, CardBorder),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (copiedFeedback) "Copied!" else "Copy Last Error",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = OnSurface
                                )
                            }

                            if (displayError != null) {
                                TextButton(onClick = {
                                    copiedFeedback = false
                                    onClearCrashLog()
                                }) {
                                    Text(
                                        text = "Clear Log",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = OnSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Diagnostic / Phase 3 note
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = SurfaceHigh.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Text(
                    text = "Zero cloud APIs, analytics, or content filters are bundled. External HTTPS is allowed only when you manually tap Verify Token, Browse HF, or Download in Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = OnSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = OnSurfaceVariant
            )
        }
        ObsidianToggle(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
