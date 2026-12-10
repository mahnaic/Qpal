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
