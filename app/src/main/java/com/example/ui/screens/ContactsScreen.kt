package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WhereToVote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Contact
import com.example.data.model.Deal
import com.example.data.model.GeoLocationPoint
import com.example.data.model.LeadStatus
import com.example.data.model.MeetingNote
import com.example.ui.components.BusinessCardScannerCard
import com.example.ui.components.ContactMonogram
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.colors
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Emerald900
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.viewmodel.CardScanUiState
import kotlinx.coroutines.launch
import java.util.Locale

private enum class ContactsViewMode(val label: String) {
    LIST("List"),
    MAP("Map"),
}

@Composable
fun ContactsScreen(
    contacts: List<Contact>,
    deals: List<Deal>,
    notes: List<MeetingNote>,
    mapAnchorLocation: GeoLocationPoint?,
    isLocatingMap: Boolean,
    onRequestMyMapLocation: () -> Unit,
    onSearchMapCustomLocation: (String) -> Unit,
    onOpenDirections: (Contact) -> Unit,
    onAddContact: () -> Unit,
    onEditContact: (Contact) -> Unit,
    onDeleteContact: (Contact) -> Unit,
    onNewDealForContact: (Contact) -> Unit,
    onNewNoteForContact: (Contact) -> Unit,
    onCheckInContact: (Contact) -> Unit,
    onDraftFollowUpForContact: (Contact) -> Unit,
) {
    val context = LocalContext.current
    var viewMode by remember { mutableStateOf(ContactsViewMode.LIST) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedStatus by remember { mutableStateOf<LeadStatus?>(null) }
    var inspectedContact by remember { mutableStateOf<Contact?>(null) }

    val statusFilteredContacts = remember(contacts, selectedStatus) {
        if (selectedStatus == null) contacts
        else contacts.filter { it.parsedLeadStatus == selectedStatus }
    }

    val filteredContacts = remember(statusFilteredContacts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) statusFilteredContacts
        else statusFilteredContacts.filter { contact ->
            contact.fullName.lowercase().contains(q) ||
                contact.company.lowercase().contains(q) ||
                contact.email.lowercase().contains(q) ||
                contact.roleTitle.lowercase().contains(q) ||
                contact.address.lowercase().contains(q) ||
                contact.tags.any { it.lowercase().contains(q) }
        }
    }

    fun dialContact(contact: Contact) {
        if (contact.phone.isNotBlank()) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${contact.phone}")))
            }
        }
    }

    fun emailContact(contact: Contact) {
        if (contact.email.isNotBlank()) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${contact.email}")))
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Unified Top Controls: List | Map Segmented Toggle + Status Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ContactsViewModeToggle(
                selected = viewMode,
                onSelect = { viewMode = it },
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                item {
                    FilterChip(
                        selected = selectedStatus == null,
                        onClick = { selectedStatus = null },
                        label = { Text("All (${contacts.size})") },
                    )
                }
                items(LeadStatus.entries) { status ->
                    val count = contacts.count { it.parsedLeadStatus == status }
                    FilterChip(
                        selected = selectedStatus == status,
                        onClick = { selectedStatus = if (selectedStatus == status) null else status },
                        label = { Text("${status.label} · $count") },
                    )
                }
            }
        }

        if (viewMode == ContactsViewMode.MAP) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                ContactsMapView(
                    contacts = statusFilteredContacts,
                    anchorLocation = mapAnchorLocation,
                    isLocating = isLocatingMap,
                    onRequestMyLocation = onRequestMyMapLocation,
                    onSearchCustomLocation = onSearchMapCustomLocation,
                    onOpenDirections = onOpenDirections,
                    onCheckInContact = onCheckInContact,
                    onCallContact = ::dialContact,
                    onLogMeetingForContact = onNewNoteForContact,
                    onInspectContact = { inspectedContact = it },
                    onAddContact = onAddContact,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "contact_search_bar") {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search contacts, companies, addresses, or tags...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("contact_search_input"),
                    )
                }

                if (filteredContacts.isEmpty()) {
                    item(key = "contacts_empty") {
                        EmptyStateCard(
                            icon = Icons.Rounded.PersonAdd,
                            title = if (contacts.isEmpty()) "Build your shared contact directory" else "No matching contacts",
                            subtitle = if (contacts.isEmpty()) {
                                "Keep decision makers, addresses, and customer details synced across your sales team."
                            } else {
                                "Try adjusting your search query or status filter."
                            },
                            actionLabel = "Add Contact",
                            actionTestTag = "empty_add_contact_button",
                            onAction = onAddContact,
                        )
                    }
                } else {
                    items(filteredContacts, key = { it.id }) { contact ->
                        val contactVisitCount = notes.count { it.contactId == contact.id && it.isVisitCheckIn }
                        ContactCard(
                            contact = contact,
                            dealCount = deals.count { it.contactId == contact.id },
                            visitCount = contactVisitCount,
                            onClick = { inspectedContact = contact },
                            onCheckIn = { onCheckInContact(contact) },
                            onCall = { dialContact(contact) },
                            onEmail = { emailContact(contact) },
                            onDirections = { onOpenDirections(contact) },
                            onLogMeeting = { onNewNoteForContact(contact) },
                            onDraftFollowUp = { onDraftFollowUpForContact(contact) },
                        )
                    }
                }
            }
        }
    }

    inspectedContact?.let { current ->
        val latest = contacts.firstOrNull { it.id == current.id } ?: current
        ContactDetailSheet(
            contact = latest,
            linkedDeals = deals.filter { it.contactId == latest.id },
            linkedNotes = notes.filter { it.contactId == latest.id },
            onDismiss = { inspectedContact = null },
            onEdit = {
                inspectedContact = null
                onEditContact(latest)
            },
            onDelete = {
                inspectedContact = null
                onDeleteContact(latest)
            },
            onDirections = { onOpenDirections(latest) },
            onNewDeal = {
                inspectedContact = null
                onNewDealForContact(latest)
            },
            onNewNote = {
                inspectedContact = null
                onNewNoteForContact(latest)
            },
            onCheckIn = {
                inspectedContact = null
                onCheckInContact(latest)
            },
            onDraftFollowUp = {
                inspectedContact = null
                onDraftFollowUpForContact(latest)
            },
        )
    }
}

