package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Deal
import com.example.data.model.DealCurrency
import com.example.data.model.DealStage
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.accentColor
import com.example.ui.components.containerColor
import com.example.ui.components.contentColor
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Emerald600
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.util.FormatUtils
import kotlin.math.roundToInt

private val ForecastBlue = Color(0xFF3B82F6)
private val PipelineSlate = Color(0xFF64748B)
private val LostRose = Color(0xFFEF4444)

@Composable
fun PipelineAnalyticsContent(
    deals: List<Deal>,
    defaultCurrency: DealCurrency,
    isMultiCurrencyMixed: Boolean,
    onCreateDeal: () -> Unit,
    onInspectStage: (DealStage) -> Unit,
    onInspectDeal: (Deal) -> Unit,
) {
    if (deals.isEmpty()) {
        EmptyStateCard(
            icon = Icons.Rounded.Insights,
            title = "Sales analytics unlock with your first deal",
            subtitle = "Add opportunities to track Win Rate %, Average Deal Size, Closed Won vs. Forecast, and your stage funnel.",
            actionLabel = "Add First Deal",
            actionTestTag = "analytics_empty_add_deal_button",
            onAction = onCreateDeal,
        )
        return
    }

    val openDeals = remember(deals) {
        deals.filter { it.parsedStage != DealStage.WON && it.parsedStage != DealStage.LOST }
    }
    val wonDeals = remember(deals) {
        deals.filter { it.parsedStage == DealStage.WON }
    }
    val lostDeals = remember(deals) {
        deals.filter { it.parsedStage == DealStage.LOST }
    }

    val closedCount = wonDeals.size + lostDeals.size
    val winRatePercent: Int? = remember(wonDeals.size, closedCount) {
        if (closedCount == 0) null
        else ((wonDeals.size.toDouble() / closedCount.toDouble()) * 100.0).roundToInt()
    }

    // For monetary averages/ratios, scope to dominant currency if mixed currencies are present
    val primaryMetricCurrency = remember(deals, defaultCurrency) {
        deals.groupBy { it.parsedCurrency }
            .maxByOrNull { it.value.size }
            ?.key ?: defaultCurrency
    }
    val metricCurrencyDeals = remember(deals, primaryMetricCurrency, isMultiCurrencyMixed) {
        if (isMultiCurrencyMixed) deals.filter { it.parsedCurrency == primaryMetricCurrency } else deals
    }

    val nonLostMetricDeals = remember(metricCurrencyDeals) {
        metricCurrencyDeals.filter { it.parsedStage != DealStage.LOST }
    }
    val avgDealSize = remember(nonLostMetricDeals) {
        val valued = nonLostMetricDeals.filter { it.amountUsd > 0L }
        if (valued.isEmpty()) 0L else valued.sumOf { it.amountUsd } / valued.size
    }

    val wonTotalMetric = remember(metricCurrencyDeals) {
        metricCurrencyDeals.filter { it.parsedStage == DealStage.WON }.sumOf { it.amountUsd }
    }
    val weightedForecastMetric = remember(metricCurrencyDeals) {
        metricCurrencyDeals
            .filter { it.parsedStage != DealStage.WON && it.parsedStage != DealStage.LOST }
            .sumOf { it.weightedAmountUsd }
    }
    val openPipelineMetric = remember(metricCurrencyDeals) {
        metricCurrencyDeals
            .filter { it.parsedStage != DealStage.WON && it.parsedStage != DealStage.LOST }
            .sumOf { it.amountUsd }
    }

    val dealsMissingNextStep = remember(openDeals) {
        openDeals.count { it.nextStep.isBlank() }
    }
    val topOpenDeals = remember(openDeals) {
        openDeals.sortedByDescending { it.amountUsd }.take(3)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pipeline_analytics_view"),
    ) {
        if (isMultiCurrencyMixed) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Showing revenue comparisons in ${primaryMetricCurrency.code}. Tap a currency chip above to switch.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        // Row 1: Win Rate % (with visual ring) + Average Deal Size
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            WinRateKpiCard(
                winRatePercent = winRatePercent,
                wonCount = wonDeals.size,
                lostCount = lostDeals.size,
                modifier = Modifier.weight(1f),
            )
            AverageDealSizeKpiCard(
                avgDealSize = avgDealSize,
                currency = primaryMetricCurrency,
                sampleCount = nonLostMetricDeals.count { it.amountUsd > 0L },
                openCount = openDeals.size,
                modifier = Modifier.weight(1f),
            )
        }

        // Closed Won vs. Weighted Forecast vs. Open Pipeline Comparison Card
        ClosedWonVsForecastCard(
            wonTotal = wonTotalMetric,
            weightedForecast = weightedForecastMetric,
            openPipeline = openPipelineMetric,
            wonCount = wonDeals.size,
            openCount = openDeals.size,
            currency = primaryMetricCurrency,
        )

        // Visual Stage-by-Stage Funnel Bar Card
        StageFunnelCard(
            deals = deals,
            onInspectStage = onInspectStage,
        )

        // Top Open Deals & Pipeline Hygiene Callout
        if (topOpenDeals.isNotEmpty()) {
            TopOpportunitiesCard(
                topOpenDeals = topOpenDeals,
                dealsMissingNextStep = dealsMissingNextStep,
                onInspectDeal = onInspectDeal,
            )
        }
    }
}

