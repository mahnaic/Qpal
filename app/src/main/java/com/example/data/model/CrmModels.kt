package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class LeadStatus(val label: String) {
    LEAD("Lead"),
    PROSPECT("Prospect"),
    CUSTOMER("Customer"),
    CHURNED("Churned");

    companion object {
        fun fromRaw(raw: String): LeadStatus =
            entries.firstOrNull { it.name == raw } ?: LEAD
    }
}

enum class DistanceUnit(val label: String, val shortUnit: String, val kmPerUnit: Double) {
    KMS("KMS", "km", 1.0),
    MILES("MILES", "mi", 1.609344);
}

enum class DealCurrency(val code: String, val symbol: String, val displayName: String) {
    USD("USD", "$", "US Dollar"),
    INR("INR", "₹", "Indian Rupee"),
    EUR("EUR", "€", "Euro"),
    GBP("GBP", "£", "British Pound"),
    AED("AED", "AED ", "UAE Dirham"),
    SGD("SGD", "S$", "Singapore Dollar"),
    CAD("CAD", "C$", "Canadian Dollar"),
    AUD("AUD", "A$", "Australian Dollar"),
    JPY("JPY", "¥", "Japanese Yen");

    companion object {
        fun fromRaw(raw: String): DealCurrency =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: USD
    }
}

enum class DealStage(val label: String, val defaultProbability: Int) {
    LEAD("Lead", 15),
    QUALIFIED("Qualified", 35),
    PROPOSAL("Proposal", 60),
    NEGOTIATION("Negotiation", 80),
    WON("Closed Won", 100),
    LOST("Closed Lost", 0);

    companion object {
        fun fromRaw(raw: String): DealStage =
            entries.firstOrNull { it.name == raw } ?: LEAD
    }
}

enum class NoteSentiment(val label: String) {
    POSITIVE("Positive"),
    NEUTRAL("Neutral"),
    AT_RISK("At Risk");

    companion object {
        fun fromRaw(raw: String): NoteSentiment =
            entries.firstOrNull { it.name == raw } ?: NEUTRAL
    }
}

enum class TaskPriority(val label: String) {
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low");