@Composable
private fun ContactsViewModeToggle(
    selected: ContactsViewMode,
    onSelect: (ContactsViewMode) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(modifier = Modifier.padding(3.dp)) {
            ContactsViewMode.entries.forEach { mode ->
                val isSelected = mode == selected
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                        )
                        .clickable { onSelect(mode) }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                        .testTag("contacts_mode_${mode.label.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (mode == ContactsViewMode.LIST) {
                            Icons.Rounded.FormatListBulleted
                        } else {
                            Icons.Rounded.Map
                        },
                        contentDescription = "${mode.label} view",
                        tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactCard(
    contact: Contact,
    dealCount: Int,
    visitCount: Int,
    onClick: () -> Unit,
    onCheckIn: () -> Unit,
    onCall: () -> Unit,
    onEmail: () -> Unit,
    onDirections: () -> Unit,
    onLogMeeting: () -> Unit,
    onDraftFollowUp: () -> Unit,
) {
    val (pillBg, pillFg) = contact.parsedLeadStatus.colors()
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("contact_card_${contact.id}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ContactMonogram(name = contact.fullName)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = contact.fullName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = listOf(contact.roleTitle, contact.company)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    text = contact.parsedLeadStatus.label,
                    containerColor = pillBg,
                    contentColor = pillFg,
                )
            }

            if (contact.address.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = if (contact.hasLocation) Emerald600 else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = contact.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (contact.tags.isNotEmpty() || dealCount > 0 || visitCount > 0) {
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (dealCount > 0) {
                        StatusPill(
                            text = "$dealCount deal${if (dealCount == 1) "" else "s"}",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    if (visitCount > 0) {
                        StatusPill(
                            text = "$visitCount visit${if (visitCount == 1) "" else "s"}",
                            containerColor = Emerald100,
                            contentColor = Emerald900,
                        )
                    }
                    contact.tags.take(2).forEach { tag ->
                        StatusPill(
                            text = tag,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onCheckIn,
                    modifier = Modifier.testTag("checkin_contact_card_${contact.id}"),
                ) {
                    Icon(
                        Icons.Rounded.WhereToVote,
                        contentDescription = "Check in at ${contact.fullName}",
                        tint = Emerald600,
                    )
                }
                if (contact.hasLocation) {
                    IconButton(onClick = onDirections) {
                        Icon(
                            Icons.Rounded.Directions,
                            contentDescription = "Directions to ${contact.fullName}",
                            tint = Emerald600,
                        )
                    }
                }
                if (contact.phone.isNotBlank()) {
                    IconButton(onClick = onCall) {
                        Icon(
                            Icons.Rounded.Call,
                            contentDescription = "Call ${contact.fullName}",
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
                if (contact.email.isNotBlank()) {
                    IconButton(onClick = onEmail) {
                        Icon(
                            Icons.Rounded.Email,
                            contentDescription = "Email ${contact.fullName}",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                IconButton(
                    onClick = onDraftFollowUp,
                    modifier = Modifier.testTag("draft_followup_contact_card_${contact.id}"),
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = "AI Draft Follow-Up for ${contact.fullName}",
                        tint = Emerald600,
                    )
                }
                IconButton(onClick = onLogMeeting) {
                    Icon(
                        Icons.Rounded.Description,
                        contentDescription = "Log meeting with ${contact.fullName}",
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContactDetailSheet(
    contact: Contact,
    linkedDeals: List<Deal>,
    linkedNotes: List<MeetingNote>,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDirections: () -> Unit,
    onNewDeal: () -> Unit,
    onNewNote: () -> Unit,
    onCheckIn: () -> Unit,
    onDraftFollowUp: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val (pillBg, pillFg) = contact.parsedLeadStatus.colors()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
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
                StatusPill(contact.parsedLeadStatus.label, pillBg, pillFg)
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_contact_button")) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit contact")
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_contact_button")) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete contact",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                ContactMonogram(name = contact.fullName, size = 52.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(contact.fullName, style = MaterialTheme.typography.headlineSmall)
                    val subtitle = listOf(contact.roleTitle, contact.company).filter { it.isNotBlank() }.joinToString(" · ")
                    if (subtitle.isNotBlank()) {
                        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            if (contact.email.isNotBlank()) {
                Text("Email: ${contact.email}", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(4.dp))
            }
            if (contact.phone.isNotBlank()) {
                Text("Phone: ${contact.phone}", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(4.dp))
            }
            if (contact.address.isNotBlank() || contact.hasLocation) {
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = Emerald600,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = contact.address.ifBlank {
                                    String.format(Locale.US, "%.4f, %.4f", contact.latitude ?: 0.0, contact.longitude ?: 0.0)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (contact.hasLocation) {
                            TextButton(onClick = onDirections) {
                                Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Directions")
                            }
                        }
                    }
                }
            }
            if (contact.notesSummary.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text("Context", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                Text(contact.notesSummary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Spacer(Modifier.height(16.dp))
            val visitCount = linkedNotes.count { it.isVisitCheckIn }
            val regularNotesCount = linkedNotes.size - visitCount
            Text(
                "CRM Activity: ${linkedDeals.size} deals · $visitCount visits · $regularNotesCount notes",
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onCheckIn,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Emerald600,
                    contentColor = Color.White,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("checkin_for_contact_button"),
            ) {
                Icon(Icons.Rounded.WhereToVote, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("1-Tap Client Visit Check-In")
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onDraftFollowUp,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("draft_followup_for_contact_button"),
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("AI Draft Follow-Up (Email / WhatsApp)")
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onNewDeal,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.TrendingUp, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Deal")
                }
                OutlinedButton(
                    onClick = onNewNote,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Log Note")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactEditorSheet(
    existingContact: Contact?,
    isSaving: Boolean,
    cardScanState: CardScanUiState,
    onScanBusinessCard: (Bitmap) -> Unit,
    onRequestCurrentGps: (onResolved: (GeoLocationPoint) -> Unit, onError: (String) -> Unit) -> Unit,
    onGeocodeAddress: suspend (String) -> GeoLocationPoint?,
    onDismiss: () -> Unit,
    onSave: (
        fullName: String,
        company: String,
        roleTitle: String,
        email: String,
        phone: String,
        address: String,
        latitude: Double?,
        longitude: Double?,
        leadStatus: LeadStatus,
        tagsRaw: String,
        notesSummary: String,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var fullName by remember(existingContact?.id) { mutableStateOf(existingContact?.fullName.orEmpty()) }
    var company by remember(existingContact?.id) { mutableStateOf(existingContact?.company.orEmpty()) }
    var roleTitle by remember(existingContact?.id) { mutableStateOf(existingContact?.roleTitle.orEmpty()) }
    var email by remember(existingContact?.id) { mutableStateOf(existingContact?.email.orEmpty()) }
    var phone by remember(existingContact?.id) { mutableStateOf(existingContact?.phone.orEmpty()) }
    var address by remember(existingContact?.id) { mutableStateOf(existingContact?.address.orEmpty()) }
    var pinnedAddressText by remember(existingContact?.id) { mutableStateOf(existingContact?.address.orEmpty()) }
    var latitude by remember(existingContact?.id) { mutableStateOf(existingContact?.latitude) }
    var longitude by remember(existingContact?.id) { mutableStateOf(existingContact?.longitude) }
    var isResolvingLocation by remember { mutableStateOf(false) }
    var locationHelperError by remember { mutableStateOf<String?>(null) }

    var leadStatus by remember(existingContact?.id) { mutableStateOf(existingContact?.parsedLeadStatus ?: LeadStatus.LEAD) }
    var tagsRaw by remember(existingContact?.id) { mutableStateOf(existingContact?.tags?.joinToString(", ").orEmpty()) }
    var notesSummary by remember(existingContact?.id) { mutableStateOf(existingContact?.notesSummary.orEmpty()) }

    LaunchedEffect(cardScanState) {
        if (cardScanState is CardScanUiState.Success) {
            val scanned = cardScanState.result
            if (scanned.fullName.isNotBlank()) fullName = scanned.fullName.take(100)
            if (scanned.company.isNotBlank()) company = scanned.company.take(100)
            if (scanned.roleTitle.isNotBlank()) roleTitle = scanned.roleTitle.take(80)
            if (scanned.email.isNotBlank()) email = scanned.email.take(120)
            if (scanned.phone.isNotBlank()) phone = scanned.phone.take(40)
            if (scanned.address.isNotBlank()) {
                val scannedAddress = scanned.address.take(240)
                if (scannedAddress.trim() != pinnedAddressText.trim()) {
                    latitude = null
                    longitude = null
                    pinnedAddressText = ""
                }
                address = scannedAddress
                locationHelperError = null
            }
            if (scanned.notesSummary.isNotBlank()) {
                notesSummary = if (notesSummary.isBlank()) {
                    scanned.notesSummary.take(1000)
                } else if (!notesSummary.contains(scanned.notesSummary, ignoreCase = true)) {
                    "${notesSummary.trim()}\n${scanned.notesSummary}".take(1000)
                } else {
                    notesSummary
                }
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (existingContact == null) "Add Sales Contact" else "Edit Contact",
                style = MaterialTheme.typography.headlineSmall,
            )

            BusinessCardScannerCard(
                scanState = cardScanState,
                onScanBitmap = onScanBusinessCard,
            )

            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it.take(100) },
                label = { Text("Full Name *") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("contact_name_input"),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = company,
                    onValueChange = { company = it.take(100) },
                    label = { Text("Company") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = roleTitle,
                    onValueChange = { roleTitle = it.take(80) },
                    label = { Text("Role / Title") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedTextField(
                value = email,
                onValueChange = { email = it.take(120) },
                label = { Text("Work Email") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it.take(40) },
                label = { Text("Phone Number") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Location & Street Address Section for Map View
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = Emerald600,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Location & Map Pin",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        if (latitude != null && longitude != null) {
                            Surface(
                                color = Emerald100,
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = Emerald900,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Pinned",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Emerald900,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = address,
                        onValueChange = { next ->
                            val bounded = next.take(240)
                            address = bounded
                            locationHelperError = null
                            // Clear stale coordinates if user edits address text so auto-geocode runs on save
                            if (bounded.trim() != pinnedAddressText.trim()) {
                                latitude = null
                                longitude = null
                            }
                        },
                        label = { Text("Street Address or City") },
                        placeholder = { Text("e.g., 100 Feet Rd, Indiranagar, Bengaluru") },
                        minLines = 1,
                        maxLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("contact_address_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                locationHelperError = null
                                isResolvingLocation = true
                                onRequestCurrentGps(
                                    { point ->
                                        isResolvingLocation = false
                                        latitude = point.latitude
                                        longitude = point.longitude
                                        if (point.label.isNotBlank() && point.label != "My Location") {
                                            address = point.label.take(240)
                                            pinnedAddressText = address
                                        } else {
                                            pinnedAddressText = address
                                        }
                                    },
                                    { errMsg ->
                                        isResolvingLocation = false
                                        locationHelperError = errMsg
                                    },
                                )
                            },
                            enabled = !isResolvingLocation,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("contact_use_gps_button"),
                        ) {
                            if (isResolvingLocation) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Use Current GPS", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }

                        Button(
                            onClick = {
                                if (address.isBlank()) return@Button
                                locationHelperError = null
                                isResolvingLocation = true
                                scope.launch {
                                    val found = onGeocodeAddress(address)
                                    isResolvingLocation = false
                                    if (found != null) {
                                        latitude = found.latitude
                                        longitude = found.longitude
                                        pinnedAddressText = address
                                    } else {
                                        locationHelperError = "Couldn't locate that address. Try adding a city or postal code."
                                    }
                                }
                            },
                            enabled = address.isNotBlank() && !isResolvingLocation,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Emerald600,
                                contentColor = Color.White,
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(0.85f)
                                .testTag("contact_pin_address_button"),
                        ) {
                            Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Pin Address", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }

                    if (latitude != null && longitude != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = String.format(Locale.US, "GPS: %.4f, %.4f", latitude, longitude),
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(
                                onClick = {
                                    latitude = null
                                    longitude = null
                                    pinnedAddressText = ""
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(2.dp))
                                Text("Clear pin", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    } else if (address.isNotBlank() && locationHelperError == null) {
                        Text(
                            text = "Address will be automatically geocoded to a map pin on save.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    locationHelperError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            Column {
                Text(
                    text = "Relationship Status",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LeadStatus.entries) { status ->
                        FilterChip(
                            selected = leadStatus == status,
                            onClick = { leadStatus = status },
                            label = { Text(status.label) },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = tagsRaw,
                onValueChange = { tagsRaw = it.take(200) },
                label = { Text("Tags (comma separated)") },
                placeholder = { Text("Enterprise, Decision Maker, Q4") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = notesSummary,
                onValueChange = { notesSummary = it.take(1000) },
                label = { Text("Notes & Context") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onSave(
                            fullName,
                            company,
                            roleTitle,
                            email,
                            phone,
                            address,
                            latitude,
                            longitude,
                            leadStatus,
                            tagsRaw,
                            notesSummary,
                        )
                    },
                    enabled = fullName.isNotBlank() && !isSaving && !isResolvingLocation,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("save_contact_button"),
                ) {
                    Text(if (existingContact == null) "Save Contact" else "Update Contact")
                }
            }
        }
    }
}
