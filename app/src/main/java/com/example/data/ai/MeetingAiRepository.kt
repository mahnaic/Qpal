package com.example.data.ai

import android.util.Log
import com.example.data.model.ExtractedTaskDraft
import com.example.data.model.MeetingExtractionResult
import com.example.data.model.NoteSentiment
import com.example.data.model.TaskPriority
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

    private val systemPrompt = content {
        text(
            "You are a senior B2B sales operations analyst. Extract ONLY factual, actionable follow-up tasks " +
                "and deal takeaways grounded directly in the user's meeting notes. Never invent commitments, " +
                "pricing, or contacts not mentioned in the notes. Keep task titles concise, verb-led, and calendar-ready."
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
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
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
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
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

        val jsonString = runWithFallback { model ->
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
}
