package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.FollowUpChannel
import com.example.data.model.FollowUpDraftContext
import com.example.data.model.FollowUpTone
import com.example.data.model.TaskStatus
import com.example.ui.theme.Emerald600
import com.example.viewmodel.FollowUpDraftUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiFollowUpDraftSheet(
    draftContext: FollowUpDraftContext,
    draftState: FollowUpDraftUiState,
    onGenerate: (channel: FollowUpChannel, tone: FollowUpTone, customInstruction: String) -> Unit,
    onShowFeedback: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val initialChannel = remember(draftContext) {
        if (draftContext.recipientEmail.isBlank() && draftContext.recipientPhone.isNotBlank()) {
            FollowUpChannel.WHATSAPP
        } else {
            FollowUpChannel.EMAIL
        }
    }

    var selectedChannel by remember(draftContext) { mutableStateOf(initialChannel) }
    var selectedTone by remember(draftContext) { mutableStateOf(FollowUpTone.FRIENDLY) }
    var customAngle by remember(draftContext) { mutableStateOf("") }
    var editableSubject by remember(draftContext) { mutableStateOf("") }
    var editableBody by remember(draftContext) { mutableStateOf("") }
    var copiedBanner by remember { mutableStateOf(false) }

    // Auto-generate when opening or switching Channel / Tone
    LaunchedEffect(draftContext, selectedChannel, selectedTone) {
        copiedBanner = false
        onGenerate(selectedChannel, selectedTone, customAngle)
    }

    // Sync editable fields whenever a new AI draft finishes
    LaunchedEffect(draftState) {
        if (draftState is FollowUpDraftUiState.Ready) {
            editableSubject = draftState.result.subject
            editableBody = draftState.result.body
        }
    }

    val openTasksCount = remember(draftContext) {
        draftContext.relatedTasks.count { it.parsedStatus == TaskStatus.OPEN }
    }
    val notesCount = remember(draftContext) {
        buildSet {
            draftContext.focusNote?.id?.let { add(it) }
            draftContext.relatedNotes.forEach { add(it.id) }
        }.size
    }

    val contextSummary = remember(draftContext, notesCount, openTasksCount) {
        buildList {
            if (draftContext.deal != null) add(draftContext.deal.parsedStage.label)
            if (notesCount > 0) add("$notesCount note${if (notesCount == 1) "" else "s"}")
            if (openTasksCount > 0) add("$openTasksCount open task${if (openTasksCount == 1) "" else "s"}")
        }.joinToString(" · ")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI Follow-Up Drafter",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = draftContext.sourceLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Recipient & Grounded Context Strip
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    val recipientHeadline = listOf(
                        draftContext.recipientName.ifBlank { "Prospect" },
                        draftContext.company,
                    ).filter { it.isNotBlank() }.joinToString(" · ")
                    Text(
                        text = "To: $recipientHeadline",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val contactChannels = buildList {
                        if (draftContext.recipientEmail.isNotBlank()) add(draftContext.recipientEmail)
                        if (draftContext.recipientPhone.isNotBlank()) add(draftContext.recipientPhone)
                    }.joinToString("  •  ")
                    if (contactChannels.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = contactChannels,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (contextSummary.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Grounded in $contextSummary",
                            style = MaterialTheme.typography.labelSmall,
                            color = Emerald600,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            // Channel Selector (Email vs WhatsApp)
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Channel",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            ChannelSegmentedToggle(
                selected = selectedChannel,
                onSelect = { selectedChannel = it },
            )

            // Tone Chips (Friendly / Executive / Nudge)
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Tone",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FollowUpTone.entries.forEach { tone ->
                    FilterChip(
                        selected = selectedTone == tone,
                        onClick = { selectedTone = tone },
                        label = { Text(tone.label) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("followup_tone_${tone.name.lowercase()}"),
                    )
                }
            }

            // Optional custom instruction + Regenerate
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = customAngle,
                    onValueChange = { customAngle = it },
                    placeholder = { Text("Optional focus (e.g., propose Friday 2 PM)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("followup_custom_angle_input"),
                )
                OutlinedButton(
                    onClick = {
                        copiedBanner = false
                        onGenerate(selectedChannel, selectedTone, customAngle)
                    },
                    enabled = draftState !is FollowUpDraftUiState.Generating,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("followup_regenerate_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Regenerate draft",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Draft Body Area (Generating / Error / Editable Ready)
            when (draftState) {
                is FollowUpDraftUiState.Idle,
                is FollowUpDraftUiState.Generating -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 170.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(30.dp),
                                strokeWidth = 3.dp,
                                color = Emerald600,
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Drafting ${selectedTone.label.lowercase()} ${selectedChannel.label}...",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Pulling details from your deal, notes, and open tasks",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                is FollowUpDraftUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Couldn't generate draft",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = draftState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Spacer(Modifier.height(10.dp))
                            TextButton(
                                onClick = { onGenerate(selectedChannel, selectedTone, customAngle) },
                                modifier = Modifier.testTag("followup_retry_button"),
                            ) {
                                Text("Try Again")
                            }
                        }
                    }
                }

                is FollowUpDraftUiState.Ready -> {
                    if (selectedChannel == FollowUpChannel.EMAIL) {
                        OutlinedTextField(
                            value = editableSubject,
                            onValueChange = { editableSubject = it },
                            label = { Text("Email Subject") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("followup_subject_input"),
                        )
                        Spacer(Modifier.height(10.dp))
                    }

                    OutlinedTextField(
                        value = editableBody,
                        onValueChange = { editableBody = it },
                        label = {
                            Text(
                                if (selectedChannel == FollowUpChannel.EMAIL) "Email Message"
                                else "WhatsApp Message"
                            )
                        },
                        minLines = if (selectedChannel == FollowUpChannel.EMAIL) 7 else 5,
                        maxLines = 12,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("followup_body_input"),
                    )

                    if (copiedBanner) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = Emerald600,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Copied to clipboard",
                                style = MaterialTheme.typography.labelMedium,
                                color = Emerald600,
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    val hasBody = editableBody.isNotBlank()

                    // Primary 1-Tap Send Action (adapts to Email vs WhatsApp)
                    if (selectedChannel == FollowUpChannel.EMAIL) {
                        Button(
                            onClick = {
                                launchEmailDraft(
                                    context = context,
                                    recipientEmail = draftContext.recipientEmail,
                                    subject = editableSubject,
                                    body = editableBody,
                                    onError = { msg -> onShowFeedback(msg, true) },
                                )
                            },
                            enabled = hasBody,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("followup_send_email_button"),
                        ) {
                            Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (draftContext.recipientEmail.isNotBlank()) "Open in Email App"
                                else "Send via Email"
                            )
                        }
                    } else {
                        Button(
                            onClick = {
                                launchWhatsAppOrShare(
                                    context = context,
                                    recipientPhone = draftContext.recipientPhone,
                                    body = editableBody,
                                    onError = { msg -> onShowFeedback(msg, true) },
                                )
                            },
                            enabled = hasBody,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Emerald600,
                                contentColor = Color.White,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("followup_send_whatsapp_button"),
                        ) {
                            Icon(Icons.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (draftContext.recipientPhone.isNotBlank()) "Send on WhatsApp"
                                else "Open WhatsApp / Share"
                            )
                        }
                    }

                    // Secondary 1-Tap Actions: Copy + Alternate Share/Channel
                    Spacer(Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedButton(
                            onClick = {
                                val textToCopy = if (selectedChannel == FollowUpChannel.EMAIL && editableSubject.isNotBlank()) {
                                    "Subject: $editableSubject\n\n$editableBody"
                                } else {
                                    editableBody
                                }
                                copyTextToClipboard(context, textToCopy)
                                copiedBanner = true
                                onShowFeedback("Follow-up copied to clipboard.", false)
                            },
                            enabled = hasBody,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("followup_copy_button"),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy")
                        }

                        OutlinedButton(
                            onClick = {
                                if (selectedChannel == FollowUpChannel.EMAIL) {
                                    launchWhatsAppOrShare(
                                        context = context,
                                        recipientPhone = draftContext.recipientPhone,
                                        body = editableBody,
                                        onError = { msg -> onShowFeedback(msg, true) },
                                    )
                                } else {
                                    launchSystemShare(
                                        context = context,
                                        subject = editableSubject,
                                        body = editableBody,
                                        onError = { msg -> onShowFeedback(msg, true) },
                                    )
                                }
                            },
                            enabled = hasBody,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("followup_share_button"),
                        ) {
                            Icon(
                                imageVector = if (selectedChannel == FollowUpChannel.EMAIL) Icons.Rounded.Chat else Icons.Rounded.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (selectedChannel == FollowUpChannel.EMAIL) "WhatsApp / Share" else "Share")
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ChannelSegmentedToggle(
    selected: FollowUpChannel,
    onSelect: (FollowUpChannel) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FollowUpChannel.entries.forEach { channel ->
                val isSelected = channel == selected
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                        )
                        .clickable { onSelect(channel) }
                        .testTag("followup_channel_${channel.name.lowercase()}"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = if (channel == FollowUpChannel.EMAIL) Icons.Rounded.Email else Icons.Rounded.Chat,
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = channel.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun copyTextToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Qpal Follow-Up", text))
}

private fun launchEmailDraft(
    context: Context,
    recipientEmail: String,
    subject: String,
    body: String,
    onError: (String) -> Unit,
) {
    val mailtoUri = Uri.parse(
        "mailto:${Uri.encode(recipientEmail.trim())}" +
            "?subject=${Uri.encode(subject)}" +
            "&body=${Uri.encode(body)}"
    )
    val emailIntent = Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
        if (recipientEmail.isNotBlank()) {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail.trim()))
        }
    }
    try {
        context.startActivity(emailIntent)
    } catch (_: ActivityNotFoundException) {
        launchSystemShare(context, subject, body, onError)
    } catch (_: Exception) {
        onError("Unable to open an email app on this device.")
    }
}

private fun launchWhatsAppOrShare(
    context: Context,
    recipientPhone: String,
    body: String,
    onError: (String) -> Unit,
) {
    val digits = recipientPhone.filter { it.isDigit() }
    val packagesToTry = listOf("com.whatsapp", "com.whatsapp.w4b")

    if (digits.length >= 7) {
        val waUri = Uri.parse("https://api.whatsapp.com/send?phone=$digits&text=${Uri.encode(body)}")
        for (pkg in packagesToTry) {
            val intent = Intent(Intent.ACTION_VIEW, waUri).setPackage(pkg)
            try {
                context.startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                // Try next WhatsApp variant or fall back to Share Sheet
            }
        }
    } else {
        for (pkg in packagesToTry) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, body)
                setPackage(pkg)
            }
            try {
                context.startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                // Try next WhatsApp variant or fall back to Share Sheet
            }
        }
    }

    launchSystemShare(context, "", body, onError)
}

private fun launchSystemShare(
    context: Context,
    subject: String,
    body: String,
    onError: (String) -> Unit,
) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        if (subject.isNotBlank()) {
            putExtra(Intent.EXTRA_SUBJECT, subject)
        }
        putExtra(Intent.EXTRA_TEXT, body)
    }
    try {
        context.startActivity(Intent.createChooser(shareIntent, "Share follow-up"))
    } catch (_: Exception) {
        onError("No messaging or share app available on this device.")
    }
}
