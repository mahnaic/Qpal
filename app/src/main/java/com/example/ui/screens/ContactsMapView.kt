package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WhereToVote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.location.LocationGeocodingManager
import com.example.data.model.Contact
import com.example.data.model.DistanceUnit
import com.example.data.model.GeoLocationPoint
import com.example.data.model.LeadStatus
import com.example.ui.components.ContactMonogram
import com.example.ui.components.StatusPill
import com.example.ui.components.colors
import com.example.ui.theme.Amber600
import com.example.ui.theme.Cobalt600
import com.example.ui.theme.Emerald600
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SlateInk500
import com.example.ui.util.FormatUtils
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import kotlin.math.ln
import kotlin.math.roundToInt

@Composable
fun ContactsMapView(
    contacts: List<Contact>,
    anchorLocation: GeoLocationPoint?,
    isLocating: Boolean,
    onRequestMyLocation: () -> Unit,
    onSearchCustomLocation: (String) -> Unit,
    onOpenDirections: (Contact) -> Unit,
    onCheckInContact: (Contact) -> Unit,
    onCallContact: (Contact) -> Unit,
    onLogMeetingForContact: (Contact) -> Unit,
    onInspectContact: (Contact) -> Unit,
    onAddContact: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current

    var locationQuery by remember { mutableStateOf("") }
    var radiusValue by remember { mutableFloatStateOf(25f) }
    var distanceUnit by remember { mutableStateOf(DistanceUnit.KMS) }
    var isRadiusPanelOpen by remember { mutableStateOf(false) }
    var selectedContactId by remember { mutableStateOf<String?>(null) }

    val locatedContacts = remember(contacts) {
        contacts.filter { it.hasLocation }
    }
    val unlocatedCount = contacts.size - locatedContacts.size

    // Fallback anchor if user hasn't picked GPS or custom city yet: first located contact
    val effectiveCenter: GeoLocationPoint? = remember(anchorLocation, locatedContacts) {
        anchorLocation ?: locatedContacts.firstOrNull()?.let { c ->
            GeoLocationPoint(
                latitude = c.latitude!!,
                longitude = c.longitude!!,
                label = c.address.ifBlank { c.company.ifBlank { c.fullName } },
            )
        }
    }

    val radiusKm = remember(radiusValue, distanceUnit) {
        radiusValue.toDouble() * distanceUnit.kmPerUnit
    }

    val contactsWithDistances = remember(locatedContacts, effectiveCenter) {
        locatedContacts.map { contact ->
            val distKm = if (effectiveCenter != null) {
                LocationGeocodingManager.distanceKm(
                    effectiveCenter.latitude,
                    effectiveCenter.longitude,
                    contact.latitude!!,
                    contact.longitude!!,
                )
            } else null
            contact to distKm
        }.sortedBy { it.second ?: Double.MAX_VALUE }
    }

    val visibleContacts = remember(contactsWithDistances, radiusKm, effectiveCenter) {
        if (effectiveCenter == null) {
            contactsWithDistances
        } else {
            contactsWithDistances.filter { (_, dist) -> dist == null || dist <= radiusKm }
        }
    }

    val selectedPair = remember(selectedContactId, visibleContacts, contactsWithDistances) {
        if (selectedContactId == null) null
        else visibleContacts.firstOrNull { it.first.id == selectedContactId }
            ?: contactsWithDistances.firstOrNull { it.first.id == selectedContactId }
    }

    // Configure OSMDroid private app cache once before instantiating MapView
    val mapView = remember(context) {
        LocationGeocodingManager(context).configureOsmdroid()
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 3.0
            maxZoomLevel = 19.0
            controller.setZoom(11.5)
            // Neutral default center (Bengaluru) until GPS or located contacts load
            controller.setCenter(GeoPoint(12.9716, 77.5946))
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    // Recenter camera smoothly whenever the search anchor or radius changes
    LaunchedEffect(effectiveCenter?.latitude, effectiveCenter?.longitude, radiusKm) {
        effectiveCenter?.let { center ->
            val targetZoom = computeZoomForRadiusKm(radiusKm)
            mapView.controller.setZoom(targetZoom)
            mapView.controller.animateTo(GeoPoint(center.latitude, center.longitude))
        }
    }

    // Center smoothly on tapped prospect pin
    LaunchedEffect(selectedPair?.first?.id) {
        selectedPair?.first?.let { contact ->
            val lat = contact.latitude ?: return@let
            val lng = contact.longitude ?: return@let
            mapView.controller.animateTo(GeoPoint(lat, lng))
        }
    }

    // Sync overlays whenever visible contacts, selection, center, or radius changes
    LaunchedEffect(visibleContacts, selectedContactId, effectiveCenter, radiusKm) {
        mapView.overlays.clear()

        // Tap empty map space to collapse callout & radius card
        mapView.overlays.add(
            MapEventsOverlay(
                object : MapEventsReceiver {
                    override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                        selectedContactId = null
                        isRadiusPanelOpen = false
                        return true
                    }

                    override fun longPressHelper(p: GeoPoint?): Boolean = false
                }
            )
        )

        // Draw Near Me radius ring + center anchor dot
        if (effectiveCenter != null) {
            val centerGeo = GeoPoint(effectiveCenter.latitude, effectiveCenter.longitude)
            val radiusCircle = Polygon(mapView).apply {
                points = Polygon.pointsAsCircle(centerGeo, radiusKm * 1000.0)
                fillPaint.color = android.graphics.Color.argb(30, 5, 150, 105)
                outlinePaint.color = android.graphics.Color.argb(170, 5, 150, 105)
                outlinePaint.strokeWidth = 3.5f
            }
            mapView.overlays.add(radiusCircle)

            val anchorMarker = Marker(mapView).apply {
                position = centerGeo
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = createAnchorDotDrawable(context)
                title = effectiveCenter.label.ifBlank { "Search Center" }
                setInfoWindow(null)
            }
            mapView.overlays.add(anchorMarker)
        }

        // Draw prospect markers
        visibleContacts.forEach { (contact, _) ->
            val lat = contact.latitude ?: return@forEach
            val lng = contact.longitude ?: return@forEach
            val isSelected = contact.id == selectedContactId
            val marker = Marker(mapView).apply {
                position = GeoPoint(lat, lng)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                icon = createProspectPinDrawable(
                    context = context,
                    initials = FormatUtils.initialsFor(contact.fullName),
                    colorInt = leadStatusPinColor(contact.parsedLeadStatus).toArgb(),
                    selected = isSelected,
                )
                title = contact.fullName
                setInfoWindow(null)
                setOnMarkerClickListener { _, _ ->
                    selectedContactId = contact.id
                    isRadiusPanelOpen = false
                    true
                }
            }
            mapView.overlays.add(marker)
        }

        mapView.invalidate()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("contacts_map_view"),
    ) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
        )

        // Floating Top Controls: Search Bar + Collapsible Near Me Radius Card
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            onRequestMyLocation()
                        },
                        modifier = Modifier.testTag("map_my_location_button"),
                    ) {
                        if (isLocating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Emerald600,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MyLocation,
                                contentDescription = "Use my GPS location",
                                tint = if (anchorLocation != null) Emerald600 else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (locationQuery.isEmpty()) {
                            Text(
                                text = anchorLocation?.label?.takeIf { it.isNotBlank() }
                                    ?: "Custom location or city...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = locationQuery,
                            onValueChange = { locationQuery = it.take(120) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (locationQuery.isNotBlank()) {
                                        focusManager.clearFocus()
                                        onSearchCustomLocation(locationQuery)
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("map_custom_location_input"),
                        )
                    }

                    if (locationQuery.isNotBlank()) {
                        IconButton(
                            onClick = {
                                focusManager.clearFocus()
                                onSearchCustomLocation(locationQuery)
                            },
                            modifier = Modifier.testTag("map_search_submit_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search location",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    // Circular Near Me Radius Badge
                    Surface(
                        shape = CircleShape,
                        color = if (isRadiusPanelOpen) Emerald600 else MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { isRadiusPanelOpen = !isRadiusPanelOpen }
                            .testTag("map_radius_badge_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = radiusValue.roundToInt().toString(),
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }
                    }
                }
            }

            // Collapsible Near Me Radius Panel
            AnimatedVisibility(
                visible = isRadiusPanelOpen,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                NearMeRadiusCard(
                    radiusValue = radiusValue,
                    unit = distanceUnit,
                    inRangeCount = visibleContacts.size,
                    totalLocatedCount = locatedContacts.size,
                    onRadiusChange = { radiusValue = it },
                    onUnitChange = { newUnit ->
                        if (newUnit != distanceUnit) {
                            val currentKm = radiusValue.toDouble() * distanceUnit.kmPerUnit
                            val converted = (currentKm / newUnit.kmPerUnit).toFloat().coerceIn(1f, 100f)
                            distanceUnit = newUnit
                            radiusValue = converted.roundToInt().toFloat().coerceIn(1f, 100f)
                        }
                    },
                )
            }
        }

        // Bottom Area: Selected Prospect Callout OR Helpful Status Banner
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (selectedPair != null) {
                val (contact, distKm) = selectedPair
                if (distKm != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
                        shadowElevation = 4.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpenDirections(contact) }
                            .testTag("map_distance_pill"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Directions,
                                contentDescription = "Open directions",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = LocationGeocodingManager.formatDistance(distKm, distanceUnit),
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                ProspectMapCalloutCard(
                    contact = contact,
                    onClose = { selectedContactId = null },
                    onCheckIn = { onCheckInContact(contact) },
                    onDirections = { onOpenDirections(contact) },
                    onCall = { onCallContact(contact) },
                    onLogMeeting = { onLogMeetingForContact(contact) },
                    onInspect = { onInspectContact(contact) },
                )
            } else {
                MapFooterStatusPill(
                    inRangeCount = visibleContacts.size,
                    locatedCount = locatedContacts.size,
                    unlocatedCount = unlocatedCount,
                    radiusLabel = "${radiusValue.roundToInt()} ${distanceUnit.shortUnit}",
                    onExpandRadius = {
                        radiusValue = 100f
                        isRadiusPanelOpen = true
                    },
                    onAddContact = onAddContact,
                )
            }
        }
    }
}

@Composable
private fun NearMeRadiusCard(
    radiusValue: Float,
    unit: DistanceUnit,
    inRangeCount: Int,
    totalLocatedCount: Int,
    onRadiusChange: (Float) -> Unit,
    onUnitChange: (DistanceUnit) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("near_me_radius_card"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Near Me Radius",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                StatusPill(
                    text = "$inRangeCount of $totalLocatedCount in range",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = radiusValue.roundToInt().toString(),
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                // Segmented KMS | MILES toggle (KMS first / default)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(modifier = Modifier.padding(3.dp)) {
                        DistanceUnit.entries.forEach { candidate ->
                            val selected = candidate == unit
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else Color.Transparent
                                    )
                                    .clickable { onUnitChange(candidate) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                    .testTag("unit_toggle_${candidate.label.lowercase()}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = candidate.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "1",
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = radiusValue,
                    onValueChange = onRadiusChange,
                    valueRange = 1f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = Emerald600,
                        activeTrackColor = Emerald600,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                        .testTag("near_me_radius_slider"),
                )
                Text(
                    text = "100",
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ProspectMapCalloutCard(
    contact: Contact,
    onClose: () -> Unit,
    onCheckIn: () -> Unit,
    onDirections: () -> Unit,
    onCall: () -> Unit,
    onLogMeeting: () -> Unit,
    onInspect: () -> Unit,
) {
    val (pillBg, pillFg) = contact.parsedLeadStatus.colors()
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("map_prospect_callout"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ContactMonogram(name = contact.fullName, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = contact.fullName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        StatusPill(contact.parsedLeadStatus.label, pillBg, pillFg)
                    }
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
                    if (contact.address.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = Emerald600,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = contact.address,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close prospect card",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onCheckIn,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Emerald600,
                        contentColor = Color.White,
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("callout_checkin_button"),
                ) {
                    Icon(Icons.Rounded.WhereToVote, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Check In", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }

                OutlinedButton(
                    onClick = onDirections,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("callout_directions_button"),
                ) {
                    Icon(
                        Icons.Rounded.Directions,
                        contentDescription = "Directions",
                        tint = Emerald600,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Go", style = MaterialTheme.typography.labelMedium)
                }

                if (contact.phone.isNotBlank()) {
                    OutlinedButton(
                        onClick = onCall,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = "Call", modifier = Modifier.size(16.dp))
                    }
                }

                OutlinedButton(
                    onClick = onLogMeeting,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = "Log note", modifier = Modifier.size(16.dp))
                }

                OutlinedButton(
                    onClick = onInspect,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Rounded.Person, contentDescription = "View details", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun MapFooterStatusPill(
    inRangeCount: Int,
    locatedCount: Int,
    unlocatedCount: Int,
    radiusLabel: String,
    onExpandRadius: () -> Unit,
    onAddContact: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        locatedCount == 0 -> "No contact addresses pinned yet"
                        inRangeCount == 0 -> "No contacts within $radiusLabel"
                        else -> "$inRangeCount prospect${if (inRangeCount == 1) "" else "s"} within $radiusLabel"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val sub = when {
                    locatedCount == 0 -> "Add an address or use GPS on any contact to see them on the map."
                    unlocatedCount > 0 -> "Tap a pin for directions · $unlocatedCount contact${if (unlocatedCount == 1) "" else "s"} without address"
                    else -> "Tap any pin to inspect or start turn-by-turn navigation."
                }
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (locatedCount == 0) {
                TextButton(onClick = onAddContact) {
                    Text("Add")
                }
            } else if (inRangeCount == 0) {
                TextButton(onClick = onExpandRadius) {
                    Text("Widen")
                }
            }
        }
    }
}

private fun leadStatusPinColor(status: LeadStatus): Color = when (status) {
    LeadStatus.LEAD -> Cobalt600
    LeadStatus.PROSPECT -> Amber600
    LeadStatus.CUSTOMER -> Emerald600
    LeadStatus.CHURNED -> SlateInk500
}

private fun computeZoomForRadiusKm(radiusKm: Double): Double {
    val safeKm = radiusKm.coerceIn(1.0, 200.0)
    // Smooth logarithmic zoom mapping: ~1km -> 14.5, ~10km -> 11.8, ~25km -> 10.5, ~100km -> 8.6
    val zoom = 15.0 - ln(safeKm) * 1.38
    return zoom.coerceIn(6.5, 16.0)
}

private fun createAnchorDotDrawable(context: Context): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val sizePx = (24 * density).roundToInt().coerceAtLeast(24)
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = sizePx / 2f
    val cy = sizePx / 2f

    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(65, 5, 150, 105)
    }
    canvas.drawCircle(cx, cy, sizePx * 0.46f, haloPaint)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
    }
    canvas.drawCircle(cx, cy, sizePx * 0.28f, borderPaint)

    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(5, 150, 105)
    }
    canvas.drawCircle(cx, cy, sizePx * 0.20f, corePaint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createProspectPinDrawable(
    context: Context,
    initials: String,
    colorInt: Int,
    selected: Boolean,
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val scale = if (selected) 1.24f else 1.0f
    val widthPx = (40 * density * scale).roundToInt().coerceAtLeast(36)
    val heightPx = (50 * density * scale).roundToInt().coerceAtLeast(46)
    val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val cx = widthPx / 2f
    val circleRadius = widthPx * 0.38f
    val cy = circleRadius + (3f * density)

    // Selection glow ring
    if (selected) {
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(
                70,
                android.graphics.Color.red(colorInt),
                android.graphics.Color.green(colorInt),
                android.graphics.Color.blue(colorInt),
            )
        }
        canvas.drawCircle(cx, cy, circleRadius * 1.22f, glowPaint)
    }

    // Teardrop pointer path
    val pointerPath = Path().apply {
        moveTo(cx - circleRadius * 0.62f, cy + circleRadius * 0.55f)
        lineTo(cx, heightPx - (2f * density))
        lineTo(cx + circleRadius * 0.62f, cy + circleRadius * 0.55f)
        close()
    }

    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorInt
        style = Paint.Style.FILL
    }

    // Outer white border + inner colored teardrop
    canvas.drawPath(pointerPath, fillPaint)
    canvas.drawCircle(cx, cy, circleRadius + (2.2f * density), strokePaint)
    canvas.drawCircle(cx, cy, circleRadius, fillPaint)

    // White initials centered inside pin head
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = circleRadius * 0.88f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val bounds = Rect()
    val label = initials.take(2)
    textPaint.getTextBounds(label, 0, label.length, bounds)
    canvas.drawText(label, cx, cy - bounds.exactCenterY(), textPaint)

    return BitmapDrawable(context.resources, bitmap)
}
