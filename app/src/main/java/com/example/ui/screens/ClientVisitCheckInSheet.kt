package com.example.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TaskAlt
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.location.LocationGeocodingManager
import com.example.data.model.Contact
import com.example.data.model.Deal
import com.example.data.model.DealStage
import com.example.data.model.GeoLocationPoint
import com.example.data.model.VisitFollowUpPreset
import com.example.data.model.VisitOutcome
import com.example.ui.components.ContactMonogram
import com.example.ui.components.StatusPill
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Emerald900
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.util.FormatUtils
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClientVisitCheckInSheet(
    contact: Contact,
    linkedDeals: List<Deal>,
    priorVisitsCount: Int,
    hasLocationPermission: Boolean,
    hasCalendarPermission: Boolean,
    isSaving: Boolean,
    onRequestCurrentGps: (onResolved: (GeoLocationPoint) -> Unit, onError: (String) -> Unit) -> Unit,
    onCheckIn: (
        linkedDeal: Deal?,
        outcome: VisitOutcome,
        visitNotes: String,
        gpsPoint: GeoLocationPoint?,
        distanceMeters: Int?,
        followUpPreset: VisitFollowUpPreset,
        saveGpsPinToContact: Boolean,
        autoSyncCalendar: Boolean,
        openFollowUpDrafterAfter: Boolean,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val checkInTimestamp = remember(contact.id) { System.currentTimeMillis() }

    val defaultDeal = remember(contact.id, linkedDeals) {
        linkedDeals.firstOrNull {
            it.parsedStage != DealStage.WON && it.parsedStage != DealStage.LOST
        } ?: linkedDeals.firstOrNull()
    }

    var selectedDealId by remember(contact.id) { mutableStateOf(defaultDeal?.id) }
    var selectedOutcome by remember(contact.id) { mutableStateOf(VisitOutcome.INTERESTED) }
    var visitNotes by remember(contact.id) { mutableStateOf("") }
    var followUpPreset by remember(contact.id) { mutableStateOf(VisitFollowUpPreset.NONE) }
    var saveGpsPin by remember(contact.id) { mutableStateOf(!contact.hasLocation) }

    var gpsPoint by remember(contact.id) { mutableStateOf<GeoLocationPoint?>(null) }
    var isFetchingGps by remember(contact.id) { mutableStateOf(false) }
    var gpsError by remember(contact.id) { mutableStateOf<String?>(null) }
    var speechError by remember(contact.id) { mutableStateOf<String?>(null) }

    val voiceNoteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotBlank()) {
                val combined = if (visitNotes.isBlank()) spoken else "${visitNotes.trimEnd()} $spoken"
                visitNotes = combined.take(2000)
                speechError = null
            }
        }
    }

    fun fetchGpsNow() {
        gpsError = null
        isFetchingGps = true
        onRequestCurrentGps(
            { point ->
                isFetchingGps = false
                gpsPoint = point
            },
            { errMsg ->
                isFetchingGps = false
                gpsError = errMsg
            },
        )
    }

    // Silently grab live GPS verification on open if permission was already granted
    LaunchedEffect(contact.id, hasLocationPermission) {
        if (hasLocationPermission && gpsPoint == null && !isFetchingGps) {
            fetchGpsNow()
        }
    }

    val distanceMeters: Int? = remember(gpsPoint, contact.latitude, contact.longitude) {
        val current = gpsPoint ?: return@remember null
        val targetLat = contact.latitude ?: return@remember null
        val targetLng = contact.longitude ?: return@remember null
        val km = LocationGeocodingManager.distanceKm(
            current.latitude,
            current.longitude,
            targetLat,
            targetLng,
        )
        (km * 1000.0).roundToInt().coerceAtLeast(0)
    }

    val isOnSiteVerified = distanceMeters != null && distanceMeters <= 350
    val selectedDeal = linkedDeals.firstOrNull { it.id == selectedDealId }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ContactMonogram(name = contact.fullName, size = 48.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WhereToVote,
                            contentDescription = null,
                            tint = Emerald600,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Client Visit Check-In",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = listOf(contact.fullName, contact.company)
                            .filter { it.isNotBlank() }
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (priorVisitsCount > 0) {
                    StatusPill(
                        text = "$priorVisitsCount prior",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }

            // Timestamp & Live GPS Verification Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isOnSiteVerified) {
                    Emerald100.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                },
                border = BorderStroke(
                    1.dp,
                    if (isOnSiteVerified) Emerald600.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("visit_checkin_gps_card"),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = FormatUtils.formatDateTimeShort(checkInTimestamp),
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        when {
                            isFetchingGps -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = Emerald600,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Checking GPS...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            isOnSiteVerified -> {
                                StatusPill(
                                    text = "On-Site · ${distanceMeters}m",
                                    containerColor = Emerald100,
                                    contentColor = Emerald900,
                                )
                            }
                            gpsPoint != null && distanceMeters != null -> {
                                val distLabel = if (distanceMeters < 1000) {
                                    "${distanceMeters}m away"
                                } else {
                                    String.format(Locale.US, "%.1f km away", distanceMeters / 1000.0)
                                }
                                StatusPill(
                                    text = "GPS · $distLabel",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            gpsPoint != null -> {
                                StatusPill(
                                    text = "GPS Captured",
                                    containerColor = Emerald100,
                                    contentColor = Emerald900,
                                )
                            }
                            else -> {
                                TextButton(
                                    onClick = { fetchGpsNow() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("visit_verify_gps_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MyLocation,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = Emerald600,
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Verify GPS",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Emerald600,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    val locationLine = when {
                        gpsPoint != null && gpsPoint!!.label.isNotBlank() && gpsPoint!!.label != "My Location" ->
                            gpsPoint!!.label
                        contact.address.isNotBlank() ->
                            contact.address
                        gpsPoint != null ->
                            String.format(Locale.US, "%.5f, %.5f", gpsPoint!!.latitude, gpsPoint!!.longitude)
                        else ->
                            "Optional: tap Verify GPS to stamp coordinates, or check in right away."
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isOnSiteVerified) Icons.Rounded.CheckCircle else Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = if (gpsPoint != null) Emerald600 else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = locationLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    gpsError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    if (!contact.hasLocation && gpsPoint != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Pin my GPS location to this contact",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = saveGpsPin,
                                onCheckedChange = { saveGpsPin = it },
                                modifier = Modifier.testTag("visit_save_gps_pin_switch"),
                            )
                        }
                    }
                }
            }

            // 1-Tap Outcome Selection
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Visit Outcome",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(VisitOutcome.entries) { outcome ->
                        FilterChip(
                            selected = selectedOutcome == outcome,
                            onClick = { selectedOutcome = outcome },
                            label = { Text(outcome.label) },
                            modifier = Modifier.testTag("visit_outcome_${outcome.name.lowercase()}"),
                        )
                    }
                }
            }

            // Linked Deal (if contact has deals)
            if (linkedDeals.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.TrendingUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Link to Deal",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedDealId == null,
                                onClick = { selectedDealId = null },
                                label = { Text("None") },
                            )
                        }
                        items(linkedDeals, key = { it.id }) { deal ->
                            FilterChip(
                                selected = selectedDealId == deal.id,
                                onClick = { selectedDealId = deal.id },
                                label = { Text(deal.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            )
                        }
                    }
                }
            }

            // Optional Quick Visit Note with Zero-Permission Voice Dictation
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = visitNotes,
                    onValueChange = { visitNotes = it.take(2000) },
                    label = { Text("Quick Visit Note (Optional)") },
                    placeholder = { Text("Met buyer on-site, asked for revised pricing by Friday...") },
                    minLines = 2,
                    maxLines = 4,
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                speechError = null
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(
                                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                                    )
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Dictate client visit note")
                                }
                                try {
                                    voiceNoteLauncher.launch(intent)
                                } catch (_: ActivityNotFoundException) {
                                    speechError = "Voice input isn't available on this device."
                                }
                            },
                            modifier = Modifier.testTag("visit_dictate_note_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Dictate visit note",
                                tint = Emerald600,
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("visit_notes_input"),
                )
                speechError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            // Optional 1-Tap Follow-Up Task
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.TaskAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Schedule Follow-Up Task",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(VisitFollowUpPreset.entries) { preset ->
                        FilterChip(
                            selected = followUpPreset == preset,
                            onClick = { followUpPreset = preset },
                            label = { Text(preset.label) },
                            modifier = Modifier.testTag("visit_followup_${preset.name.lowercase()}"),
                        )
                    }
                }
                if (followUpPreset.dueInDays != null && hasCalendarPermission) {
                    Text(
                        text = "Will also auto-sync to your device Calendar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Emerald600,
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            // Primary 1-Tap Check-In CTA
            Button(
                onClick = {
                    onCheckIn(
                        selectedDeal,
                        selectedOutcome,
                        visitNotes,
                        gpsPoint,
                        distanceMeters,
                        followUpPreset,
                        saveGpsPin,
                        hasCalendarPermission,
                        false,
                    )
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Emerald600,
                    contentColor = Color.White,
                ),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("confirm_visit_check_in_button"),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Checking In...")
                } else {
                    Icon(Icons.Rounded.WhereToVote, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Check In Now",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // Secondary CTA: Check In & immediately open AI Follow-Up Drafter
            OutlinedButton(
                onClick = {
                    onCheckIn(
                        selectedDeal,
                        selectedOutcome,
                        visitNotes,
                        gpsPoint,
                        distanceMeters,
                        followUpPreset,
                        saveGpsPin,
                        hasCalendarPermission,
                        true,
                    )
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("checkin_and_draft_followup_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Emerald600,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Check In & Draft AI Follow-Up")
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}
