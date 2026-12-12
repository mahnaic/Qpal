package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Contact
import com.example.data.model.Deal
import com.example.data.model.DealCurrency
import com.example.data.model.DealStage
import com.example.data.model.FollowUpTask
import com.example.data.model.MeetingNote
import com.example.data.model.TaskStatus
import com.example.ui.components.CalendarDateField
import com.example.ui.components.DealPulseIsoDatePickerDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MetaLinkChip
import com.example.ui.components.OptionalEntitySelectorRow
import com.example.ui.components.StatusPill
import com.example.ui.components.accentColor
import com.example.ui.components.containerColor
import com.example.ui.components.contentColor
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Emerald600
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SlateInk800
import com.example.ui.theme.SlateInk900
import com.example.ui.theme.SlateInk950
import com.example.ui.util.FormatUtils

private fun summarizeCurrencyTotals(
    deals: List<Deal>,
    selector: (Deal) -> Long,
    compact: Boolean,
    fallbackCurrency: DealCurrency,
): String {
    if (deals.isEmpty()) {
        return if (compact) FormatUtils.formatCompactCurrency(0L, fallbackCurrency)
        else FormatUtils.formatCurrency(0L, fallbackCurrency)
    }
    val grouped = deals
        .groupBy { it.parsedCurrency }
        .mapValues { (_, list) -> list.sumOf(selector) }
        .entries
        .sortedByDescending { it.value }

    if (grouped.size == 1) {
        val (currency, total) = grouped.first()
        return if (compact) FormatUtils.formatCompactCurrency(total, currency)
        else FormatUtils.formatCurrency(total, currency)
    }
    return grouped.joinToString(" + ") { (currency, total) ->
        FormatUtils.formatCompactCurrency(total, currency)
    }
}

private enum class PipelineViewMode(val label: String) {
    DEALS("Deals"),
    ANALYTICS("Analytics"),
}

