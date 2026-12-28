package com.amil.treblewave.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

/**
 * Manages persistent per-account custom profile pictures stored inside internal app storage
 * (`filesDir/avatars/<accountKey>.jpg`). Center-crops, fixes EXIF orientation, and saves
 * atomically so switching accounts or rebooting never leaves stale/revoked content URIs.
 */
object ProfileAvatarStore {

    private const val AVATARS_DIR = "avatars"
    private const val CAMERA_CAPTURES_DIR = "camera_captures"
    private const val TARGET_SIZE_PX = 512

    private fun sanitizeKey(accountKey: String): String {
        val cleaned = accountKey
            .trim()
            .lowercase()
            .replace(Regex("[^a-z0-9._-]"), "_")
            .take(64)
        return cleaned.ifBlank { "default" }
    }

    fun getAvatarFile(context: Context, accountKey: String): File {
        val dir = File(context.applicationContext.filesDir, AVATARS_DIR).apply { mkdirs() }
        return File(dir, "${sanitizeKey(accountKey)}.jpg")
    }

    fun hasCustomAvatar(context: Context, accountKey: String): Boolean {
        val file = getAvatarFile(context, accountKey)
        return file.isFile && file.length() > 0L
    }

    fun loadCustomAvatarBitmap(context: Context, accountKey: String): Bitmap? {
        val file = getAvatarFile(context, accountKey)
        if (!file.isFile || file.length() <= 0L) return null
        return runCatching {
            BitmapFactory.decodeFile(file.absolutePath)
        }.getOrNull()
    }

    fun deleteCustomAvatar(context: Context, accountKey: String): Boolean {
        val file = getAvatarFile(context, accountKey)
        return if (file.exists()) file.delete() else false
    }

    fun createTempCameraCaptureFileAndUri(context: Context): Pair<File, Uri> {
        val appContext = context.applicationContext
        val dir = File(appContext.cacheDir, CAMERA_CAPTURES_DIR).apply { mkdirs() }
        // Clean up any stale camera temp files older than 1 hour
        val cutoff = System.currentTimeMillis() - 3_600_000L
        dir.listFiles()?.forEach { f ->
            if (f.lastModified() < cutoff) {
                runCatching { f.delete() }
            }
        }
        val captureFile = File(dir, "avatar_capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            captureFile
        )
        return captureFile to uri
    }

    fun saveCenterCroppedAvatar(
        context: Context,
        accountKey: String,
        sourceUri: Uri
    ): Boolean {
        val appContext = context.applicationContext
        return runCatching {
            val resolver = appContext.contentResolver

            // 1. Read EXIF orientation if present
            val exifOrientation = runCatching {
                resolver.openInputStream(sourceUri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }
            }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

            // 2. Measure bounds first for memory-safe downsampling
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching false

            val minSide = min(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (minSide / (sampleSize * 2) >= TARGET_SIZE_PX * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = resolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching false

            val oriented = applyExifOrientation(decoded, exifOrientation)
            if (oriented !== decoded) {
                decoded.recycle()
            }

            // 3. Center-crop square and scale cleanly to 512x512
            val cropSize = min(oriented.width, oriented.height).coerceAtLeast(1)
            val cropX = ((oriented.width - cropSize) / 2).coerceAtLeast(0)
            val cropY = ((oriented.height - cropSize) / 2).coerceAtLeast(0)
            val cropped = Bitmap.createBitmap(oriented, cropX, cropY, cropSize, cropSize)
            if (cropped !== oriented) {
                oriented.recycle()
            }

            val finalBitmap = if (cropSize != TARGET_SIZE_PX) {
                val scaled = Bitmap.createScaledBitmap(cropped, TARGET_SIZE_PX, TARGET_SIZE_PX, true)
                if (scaled !== cropped) {
                    cropped.recycle()
                }
                scaled
            } else {
                cropped
            }

            // 4. Write atomically to internal storage
            val destFile = getAvatarFile(appContext, accountKey)
            val tmpFile = File(destFile.parentFile, "${destFile.name}.tmp")
            FileOutputStream(tmpFile).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                out.flush()
            }
            finalBitmap.recycle()

            if (destFile.exists()) {
                destFile.delete()
            }
            if (!tmpFile.renameTo(destFile)) {
                tmpFile.copyTo(destFile, overwrite = true)
                tmpFile.delete()
            }
            destFile.isFile && destFile.length() > 0L
        }.getOrDefault(false)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }
}
