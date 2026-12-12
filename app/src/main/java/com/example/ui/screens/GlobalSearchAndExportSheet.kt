package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Contact
import com.example.data.model.Deal
import com.example.data.model.FollowUpTask
import com.example.data.model.MeetingNote
import com.example.data.model.TaskStatus
import com.example.ui.components.ContactMonogram
import com.example.ui.components.StatusPill
import com.example.ui.components.colors
import com.example.ui.components.containerColor
import com.example.ui.components.contentColor
import com.example.ui.theme.Emerald600
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.util.FormatUtils

private enum class SearchScope(val label: String) {
    ALL("All"),
    DEALS("Deals"),
    CONTACTS("Contacts"),
    NOTES("Notes"),
    TASKS("Tasks"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchAndExportSheet(
    teamName: String,
    deals: List<Deal>,
    contacts: List<Contact>,
    notes: List<MeetingNote>,
    tasks: List<FollowUpTask>,
    onExportDealsCsv: () -> Unit,
    onExportContactsCsv: () -> Unit,
    onSelectDeal: (Deal) -> Unit,
    onSelectContact: (Contact) -> Unit,
    onSelectNote: (MeetingNote) -> Unit,
    onSelectTask: (FollowUpTask) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(SearchScope.ALL) }

    val q = query.trim().lowercase()

    val matchedDeals = remember(deals, q) {
        if (q.isEmpty()) deals.take(5)
        else deals.filter { d ->
            d.title.lowercase().contains(q) ||
                d.company.lowercase().contains(q) ||
                d.contactName.lowercase().contains(q) ||
                d.nextStep.lowercase().contains(q) ||
                d.parsedStage.label.lowercase().contains(q)
        }
    }

    val matchedContacts = remember(contacts, q) {
        if (q.isEmpty()) contacts.take(5)
        else contacts.filter { c ->
            c.fullName.lowercase().contains(q) ||
                c.company.lowercase().contains(q) ||
                c.roleTitle.lowercase().contains(q) ||
                c.email.lowercase().contains(q) ||
                c.phone.lowercase().contains(q) ||
                c.address.lowercase().contains(q) ||
                c.tags.any { it.lowercase().contains(q) }
        }
    }

    val matchedNotes = remember(notes, q) {
        if (q.isEmpty()) notes.take(4)
        else notes.filter { n ->
            n.title.lowercase().contains(q) ||
                n.aiSummary.lowercase().contains(q) ||
                n.rawNotes.lowercase().contains(q) ||
                n.dealTitle.lowercase().contains(q) ||
                n.contactName.lowercase().contains(q)
        }
    }

    val matchedTasks = remember(tasks, q) {
        if (q.isEmpty()) tasks.filter { it.parsedStatus == TaskStatus.OPEN }.take(5)
        else tasks.filter { t ->
            t.title.lowercase().contains(q) ||
                t.details.lowercase().contains(q) ||
                t.dealTitle.lowercase().contains(q) ||
                t.contactName.lowercase().contains(q) ||
                t.assigneeName.lowercase().contains(q)
        }
    }

    val totalMatches = matchedDeals.size + matchedContacts.size + matchedNotes.size + matchedTasks.size

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Search & Export",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = teamName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(100) },
                placeholder = { Text("Search deals, contacts, notes, tasks...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("global_search_input"),
            )

            Spacer(Modifier.height(10.dp))

            // Quick 1-Tap CSV Export Strip
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.FileDownload,
                            contentDescription = null,
                            tint = Emerald600,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Export CSV Reports",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedButton(
                            onClick = onExportDealsCsv,
                            enabled = deals.isNotEmpty(),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_pipeline_csv_button"),
                        ) {
                            Icon(Icons.Rounded.TrendingUp, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Pipeline (${deals.size})",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = onExportContactsCsv,
                            enabled = contacts.isNotEmpty(),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_contacts_csv_button"),
                        ) {
                            Icon(Icons.Rounded.Contacts, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Contacts (${contacts.size})",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Category Filter Chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(SearchScope.entries) { itemScope ->
                    val count = when (itemScope) {
                        SearchScope.ALL -> totalMatches
                        SearchScope.DEALS -> matchedDeals.size
                        SearchScope.CONTACTS -> matchedContacts.size
                        SearchScope.NOTES -> matchedNotes.size
                        SearchScope.TASKS -> matchedTasks.size
                    }
                    FilterChip(
                        selected = scope == itemScope,
                        onClick = { scope = itemScope },
                        label = { Text("${itemScope.label} ($count)") },
                        modifier = Modifier.testTag("search_scope_${itemScope.name.lowercase()}"),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            val showDeals = (scope == SearchScope.ALL || scope == SearchScope.DEALS) && matchedDeals.isNotEmpty()
            val showContacts = (scope == SearchScope.ALL || scope == SearchScope.CONTACTS) && matchedContacts.isNotEmpty()
            val showNotes = (scope == SearchScope.ALL || scope == SearchScope.NOTES) && matchedNotes.isNotEmpty()
            val showTasks = (scope == SearchScope.ALL || scope == SearchScope.TASKS) && matchedTasks.isNotEmpty()

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 420.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!showDeals && !showContacts && !showNotes && !showTasks) {
                    item(key = "no_search_results") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = if (q.isEmpty()) "No CRM records yet" else "No matches for \"$query\"",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (q.isEmpty()) {
                                        "Deals, contacts, meeting notes, and tasks will appear here."
                                    } else {
                                        "Try searching by contact name, company, deal title, or keyword."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                if (showDeals) {
                    item(key = "hdr_deals") {
                        SearchSectionHeader(
                            title = if (q.isEmpty()) "Recent Deals" else "Deals (${matchedDeals.size})",
                        )
                    }
                    items(matchedDeals, key = { "deal_${it.id}" }) { deal ->
                        val stage = deal.parsedStage
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectDeal(deal) },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = deal.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sub = listOf(deal.company, deal.contactName).filter { it.isNotBlank() }.joinToString(" · ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    StatusPill(stage.label, stage.containerColor(), stage.contentColor())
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

                if (showContacts) {
                    item(key = "hdr_contacts") {
                        SearchSectionHeader(
                            title = if (q.isEmpty()) "Recent Contacts" else "Contacts (${matchedContacts.size})",
                        )
                    }
                    items(matchedContacts, key = { "contact_${it.id}" }) { contact ->
                        val (bg, fg) = contact.parsedLeadStatus.colors()
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectContact(contact) },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ContactMonogram(name = contact.fullName, size = 38.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = contact.fullName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val meta = listOf(contact.roleTitle, contact.company, contact.email)
                                        .filter { it.isNotBlank() }
                                        .take(2)
                                        .joinToString(" · ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                StatusPill(contact.parsedLeadStatus.label, bg, fg)
                            }
                        }
                    }
                }

                if (showNotes) {
                    item(key = "hdr_notes") {
                        SearchSectionHeader(
                            title = if (q.isEmpty()) "Recent Meeting Notes" else "Meeting Notes (${matchedNotes.size})",
                        )
                    }
                    items(matchedNotes, key = { "note_${it.id}" }) { note ->
                        val (bg, fg) = note.parsedSentiment.colors()
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectNote(note) },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = Emerald600,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = note.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = note.aiSummary.ifBlank { note.rawNotes },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    StatusPill(note.parsedSentiment.label, bg, fg)
                                    Spacer(Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = Emerald600,
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            text = "Draft",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Emerald600,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (showTasks) {
                    item(key = "hdr_tasks") {
                        SearchSectionHeader(
                            title = if (q.isEmpty()) "Upcoming Tasks" else "Tasks (${matchedTasks.size})",
                        )
                    }
                    items(matchedTasks, key = { "task_${it.id}" }) { task ->
                        val (bg, fg) = task.parsedPriority.colors()
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectTask(task) },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.TaskAlt,
                                    contentDescription = null,
                                    tint = if (task.parsedStatus == TaskStatus.DONE) Emerald600 else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${FormatUtils.formatDateTimeShort(task.dueAtMillis)} · ${task.parsedStatus.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                StatusPill(task.parsedPriority.label, bg, fg)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
    )
}
