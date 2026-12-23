package com.prismforge.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prismforge.app.model.EditSnapshot
import com.prismforge.app.ui.components.PrismPrimaryButton
import com.prismforge.app.ui.theme.CardBorder
import com.prismforge.app.ui.theme.CardSurface
import com.prismforge.app.ui.theme.MonoSm
import com.prismforge.app.ui.theme.OnSurface
import com.prismforge.app.ui.theme.OnSurfaceVariant
import com.prismforge.app.ui.theme.Primary
import com.prismforge.app.ui.theme.VioletAccent

/**
 * Edit History Stack matching edit_history_stack/screen.png:
 * Chronological non-destructive snapshot list where tapping any step restores it.
 */
@Composable
fun HistorySheet(
    snapshots: List<EditSnapshot>,
    activeSnapshotId: String?,
    onSelectSnapshot: (EditSnapshot) -> Unit,
    onRevertToOriginal: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    showFooterButtons: Boolean = true
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "EditParams Stack",
                style = MaterialTheme.typography.titleMedium,
                color = OnSurface
            )
            Text(
                text = "${snapshots.size} snapshots",
                style = MonoSm,
                color = OnSurfaceVariant
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            snapshots.forEach { snapshot ->
                val isActive = snapshot.id == activeSnapshotId
                Surface(
                    onClick = { onSelectSnapshot(snapshot) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = CardSurface,
                    border = BorderStroke(
                        width = if (isActive) 1.5.dp else 1.dp,
                        color = if (isActive) VioletAccent else CardBorder
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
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
                                text = snapshot.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = OnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = snapshot.subtitle,
                                style = MonoSm,
                                color = if (isActive) Primary else OnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (isActive) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = "Active snapshot",
                                tint = Primary,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Text(
                                text = snapshot.timestamp,
                                style = MonoSm,
                                color = OnSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (showFooterButtons) {
            HorizontalDivider(color = CardBorder, thickness = 1.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onRevertToOriginal) {
                    Text(
                        text = "Revert to Original",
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
