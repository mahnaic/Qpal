package com.example.ui.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.data.model.Contact
import com.example.data.model.Deal
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvExportUtils {

    fun exportDealsCsv(
        context: Context,
        teamName: String,
        deals: List<Deal>,
        onResult: (message: String, isError: Boolean) -> Unit,
    ) {
        if (deals.isEmpty()) {
            onResult("No deals to export yet. Add a deal first.", true)
            return
        }
        runCatching {
            val csv = buildString {
                // UTF-8 BOM so Excel / Google Sheets renders currency symbols (₹, €, £) cleanly
                append('\uFEFF')
                appendLine(
                    csvRow(
                        "Deal Title",
                        "Company",
                        "Contact",
                        "Stage",
                        "Amount",
                        "Currency",
                        "Probability (%)",
                        "Weighted Value",
                        "Expected Close Date",
                        "Next Step",
                        "Owner",
                    )
                )
                deals.forEach { d ->
                    appendLine(
                        csvRow(
                            d.title,
                            d.company,
                            d.contactName,
                            d.parsedStage.label,
                            d.amountUsd.toString(),
                            d.parsedCurrency.code,
                            d.probability.toString(),
                            d.weightedAmountUsd.toString(),
                            d.expectedCloseDate,
                            d.nextStep,
                            d.ownerName,
                        )
                    )
                }
            }
            val safeTeam = sanitizeFilePart(teamName)
            val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
            val file = writeExportFile(context, "qpal-pipeline-${safeTeam}-$dateStamp.csv", csv)
            shareCsvFile(
                context = context,
                file = file,
                chooserTitle = "Export Pipeline CSV",
                subject = "Qpal Pipeline Report — $teamName ($dateStamp)",
            )
            onResult("Pipeline CSV ready (${deals.size} deal${if (deals.size == 1) "" else "s"}).", false)
        }.onFailure { err ->
            onResult(err.localizedMessage ?: "Unable to export pipeline CSV.", true)
        }
    }

    fun exportContactsCsv(
        context: Context,
        teamName: String,
        contacts: List<Contact>,
        onResult: (message: String, isError: Boolean) -> Unit,
    ) {
        if (contacts.isEmpty()) {
            onResult("No contacts to export yet. Add a contact first.", true)
            return
        }
        runCatching {
            val csv = buildString {
                append('\uFEFF')
                appendLine(
                    csvRow(
                        "Full Name",
                        "Company",
                        "Role / Title",
                        "Status",
                        "Email",
                        "Phone",
                        "Address",
                        "Tags",
                        "Notes",
                    )
                )
                contacts.forEach { c ->
                    appendLine(
                        csvRow(
                            c.fullName,
                            c.company,
                            c.roleTitle,
                            c.parsedLeadStatus.label,
                            c.email,
                            c.phone,
                            c.address,
                            c.tags.joinToString("; "),
                            c.notesSummary,
                        )
                    )
                }
            }
            val safeTeam = sanitizeFilePart(teamName)
            val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
            val file = writeExportFile(context, "qpal-contacts-${safeTeam}-$dateStamp.csv", csv)
            shareCsvFile(
                context = context,
                file = file,
                chooserTitle = "Export Contacts CSV",
                subject = "Qpal Contacts Export — $teamName ($dateStamp)",
            )
            onResult("Contacts CSV ready (${contacts.size} contact${if (contacts.size == 1) "" else "s"}).", false)
        }.onFailure { err ->
            onResult(err.localizedMessage ?: "Unable to export contacts CSV.", true)
        }
    }

    private fun writeExportFile(context: Context, fileName: String, content: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        // Clean old exports to keep cache lean
        dir.listFiles()?.forEach { existing ->
            if (System.currentTimeMillis() - existing.lastModified() > 24L * 60L * 60L * 1000L) {
                existing.delete()
            }
        }
        return File(dir, fileName).apply {
            writeText(content, Charsets.UTF_8)
        }
    }

    private fun shareCsvFile(
        context: Context,
        file: File,
        chooserTitle: String,
        subject: String,
    ) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
    }

    private fun sanitizeFilePart(raw: String): String =
        raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(24)
            .ifBlank { "workspace" }

    private fun csvRow(vararg cells: String): String =
        cells.joinToString(",") { escapeCsvCell(it) }

    private fun escapeCsvCell(raw: String): String {
        val normalized = raw.replace("\r\n", "\n").replace("\r", "\n").trim()
        // Prevent CSV formula injection in Excel / Google Sheets
        val formulaSafe = if (normalized.isNotEmpty() && normalized.first() in charArrayOf('=', '+', '-', '@', '\t')) {
            "'$normalized"
        } else {
            normalized
        }
        return if (formulaSafe.any { it == ',' || it == '"' || it == '\n' }) {
            "\"${formulaSafe.replace("\"", "\"\"")}\""
        } else {
            formulaSafe
        }
    }
}