@Composable
fun PipelineScreen(
    deals: List<Deal>,
    contacts: List<Contact>,
    notes: List<MeetingNote>,
    tasks: List<FollowUpTask>,
    isSaving: Boolean,
    onCreateDeal: () -> Unit,
    onMoveStage: (Deal, DealStage) -> Unit,
    onEditDeal: (Deal) -> Unit,
    onDeleteDeal: (Deal) -> Unit,
    onLogNoteForDeal: (Deal) -> Unit,
    onDraftFollowUpForDeal: (Deal) -> Unit,
    onOpenSalesCoach: () -> Unit,
    onEditTask: (FollowUpTask) -> Unit,
) {
    var viewMode by remember { mutableStateOf(PipelineViewMode.DEALS) }
    var selectedStage by remember { mutableStateOf<DealStage?>(null) }
    var selectedCurrency by remember { mutableStateOf<DealCurrency?>(null) }
    var inspectedDeal by remember { mutableStateOf<Deal?>(null) }

    val activeCurrencies = remember(deals) {
        deals.map { it.parsedCurrency }.distinct()
    }
    val effectiveCurrency = selectedCurrency?.takeIf { it in activeCurrencies }
    val currencyScopedDeals = remember(deals, effectiveCurrency) {
        if (effectiveCurrency == null) deals else deals.filter { it.parsedCurrency == effectiveCurrency }
    }
    val defaultDisplayCurrency = effectiveCurrency ?: activeCurrencies.firstOrNull() ?: DealCurrency.USD

    val openDeals = remember(currencyScopedDeals) {
        currencyScopedDeals.filter { it.parsedStage != DealStage.WON && it.parsedStage != DealStage.LOST }
    }
    val wonDeals = remember(currencyScopedDeals) {
        currencyScopedDeals.filter { it.parsedStage == DealStage.WON }
    }

    val activePipelineText = remember(openDeals, defaultDisplayCurrency) {
        summarizeCurrencyTotals(openDeals, { it.amountUsd }, compact = false, fallbackCurrency = defaultDisplayCurrency)
    }
    val weightedForecastText = remember(openDeals, defaultDisplayCurrency) {
        summarizeCurrencyTotals(openDeals, { it.weightedAmountUsd }, compact = true, fallbackCurrency = defaultDisplayCurrency)
    }
    val closedWonText = remember(wonDeals, defaultDisplayCurrency) {
        summarizeCurrencyTotals(wonDeals, { it.amountUsd }, compact = true, fallbackCurrency = defaultDisplayCurrency)
    }

    val filteredDeals = remember(currencyScopedDeals, selectedStage) {
        if (selectedStage == null) currencyScopedDeals
        else currencyScopedDeals.filter { it.parsedStage == selectedStage }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Executive Pipeline Pulse Banner
        item(key = "pipeline_pulse_card") {
            PipelineSummaryBanner(
                activePipelineText = activePipelineText,
                weightedForecastText = weightedForecastText,
                closedWonText = closedWonText,
                openCount = openDeals.size,
                activeCurrencyBadge = effectiveCurrency?.code
                    ?: if (activeCurrencies.size > 1) "${activeCurrencies.size} CURRENCIES" else defaultDisplayCurrency.code,
            )
        }

        // AI Sales Coach — Today's Focus & Deal Risk Radar trigger
        item(key = "ai_sales_coach_trigger") {
            val overdueCount = remember(tasks) {
                val now = System.currentTimeMillis()
                tasks.count { it.parsedStatus == TaskStatus.OPEN && it.dueAtMillis in 1L until now }
            }
            val missingNextStepCount = remember(openDeals) {
                openDeals.count { it.nextStep.isBlank() }
            }
            val subtitleText = remember(overdueCount, missingNextStepCount, openDeals.size) {
                buildList {
                    if (overdueCount > 0) add("$overdueCount overdue task${if (overdueCount == 1) "" else "s"}")
                    if (missingNextStepCount > 0) add("$missingNextStepCount deal${if (missingNextStepCount == 1) "" else "s"} missing next step")
                }.joinToString(" · ").ifBlank {
                    "Today's top moves & deal risk radar"
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenSalesCoach)
                    .testTag("open_ai_sales_coach_button"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Emerald600,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AI Sales Coach · Daily Brief",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Open AI Sales Coach",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Currency Filter Strip (shown whenever deals use more than 1 currency)
        if (activeCurrencies.size > 1) {
            item(key = "currency_filter_row") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                ) {
                    item {
                        FilterChip(
                            selected = effectiveCurrency == null,
                            onClick = { selectedCurrency = null },
                            label = { Text("All Currencies (${deals.size})") },
                            modifier = Modifier.testTag("currency_filter_all"),
                        )
                    }
                    items(activeCurrencies) { currency ->
                        val count = deals.count { it.parsedCurrency == currency }
                        FilterChip(
                            selected = effectiveCurrency == currency,
                            onClick = {
                                selectedCurrency = if (effectiveCurrency == currency) null else currency
                            },
                            label = { Text("${currency.code} (${currency.symbol.trim()}) · $count") },
                            modifier = Modifier.testTag("currency_filter_${currency.code.lowercase()}"),
                        )
                    }
                }
            }
        }

        // Deals | Analytics View Toggle
        item(key = "pipeline_mode_toggle") {
            PipelineViewModeToggle(
                selected = viewMode,
                onSelect = { viewMode = it },
            )
        }

        if (viewMode == PipelineViewMode.ANALYTICS) {
            item(key = "pipeline_analytics_section") {
                PipelineAnalyticsContent(
                    deals = currencyScopedDeals,
                    defaultCurrency = defaultDisplayCurrency,
                    isMultiCurrencyMixed = effectiveCurrency == null && activeCurrencies.size > 1,
                    onCreateDeal = onCreateDeal,
                    onInspectStage = { stage ->
                        selectedStage = stage
                        viewMode = PipelineViewMode.DEALS
                    },
                    onInspectDeal = { deal -> inspectedDeal = deal },
                )
            }
        } else {
            // Interactive Stage Funnel Chips
            item(key = "stage_filter_row") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    item {
                        FilterChip(
                            selected = selectedStage == null,
                            onClick = { selectedStage = null },
                            label = { Text("All (${currencyScopedDeals.size})") },
                            modifier = Modifier.testTag("stage_filter_all"),
                        )
                    }
                    items(DealStage.entries) { stage ->
                        val stageDeals = currencyScopedDeals.filter { it.parsedStage == stage }
                        val stageCurrencies = stageDeals.map { it.parsedCurrency }.distinct()
                        val subtotalSuffix = if (stageDeals.isNotEmpty() && stageCurrencies.size == 1) {
                            val curr = stageCurrencies.first()
                            val subtotal = stageDeals.sumOf { it.amountUsd }
                            if (subtotal > 0L) " (${FormatUtils.formatCompactCurrency(subtotal, curr)})" else ""
                        } else ""
                        FilterChip(
                            selected = selectedStage == stage,
                            onClick = { selectedStage = if (selectedStage == stage) null else stage },
                            label = {
                                Text("${stage.label} · ${stageDeals.size}$subtotalSuffix")
                            },
                            modifier = Modifier.testTag("stage_filter_${stage.name.lowercase()}"),
                        )
                    }
                }
            }

            if (filteredDeals.isEmpty()) {
                item(key = "pipeline_empty") {
                    EmptyStateCard(
                        icon = Icons.Rounded.TrendingUp,
                        title = if (selectedStage == null) "Your deal pipeline is ready" else "No deals in ${selectedStage?.label}",
                        subtitle = if (selectedStage == null) {
                            "Track opportunities in multiple currencies from Lead to Closed Won with weighted revenue forecasting."
                        } else {
                            "Add a new deal or move an existing opportunity into this stage."
                        },
                        actionLabel = "Add First Deal",
                        actionTestTag = "empty_add_deal_button",
                        onAction = onCreateDeal,
                    )
                }
            } else {
                items(filteredDeals, key = { it.id }) { deal ->
                    DealPipelineCard(
                        deal = deal,
                        onClick = { inspectedDeal = deal },
                        onMoveStage = { newStage -> onMoveStage(deal, newStage) },
                    )
                }
            }
        }
    }

    inspectedDeal?.let { current ->
        val latest = deals.firstOrNull { it.id == current.id } ?: current
        DealDetailSheet(
            deal = latest,
            linkedNotes = notes.filter { it.dealId == latest.id },
            linkedTasks = tasks.filter { it.dealId == latest.id },
            onDismiss = { inspectedDeal = null },
            onEdit = {
                inspectedDeal = null
                onEditDeal(latest)
            },
            onDelete = {
                inspectedDeal = null
                onDeleteDeal(latest)
            },
            onMoveStage = { stage -> onMoveStage(latest, stage) },
            onLogMeetingNote = {
                inspectedDeal = null
                onLogNoteForDeal(latest)
            },
            onDraftFollowUp = {
                inspectedDeal = null
                onDraftFollowUpForDeal(latest)
            },
            onEditTask = { task ->
                inspectedDeal = null
                onEditTask(task)
            },
        )
    }
}

