package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun rememberShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "qpal_shimmer_wave")
    val translateAnim by transition.animateFloat(
        initialValue = -360f,
        targetValue = 1360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "qpal_shimmer_offset",
    )

    val baseColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
    val highlightColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)

    return Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(x = translateAnim, y = 0f),
        end = Offset(x = translateAnim + 420f, y = 260f),
    )
}

@Composable
fun ShimmerBlock(
    brush: Brush,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush),
    )
}

@Composable
fun TopBarTeamPillShimmer(modifier: Modifier = Modifier) {
    val brush = rememberShimmerBrush()
    ShimmerBlock(
        brush = brush,
        shape = RoundedCornerShape(100.dp),
        modifier = modifier
            .width(86.dp)
            .height(14.dp),
    )
}

@Composable
private fun SkeletonSurfaceCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content,
        )
    }
}

@Composable
fun WorkspaceSkeletonHost(
    activeRoute: String,
    userDisplayName: String?,
    modifier: Modifier = Modifier,
) {
    val brush = rememberShimmerBrush()
    val greetingName = userDisplayName
        ?.trim()
        ?.takeIf { it.isNotBlank() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("workspace_skeleton_loading"),
        contentAlignment = Alignment.TopCenter,
    ) {
        when (activeRoute) {
            "contacts" -> ContactsSkeletonContent(brush = brush, greetingName = greetingName)
            "notes" -> NotesSkeletonContent(brush = brush, greetingName = greetingName)
            "tasks" -> TasksSkeletonContent(brush = brush, greetingName = greetingName)
            else -> PipelineSkeletonContent(brush = brush, greetingName = greetingName)
        }
    }
}

@Composable
private fun SkeletonGreetingHeader(
    greetingName: String?,
    sectionTitle: String,
    brush: Brush,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
    ) {
        Text(
            text = if (greetingName != null) "Welcome back, $greetingName" else "Welcome back",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = sectionTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            ShimmerBlock(
                brush = brush,
                shape = RoundedCornerShape(100.dp),
                modifier = Modifier
                    .width(64.dp)
                    .height(14.dp),
            )
        }
    }
}

