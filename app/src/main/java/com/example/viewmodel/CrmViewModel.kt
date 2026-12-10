package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.MeetingAiRepository
import com.example.data.auth.deleteCurrentFirebaseUser
import com.example.data.auth.needsRecentReauthentication
import com.example.data.auth.reauthenticateWithGoogle
import com.example.data.calendar.CalendarSyncManager
import com.example.data.calendar.CalendarSyncResult
import com.example.data.location.LocationGeocodingManager
import com.example.data.model.Contact
import com.example.data.model.Deal
import com.example.data.model.DealCurrency
import com.example.data.model.DealStage
import com.example.data.model.DeviceCalendarEvent
import com.example.data.model.ExtractedTaskDraft
import com.example.data.model.FollowUpTask
import com.example.data.model.GeoLocationPoint
import com.example.data.model.LeadStatus
import com.example.data.model.MeetingExtractionResult
import com.example.data.model.MeetingNote
import com.example.data.model.NoteSentiment
import com.example.data.model.SalesTeam
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.UserProfile
import com.example.data.repository.CrmRepository
import com.example.ui.util.FormatUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "CrmViewModel"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiExtractionUiState {
    data object Idle : AiExtractionUiState
    data object Extracting : AiExtractionUiState
    data class Ready(val result: MeetingExtractionResult) : AiExtractionUiState
    data class Error(val message: String) : AiExtractionUiState
}

data class UiFeedback(
    val message: String,
    val isError: Boolean = false,
)

data class CrmWorkspaceData(
    val userProfile: UserProfile?,
    val teams: List<SalesTeam>,
    val activeTeam: SalesTeam?,
    val contacts: List<Contact>,
    val deals: List<Deal>,
    val meetingNotes: List<MeetingNote>,
    val tasks: List<FollowUpTask>,
)