@Composable
private fun PipelineViewModeToggle(
    selected: PipelineViewMode,
    onSelect: (PipelineViewMode) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PipelineViewMode.entries.forEach { mode ->
                val isSelected = mode == selected
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                        )
                        .clickable { onSelect(mode) }
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                        .testTag("pipeline_mode_${mode.label.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (mode == PipelineViewMode.DEALS) {
                            Icons.Rounded.ViewAgenda
                        } else {
                            Icons.Rounded.Insights
                        },
                        contentDescription = null,
                        tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PipelineSummaryBanner(
    activePipelineText: String,
    weightedForecastText: String,
    closedWonText: String,
    openCount: Int,
    activeCurrencyBadge: String,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = SlateInk950,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(SlateInk950, SlateInk900, SlateInk800)
                    )
                )
                .padding(20.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "ACTIVE PIPELINE · $activeCurrencyBadge",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8),
                    )
                    Surface(
                        color = Emerald500.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(100.dp),
                    ) {
                        Text(
                            text = "$openCount OPEN",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF6EE7B7),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = activePipelineText,
                    fontFamily = JetBrainsMonoFamily,
                    style = if (activePipelineText.length > 16) {
                        MaterialTheme.typography.headlineMedium
                    } else {
                        MaterialTheme.typography.displaySmall
                    },
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MetricPill(
                        label = "Weighted Forecast",
                        value = weightedForecastText,
                        valueColor = Color(0xFF93C5FD),
                        modifier = Modifier.weight(1f),
                    )
                    MetricPill(
                        label = "Closed Won",
                        value = closedWonText,
                        valueColor = Color(0xFF6EE7B7),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(alpha = 0.06f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFCBD5E1),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.titleMedium,
                color = valueColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DealPipelineCard(
    deal: Deal,
    onClick: () -> Unit,
    onMoveStage: (DealStage) -> Unit,
) {
    var stageMenuExpanded by remember { mutableStateOf(false) }
    val stage = deal.parsedStage
    val currency = deal.parsedCurrency

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("deal_card_${deal.id}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(stage.accentColor())
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = deal.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (deal.company.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = deal.company,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = FormatUtils.formatCurrency(deal.amountUsd, currency),
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${currency.code} · ${deal.probability}% prob",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        StatusPill(
                            text = stage.label,
                            containerColor = stage.containerColor(),
                            contentColor = stage.contentColor(),
                        )
                        if (deal.contactName.isNotBlank()) {
                            MetaLinkChip(
                                icon = Icons.Rounded.Person,
                                text = deal.contactName,
                            )
                        }
                    }

                    Box {
                        TextButton(
                            onClick = { stageMenuExpanded = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("move_stage_button_${deal.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = "Move stage",
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Stage", style = MaterialTheme.typography.labelMedium)
                        }
                        DropdownMenu(
                            expanded = stageMenuExpanded,
                            onDismissRequest = { stageMenuExpanded = false },
                        ) {
                            DealStage.entries.forEach { target ->
                                DropdownMenuItem(
                                    text = { Text("${target.label} (${target.defaultProbability}%)") },
                                    onClick = {
                                        stageMenuExpanded = false
                                        onMoveStage(target)
                                    },
                                )
                            }
                        }
                    }
                }

                if (deal.nextStep.isNotBlank() || deal.expectedCloseDate.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (deal.nextStep.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = deal.nextStep,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (deal.expectedCloseDate.isNotBlank()) {
                            Spacer(Modifier.width(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarToday,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = deal.expectedCloseDate,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DealDetailSheet(
    deal: Deal,
    linkedNotes: List<MeetingNote>,
    linkedTasks: List<FollowUpTask>,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMoveStage: (DealStage) -> Unit,
    onLogMeetingNote: () -> Unit,
    onDraftFollowUp: () -> Unit,
    onEditTask: (FollowUpTask) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val currency = deal.parsedCurrency
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(
                        text = deal.parsedStage.label,
                        containerColor = deal.parsedStage.containerColor(),
                        contentColor = deal.parsedStage.contentColor(),
                    )
                    StatusPill(
                        text = currency.code,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_deal_button")) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit deal")
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_deal_button")) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete deal",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(text = deal.title, style = MaterialTheme.typography.headlineSmall)
            if (deal.company.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Icon(
                        Icons.Rounded.Business,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = deal.company,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            "Deal Value (${currency.code})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            FormatUtils.formatCurrency(deal.amountUsd, currency),
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Weighted", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "${FormatUtils.formatCompactCurrency(deal.weightedAmountUsd, currency)} (${deal.probability}%)",
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text("Move Stage", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DealStage.entries) { stage ->
                    FilterChip(
                        selected = deal.parsedStage == stage,
                        onClick = { onMoveStage(stage) },
                        label = { Text(stage.label) },
                    )
                }
            }

            if (deal.nextStep.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Text("Next Step", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = deal.nextStep,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = "Linked Activity (${linkedNotes.size} notes · ${linkedTasks.size} tasks)",
                style = MaterialTheme.typography.labelLarge,
            )
            if (linkedTasks.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    linkedTasks.take(5).forEach { task ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onEditTask(task) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${FormatUtils.formatDateTimeShort(task.dueAtMillis)} · ${task.parsedPriority.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit linked task",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onDraftFollowUp,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("draft_followup_for_deal_button"),
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("AI Draft Follow-Up (Email / WhatsApp)")
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onLogMeetingNote,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("log_note_for_deal_button"),
            ) {
                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Log Meeting Note & Extract Follow-Ups")
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DealEditorSheet(
    existingDeal: Deal?,
    contacts: List<Contact>,
    preselectedContact: Contact?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        company: String,
        contact: Contact?,
        amountUsd: Long,
        currency: DealCurrency,
        stage: DealStage,
        probability: Int,
        expectedCloseDate: String,
        nextStep: String,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(existingDeal) { mutableStateOf(existingDeal?.title.orEmpty()) }
    var company by remember(existingDeal, preselectedContact) {
        mutableStateOf(existingDeal?.company ?: preselectedContact?.company.orEmpty())
    }
    var selectedContact by remember(existingDeal, preselectedContact, contacts) {
        mutableStateOf(
            contacts.firstOrNull { it.id == existingDeal?.contactId } ?: preselectedContact
        )
    }
    var currency by remember(existingDeal) {
        mutableStateOf(existingDeal?.parsedCurrency ?: DealCurrency.USD)
    }
    var amountText by remember(existingDeal) {
        mutableStateOf(if (existingDeal != null && existingDeal.amountUsd > 0L) existingDeal.amountUsd.toString() else "")
    }
    var stage by remember(existingDeal) { mutableStateOf(existingDeal?.parsedStage ?: DealStage.LEAD) }
    var probabilityText by remember(existingDeal) {
        mutableStateOf((existingDeal?.probability?.toInt() ?: stage.defaultProbability).toString())
    }
    var expectedCloseDate by remember(existingDeal) {
        mutableStateOf(existingDeal?.expectedCloseDate?.ifBlank { FormatUtils.formatIsoDateDaysFromNow(30) }
            ?: FormatUtils.formatIsoDateDaysFromNow(30))
    }
    var showCloseDatePicker by remember { mutableStateOf(false) }
    var nextStep by remember(existingDeal) { mutableStateOf(existingDeal?.nextStep.orEmpty()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (existingDeal == null) "New Pipeline Deal" else "Edit Deal",
                style = MaterialTheme.typography.headlineSmall,
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(120) },
                label = { Text("Deal Title *") },
                placeholder = { Text("e.g., Acme Annual Platform License") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("deal_title_input"),
            )

            OutlinedTextField(
                value = company,
                onValueChange = { company = it.take(100) },
                label = { Text("Company") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("deal_company_input"),
            )

            Column {
                Text(
                    text = "Currency",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DealCurrency.entries) { candidate ->
                        FilterChip(
                            selected = currency == candidate,
                            onClick = { currency = candidate },
                            label = { Text("${candidate.code} (${candidate.symbol.trim()})") },
                            modifier = Modifier.testTag("deal_currency_${candidate.code.lowercase()}"),
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { ch -> ch.isDigit() }.take(11) },
                    label = { Text("Value (${currency.code})") },
                    prefix = { Text(currency.symbol) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.3f)
                        .testTag("deal_amount_input"),
                )
                OutlinedTextField(
                    value = probabilityText,
                    onValueChange = { probabilityText = it.filter { ch -> ch.isDigit() }.take(3) },
                    label = { Text("Prob %") },
                    suffix = { Text("%") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(0.7f),
                )
            }

            Column {
                Text(
                    text = "Pipeline Stage",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DealStage.entries) { candidate ->
                        FilterChip(
                            selected = stage == candidate,
                            onClick = {
                                stage = candidate
                                probabilityText = candidate.defaultProbability.toString()
                            },
                            label = { Text(candidate.label) },
                        )
                    }
                }
            }

            if (contacts.isNotEmpty()) {
                OptionalEntitySelectorRow(
                    label = "Primary Contact",
                    items = contacts,
                    selectedId = selectedContact?.id,
                    idOf = { it.id },
                    labelOf = { it.fullName },
                    onSelect = { chosen ->
                        selectedContact = chosen
                        if (company.isBlank() && chosen != null && chosen.company.isNotBlank()) {
                            company = chosen.company
                        }
                    },
                )
            }

            CalendarDateField(
                label = "Target Close Date",
                valueText = FormatUtils.formatIsoDateFriendly(expectedCloseDate),
                supportingText = if (expectedCloseDate.isNotBlank()) expectedCloseDate else "Tap to choose on calendar",
                onClick = { showCloseDatePicker = true },
                modifier = Modifier.fillMaxWidth(),
                testTag = "deal_close_date_field",
            )

            OutlinedTextField(
                value = nextStep,
                onValueChange = { nextStep = it.take(300) },
                label = { Text("Immediate Next Step") },
                placeholder = { Text("e.g., Deliver tailored pricing deck") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val amount = amountText.toLongOrNull() ?: 0L
                        val prob = (probabilityText.toIntOrNull() ?: stage.defaultProbability).coerceIn(0, 100)
                        onSave(title, company, selectedContact, amount, currency, stage, prob, expectedCloseDate, nextStep)
                    },
                    enabled = title.isNotBlank() && !isSaving,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("save_deal_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (existingDeal == null) "Save Deal" else "Update Deal")
                }
            }
        }
    }

    if (showCloseDatePicker) {
        DealPulseIsoDatePickerDialog(
            initialIsoDate = expectedCloseDate,
            onDismiss = { showCloseDatePicker = false },
            onIsoDateSelected = { isoDate ->
                expectedCloseDate = isoDate
                showCloseDatePicker = false
            },
        )
    }
}