    companion object {
        fun fromRaw(raw: String): TaskPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class TaskStatus(val label: String) {
    OPEN("Open"),
    DONE("Done");

    companion object {
        fun fromRaw(raw: String): TaskStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val activeTeamId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SalesTeam(
    @DocumentId val id: String = "",
    val name: String = "",
    val inviteCode: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val memberNames: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Contact(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val fullName: String = "",
    val company: String = "",
    val roleTitle: String = "",
    val email: String = "",
    val phone: String = "",
    val address: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val leadStatus: String = LeadStatus.LEAD.name,
    val tags: List<String> = emptyList(),
    val notesSummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedLeadStatus: LeadStatus get() = LeadStatus.fromRaw(leadStatus)
    val hasLocation: Boolean get() = latitude != null && longitude != null
}

@Keep
@IgnoreExtraProperties
data class Deal(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val company: String = "",
    val contactId: String = "",
    val contactName: String = "",
    val amountUsd: Long = 0L,
    val currency: String = DealCurrency.USD.code,
    val stage: String = DealStage.LEAD.name,
    val probability: Long = 15L,
    val expectedCloseDate: String = "",
    val nextStep: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedStage: DealStage get() = DealStage.fromRaw(stage)
    val parsedCurrency: DealCurrency get() = DealCurrency.fromRaw(currency)
    val weightedAmountUsd: Long get() = (amountUsd * probability) / 100L
}

@Keep
@IgnoreExtraProperties
data class MeetingNote(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val ownerId: String = "",
    val authorName: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val rawNotes: String = "",
    val aiSummary: String = "",
    val sentiment: String = NoteSentiment.NEUTRAL.name,
    val contactId: String = "",
    val contactName: String = "",
    val dealId: String = "",
    val dealTitle: String = "",
    val meetingDateMillis: Long = 0L,
    val tasksGeneratedCount: Long = 0L,
    val calendarEventId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedSentiment: NoteSentiment get() = NoteSentiment.fromRaw(sentiment)
    val isVisitCheckIn: Boolean
        get() = title.startsWith(VISIT_CHECK_IN_TITLE_PREFIX, ignoreCase = true) ||
            aiSummary.startsWith("[Visit Check-In", ignoreCase = true)
}

@Keep
@IgnoreExtraProperties
data class FollowUpTask(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val ownerId: String = "",
    val assigneeName: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val details: String = "",
    val priority: String = TaskPriority.MEDIUM.name,
    val status: String = TaskStatus.OPEN.name,
    val dueAtMillis: Long = 0L,
    val durationMinutes: Long = 30L,
    val contactId: String = "",
    val contactName: String = "",
    val dealId: String = "",
    val dealTitle: String = "",
    val sourceNoteId: String = "",
    val calendarEventId: String = "",
    val calendarSyncedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedPriority: TaskPriority get() = TaskPriority.fromRaw(priority)
    val parsedStatus: TaskStatus get() = TaskStatus.fromRaw(status)
    val syncedToCalendar: Boolean get() = calendarEventId.isNotBlank()
}

data class ExtractedTaskDraft(
    val title: String,
    val details: String,
    val priority: TaskPriority,
    val dueInDays: Int,
    val durationMinutes: Int,
    val selected: Boolean = true,
)

data class MeetingExtractionResult(
    val summary: String,
    val sentiment: NoteSentiment,
    val recommendedNextStep: String,
    val tasks: List<ExtractedTaskDraft>,
)

data class DeviceCalendarEvent(
    val eventId: String,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val location: String,
    val description: String,
)

data class GeoLocationPoint(
    val latitude: Double,
    val longitude: Double,
    val label: String = "",
)

enum class FollowUpChannel(val label: String) {
    EMAIL("Email"),
    WHATSAPP("WhatsApp"),
}

enum class FollowUpTone(val label: String, val guidance: String) {
    FRIENDLY(
        label = "Friendly",
        guidance = "Warm, personable, conversational, and helpful without sounding overly casual or robotic.",
    ),
    EXECUTIVE(
        label = "Executive",
        guidance = "Crisp, structured, outcome-oriented, and respectful of an executive's time.",
    ),
    NUDGE(
        label = "Nudge",
        guidance = "Short, polite, low-friction check-in that makes replying effortless and highlights the agreed next step.",
    ),
}

data class FollowUpDraftContext(
    val sourceLabel: String,
    val recipientName: String,
    val recipientEmail: String,
    val recipientPhone: String,
    val company: String,
    val senderName: String,
    val deal: Deal? = null,
    val contact: Contact? = null,
    val focusNote: MeetingNote? = null,
    val relatedNotes: List<MeetingNote> = emptyList(),
    val relatedTasks: List<FollowUpTask> = emptyList(),
)

data class FollowUpDraftResult(
    val subject: String,
    val body: String,
    val channel: FollowUpChannel,
    val tone: FollowUpTone,
)

data class BusinessCardScanResult(
    val fullName: String = "",
    val company: String = "",
    val roleTitle: String = "",
    val email: String = "",
    val phone: String = "",
    val address: String = "",
    val notesSummary: String = "",
) {
    val populatedFieldCount: Int
        get() = listOf(fullName, company, roleTitle, email, phone, address, notesSummary)
            .count { it.isNotBlank() }

    val hasAnyField: Boolean
        get() = populatedFieldCount > 0
}

enum class DealRiskLevel(val label: String) {
    HIGH("High Risk"),
    MEDIUM("Watch"),
    HEALTHY("On Track");

    companion object {
        fun fromRaw(raw: String): DealRiskLevel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

data class CoachActionItem(
    val title: String,
    val reason: String,
    val urgency: String,
    val linkedDealId: String = "",
    val linkedDealTitle: String = "",
)

data class DealRiskAlert(
    val dealId: String,
    val dealTitle: String,
    val riskLevel: DealRiskLevel,
    val reason: String,
    val suggestedMove: String,
)

data class SalesCoachBriefing(
    val headline: String,
    val priorityActions: List<CoachActionItem>,
    val riskAlerts: List<DealRiskAlert>,
    val generatedAtMillis: Long = System.currentTimeMillis(),
)

const val VISIT_CHECK_IN_TITLE_PREFIX = "Visit Check-In · "

enum class VisitOutcome(
    val label: String,
    val shortLabel: String,
    val sentiment: NoteSentiment,
    val defaultTaskTitlePrefix: String,
    val defaultTaskPriority: TaskPriority,
) {
    INTERESTED(
        label = "Interested / Positive",
        shortLabel = "Interested",
        sentiment = NoteSentiment.POSITIVE,
        defaultTaskTitlePrefix = "Follow up on interest",
        defaultTaskPriority = TaskPriority.HIGH,
    ),
    DEMO_GIVEN(
        label = "Demo / Pitch Done",
        shortLabel = "Demo Done",
        sentiment = NoteSentiment.POSITIVE,
        defaultTaskTitlePrefix = "Send demo recap & next steps",
        defaultTaskPriority = TaskPriority.HIGH,
    ),
    PROPOSAL_REQUESTED(
        label = "Quote Requested",
        shortLabel = "Quote Req.",
        sentiment = NoteSentiment.POSITIVE,
        defaultTaskTitlePrefix = "Send proposal / quote",
        defaultTaskPriority = TaskPriority.HIGH,
    ),
    LEFT_INFO(
        label = "Met / Left Info",
        shortLabel = "Left Info",
        sentiment = NoteSentiment.NEUTRAL,
        defaultTaskTitlePrefix = "Check in after visit",
        defaultTaskPriority = TaskPriority.MEDIUM,
    ),
    RESCHEDULED(
        label = "Rescheduled",
        shortLabel = "Rescheduled",
        sentiment = NoteSentiment.NEUTRAL,
        defaultTaskTitlePrefix = "Confirm rescheduled meeting",
        defaultTaskPriority = TaskPriority.MEDIUM,
    ),
    NOT_AVAILABLE(
        label = "Not Available",
        shortLabel = "Unavailable",
        sentiment = NoteSentiment.AT_RISK,
        defaultTaskTitlePrefix = "Retry client visit / call",
        defaultTaskPriority = TaskPriority.MEDIUM,
    ),
}

enum class VisitFollowUpPreset(
    val label: String,
    val dueInDays: Int?,
) {
    NONE("No task", null),
    TOMORROW("Tomorrow", 1),
    IN_THREE_DAYS("In 3 days", 3),
    NEXT_WEEK("Next week", 7),
}




