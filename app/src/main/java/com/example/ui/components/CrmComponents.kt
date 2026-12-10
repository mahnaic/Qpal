package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.DealStage
import com.example.data.model.LeadStatus
import com.example.data.model.NoteSentiment
import com.example.data.model.TaskPriority
import com.example.ui.theme.Amber100
import com.example.ui.theme.Amber600
import com.example.ui.theme.Amber900
import com.example.ui.theme.Cobalt100
import com.example.ui.theme.Cobalt600
import com.example.ui.theme.Cobalt900
import com.example.ui.theme.Crimson100
import com.example.ui.theme.Crimson600
import com.example.ui.theme.Crimson900
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Emerald900
import com.example.ui.theme.SlateInk200
import com.example.ui.theme.SlateInk500
import com.example.ui.theme.SlateInk700
import com.example.ui.theme.SlateInk900
import com.example.ui.theme.Violet100
import com.example.ui.theme.Violet600
import com.example.ui.util.FormatUtils

fun DealStage.accentColor(): Color = when (this) {
    DealStage.LEAD -> SlateInk500
    DealStage.QUALIFIED -> Cobalt600
    DealStage.PROPOSAL -> Violet600
    DealStage.NEGOTIATION -> Amber600
    DealStage.WON -> Emerald600
    DealStage.LOST -> Crimson600
}

fun DealStage.containerColor(): Color = when (this) {
    DealStage.LEAD -> SlateInk200
    DealStage.QUALIFIED -> Cobalt100
    DealStage.PROPOSAL -> Violet100
    DealStage.NEGOTIATION -> Amber100
    DealStage.WON -> Emerald100
    DealStage.LOST -> Crimson100
}

fun DealStage.contentColor(): Color = when (this) {
    DealStage.LEAD -> SlateInk900
    DealStage.QUALIFIED -> Cobalt900
    DealStage.PROPOSAL -> Violet600
    DealStage.NEGOTIATION -> Amber900
    DealStage.WON -> Emerald900
    DealStage.LOST -> Crimson900
}

fun LeadStatus.colors(): Pair<Color, Color> = when (this) {
    LeadStatus.LEAD -> SlateInk200 to SlateInk900
    LeadStatus.PROSPECT -> Cobalt100 to Cobalt900
    LeadStatus.CUSTOMER -> Emerald100 to Emerald900
    LeadStatus.CHURNED -> Crimson100 to Crimson900
}

fun NoteSentiment.colors(): Pair<Color, Color> = when (this) {
    NoteSentiment.POSITIVE -> Emerald100 to Emerald900
    NoteSentiment.NEUTRAL -> SlateInk200 to SlateInk900
    NoteSentiment.AT_RISK -> Crimson100 to Crimson900
}

fun TaskPriority.colors(): Pair<Color, Color> = when (this) {
    TaskPriority.HIGH -> Crimson100 to Crimson900
    TaskPriority.MEDIUM -> Amber100 to Amber900
    TaskPriority.LOW -> SlateInk200 to SlateInk700
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = text,
            color = contentColor,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun ContactMonogram(
    name: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val palette = listOf(
        Cobalt100 to Cobalt900,
        Emerald100 to Emerald900,
        Amber100 to Amber900,
        Violet100 to Violet600,
    )
    val idx = (name.hashCode().and(0x7fffffff)) % palette.size
    val (bg, fg) = palette[idx]
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = FormatUtils.initialsFor(name),
            color = fg,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String,
    actionTestTag: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.testTag(actionTestTag),
            ) {
                Text(text = actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun <T> OptionalEntitySelectorRow(
    label: String,
    items: List<T>,
    selectedId: String?,
    idOf: (T) -> String,
    labelOf: (T) -> String,
    onSelect: (T?) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = selectedId.isNullOrBlank(),
                    onClick = { onSelect(null) },
                    label = { Text("None") },
                )
            }
            items(items, key = idOf) { item ->
                FilterChip(
                    selected = selectedId == idOf(item),
                    onClick = { onSelect(item) },
                    label = {
                        Text(
                            text = labelOf(item),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
    }
}

@Composable
fun MetaLinkChip(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
