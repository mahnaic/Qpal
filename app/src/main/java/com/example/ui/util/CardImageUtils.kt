package com.example.ui.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object CardImageUtils {
    private const val MAX_SCAN_DIMENSION_PX = 1600

    fun createTempCardPhotoFile(context: Context): Pair<File, Uri> {
        val dir = File(context.cacheDir, "card_scans").apply { mkdirs() }
        val file = File(dir, "card_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        return file to uri
    }

    suspend fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sampleSize = 1
            var longest = maxOf(bounds.outWidth, bounds.outHeight)
            while (longest / sampleSize > MAX_SCAN_DIMENSION_PX) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching null

            // Fine-scale if still above MAX_SCAN_DIMENSION_PX to keep payload compact & crisp
            val currentMax = maxOf(decoded.width, decoded.height)
            if (currentMax > MAX_SCAN_DIMENSION_PX) {
                val scale = MAX_SCAN_DIMENSION_PX.toFloat() / currentMax.toFloat()
                val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
                val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
                if (scaled != decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }
        }.getOrNull()
    }
}