@Composable
private fun WinRateKpiCard(
    winRatePercent: Int?,
    wonCount: Int,
    lostCount: Int,
    modifier: Modifier = Modifier,
) {
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val animatedSweep by animateFloatAsState(
        targetValue = ((winRatePercent ?: 0) / 100f) * 360f,
        animationSpec = tween(durationMillis = 450),
        label = "winRateSweep",
    )

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.testTag("analytics_win_rate_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "Win Rate",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(46.dp),
                ) {
                    Canvas(modifier = Modifier.size(46.dp)) {
                        val stroke = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = stroke,
                        )
                        if (animatedSweep > 0f) {
                            drawArc(
                                color = Emerald500,
                                startAngle = -90f,
                                sweepAngle = animatedSweep,
                                useCenter = false,
                                style = stroke,
                            )
                        }
                    }
                    Text(
                        text = winRatePercent?.let { "$it%" } ?: "—",
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = winRatePercent?.let { "$it%" } ?: "—",
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (winRatePercent != null) Emerald600 else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (wonCount + lostCount == 0) "No closed deals" else "$wonCount won · $lostCount lost",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AverageDealSizeKpiCard(
    avgDealSize: Long,
    currency: DealCurrency,
    sampleCount: Int,
    openCount: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.testTag("analytics_avg_deal_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Avg Deal Size",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = currency.code,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (sampleCount > 0) FormatUtils.formatCompactCurrency(avgDealSize, currency) else "—",
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "$sampleCount active/won · $openCount open",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ClosedWonVsForecastCard(
    wonTotal: Long,
    weightedForecast: Long,
    openPipeline: Long,
    wonCount: Int,
    openCount: Int,
    currency: DealCurrency,
) {
    val maxMetric = maxOf(wonTotal, weightedForecast, openPipeline, 1L).toFloat()
    val projectedTotal = wonTotal + weightedForecast

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analytics_won_vs_forecast_card"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Closed Won vs. Forecast",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Revenue realized compared to weighted open pipeline",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            MetricComparisonBar(
                label = "Closed Won ($wonCount)",
                valueText = FormatUtils.formatCurrency(wonTotal, currency),
                fraction = (wonTotal / maxMetric).coerceIn(0f, 1f),
                barColor = Emerald500,
            )
            Spacer(Modifier.height(12.dp))
            MetricComparisonBar(
                label = "Weighted Forecast ($openCount open)",
                valueText = FormatUtils.formatCurrency(weightedForecast, currency),
                fraction = (weightedForecast / maxMetric).coerceIn(0f, 1f),
                barColor = ForecastBlue,
            )
            Spacer(Modifier.height(12.dp))
            MetricComparisonBar(
                label = "Total Open Pipeline",
                valueText = FormatUtils.formatCurrency(openPipeline, currency),
                fraction = (openPipeline / maxMetric).coerceIn(0f, 1f),
                barColor = PipelineSlate,
            )

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Projected Total (Won + Weighted)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = FormatUtils.formatCompactCurrency(projectedTotal, currency),
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Emerald600,
                )
            }
        }
    }
}

