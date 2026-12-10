package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.Contact
import com.example.data.model.Deal
import com.example.data.model.DealCurrency
import com.example.data.model.DealStage
import com.example.data.model.FollowUpTask
import com.example.data.model.LeadStatus
import com.example.data.model.MeetingNote
import com.example.data.model.NoteSentiment
import com.example.data.model.SalesTeam
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

class CrmRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun currentDisplayName(): String =
        auth.currentUser?.displayName?.trim()?.take(80)?.ifBlank { null }
            ?: auth.currentUser?.email?.substringBefore("@")?.take(80)?.ifBlank { null }
            ?: "Sales Rep"

    private fun currentEmail(): String =
        auth.currentUser?.email?.trim()?.take(120) ?: ""

    private fun generateInviteCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
        return buildString(6) {
            repeat(6) { append(alphabet[random.nextInt(alphabet.length)]) }
        }
    }

    /**
     * Ensures the authenticated user has a profile document and an active sales team workspace.
     * Returns the active teamId.
     */
    suspend fun ensureUserAndTeamInitialized(): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val userRef = db.collection("users").document(uid)
        return try {
            val userSnap = userRef.get().await()
            if (userSnap.exists()) {
                val existingProfile = userSnap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                val activeTeamId = existingProfile?.activeTeamId.orEmpty()
                if (activeTeamId.isNotBlank()) {
                    return Result.success(activeTeamId)
                }
            }

            // Create initial sales team workspace and invite lookup atomically
            val teamRef = db.collection("teams").document()
            val teamId = teamRef.id
            val displayName = currentDisplayName()
            val firstName = displayName.substringBefore(" ").ifBlank { displayName }
            val teamName = "$firstName's Sales Team".take(80)
            val inviteCode = generateInviteCode()
            val inviteRef = db.collection("team_invites").document(inviteCode)

            val batch = db.batch()
            batch.set(
                teamRef,
                mapOf(
                    "name" to teamName,
                    "inviteCode" to inviteCode,
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "memberNames" to listOf(displayName),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.set(
                inviteRef,
                mapOf(
                    "teamId" to teamId,
                    "teamName" to teamName,
                    "ownerId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.set(
                userRef,
                mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "email" to currentEmail(),
                    "activeTeamId" to teamId,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(teamId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeTeams(userId: String): Flow<List<SalesTeam>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "teams"
        emitAll(
            db.collection("teams")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SalesTeam::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.name.lowercase() }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeContacts(userId: String): Flow<List<Contact>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "contacts"
        emitAll(
            db.collection("contacts")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        Contact::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.fullName.lowercase() }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeDeals(userId: String): Flow<List<Deal>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "deals"
        emitAll(
            db.collection("deals")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        Deal::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeMeetingNotes(userId: String): Flow<List<MeetingNote>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "meeting_notes"
        emitAll(
            db.collection("meeting_notes")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        MeetingNote::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.meetingDateMillis }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeFollowUpTasks(userId: String): Flow<List<FollowUpTask>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "follow_up_tasks"
        emitAll(
            db.collection("follow_up_tasks")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        FollowUpTask::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<FollowUpTask> { it.parsedStatus == TaskStatus.DONE }
                            .thenBy { it.dueAtMillis }
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    private fun handleFlowError(
        error: Throwable,
        op: OperationType,
        path: String,
        expectedUid: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    // --- TEAM OPERATIONS ---

    suspend fun createTeam(teamName: String): Result<String> {
        val trimmedName = teamName.trim().take(80)
        if (trimmedName.isEmpty()) return Result.failure(IllegalArgumentException("Team name is required."))
        return try {
            val uid = requireUserId()
            val displayName = currentDisplayName()
            val teamRef = db.collection("teams").document()
            val inviteCode = generateInviteCode()
            val inviteRef = db.collection("team_invites").document(inviteCode)
            val userRef = db.collection("users").document(uid)

            val batch = db.batch()
            batch.set(
                teamRef,
                mapOf(
                    "name" to trimmedName,
                    "inviteCode" to inviteCode,
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "memberNames" to listOf(displayName),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.set(
                inviteRef,
                mapOf(
                    "teamId" to teamRef.id,
                    "teamName" to trimmedName,
                    "ownerId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(
                userRef,
                mapOf(
                    "activeTeamId" to teamRef.id,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(teamRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "teams")
            Result.failure(e)
        }
    }

    suspend fun joinTeamByInviteCode(rawCode: String): Result<String> {
        val code = rawCode.trim().uppercase()
        if (!code.matches(Regex("^[A-Z0-9]{4,16}$"))) {
            return Result.failure(IllegalArgumentException("Enter a valid 6-character team invite code."))
        }
        return try {
            val uid = requireUserId()
            val displayName = currentDisplayName()
            val inviteSnap = db.collection("team_invites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Invite code not found. Double-check with your teammate."))
            }
            val teamId = inviteSnap.getString("teamId").orEmpty()
            val teamName = inviteSnap.getString("teamName").orEmpty()
            if (teamId.isBlank()) {
                return Result.failure(IllegalStateException("Invite record is invalid."))
            }

            // Append current user via arrayUnion and switch activeTeamId
            val teamRef = db.collection("teams").document(teamId)
            teamRef.update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "memberNames" to FieldValue.arrayUnion(displayName),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            db.collection("users").document(uid).update(
                mapOf(
                    "activeTeamId" to teamId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            Result.success(teamName.ifBlank { "Sales Team" })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "team_invites/$code")
            Result.failure(e)
        }
    }

    suspend fun switchActiveTeam(teamId: String): Result<Unit> {
        if (teamId.isBlank()) return Result.failure(IllegalArgumentException("Team ID cannot be blank."))
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).update(
                mapOf(
                    "activeTeamId" to teamId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${auth.currentUser?.uid}")
            Result.failure(e)
        }
    }

    /**
     * Propagates updated team memberUids onto existing CRM records so newly joined teammates see prior records.
     */
    suspend fun syncTeamAccessOnRecords(
        team: SalesTeam,
        contacts: List<Contact>,
        deals: List<Deal>,
        notes: List<MeetingNote>,
        tasks: List<FollowUpTask>,
    ): Result<Int> {
        return try {
            requireUserId()
            val targetMembers = team.memberUids.distinct().take(50)
            if (targetMembers.isEmpty()) return Result.success(0)

            val updates = mutableListOf<Pair<String, String>>()
            contacts.filter { it.teamId == team.id && !it.memberUids.containsAll(targetMembers) }
                .forEach { updates.add("contacts" to it.id) }
            deals.filter { it.teamId == team.id && !it.memberUids.containsAll(targetMembers) }
                .forEach { updates.add("deals" to it.id) }
            notes.filter { it.teamId == team.id && !it.memberUids.containsAll(targetMembers) }
                .forEach { updates.add("meeting_notes" to it.id) }
            tasks.filter { it.teamId == team.id && !it.memberUids.containsAll(targetMembers) }
                .forEach { updates.add("follow_up_tasks" to it.id) }

            if (updates.isEmpty()) return Result.success(0)

            updates.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (collection, docId) ->
                    batch.update(
                        db.collection(collection).document(docId),
                        mapOf(
                            "memberUids" to targetMembers,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(updates.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "teams/${team.id}")
            Result.failure(e)
        }
    }

    // --- CONTACT CRUD ---

    suspend fun saveContact(
        team: SalesTeam,
        existingContactId: String?,
        fullName: String,
        company: String,
        roleTitle: String,
        email: String,
        phone: String,
        address: String = "",
        latitude: Double? = null,
        longitude: Double? = null,
        leadStatus: LeadStatus,
        tags: List<String>,
        notesSummary: String,
    ): Result<String> {
        val cleanName = fullName.trim().take(100)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Contact name is required."))
        val cleanTags = tags.map { it.trim().take(32) }.filter { it.isNotEmpty() }.distinct().take(10)
        val cleanAddress = address.trim().take(240)
        val validCoords = latitude != null && longitude != null &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0
        var path = "contacts"
        return try {
            val uid = requireUserId()
            val members = (team.memberUids + uid).distinct().take(50)
            if (existingContactId.isNullOrBlank()) {
                val ref = db.collection("contacts").document()
                path = ref.path
                val payload = mutableMapOf<String, Any>(
                    "teamId" to team.id,
                    "ownerId" to uid,
                    "memberUids" to members,
                    "fullName" to cleanName,
                    "company" to company.trim().take(100),
                    "roleTitle" to roleTitle.trim().take(80),
                    "email" to email.trim().take(120),
                    "phone" to phone.trim().take(40),
                    "address" to cleanAddress,
                    "leadStatus" to leadStatus.name,
                    "tags" to cleanTags,
                    "notesSummary" to notesSummary.trim().take(1000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (validCoords) {
                    payload["latitude"] = latitude!!
                    payload["longitude"] = longitude!!
                }
                ref.set(payload).await()
                Result.success(ref.id)
            } else {
                val ref = db.collection("contacts").document(existingContactId)
                path = ref.path
                val updates = mutableMapOf<String, Any>(
                    "fullName" to cleanName,
                    "company" to company.trim().take(100),
                    "roleTitle" to roleTitle.trim().take(80),
                    "email" to email.trim().take(120),
                    "phone" to phone.trim().take(40),
                    "address" to cleanAddress,
                    "leadStatus" to leadStatus.name,
                    "tags" to cleanTags,
                    "notesSummary" to notesSummary.trim().take(1000),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (validCoords) {
                    updates["latitude"] = latitude!!
                    updates["longitude"] = longitude!!
                } else {
                    updates["latitude"] = FieldValue.delete()
                    updates["longitude"] = FieldValue.delete()
                }
                ref.update(updates).await()
                Result.success(existingContactId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingContactId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteContact(contactId: String): Result<Unit> {
        val path = "contacts/$contactId"
        return try {
            requireUserId()
            require(contactId.isNotBlank()) { "Contact ID required" }
            db.collection("contacts").document(contactId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- DEAL CRUD ---

    suspend fun saveDeal(
        team: SalesTeam,
        existingDealId: String?,
        title: String,
        company: String,
        contactId: String,
        contactName: String,
        amountUsd: Long,
        currency: DealCurrency,
        stage: DealStage,
        probability: Int,
        expectedCloseDate: String,
        nextStep: String,
    ): Result<String> {
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("Deal title is required."))
        val safeAmount = amountUsd.coerceIn(0L, 100_000_000_000L)
        val safeProb = probability.coerceIn(0, 100).toLong()
        var path = "deals"
        return try {
            val uid = requireUserId()
            val ownerName = currentDisplayName()
            val members = (team.memberUids + uid).distinct().take(50)
            if (existingDealId.isNullOrBlank()) {
                val ref = db.collection("deals").document()
                path = ref.path
                ref.set(
                    mapOf(
                        "teamId" to team.id,
                        "ownerId" to uid,
                        "ownerName" to ownerName,
                        "memberUids" to members,
                        "title" to cleanTitle,
                        "company" to company.trim().take(100),
                        "contactId" to contactId.trim().take(128),
                        "contactName" to contactName.trim().take(100),
                        "amountUsd" to safeAmount,
                        "currency" to currency.code,
                        "stage" to stage.name,
                        "probability" to safeProb,
                        "expectedCloseDate" to expectedCloseDate.trim().take(30),
                        "nextStep" to nextStep.trim().take(300),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                Result.success(ref.id)
            } else {
                val ref = db.collection("deals").document(existingDealId)
                path = ref.path
                ref.update(
                    mapOf(
                        "title" to cleanTitle,
                        "company" to company.trim().take(100),
                        "contactId" to contactId.trim().take(128),
                        "contactName" to contactName.trim().take(100),
                        "amountUsd" to safeAmount,
                        "currency" to currency.code,
                        "stage" to stage.name,
                        "probability" to safeProb,
                        "expectedCloseDate" to expectedCloseDate.trim().take(30),
                        "nextStep" to nextStep.trim().take(300),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                Result.success(existingDealId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingDealId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun moveDealStage(dealId: String, stage: DealStage): Result<Unit> {
        val path = "deals/$dealId"
        return try {
            requireUserId()
            require(dealId.isNotBlank()) { "Deal ID required" }
            db.collection("deals").document(dealId).update(
                mapOf(
                    "stage" to stage.name,
                    "probability" to stage.defaultProbability.toLong(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDeal(dealId: String): Result<Unit> {
        val path = "deals/$dealId"
        return try {
            requireUserId()
            require(dealId.isNotBlank()) { "Deal ID required" }
            db.collection("deals").document(dealId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- MEETING NOTES + BATCH FOLLOW-UP TASK CREATION ---

    suspend fun saveMeetingNoteAndTasks(
        team: SalesTeam,
        title: String,
        rawNotes: String,
        aiSummary: String,
        sentiment: NoteSentiment,
        contactId: String,
        contactName: String,
        dealId: String,
        dealTitle: String,
        meetingDateMillis: Long,
        calendarEventId: String,
        newTasks: List<FollowUpTask>,
    ): Result<Pair<String, List<FollowUpTask>>> {
        val cleanTitle = title.trim().take(140)
        val cleanRaw = rawNotes.trim().take(10000)
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("Meeting title is required."))
        if (cleanRaw.isEmpty()) return Result.failure(IllegalArgumentException("Meeting notes cannot be empty."))

        return try {
            val uid = requireUserId()
            val authorName = currentDisplayName()
            val members = (team.memberUids + uid).distinct().take(50)
            val noteRef = db.collection("meeting_notes").document()
            val boundedTasks = newTasks.take(20)

            val batch = db.batch()
            batch.set(
                noteRef,
                mapOf(
                    "teamId" to team.id,
                    "ownerId" to uid,
                    "authorName" to authorName,
                    "memberUids" to members,
                    "title" to cleanTitle,
                    "rawNotes" to cleanRaw,
                    "aiSummary" to aiSummary.trim().take(2000),
                    "sentiment" to sentiment.name,
                    "contactId" to contactId.trim().take(128),
                    "contactName" to contactName.trim().take(100),
                    "dealId" to dealId.trim().take(128),
                    "dealTitle" to dealTitle.trim().take(120),
                    "meetingDateMillis" to meetingDateMillis.coerceAtLeast(0L),
                    "tasksGeneratedCount" to boundedTasks.size.toLong(),
                    "calendarEventId" to calendarEventId.trim().take(128),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )

            val createdTasks = mutableListOf<FollowUpTask>()
            boundedTasks.forEach { draft ->
                val taskRef = db.collection("follow_up_tasks").document()
                val taskTitle = draft.title.trim().take(160).ifBlank { "Follow up on $cleanTitle".take(160) }
                val duration = draft.durationMinutes.coerceIn(5L, 480L)
                val due = draft.dueAtMillis.coerceAtLeast(0L)
                val assignee = draft.assigneeName.trim().take(80).ifBlank { authorName }
                batch.set(
                    taskRef,
                    mapOf(
                        "teamId" to team.id,
                        "ownerId" to uid,
                        "assigneeName" to assignee,
                        "memberUids" to members,
                        "title" to taskTitle,
                        "details" to draft.details.trim().take(1000),
                        "priority" to draft.parsedPriority.name,
                        "status" to TaskStatus.OPEN.name,
                        "dueAtMillis" to due,
                        "durationMinutes" to duration,
                        "contactId" to contactId.trim().take(128),
                        "contactName" to contactName.trim().take(100),
                        "dealId" to dealId.trim().take(128),
                        "dealTitle" to dealTitle.trim().take(120),
                        "sourceNoteId" to noteRef.id,
                        "calendarEventId" to draft.calendarEventId.trim().take(128),
                        "calendarSyncedAtMillis" to draft.calendarSyncedAtMillis.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                createdTasks.add(
                    draft.copy(
                        id = taskRef.id,
                        teamId = team.id,
                        ownerId = uid,
                        assigneeName = assignee,
                        memberUids = members,
                        title = taskTitle,
                        durationMinutes = duration,
                        dueAtMillis = due,
                        contactId = contactId.trim().take(128),
                        contactName = contactName.trim().take(100),
                        dealId = dealId.trim().take(128),
                        dealTitle = dealTitle.trim().take(120),
                        sourceNoteId = noteRef.id,
                    )
                )
            }

            batch.commit().await()
            Result.success(noteRef.id to createdTasks)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "meeting_notes")
            Result.failure(e)
        }
    }

    suspend fun deleteMeetingNote(noteId: String): Result<Unit> {
        val path = "meeting_notes/$noteId"
        return try {
            requireUserId()
            require(noteId.isNotBlank()) { "Note ID required" }
            db.collection("meeting_notes").document(noteId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- FOLLOW-UP TASK CRUD ---

    suspend fun saveTask(
        team: SalesTeam,
        existingTaskId: String?,
        title: String,
        details: String,
        priority: TaskPriority,
        status: TaskStatus = TaskStatus.OPEN,
        dueAtMillis: Long,
        durationMinutes: Int,
        assigneeName: String,
        contactId: String,
        contactName: String,
        dealId: String,
        dealTitle: String,
        sourceNoteId: String = "",
    ): Result<String> {
        val cleanTitle = title.trim().take(160)
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("Task title is required."))
        val safeDuration = durationMinutes.coerceIn(5, 480).toLong()
        val safeDue = dueAtMillis.coerceAtLeast(0L)
        var path = "follow_up_tasks"
        return try {
            val uid = requireUserId()
            val assignee = assigneeName.trim().take(80).ifBlank { currentDisplayName() }
            val members = (team.memberUids + uid).distinct().take(50)
            if (existingTaskId.isNullOrBlank()) {
                val ref = db.collection("follow_up_tasks").document()
                path = ref.path
                ref.set(
                    mapOf(
                        "teamId" to team.id,
                        "ownerId" to uid,
                        "assigneeName" to assignee,
                        "memberUids" to members,
                        "title" to cleanTitle,
                        "details" to details.trim().take(1000),
                        "priority" to priority.name,
                        "status" to status.name,
                        "dueAtMillis" to safeDue,
                        "durationMinutes" to safeDuration,
                        "contactId" to contactId.trim().take(128),
                        "contactName" to contactName.trim().take(100),
                        "dealId" to dealId.trim().take(128),
                        "dealTitle" to dealTitle.trim().take(120),
                        "sourceNoteId" to sourceNoteId.trim().take(128),
                        "calendarEventId" to "",
                        "calendarSyncedAtMillis" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                Result.success(ref.id)
            } else {
                val ref = db.collection("follow_up_tasks").document(existingTaskId)
                path = ref.path
                ref.update(
                    mapOf(
                        "assigneeName" to assignee,
                        "title" to cleanTitle,
                        "details" to details.trim().take(1000),
                        "priority" to priority.name,
                        "status" to status.name,
                        "dueAtMillis" to safeDue,
                        "durationMinutes" to safeDuration,
                        "contactId" to contactId.trim().take(128),
                        "contactName" to contactName.trim().take(100),
                        "dealId" to dealId.trim().take(128),
                        "dealTitle" to dealTitle.trim().take(120),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                Result.success(existingTaskId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingTaskId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskStatus(taskId: String, newStatus: TaskStatus): Result<Unit> {
        val path = "follow_up_tasks/$taskId"
        return try {
            requireUserId()
            require(taskId.isNotBlank()) { "Task ID required" }
            db.collection("follow_up_tasks").document(taskId).update(
                mapOf(
                    "status" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markTaskCalendarSynced(taskId: String, calendarEventId: String, syncedAtMillis: Long): Result<Unit> {
        val path = "follow_up_tasks/$taskId"
        return try {
            requireUserId()
            require(taskId.isNotBlank()) { "Task ID required" }
            db.collection("follow_up_tasks").document(taskId).update(
                mapOf(
                    "calendarEventId" to calendarEventId.trim().take(128),
                    "calendarSyncedAtMillis" to syncedAtMillis.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(taskId: String): Result<Unit> {
        val path = "follow_up_tasks/$taskId"
        return try {
            requireUserId()
            require(taskId.isNotBlank()) { "Task ID required" }
            db.collection("follow_up_tasks").document(taskId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- ACCOUNT DATA ERASURE (PLAY POLICY COMPLIANCE) ---

    /**
     * Permanently deletes the current user's profile and all solo-owned sales workspaces
     * (including their invite codes, contacts, deals, meeting notes, and follow-up tasks).
     * Shared multi-member team workspaces remain intact for active teammates.
     */
    suspend fun deleteUserAccountData(): Result<Unit> {
        return try {
            val uid = requireUserId()
            val refsToDelete = mutableListOf<com.google.firebase.firestore.DocumentReference>()

            val teamsSnap = db.collection("teams")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()

            val soloTeams = teamsSnap.documents.mapNotNull { doc ->
                val team = doc.toObject(SalesTeam::class.java) ?: return@mapNotNull null
                if (team.ownerId == uid && team.memberUids.all { it == uid }) {
                    team.copy(id = doc.id)
                } else {
                    null
                }
            }
            val soloTeamIds = soloTeams.map { it.id }.toSet()

            if (soloTeamIds.isNotEmpty()) {
                val crmCollections = listOf("contacts", "deals", "meeting_notes", "follow_up_tasks")
                for (collectionName in crmCollections) {
                    val snap = db.collection(collectionName)
                        .whereArrayContains("memberUids", uid)
                        .get()
                        .await()
                    snap.documents.forEach { doc ->
                        val teamId = doc.getString("teamId").orEmpty()
                        if (teamId in soloTeamIds) {
                            refsToDelete.add(doc.reference)
                        }
                    }
                }

                soloTeams.forEach { team ->
                    if (team.inviteCode.isNotBlank()) {
                        refsToDelete.add(db.collection("team_invites").document(team.inviteCode))
                    }
                    refsToDelete.add(db.collection("teams").document(team.id))
                }
            }

            refsToDelete.add(db.collection("users").document(uid))

            refsToDelete.distinctBy { it.path }.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid}")
            Result.failure(e)
        }
    }
}
