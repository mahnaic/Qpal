package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ui.theme.Emerald600
import com.example.ui.theme.JetBrainsMonoFamily

private data class PolicySection(
    val icon: ImageVector,
    val title: String,
    val body: String,
)

private val QPAL_POLICY_SECTIONS = listOf(
    PolicySection(
        icon = Icons.Rounded.Person,
        title = "Account & Data Stored",
        body = "When you sign in with Google, Qpal stores your Google display name, email address, and unique user ID alongside the sales data you choose to enter—including contacts, street addresses/coordinates, deal pipelines, meeting notes, follow-up tasks, and shared team workspaces—securely in Google Cloud Firestore.",
    ),
    PolicySection(
        icon = Icons.Rounded.AutoAwesome,
        title = "AI Features Disclosure",
        body = "Qpal uses Qpal AI (powered by cloud AI via Firebase AI Logic) only when you explicitly trigger an AI action—such as extracting follow-up tasks from meeting notes, drafting follow-up emails/WhatsApp messages, scanning a business card photo, or generating an AI Sales Coach briefing. Your data is never analyzed in the background without your action.",
    ),
    PolicySection(
        icon = Icons.Rounded.LocationOn,
        title = "Optional Device Permissions",
        body = "Location (Foreground Only): Used solely when you tap \"Near Me\" on the Prospect Map or \"Use Current GPS\" in a contact form. Qpal never tracks your location in the background.\n\nDevice Calendar: Used solely when you choose to connect your calendar to display upcoming meetings inside Tasks and sync follow-up reminders.",
    ),
    PolicySection(
        icon = Icons.Rounded.Map,
        title = "Maps & Address Lookup",
        body = "Prospect Map tiles are loaded from OpenStreetMap (© OpenStreetMap contributors) and cached privately inside app storage. Typed street addresses are converted to coordinates using Android's system Geocoder service.",
    ),
    PolicySection(
        icon = Icons.Rounded.DeleteForever,
        title = "Data Security & Account Deletion",
        body = "All data is encrypted in transit over HTTPS/TLS and protected by team-scoped Firestore security rules. You can permanently delete your Qpal account, user profile, and any solo workspaces you own at any time inside Team Workspace → Delete Account & Data. Records in shared multi-member workspaces remain available to your active teammates.",
    ),
)

private fun buildPlainTextPrivacyPolicy(): String = buildString {
    appendLine("Qpal — Privacy Policy & AI Data Notice")
    appendLine("App Version: ${BuildConfig.VERSION_NAME}")
    appendLine()
    QPAL_POLICY_SECTIONS.forEach { section ->
        appendLine(section.title)
        appendLine(section.body)
        appendLine()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyPolicySheet(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var copied by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("privacy_policy_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = Emerald600,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Privacy Policy & AI Notice",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(
                            text = "How Qpal handles your team & device data",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            QPAL_POLICY_SECTIONS.forEach { section ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = section.icon,
                                contentDescription = null,
                                tint = Emerald600,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = section.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = section.body,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (copied) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = Emerald600,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Privacy policy text copied to clipboard.",
                        style = MaterialTheme.typography.labelMedium,
                        color = Emerald600,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(
                            ClipData.newPlainText("Qpal Privacy Policy", buildPlainTextPrivacyPolicy())
                        )
                        copied = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.1f)
                        .testTag("copy_privacy_policy_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Policy")
                }
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("close_privacy_policy_button"),
                ) {
                    Text("Done")
                }
            }
        }
    }
}