class CrmViewModel(
    private val repository: CrmRepository,
    private val aiRepository: MeetingAiRepository,
    private val calendarSyncManager: CalendarSyncManager,
    private val locationManager: LocationGeocodingManager,
    val currentUserId: String,
) : ViewModel() {

    private val _initError = MutableStateFlow<String?>(null)

    private val _feedback = MutableStateFlow<UiFeedback?>(null)
    val feedback: StateFlow<UiFeedback?> = _feedback.asStateFlow()

    private val _aiExtractionState = MutableStateFlow<AiExtractionUiState>(AiExtractionUiState.Idle)
    val aiExtractionState: StateFlow<AiExtractionUiState> = _aiExtractionState.asStateFlow()

    private val _hasCalendarPermission = MutableStateFlow(calendarSyncManager.hasFullCalendarPermissions())
    val hasCalendarPermission: StateFlow<Boolean> = _hasCalendarPermission.asStateFlow()

    private val _upcomingCalendarEvents = MutableStateFlow<List<DeviceCalendarEvent>>(emptyList())
    val upcomingCalendarEvents: StateFlow<List<DeviceCalendarEvent>> = _upcomingCalendarEvents.asStateFlow()

    private val _calendarWindowEvents = MutableStateFlow<List<DeviceCalendarEvent>>(emptyList())
    val calendarWindowEvents: StateFlow<List<DeviceCalendarEvent>> = _calendarWindowEvents.asStateFlow()

    private val _pendingCalendarIntentTask = MutableStateFlow<FollowUpTask?>(null)
    val pendingCalendarIntentTask: StateFlow<FollowUpTask?> = _pendingCalendarIntentTask.asStateFlow()

    private val _mapAnchorLocation = MutableStateFlow<GeoLocationPoint?>(null)
    val mapAnchorLocation: StateFlow<GeoLocationPoint?> = _mapAnchorLocation.asStateFlow()

    private val _isLocatingMap = MutableStateFlow(false)
    val isLocatingMap: StateFlow<Boolean> = _isLocatingMap.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _isDeletingAccount = MutableStateFlow(false)
    val isDeletingAccount: StateFlow<Boolean> = _isDeletingAccount.asStateFlow()

    private fun <T> Flow<T>.toSafeUiState(label: String): Flow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label"))
            }

    private val profileFlow = repository.observeUserProfile(currentUserId).toSafeUiState("profile")
    private val teamsFlow = repository.observeTeams(currentUserId).toSafeUiState("teams")
    private val contactsFlow = repository.observeContacts(currentUserId).toSafeUiState("contacts")
    private val dealsFlow = repository.observeDeals(currentUserId).toSafeUiState("deals")
    private val notesFlow = repository.observeMeetingNotes(currentUserId).toSafeUiState("meeting notes")
    private val tasksFlow = repository.observeFollowUpTasks(currentUserId).toSafeUiState("tasks")

    private val coreStreams = combine(profileFlow, teamsFlow, contactsFlow) { p, t, c -> Triple(p, t, c) }
    private val workStreams = combine(dealsFlow, notesFlow, tasksFlow) { d, n, f -> Triple(d, n, f) }

    val workspaceState: StateFlow<UiState<CrmWorkspaceData>> = combine(
        coreStreams,
        workStreams,
        _initError,
    ) { (profileState, teamsState, contactsState), (dealsState, notesState, tasksState), initErr ->
        val firstError = listOf(profileState, teamsState, contactsState, dealsState, notesState, tasksState)
            .filterIsInstance<UiState.Error>()
            .firstOrNull()

        when {
            initErr != null -> UiState.Error(initErr)
            firstError != null -> firstError
            profileState is UiState.Loading || teamsState is UiState.Loading ||
                contactsState is UiState.Loading || dealsState is UiState.Loading ||
                notesState is UiState.Loading || tasksState is UiState.Loading -> UiState.Loading
            else -> {
                val profile = (profileState as UiState.Success).data
                val teams = (teamsState as UiState.Success).data
                val allContacts = (contactsState as UiState.Success).data
                val allDeals = (dealsState as UiState.Success).data
                val allNotes = (notesState as UiState.Success).data
                val allTasks = (tasksState as UiState.Success).data

                val activeTeam = teams.firstOrNull { it.id == profile?.activeTeamId }
                    ?: teams.firstOrNull()
                val activeTeamId = activeTeam?.id.orEmpty()

                val filteredContacts = if (activeTeamId.isNotBlank()) allContacts.filter { it.teamId == activeTeamId } else emptyList()
                val filteredDeals = if (activeTeamId.isNotBlank()) allDeals.filter { it.teamId == activeTeamId } else emptyList()
                val filteredNotes = if (activeTeamId.isNotBlank()) allNotes.filter { it.teamId == activeTeamId } else emptyList()
                val filteredTasks = if (activeTeamId.isNotBlank()) allTasks.filter { it.teamId == activeTeamId } else emptyList()

                UiState.Success(
                    CrmWorkspaceData(
                        userProfile = profile,
                        teams = teams,
                        activeTeam = activeTeam,
                        contacts = filteredContacts,
                        deals = filteredDeals,
                        meetingNotes = filteredNotes,
                        tasks = filteredTasks,
                    )
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Loading,
    )

    init {
        initializeWorkspace()
        refreshCalendarStatus()
    }

    fun initializeWorkspace() {
        viewModelScope.launch {
            _initError.value = null
            repository.ensureUserAndTeamInitialized().onFailure { err ->
                _initError.value = err.localizedMessage ?: "Unable to initialize your CRM workspace."
            }
        }
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    fun showFeedback(message: String, isError: Boolean = false) {
        _feedback.value = UiFeedback(message, isError)
    }

    fun consumePendingCalendarIntent() {
        _pendingCalendarIntentTask.value = null
    }

    fun resetAiExtraction() {
        _aiExtractionState.value = AiExtractionUiState.Idle
    }

    // --- MAP & LOCATION ---

    fun hasLocationPermission(): Boolean = locationManager.hasLocationPermission()

    fun refreshMyMapLocation() {
        viewModelScope.launch {
            _isLocatingMap.value = true
            locationManager.fetchCurrentLocation()
                .onSuccess { point ->
                    _mapAnchorLocation.value = point.copy(
                        label = point.label.ifBlank { "My Location" }
                    )
                }
                .onFailure { err ->
                    _feedback.value = UiFeedback(
                        err.localizedMessage ?: "Unable to read GPS location. Try searching a city instead.",
                        isError = true,
                    )
                }
            _isLocatingMap.value = false
        }
    }

    fun searchMapCustomLocation(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        viewModelScope.launch {
            _isLocatingMap.value = true
            val result = locationManager.geocodeAddress(clean)
            if (result != null) {
                _mapAnchorLocation.value = result
            } else {
                _feedback.value = UiFeedback(
                    "Couldn't find \"$clean\". Try a city name or street address.",
                    isError = true,
                )
            }
            _isLocatingMap.value = false
        }
    }

    suspend fun fetchCurrentGpsPoint(): Result<GeoLocationPoint> =
        locationManager.fetchCurrentLocation()

    suspend fun geocodeContactAddress(address: String): GeoLocationPoint? =
        locationManager.geocodeAddress(address)

    private fun currentWorkspace(): CrmWorkspaceData? =
        (workspaceState.value as? UiState.Success)?.data

    // --- CALENDAR SYNC ---

    fun refreshCalendarStatus() {
        val granted = calendarSyncManager.hasFullCalendarPermissions()
        _hasCalendarPermission.value = granted
        if (granted) {
            viewModelScope.launch {
                val windowEvents = calendarSyncManager.fetchCalendarEvents(
                    daysBack = 30,
                    daysAhead = 90,
                    maxEvents = 120,
                )
                val now = System.currentTimeMillis()
                val upcomingStart = now - 2L * 60L * 60L * 1000L
                val upcomingEnd = now + 7L * 24L * 60L * 60L * 1000L
                _calendarWindowEvents.value = windowEvents
                _upcomingCalendarEvents.value = windowEvents
                    .filter { it.endMillis >= upcomingStart && it.startMillis <= upcomingEnd }
                    .take(20)
            }
        } else {
            _calendarWindowEvents.value = emptyList()
            _upcomingCalendarEvents.value = emptyList()
        }
    }

    fun syncSingleTaskToCalendar(task: FollowUpTask) {
        viewModelScope.launch {
            when (val result = calendarSyncManager.syncTaskToDeviceCalendar(task)) {
                is CalendarSyncResult.SyncedDirectly -> {
                    val now = System.currentTimeMillis()
                    repository.markTaskCalendarSynced(task.id, result.calendarEventId, now)
                        .onSuccess {
                            _feedback.value = UiFeedback("Synced to ${result.calendarName}")
                            refreshCalendarStatus()
                        }
                        .onFailure { err ->
                            _feedback.value = UiFeedback(err.localizedMessage ?: "Failed updating sync status.", true)
                        }
                }
                is CalendarSyncResult.NeedsCalendarIntentFallback -> {
                    _pendingCalendarIntentTask.value = task
                    _feedback.value = UiFeedback(result.reason)
                }
                is CalendarSyncResult.Error -> {
                    _feedback.value = UiFeedback(result.message, true)
                }
            }
        }
    }

    fun syncAllOpenTasksToCalendar() {
        val ws = currentWorkspace() ?: return
        val unsynced = ws.tasks.filter { it.parsedStatus == TaskStatus.OPEN && !it.syncedToCalendar }
        if (unsynced.isEmpty()) {
            _feedback.value = UiFeedback("All open tasks are already synced to Calendar.")
            return
        }
        viewModelScope.launch {
            var syncedCount = 0
            var fallbackTriggered = false
            for (task in unsynced) {
                when (val result = calendarSyncManager.syncTaskToDeviceCalendar(task)) {
                    is CalendarSyncResult.SyncedDirectly -> {
                        repository.markTaskCalendarSynced(task.id, result.calendarEventId, System.currentTimeMillis())
                        syncedCount++
                    }
                    is CalendarSyncResult.NeedsCalendarIntentFallback -> {
                        if (!fallbackTriggered) {
                            fallbackTriggered = true
                            _pendingCalendarIntentTask.value = task
                            _feedback.value = UiFeedback(result.reason)
                        }
                        break
                    }
                    is CalendarSyncResult.Error -> {
                        _feedback.value = UiFeedback(result.message, true)
                        break
                    }
                }
            }
            if (syncedCount > 0) {
                _feedback.value = UiFeedback("Synced $syncedCount follow-up task${if (syncedCount == 1) "" else "s"} to Calendar.")
                refreshCalendarStatus()
            }
        }
    }

    fun openTaskInCalendarApp(task: FollowUpTask) {
        _pendingCalendarIntentTask.value = task
    }

    // --- TEAM MANAGEMENT ---

    fun createTeam(name: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            repository.createTeam(name)
                .onSuccess {
                    _feedback.value = UiFeedback("Created team \"$name\".")
                    onDone()
                }
                .onFailure { err ->
                    _feedback.value = UiFeedback(err.localizedMessage ?: "Could not create team.", true)
                }
            _isSaving.value = false
        }
    }

    fun joinTeam(inviteCode: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            repository.joinTeamByInviteCode(inviteCode)
                .onSuccess { teamName ->
                    _feedback.value = UiFeedback("Joined $teamName!")
                    onDone()
                }
                .onFailure { err ->
                    _feedback.value = UiFeedback(err.localizedMessage ?: "Could not join team.", true)
                }
            _isSaving.value = false
        }
    }

    fun switchTeam(teamId: String) {
        viewModelScope.launch {
            repository.switchActiveTeam(teamId)
                .onFailure { err ->
                    _feedback.value = UiFeedback(err.localizedMessage ?: "Failed switching workspace.", true)
                }
        }
    }

    fun syncTeamRecordPermissions() {
        val ws = currentWorkspace() ?: return
        val team = ws.activeTeam ?: return
        viewModelScope.launch {
            _isSaving.value = true
            repository.syncTeamAccessOnRecords(team, ws.contacts, ws.deals, ws.meetingNotes, ws.tasks)
                .onSuccess { count ->
                    _feedback.value = if (count > 0) {
                        UiFeedback("Shared $count existing records with all team members.")
                    } else {
                        UiFeedback("All records are already shared with your team.")
                    }
                }
                .onFailure { err ->
                    _feedback.value = UiFeedback(err.localizedMessage ?: "Failed syncing team permissions.", true)
                }
            _isSaving.value = false
        }
    }

    // --- CONTACTS ---

    fun saveContact(
        existingId: String?,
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
        onSaved: () -> Unit = {},
    ) {
        val team = currentWorkspace()?.activeTeam
        if (team == null) {
            _feedback.value = UiFeedback("Workspace is still loading. Please try again.", true)
            return
        }
        val tags = tagsRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val cleanAddress = address.trim().take(240)
        viewModelScope.launch {
            _isSaving.value = true
            var resolvedLat = latitude
            var resolvedLng = longitude
            var autoGeocoded = false
            if (cleanAddress.isNotEmpty() && (resolvedLat == null || resolvedLng == null)) {
                val geocoded = locationManager.geocodeAddress(cleanAddress)
                if (geocoded != null) {
                    resolvedLat = geocoded.latitude
                    resolvedLng = geocoded.longitude
                    autoGeocoded = true
                }
            }
            repository.saveContact(
                team = team,
                existingContactId = existingId,
                fullName = fullName,
                company = company,
                roleTitle = roleTitle,
                email = email,
                phone = phone,
                address = cleanAddress,
                latitude = resolvedLat,
                longitude = resolvedLng,
                leadStatus = leadStatus,
                tags = tags,
                notesSummary = notesSummary,
            ).onSuccess {
                val msg = when {
                    existingId == null && autoGeocoded -> "Contact added & pinned on map."
                    existingId != null && autoGeocoded -> "Contact updated & pinned on map."
                    existingId == null -> "Contact added."
                    else -> "Contact updated."
                }
                _feedback.value = UiFeedback(msg)
                onSaved()
            }.onFailure { err ->
                _feedback.value = UiFeedback(err.localizedMessage ?: "Could not save contact.", true)
            }
            _isSaving.value = false
        }
    }

    fun deleteContact(contactId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteContact(contactId)
                .onSuccess {
                    _feedback.value = UiFeedback("Contact removed.")
                    onDeleted()
                }
                .onFailure { err ->
                    _feedback.value = UiFeedback(err.localizedMessage ?: "Could not delete contact.", true)
                }
        }
    }

    // --- DEALS ---

    fun saveDeal(
        existingId: String?,
        title: String,
        company: String,
        contact: Contact?,
        amountUsd: Long,
        currency: DealCurrency,
        stage: DealStage,
        probability: Int,
        expectedCloseDate: String,
        nextStep: String,
        onSaved: () -> Unit = {},
    ) {
        val team = currentWorkspace()?.activeTeam
        if (team == null) {
            _feedback.value = UiFeedback("Workspace is still loading. Please try again.", true)
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            repository.saveDeal(
                team = team,
                existingDealId = existingId,
                title = title,
                company = company.ifBlank { contact?.company.orEmpty() },
                contactId = contact?.id.orEmpty(),
                contactName = contact?.fullName.orEmpty(),
                amountUsd = amountUsd,
                currency = currency,
                stage = stage,
                probability = probability,
                expectedCloseDate = expectedCloseDate,
                nextStep = nextStep,
            ).onSuccess {
                _feedback.value = UiFeedback(if (existingId == null) "Deal added to pipeline." else "Deal updated.")
                onSaved()
            }.onFailure { err ->
                _feedback.value = UiFeedback(err.localizedMessage ?: "Could not save deal.", true)
            }
            _isSaving.value = false
        }
    }

    fun moveDealStage(deal: Deal, newStage: DealStage) {
        viewModelScope.launch {
            repository.moveDealStage(deal.id, newStage)
                .onSuccess {
                    _feedback.value = UiFeedback("\"${deal.title}\" moved to ${newStage.label}.")
                }
                .onFailure { err ->
                    _feedback.value = UiFeedback(err.localizedMessage ?: "Could not move deal stage.", true)
                }
        }
    }

    fun deleteDeal(dealId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteDeal(dealId)
                .onSuccess {
                    _feedback.value = UiFeedback("Deal deleted.")
                    onDeleted()
                }
                .onFailure { err ->
                    _feedback.value = UiFeedback(err.localizedMessage ?: "Could not delete deal.", true)
                }
        }
    }

    // --- AI MEETING NOTES -> FOLLOW-UP TASKS ---

    fun extractFollowUpTasksWithAi(
        meetingTitle: String,
        rawNotes: String,
        deal: Deal?,
        contact: Contact?,
    ) {
        if (rawNotes.trim().length < 10) {
            _aiExtractionState.value = AiExtractionUiState.Error(
                "Add a bit more detail to your meeting notes so AI can extract accurate follow-up tasks."
            )
            return
        }
        viewModelScope.launch {
            _aiExtractionState.value = AiExtractionUiState.Extracting
            try {
                val dealCtx = deal?.let { "${it.title} (${it.company}, ${it.parsedStage.label}, ${FormatUtils.formatCurrency(it.amountUsd, it.parsedCurrency)})" }.orEmpty()
                val contactCtx = contact?.let { "${it.fullName} — ${it.roleTitle} at ${it.company}" }.orEmpty()
                val result = aiRepository.extractTasksFromMeetingNotes(
                    meetingTitle = meetingTitle.ifBlank { "Sales Meeting" },
                    rawNotes = rawNotes,
                    dealContext = dealCtx,
                    contactContext = contactCtx,
                )
                _aiExtractionState.value = AiExtractionUiState.Ready(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI extraction timed out", e)
                _aiExtractionState.value = AiExtractionUiState.Error(
                    "AI analysis timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI extraction failed", e)
                _aiExtractionState.value = AiExtractionUiState.Error(
                    e.localizedMessage ?: "AI extraction failed. You can still save the note and add tasks manually."
                )
            }
        }
    }

    fun toggleExtractedTaskSelection(index: Int) {
        val current = _aiExtractionState.value as? AiExtractionUiState.Ready ?: return
        val updated = current.result.tasks.mapIndexed { idx, draft ->
            if (idx == index) draft.copy(selected = !draft.selected) else draft
        }
        _aiExtractionState.value = AiExtractionUiState.Ready(current.result.copy(tasks = updated))
    }

    fun updateExtractedTaskDraft(index: Int, updatedDraft: ExtractedTaskDraft) {
        val current = _aiExtractionState.value as? AiExtractionUiState.Ready ?: return
        val updated = current.result.tasks.mapIndexed { idx, draft ->
            if (idx == index) updatedDraft else draft
        }
        _aiExtractionState.value = AiExtractionUiState.Ready(current.result.copy(tasks = updated))
    }

    fun saveMeetingNoteWithFollowUps(
        title: String,
        rawNotes: String,
        deal: Deal?,
        contact: Contact?,
        meetingDateMillis: Long,
        calendarEventId: String,
        autoSyncToCalendar: Boolean,
        customDrafts: List<ExtractedTaskDraft>,
        aiSummary: String,
        sentiment: NoteSentiment,
        onSaved: () -> Unit = {},
    ) {
        val ws = currentWorkspace()
        val team = ws?.activeTeam
        if (team == null) {
            _feedback.value = UiFeedback("Workspace is still loading. Please try again.", true)
            return
        }
        val selectedDrafts = customDrafts.filter { it.selected }
        val assignee = ws.userProfile?.displayName?.ifBlank { "Sales Rep" } ?: "Sales Rep"

        val taskModels = selectedDrafts.map { draft ->
            FollowUpTask(
                assigneeName = assignee,
                title = draft.title,
                details = draft.details,
                priority = draft.priority.name,
                status = TaskStatus.OPEN.name,
                dueAtMillis = FormatUtils.millisDaysFromNowAtMorning(draft.dueInDays, hourOfDay = 10),
                durationMinutes = draft.durationMinutes.toLong(),
            )
        }

        viewModelScope.launch {
            _isSaving.value = true
            repository.saveMeetingNoteAndTasks(
                team = team,
                title = title,
                rawNotes = rawNotes,
                aiSummary = aiSummary,
                sentiment = sentiment,
                contactId = contact?.id.orEmpty(),
                contactName = contact?.fullName.orEmpty(),
                dealId = deal?.id.orEmpty(),
                dealTitle = deal?.title.orEmpty(),
                meetingDateMillis = meetingDateMillis,
                calendarEventId = calendarEventId,
                newTasks = taskModels,
            ).onSuccess { (_, createdTasks) ->
                var syncedCount = 0
                if (autoSyncToCalendar && createdTasks.isNotEmpty() && calendarSyncManager.hasWritePermission()) {
                    for (task in createdTasks) {
                        val syncRes = calendarSyncManager.syncTaskToDeviceCalendar(task)
                        if (syncRes is CalendarSyncResult.SyncedDirectly) {
                            repository.markTaskCalendarSynced(task.id, syncRes.calendarEventId, System.currentTimeMillis())
                            syncedCount++
                        }
                    }
                    if (syncedCount > 0) refreshCalendarStatus()
                }

                val summaryMsg = when {
                    createdTasks.isEmpty() -> "Meeting note saved."
                    syncedCount > 0 -> "Saved note, created ${createdTasks.size} follow-up tasks & synced $syncedCount to Calendar."
                    else -> "Saved note & created ${createdTasks.size} follow-up task${if (createdTasks.size == 1) "" else "s"}."
                }
                _feedback.value = UiFeedback(summaryMsg)
                _aiExtractionState.value = AiExtractionUiState.Idle
                onSaved()
            }.onFailure { err ->
                _feedback.value = UiFeedback(err.localizedMessage ?: "Failed saving meeting note.", true)
            }
            _isSaving.value = false
        }
    }

    fun deleteMeetingNote(noteId: String) {
        viewModelScope.launch {
            repository.deleteMeetingNote(noteId)
                .onSuccess { _feedback.value = UiFeedback("Meeting note deleted.") }
                .onFailure { err -> _feedback.value = UiFeedback(err.localizedMessage ?: "Could not delete note.", true) }
        }
    }

    // --- FOLLOW-UP TASKS ---

    fun saveTask(
        existingTask: FollowUpTask?,
        title: String,
        details: String,
        priority: TaskPriority,
        status: TaskStatus,
        dueAtMillis: Long,
        durationMinutes: Int,
        assigneeName: String,
        deal: Deal?,
        contact: Contact?,
        autoSyncCalendar: Boolean,
        onSaved: () -> Unit = {},
    ) {
        val team = currentWorkspace()?.activeTeam
        if (team == null) {
            _feedback.value = UiFeedback("Workspace is still loading. Please try again.", true)
            return
        }
        val existingId = existingTask?.id?.takeIf { it.isNotBlank() }
        viewModelScope.launch {
            _isSaving.value = true
            repository.saveTask(
                team = team,
                existingTaskId = existingId,
                title = title,
                details = details,
                priority = priority,
                status = status,
                dueAtMillis = dueAtMillis,
                durationMinutes = durationMinutes,
                assigneeName = assigneeName,
                contactId = contact?.id.orEmpty(),
                contactName = contact?.fullName.orEmpty(),
                dealId = deal?.id.orEmpty(),
                dealTitle = deal?.title.orEmpty(),
            ).onSuccess { savedTaskId ->
                if (autoSyncCalendar) {
                    val syncedTask = FollowUpTask(
                        id = savedTaskId,
                        title = title,
                        details = details,
                        priority = priority.name,
                        status = status.name,
                        dueAtMillis = dueAtMillis,
                        durationMinutes = durationMinutes.toLong(),
                        contactName = contact?.fullName.orEmpty(),
                        dealTitle = deal?.title.orEmpty(),
                        calendarEventId = existingTask?.calendarEventId.orEmpty(),
                    )
                    syncSingleTaskToCalendar(syncedTask)
                } else {
                    _feedback.value = UiFeedback(if (existingId == null) "Follow-up task created." else "Task updated.")
                }
                onSaved()
            }.onFailure { err ->
                _feedback.value = UiFeedback(err.localizedMessage ?: "Could not save task.", true)
            }
            _isSaving.value = false
        }
    }

    fun toggleTaskDone(task: FollowUpTask) {
        val next = if (task.parsedStatus == TaskStatus.DONE) TaskStatus.OPEN else TaskStatus.DONE
        viewModelScope.launch {
            repository.toggleTaskStatus(task.id, next)
                .onFailure { err ->
                    _feedback.value = UiFeedback(err.localizedMessage ?: "Could not update task.", true)
                }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            repository.deleteTask(taskId)
                .onSuccess { _feedback.value = UiFeedback("Task deleted.") }
                .onFailure { err -> _feedback.value = UiFeedback(err.localizedMessage ?: "Could not delete task.", true) }
        }
    }

    // --- ACCOUNT DELETION ---

    fun deleteAccountAndData(
        context: Context,
        credentialManager: CredentialManager,
        onDeleted: () -> Unit = {},
    ) {
        if (_isDeletingAccount.value) return
        viewModelScope.launch {
            _isDeletingAccount.value = true
            try {
                // Re-authenticate up front if the session isn't fresh so we never wipe Firestore
                // data and then fail on Firebase Auth user deletion.
                if (needsRecentReauthentication()) {
                    val reauth = reauthenticateWithGoogle(context, credentialManager)
                    if (reauth.isFailure) {
                        val err = reauth.exceptionOrNull()
                        val msg = if (err is GetCredentialCancellationException) {
                            "Account deletion cancelled. No data was deleted."
                        } else {
                            err?.localizedMessage ?: "Please verify your Google account to delete your data."
                        }
                        _feedback.value = UiFeedback(msg, isError = err !is GetCredentialCancellationException)
                        return@launch
                    }
                }

                val dataResult = repository.deleteUserAccountData()
                if (dataResult.isFailure) {
                    _feedback.value = UiFeedback(
                        dataResult.exceptionOrNull()?.localizedMessage
                            ?: "Unable to delete cloud data right now. Please try again.",
                        isError = true,
                    )
                    return@launch
                }

                val authResult = deleteCurrentFirebaseUser(context, credentialManager)
                if (authResult.isSuccess) {
                    onDeleted()
                } else {
                    val err = authResult.exceptionOrNull()
                    val msg = if (err is GetCredentialCancellationException) {
                        "Verification cancelled before removing sign-in account."
                    } else {
                        err?.localizedMessage ?: "Cloud data removed, but account deletion failed. Please retry."
                    }
                    _feedback.value = UiFeedback(msg, isError = true)
                }
            } finally {
                _isDeletingAccount.value = false
            }
        }
    }
}
