package com.prismforge.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prismforge.app.ui.theme.CardBorder
import com.prismforge.app.ui.theme.CardSurface
import com.prismforge.app.ui.theme.OfflineDot
import com.prismforge.app.ui.theme.OnPrimaryContainer
import com.prismforge.app.ui.theme.OnStatusOfflineContainer
import com.prismforge.app.ui.theme.OnSurface
import com.prismforge.app.ui.theme.PrimaryContainer
import com.prismforge.app.ui.theme.StatusOfflineContainer
import com.prismforge.app.ui.theme.VioletAccent

@Composable
fun StatusPill(
    label: String,
    modifier: Modifier = Modifier,
    dotColor: Color = OfflineDot,
    containerColor: Color = CardSurface,
    contentColor: Color = OnSurface,
    borderColor: Color = CardBorder
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ConnectedStatusPill(
    label: String,
    isConnected: Boolean,
    modifier: Modifier = Modifier
) {
    StatusPill(
        label = label,
        modifier = modifier,
        dotColor = if (isConnected) OfflineDot else Color(0xFFF59E0B),
        containerColor = if (isConnected) StatusOfflineContainer.copy(alpha = 0.55f) else CardSurface,
        contentColor = if (isConnected) OnStatusOfflineContainer else OnSurface,
        borderColor = if (isConnected) OfflineDot.copy(alpha = 0.45f) else CardBorder
    )
}

@Composable
fun PrismPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    leadingIcon: (@Composable () -> Unit)? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = PrimaryContainer,
            contentColor = OnPrimaryContainer,
            disabledContainerColor = PrimaryContainer.copy(alpha = 0.4f),
            disabledContentColor = OnPrimaryContainer.copy(alpha = 0.5f)
        ),
        contentPadding = contentPadding
    ) {
        if (leadingIcon != null) {
            leadingIcon()
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ObsidianToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackColor = if (checked) VioletAccent else Color(0xFF2D313E)
    val thumbAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart

    Surface(
        onClick = { onCheckedChange(!checked) },
        modifier = modifier
            .width(44.dp)
            .height(26.dp),
        shape = CircleShape,
        color = trackColor,
        border = if (checked) null else BorderStroke(1.dp, Color(0xFF454958))
    ) {
        Box(
            modifier = Modifier.padding(3.dp),
            contentAlignment = thumbAlignment
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (checked) OnPrimaryContainer else Color(0xFFA8AAB8))
            )
        }
    }
}

@Composable
fun FormatBadge(
    text: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xD90D0E12))
            .border(1.dp, CardBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            style = com.prismforge.app.ui.theme.MonoXs,
            color = OnSurface,
            maxLines = 1
        )
    }
}
