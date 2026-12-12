package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.BusinessCardScanResult
import com.example.data.model.CoachActionItem
import com.example.data.model.Deal
import com.example.data.model.DealRiskAlert
import com.example.data.model.DealRiskLevel
import com.example.data.model.DealStage
import com.example.data.model.ExtractedTaskDraft
import com.example.data.model.FollowUpChannel
import com.example.data.model.FollowUpDraftContext
import com.example.data.model.FollowUpDraftResult
import com.example.data.model.FollowUpTask
import com.example.data.model.FollowUpTone
import com.example.data.model.MeetingExtractionResult
import com.example.data.model.MeetingNote
import com.example.data.model.NoteSentiment
import com.example.data.model.SalesCoachBriefing
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.ui.util.FormatUtils
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "MeetingAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class MeetingAiRepository {

    private val extractionSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "2-3 crisp sentences summarizing key outcomes, objections, and buying signals."),
            "sentiment" to Schema.enumeration(
                values = listOf("POSITIVE", "NEUTRAL", "AT_RISK"),
                description = "Overall deal momentum sentiment from the meeting."
            ),
            "recommendedNextStep" to Schema.string(description = "Single highest-leverage next step for the sales rep."),
            "tasks" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Actionable follow-up task title under 80 characters."),
                        "details" to Schema.string(description = "Specific context, deliverables, or talking points."),
                        "priority" to Schema.enumeration(
                            values = listOf("HIGH", "MEDIUM", "LOW"),
                            description = "Urgency based on buying timeline."
                        ),
                        "dueInDays" to Schema.integer(description = "Recommended days from today (0 to 30) when this follow-up should happen."),
                        "durationMinutes" to Schema.integer(description = "Calendar block duration in minutes (15, 30, 45, or 60).")
                    )
                ),
                description = "1 to 6 concrete follow-up tasks directly grounded in the meeting notes."
            )
        )
    )

    private val followUpDraftSchema = Schema.obj(
        properties = mapOf(
            "subject" to Schema.string(
                description = "Concise, specific email subject line under 75 characters. For WhatsApp channel, return a short 2-5 word topic label."
            ),
            "body" to Schema.string(
                description = "Ready-to-send follow-up message body strictly grounded in the CRM context. Plain text only (no markdown bold/asterisks unless appropriate for bullets). Never invent pricing, dates, discounts, or promises not present in the context."
            )
        )
    )

    private val systemPrompt = content {
        text(
            "You are a senior B2B sales operations analyst. Extract ONLY factual, actionable follow-up tasks " +
                "and deal takeaways grounded directly in the user's meeting notes. Never invent commitments, " +
                "pricing, or contacts not mentioned in the notes. Keep task titles concise, verb-led, and calendar-ready."
        )
    }

    private val followUpSystemPrompt = content {
        text(
            "You are an experienced B2B sales account executive writing a real follow-up message to a prospect or customer. " +
                "Ground every sentence strictly in the provided CRM deal, contact, meeting notes, and follow-up tasks. " +
                "Never invent prices, discounts, dates, deliverables, or facts not present in the context. " +
                "Do not use bracketed placeholders like [Insert Date] when real details are missing—write naturally around available facts. " +
                "Avoid cheesy sales clichés and keep the message clear, human, and immediately sendable."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = extractionSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun buildFollowUpConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = followUpDraftSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps latency crisp.
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt,
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt,
        )
    }

    private val cardScanSchema = Schema.obj(
        properties = mapOf(
            "fullName" to Schema.string(description = "Full name of the person as printed on the card or screenshot. Empty string if not visible."),
            "company" to Schema.string(description = "Company or organization name. Empty string if not visible."),
            "roleTitle" to Schema.string(description = "Job title or role (e.g., VP of Sales, Founder). Empty string if not visible."),
            "email" to Schema.string(description = "Primary email address. Empty string if not visible."),
            "phone" to Schema.string(description = "Primary phone or mobile number preserving country code (e.g., +91, +1) if visible. Empty string if not visible."),
            "address" to Schema.string(description = "Full office street address, city, and postal code on a single clean line. Empty string if not visible."),
            "notesSummary" to Schema.string(description = "Any extra useful details printed on the card such as website URL, LinkedIn handle, secondary phone, or tagline. Empty string if none."),
        )
    )

    private val cardScanSystemPrompt = content {
        text(
            "You are a precision business card and contact screenshot extractor. " +
                "Extract ONLY text that is actually visible in the image. " +
                "Never guess, infer, or invent missing fields—always return an empty string \"\" for any field not clearly visible. " +
                "Format phone numbers cleanly with country code when printed, and join multi-line postal addresses with commas."
        )
    }

    private fun buildCardScanConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = cardScanSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryFollowUpModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildFollowUpConfig(ThinkingLevel.LOW),
            systemInstruction = followUpSystemPrompt,
        )
    }

    private val fallbackFollowUpModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildFollowUpConfig(ThinkingLevel.MINIMAL),
            systemInstruction = followUpSystemPrompt,
        )
    }

    private val coachBriefingSchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(
                description = "1 crisp sentence summarizing today's highest-leverage sales focus grounded in the CRM data."
            ),
            "priorityActions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Actionable verb-led move under 75 characters."),
                        "reason" to Schema.string(description = "Brief factual reason grounded in the deal, task, or meeting note."),
                        "urgency" to Schema.string(description = "Short tag such as 'Today', 'Overdue', 'High Value', or 'Quick Win'."),
                        "linkedDealId" to Schema.string(description = "Exact dealId from the provided open deals list if applicable, else empty string."),
                        "linkedDealTitle" to Schema.string(description = "Exact deal title if linked to a deal, else empty string."),
                    )
                ),
                description = "1 to 3 highest-priority moves for the sales rep today."
            ),
            "riskAlerts" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "dealId" to Schema.string(description = "Exact dealId from the provided open deals list."),
                        "dealTitle" to Schema.string(description = "Exact title of the deal."),
                        "riskLevel" to Schema.enumeration(
                            values = listOf("HIGH", "MEDIUM", "HEALTHY"),
                            description = "Deal risk level based on close date, missing next steps, overdue tasks, or At-Risk meeting sentiment."
                        ),
                        "reason" to Schema.string(description = "Concise factual explanation of the risk or status."),
                        "suggestedMove" to Schema.string(description = "Specific immediate action to de-risk or advance this deal."),
                    )
                ),
                description = "0 to 3 open deals that need attention right now."
            ),
        )
    )

    private val coachSystemPrompt = content {
        text(
            "You are a sharp B2B VP of Sales coaching an account executive during their morning pipeline review. " +
                "Analyze ONLY the real open deals, tasks, and meeting notes provided. " +
                "Never invent deals, contacts, dates, or revenue numbers. " +
                "When linking a priority action or risk alert to a deal, copy its exact dealId and dealTitle from the input. " +
                "Keep every recommendation concrete, concise, and immediately actionable."
        )
    }

    private fun buildCoachConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = coachBriefingSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryCardScanModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildCardScanConfig(ThinkingLevel.LOW),
            systemInstruction = cardScanSystemPrompt,
        )
    }

    private val fallbackCardScanModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildCardScanConfig(ThinkingLevel.MINIMAL),
            systemInstruction = cardScanSystemPrompt,
        )
    }

    private val primaryCoachModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildCoachConfig(ThinkingLevel.LOW),
            systemInstruction = coachSystemPrompt,
        )
    }

    private val fallbackCoachModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildCoachConfig(ThinkingLevel.MINIMAL),
            systemInstruction = coachSystemPrompt,
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryModel,
        fallback: GenerativeModel = fallbackModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun extractTasksFromMeetingNotes(
        meetingTitle: String,
        rawNotes: String,
        dealContext: String,
        contactContext: String,
    ): MeetingExtractionResult {
        val prompt = buildString {
            appendLine("Meeting Title: $meetingTitle")
            if (dealContext.isNotBlank()) appendLine("Linked Deal: $dealContext")
            if (contactContext.isNotBlank()) appendLine("Primary Contact: $contactContext")
            appendLine()
            appendLine("Meeting Notes:")
            appendLine(rawNotes.trim())
            appendLine()
            append("Extract a concise summary, deal sentiment, recommended next step, and concrete follow-up tasks.")
        }

        val jsonString = runWithFallback(
            primary = primaryModel,
            fallback = fallbackModel,
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty response. Please try again.")
        }

        val root = JSONObject(jsonString)
        val summary = root.optString("summary", "").trim()
        val sentiment = NoteSentiment.fromRaw(root.optString("sentiment", "NEUTRAL").uppercase())
        val nextStep = root.optString("recommendedNextStep", "").trim()
        val tasksArray = root.optJSONArray("tasks")

        val extractedTasks = buildList {
            if (tasksArray != null) {
                for (i in 0 until tasksArray.length()) {
                    val item = tasksArray.optJSONObject(i) ?: continue
                    val title = item.optString("title", "").trim().take(160)
                    if (title.isBlank()) continue
                    val details = item.optString("details", "").trim().take(1000)
                    val priority = TaskPriority.fromRaw(item.optString("priority", "MEDIUM").uppercase())
                    val dueInDays = item.optInt("dueInDays", 2).coerceIn(0, 30)
                    val durationMinutes = item.optInt("durationMinutes", 30).coerceIn(15, 180)
                    add(
                        ExtractedTaskDraft(
                            title = title,
                            details = details,
                            priority = priority,
                            dueInDays = dueInDays,
                            durationMinutes = durationMinutes,
                            selected = true,
                        )
                    )
                }
            }
        }

        return MeetingExtractionResult(
            summary = summary,
            sentiment = sentiment,
            recommendedNextStep = nextStep,
            tasks = extractedTasks,
        )
    }

    suspend fun draftFollowUpMessage(
        context: FollowUpDraftContext,
        channel: FollowUpChannel,
        tone: FollowUpTone,
        customInstruction: String = "",
    ): FollowUpDraftResult {
        val prompt = buildString {
            appendLine("Target Channel: ${channel.label}")
            appendLine(
                if (channel == FollowUpChannel.EMAIL) {
                    "Channel Formatting: Write a ready-to-send business email with a greeting, 2-3 concise paragraphs (or brief bullet list of agreed next steps), a clear call-to-action, and a sign-off with the sender's name."
                } else {
                    "Channel Formatting: Write a natural, compact WhatsApp message (3-6 short lines max) that reads well on mobile, has no formal email header or signature block, and makes replying quick and easy."
                }
            )
            appendLine("Desired Tone: ${tone.label} — ${tone.guidance}")
            appendLine()
            appendLine("Sender Name: ${context.senderName.ifBlank { "Sales Team" }}")
            if (context.recipientName.isNotBlank()) appendLine("Recipient Name: ${context.recipientName}")
            if (context.company.isNotBlank()) appendLine("Company: ${context.company}")
            context.contact?.let { c ->
                if (c.roleTitle.isNotBlank()) appendLine("Recipient Role: ${c.roleTitle}")
                appendLine("Lead Status: ${c.parsedLeadStatus.label}")
                if (c.notesSummary.isNotBlank()) appendLine("Contact Context: ${c.notesSummary.take(400)}")
            }
            context.deal?.let { d ->
                appendLine()
                appendLine("Linked Deal:")
                appendLine("- Title: ${d.title}")
                appendLine("- Stage: ${d.parsedStage.label} (${d.probability}% probability)")
                if (d.amountUsd > 0L) {
                    appendLine("- Value: ${FormatUtils.formatCurrency(d.amountUsd, d.parsedCurrency)} (${d.parsedCurrency.code})")
                }
                if (d.expectedCloseDate.isNotBlank()) appendLine("- Target Close Date: ${d.expectedCloseDate}")
                if (d.nextStep.isNotBlank()) appendLine("- Agreed Next Step: ${d.nextStep}")
            }

            val notesToInclude = buildList {
                context.focusNote?.let { add(it) }
                context.relatedNotes.forEach { note ->
                    if (none { it.id == note.id }) add(note)
                }
            }.take(3)

            if (notesToInclude.isNotEmpty()) {
                appendLine()
                appendLine("Recent Meeting Notes:")
                notesToInclude.forEachIndexed { idx, note ->
                    appendLine("${idx + 1}. ${note.title} (${FormatUtils.formatDateShort(note.meetingDateMillis)}, sentiment: ${note.parsedSentiment.label})")
                    if (note.aiSummary.isNotBlank()) {
                        appendLine("   Summary: ${note.aiSummary.take(400)}")
                    } else if (note.rawNotes.isNotBlank()) {
                        appendLine("   Notes: ${note.rawNotes.take(400)}")
                    }
                }
            }

            val openTasks = context.relatedTasks
                .filter { it.parsedStatus == TaskStatus.OPEN }
                .take(4)
            if (openTasks.isNotEmpty()) {
                appendLine()
                appendLine("Open Follow-Up Tasks:")
                openTasks.forEach { task ->
                    val dueLabel = if (task.dueAtMillis > 0L) " (due ${FormatUtils.formatDateShort(task.dueAtMillis)})" else ""
                    appendLine("- ${task.title}$dueLabel")
                    if (task.details.isNotBlank()) {
                        appendLine("  Details: ${task.details.take(200)}")
                    }
                }
            }

            if (customInstruction.isNotBlank()) {
                appendLine()
                appendLine("Specific Rep Request: ${customInstruction.trim().take(300)}")
            }

            appendLine()
            append("Generate a grounded, authentic ${channel.label} follow-up in a ${tone.label} tone.")
        }

        val jsonString = runWithFallback(
            primary = primaryFollowUpModel,
            fallback = fallbackFollowUpModel,
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty draft. Please try again.")
        }

        val root = JSONObject(jsonString)
        val subject = root.optString("subject", "").trim().take(140)
        val body = root.optString("body", "").trim()
        if (body.isBlank()) {
            throw IllegalStateException("AI returned an empty message body. Please try again.")
        }

        return FollowUpDraftResult(
            subject = subject.ifBlank {
                context.deal?.title?.let { "Follow-up: $it" }
                    ?: context.focusNote?.title?.let { "Follow-up: $it" }
                    ?: "Following up"
            },
            body = body,
            channel = channel,
            tone = tone,
        )
    }

    suspend fun scanBusinessCard(bitmap: Bitmap): BusinessCardScanResult {
        val multimodalPrompt = content {
            image(bitmap)
            text(
                "Extract all visible contact details from this business card photo, email signature, or contact screenshot. " +
                    "Return empty strings for any fields that are not clearly visible."
            )
        }

        val jsonString = runWithFallback(
            primary = primaryCardScanModel,
            fallback = fallbackCardScanModel,
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(multimodalPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty response while reading the card. Please try again.")
        }

        val root = JSONObject(jsonString)
        return BusinessCardScanResult(
            fullName = root.optString("fullName", "").trim().take(100),
            company = root.optString("company", "").trim().take(100),
            roleTitle = root.optString("roleTitle", "").trim().take(80),
            email = root.optString("email", "").trim().take(120),
            phone = root.optString("phone", "").trim().take(40),
            address = root.optString("address", "").trim().take(240),
            notesSummary = root.optString("notesSummary", "").trim().take(600),
        )
    }

    suspend fun generateSalesCoachBriefing(
        deals: List<Deal>,
        notes: List<MeetingNote>,
        tasks: List<FollowUpTask>,
    ): SalesCoachBriefing {
        val nowMillis = System.currentTimeMillis()
        val todayIso = FormatUtils.formatIsoDateDaysFromNow(0)
        val openDeals = deals
            .filter { it.parsedStage != DealStage.WON && it.parsedStage != DealStage.LOST }
            .sortedByDescending { it.amountUsd }
            .take(15)
        val openTasks = tasks
            .filter { it.parsedStatus == TaskStatus.OPEN }
            .sortedBy { if (it.dueAtMillis > 0L) it.dueAtMillis else Long.MAX_VALUE }
            .take(12)
        val recentNotes = notes
            .sortedByDescending { it.meetingDateMillis }
            .take(8)

        val validDealIds = openDeals.associateBy { it.id }

        val prompt = buildString {
            appendLine("Today's Date: $todayIso")
            appendLine()
            appendLine("Open Deals (${openDeals.size}):")
            if (openDeals.isEmpty()) {
                appendLine("- None")
            } else {
                openDeals.forEach { d ->
                    val closeStatus = if (d.expectedCloseDate.isNotBlank() && d.expectedCloseDate < todayIso) {
                        " [PAST EXPECTED CLOSE DATE]"
                    } else ""
                    val nextStepText = d.nextStep.ifBlank { "MISSING NEXT STEP" }
                    appendLine(
                        "- dealId=${d.id} | title=${d.title} | company=${d.company.ifBlank { "N/A" }} | " +
                            "stage=${d.parsedStage.label} (${d.probability}%) | " +
                            "value=${FormatUtils.formatCurrency(d.amountUsd, d.parsedCurrency)} | " +
                            "closeDate=${d.expectedCloseDate.ifBlank { "Unset" }}$closeStatus | " +
                            "nextStep=$nextStepText"
                    )
                }
            }

            appendLine()
            appendLine("Open Follow-Up Tasks (${openTasks.size}):")
            if (openTasks.isEmpty()) {
                appendLine("- None")
            } else {
                openTasks.forEach { t ->
                    val overdueTag = if (t.dueAtMillis in 1L until nowMillis) " [OVERDUE]" else ""
                    val dueStr = if (t.dueAtMillis > 0L) FormatUtils.formatDateTimeShort(t.dueAtMillis) else "Unscheduled"
                    appendLine(
                        "- ${t.title} | priority=${t.parsedPriority.label} | due=$dueStr$overdueTag | " +
                            "dealId=${t.dealId} | dealTitle=${t.dealTitle.ifBlank { "N/A" }}"
                    )
                }
            }

            if (recentNotes.isNotEmpty()) {
                appendLine()
                appendLine("Recent Meeting Notes (${recentNotes.size}):")
                recentNotes.forEach { n ->
                    val snippet = n.aiSummary.ifBlank { n.rawNotes }.take(220)
                    appendLine(
                        "- ${n.title} (${FormatUtils.formatDateShort(n.meetingDateMillis)}) | " +
                            "sentiment=${n.parsedSentiment.label} | dealId=${n.dealId} | dealTitle=${n.dealTitle.ifBlank { "N/A" }} | " +
                            "summary=$snippet"
                    )
                }
            }

            appendLine()
            append("Produce today's concise Sales Coach Briefing with top 1-3 priority actions and 0-3 deal risk alerts.")
        }

        val jsonString = runWithFallback(
            primary = primaryCoachModel,
            fallback = fallbackCoachModel,
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI Coach returned an empty briefing. Please try again.")
        }

        val root = JSONObject(jsonString)
        val headline = root.optString("headline", "").trim().take(200)
            .ifBlank { "Focus on your highest-priority open deals and upcoming follow-ups today." }

        val actionsArray = root.optJSONArray("priorityActions")
        val actions = buildList {
            if (actionsArray != null) {
                for (i in 0 until actionsArray.length()) {
                    val item = actionsArray.optJSONObject(i) ?: continue
                    val title = item.optString("title", "").trim().take(120)
                    if (title.isBlank()) continue
                    val rawDealId = item.optString("linkedDealId", "").trim()
                    val matchedDeal = validDealIds[rawDealId]
                    add(
                        CoachActionItem(
                            title = title,
                            reason = item.optString("reason", "").trim().take(240),
                            urgency = item.optString("urgency", "Today").trim().take(24).ifBlank { "Today" },
                            linkedDealId = matchedDeal?.id.orEmpty(),
                            linkedDealTitle = matchedDeal?.title
                                ?: item.optString("linkedDealTitle", "").trim().take(100),
                        )
                    )
                }
            }
        }.take(3)

        val risksArray = root.optJSONArray("riskAlerts")
        val risks = buildList {
            if (risksArray != null) {
                for (i in 0 until risksArray.length()) {
                    val item = risksArray.optJSONObject(i) ?: continue
                    val rawDealId = item.optString("dealId", "").trim()
                    val matchedDeal = validDealIds[rawDealId]
                    val dealTitle = matchedDeal?.title ?: item.optString("dealTitle", "").trim().take(120)
                    if (dealTitle.isBlank()) continue
                    add(
                        DealRiskAlert(
                            dealId = matchedDeal?.id.orEmpty(),
                            dealTitle = dealTitle,
                            riskLevel = DealRiskLevel.fromRaw(item.optString("riskLevel", "MEDIUM")),
                            reason = item.optString("reason", "").trim().take(240),
                            suggestedMove = item.optString("suggestedMove", "").trim().take(220),
                        )
                    )
                }
            }
        }.take(3)

        return SalesCoachBriefing(
            headline = headline,
            priorityActions = actions,
            riskAlerts = risks,
            generatedAtMillis = System.currentTimeMillis(),
        )
    }
}