@Composable
private fun PipelineSkeletonContent(
    brush: Brush,
    greetingName: String?,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        userScrollEnabled = false,
    ) {
        item(key = "skeleton_pipeline_greeting") {
            SkeletonGreetingHeader(
                greetingName = greetingName,
                sectionTitle = "Your Pipeline",
                brush = brush,
            )
        }

        // Featured Deal Card Skeleton (square emblem + 3 staggered bars + dual action buttons)
        item(key = "skeleton_pipeline_lead_card") {
            SkeletonSurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                ) {
                    ShimmerBlock(
                        brush = brush,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(64.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ShimmerBlock(
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.42f)
                                .height(14.dp),
                        )
                        ShimmerBlock(
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .height(14.dp),
                        )
                        ShimmerBlock(
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .height(14.dp),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp),
                    ) {}
                    ShimmerBlock(
                        brush = brush,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp),
                    )
                }
            }
        }

        // Executive Forecast & Gauge Card Skeleton
        item(key = "skeleton_pipeline_gauge_card") {
            SkeletonSurfaceCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(4.dp))
                    SkeletonGaugeArch(brush = brush)
                    Spacer(Modifier.height(10.dp))
                    ShimmerBlock(
                        brush = brush,
                        shape = RoundedCornerShape(100.dp),
                        modifier = Modifier
                            .width(116.dp)
                            .height(14.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                Spacer(Modifier.height(14.dp))
                ShimmerBlock(
                    brush = brush,
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(14.dp),
                )
                Spacer(Modifier.height(14.dp))
                ShimmerBlock(
                    brush = brush,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                )
                Spacer(Modifier.height(12.dp))
                ShimmerBlock(
                    brush = brush,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                )
            }
        }

        // Stage Filter Pills Row Skeleton
        item(key = "skeleton_pipeline_chips") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(64.dp, 78.dp, 86.dp, 74.dp).forEach { w ->
                    ShimmerBlock(
                        brush = brush,
                        shape = RoundedCornerShape(100.dp),
                        modifier = Modifier
                            .width(w)
                            .height(32.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SkeletonGaugeArch(brush: Brush) {
    Box(
        modifier = Modifier
            .width(112.dp)
            .height(60.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 10.dp.toPx()
            val diameter = size.width - strokeWidth
            drawArc(
                brush = brush,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f),
                size = Size(diameter, diameter),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }
        ShimmerBlock(
            brush = brush,
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .padding(bottom = 6.dp)
                .width(34.dp)
                .height(12.dp),
        )
    }
}

@Composable
private fun ContactsSkeletonContent(
    brush: Brush,
    greetingName: String?,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = false,
    ) {
        item(key = "skeleton_contacts_greeting") {
            SkeletonGreetingHeader(
                greetingName = greetingName,
                sectionTitle = "Your Contacts",
                brush = brush,
            )
        }

        // List | Map toggle + status pills
        item(key = "skeleton_contacts_controls") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShimmerBlock(
                    brush = brush,
                    shape = RoundedCornerShape(100.dp),
                    modifier = Modifier
                        .width(126.dp)
                        .height(36.dp),
                )
                ShimmerBlock(
                    brush = brush,
                    shape = RoundedCornerShape(100.dp),
                    modifier = Modifier
                        .width(72.dp)
                        .height(32.dp),
                )
                ShimmerBlock(
                    brush = brush,
                    shape = RoundedCornerShape(100.dp),
                    modifier = Modifier
                        .width(78.dp)
                        .height(32.dp),
                )
            }
        }

        // Search input wireframe
        item(key = "skeleton_contacts_search") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    ShimmerBlock(
                        brush = brush,
                        modifier = Modifier
                            .fillMaxWidth(0.65f)
                            .height(14.dp),
                    )
                }
            }
        }

        items(3, key = { "skeleton_contact_card_$it" }) {
            SkeletonSurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ShimmerBlock(
                        brush = brush,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(48.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ShimmerBlock(
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .height(15.dp),
                        )
                        ShimmerBlock(
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.80f)
                                .height(12.dp),
                        )
                    }
                    ShimmerBlock(
                        brush = brush,
                        shape = RoundedCornerShape(100.dp),
                        modifier = Modifier
                            .width(58.dp)
                            .height(24.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp),
                    ) {}
                    ShimmerBlock(
                        brush = brush,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun NotesSkeletonContent(
    brush: Brush,
    greetingName: String?,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = false,
    ) {
        item(key = "skeleton_notes_greeting") {
            SkeletonGreetingHeader(
                greetingName = greetingName,
                sectionTitle = "Meeting Notes",
                brush = brush,
            )
        }

        // AI Meeting Notes Banner Wireframe
        item(key = "skeleton_notes_banner") {
            SkeletonSurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ShimmerBlock(
                        brush = brush,
                        shape = CircleShape,
                        modifier = Modifier.size(36.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ShimmerBlock(
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.62f)
                                .height(15.dp),
                        )
                        ShimmerBlock(
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .height(12.dp),
                        )
                    }
                }
            }
        }

        // Calendar Quick Capture Strip Skeleton
        item(key = "skeleton_notes_calendar_strip") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                repeat(2) {
                    SkeletonSurfaceCard(modifier = Modifier.weight(1f)) {
                        ShimmerBlock(
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.60f)
                                .height(11.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        ShimmerBlock(
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.90f)
                                .height(14.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        ShimmerBlock(
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.45f)
                                .height(11.dp),
                        )
                    }
                }
            }
        }

        items(3, key = { "skeleton_note_card_$it" }) {
            SkeletonSurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ShimmerBlock(
                        brush = brush,
                        modifier = Modifier
                            .fillMaxWidth(0.58f)
                            .height(16.dp),
                    )
                    ShimmerBlock(
                        brush = brush,
                        shape = RoundedCornerShape(100.dp),
                        modifier = Modifier
                            .width(66.dp)
                            .height(22.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                ShimmerBlock(
                    brush = brush,
                    modifier = Modifier
                        .fillMaxWidth(0.95f)
                        .height(12.dp),
                )
                Spacer(Modifier.height(8.dp))
                ShimmerBlock(
                    brush = brush,
                    modifier = Modifier
                        .fillMaxWidth(0.74f)
                        .height(12.dp),
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShimmerBlock(
                        brush = brush,
                        shape = RoundedCornerShape(100.dp),
                        modifier = Modifier
                            .width(84.dp)
                            .height(24.dp),
                    )
                    ShimmerBlock(
                        brush = brush,
                        shape = RoundedCornerShape(100.dp),
                        modifier = Modifier
                            .width(72.dp)
                            .height(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TasksSkeletonContent(
    brush: Brush,
    greetingName: String?,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = false,
    ) {
        item(key = "skeleton_tasks_greeting") {
            SkeletonGreetingHeader(
                greetingName = greetingName,
                sectionTitle = "Your Tasks",
                brush = brush,
            )
        }

        // List | Calendar Toggle + Summary Wireframe
        item(key = "skeleton_tasks_toggle") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShimmerBlock(
                    brush = brush,
                    shape = RoundedCornerShape(100.dp),
                    modifier = Modifier
                        .width(156.dp)
                        .height(36.dp),
                )
                ShimmerBlock(
                    brush = brush,
                    modifier = Modifier
                        .width(96.dp)
                        .height(14.dp),
                )
            }
        }

        // Calendar Sync Control Center Wireframe
        item(key = "skeleton_tasks_sync_card") {
            SkeletonSurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ShimmerBlock(
                        brush = brush,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(38.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ShimmerBlock(
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.65f)
                                .height(15.dp),
                        )
                        ShimmerBlock(
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.48f)
                                .height(12.dp),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                ShimmerBlock(
                    brush = brush,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp),
                )
            }
        }

        // Filter Chips Row
        item(key = "skeleton_tasks_filters") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(68.dp, 76.dp, 68.dp, 54.dp).forEach { w ->
                    ShimmerBlock(
                        brush = brush,
                        shape = RoundedCornerShape(100.dp),
                        modifier = Modifier
                            .width(w)
                            .height(32.dp),
                    )
                }
            }
        }

        items(3, key = { "skeleton_task_card_$it" }) {
            SkeletonSurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                ) {
                    ShimmerBlock(
                        brush = brush,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ShimmerBlock(
                                brush = brush,
                                modifier = Modifier
                                    .fillMaxWidth(0.62f)
                                    .height(15.dp),
                            )
                            ShimmerBlock(
                                brush = brush,
                                shape = RoundedCornerShape(100.dp),
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(22.dp),
                            )
                        }
                        ShimmerBlock(
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.84f)
                                .height(12.dp),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ShimmerBlock(
                                brush = brush,
                                shape = RoundedCornerShape(100.dp),
                                modifier = Modifier
                                    .width(106.dp)
                                    .height(24.dp),
                            )
                            ShimmerBlock(
                                brush = brush,
                                shape = RoundedCornerShape(100.dp),
                                modifier = Modifier
                                    .width(84.dp)
                                    .height(24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