@Composable
private fun MetricComparisonBar(
    label: String,
    valueText: String,
    fraction: Float,
    barColor: Color,
) {
    val animatedFraction by animateFloatAsState(
        targetValue = if (fraction > 0f) fraction.coerceAtLeast(0.04f) else 0f,
        animationSpec = tween(durationMillis = 380),
        label = "metricBar",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = valueText,
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(100.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            if (animatedFraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedFraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(100.dp))
                        .background(barColor),
                )
            }
        }
    }
}

@Composable
private fun StageFunnelCard(
    deals: List<Deal>,
    onInspectStage: (DealStage) -> Unit,
) {
    val funnelStages = remember {
        listOf(
            DealStage.LEAD,
            DealStage.QUALIFIED,
            DealStage.PROPOSAL,
            DealStage.NEGOTIATION,
            DealStage.WON,
        )
    }
    val stageCounts = remember(deals) {
        DealStage.entries.associateWith { stage -> deals.filter { it.parsedStage == stage } }
    }
    val maxStageCount = remember(stageCounts, funnelStages) {
        funnelStages.maxOfOrNull { stageCounts[it]?.size ?: 0 }?.coerceAtLeast(1) ?: 1
    }
    val lostDeals = stageCounts[DealStage.LOST].orEmpty()

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analytics_stage_funnel_card"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Stage-by-Stage Funnel",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Tap any stage to filter those deals",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "${deals.size} total",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(14.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                funnelStages.forEach { stage ->
                    val stageDeals = stageCounts[stage].orEmpty()
                    val count = stageDeals.size
                    val ratio = count.toFloat() / maxStageCount.toFloat()
                    val animatedRatio by animateFloatAsState(
                        targetValue = if (count > 0) ratio.coerceAtLeast(0.06f) else 0f,
                        animationSpec = tween(durationMillis = 360),
                        label = "funnel_${stage.name}",
                    )
                    val valueSummary = summarizeStageValue(stageDeals)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onInspectStage(stage) }
                            .padding(vertical = 4.dp)
                            .testTag("analytics_funnel_row_${stage.name.lowercase()}"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(stage.accentColor()),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stage.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "($count)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = valueSummary,
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.width(2.dp))
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Filter ${stage.label}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(100.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            if (animatedRatio > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(animatedRatio)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(100.dp))
                                        .background(stage.accentColor()),
                                )
                            }
                        }
                    }
                }
            }

            if (lostDeals.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onInspectStage(DealStage.LOST) }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(LostRose),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Closed Lost (${lostDeals.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = summarizeStageValue(lostDeals),
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Filter Closed Lost",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopOpportunitiesCard(
    topOpenDeals: List<Deal>,
    dealsMissingNextStep: Int,
    onInspectDeal: (Deal) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Top Open Opportunities",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                topOpenDeals.forEach { deal ->
                    val stage = deal.parsedStage
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onInspectDeal(deal) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = deal.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                StatusPill(
                                    text = "${stage.label} · ${deal.probability}%",
                                    containerColor = stage.containerColor(),
                                    contentColor = stage.contentColor(),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = FormatUtils.formatCompactCurrency(deal.amountUsd, deal.parsedCurrency),
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            if (dealsMissingNextStep > 0) {
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = Color(0xFFD97706),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "$dealsMissingNextStep open deal${if (dealsMissingNextStep == 1) "" else "s"} missing a next step",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun summarizeStageValue(stageDeals: List<Deal>): String {
    if (stageDeals.isEmpty()) return "—"
    val grouped = stageDeals
        .groupBy { it.parsedCurrency }
        .mapValues { (_, list) -> list.sumOf { it.amountUsd } }
        .entries
        .sortedByDescending { it.value }
    return grouped.joinToString(" + ") { (currency, total) ->
        FormatUtils.formatCompactCurrency(total, currency)
    }
}
