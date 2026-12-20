package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class PendingImageAttachment(
    val id: String = UUID.randomUUID().toString(),
    val filePath: String,
    val displayName: String,
    val sizeBytes: Long
)

sealed class ImageImportResult {
    data class Success(val attachment: PendingImageAttachment) : ImageImportResult()
    data class Failure(val reason: String) : ImageImportResult()
}

object ImageAttachmentManager {
    private const val TAG = "ImageAttachmentManager"
    private const val ATTACHMENTS_DIR = "attachments"
    private const val TEMP_PREFIX = "import_tmp_"
    private const val MAX_DIMENSION_PX = 1600
    private const val FALLBACK_MAX_DIMENSION_PX = 1024
    private const val JPEG_QUALITY = 85

    suspend fun importImageFromUri(
        context: Context,
        uri: Uri
    ): ImageImportResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val displayName = resolveDisplayName(appContext, uri)
        val mimeType = runCatching { appContext.contentResolver.getType(uri) }.getOrNull()

        var tempFile: File? = null
        try {
            // Copy URI content once into a seekable temp file to avoid single-use
            // Photo Picker / cloud provider streams failing on a second open.
            tempFile = copyUriToTempFile(appContext, uri)

            val decoded = try {
                decodeBitmap(appContext, uri, tempFile, MAX_DIMENSION_PX)
            } catch (oom: OutOfMemoryError) {
                Log.w(TAG, "OOM decoding image at ${MAX_DIMENSION_PX}px; retrying at ${FALLBACK_MAX_DIMENSION_PX}px", oom)
                decodeBitmap(appContext, uri, tempFile, FALLBACK_MAX_DIMENSION_PX)
            }

            if (decoded == null) {
                val hint = if (!mimeType.isNullOrBlank()) " ($mimeType)" else ""
                return@withContext ImageImportResult.Failure(
                    "Unsupported or unreadable image format$hint."
                )
            }

            val uploadBitmap = prepareBitmapForJpeg(decoded, MAX_DIMENSION_PX)
            if (uploadBitmap !== decoded) {
                decoded.recycle()
            }

            val attachmentsDir = File(appContext.filesDir, ATTACHMENTS_DIR)
            if (!attachmentsDir.exists() && !attachmentsDir.mkdirs()) {
                uploadBitmap.recycle()
                return@withContext ImageImportResult.Failure("Unable to create local attachment storage.")
            }

            val id = UUID.randomUUID().toString()
            val outFile = File(attachmentsDir, "img_$id.jpg")
            val compressed = try {
                FileOutputStream(outFile).use { out ->
                    uploadBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                }
            } finally {
                uploadBitmap.recycle()
            }

            if (!compressed || !outFile.exists() || outFile.length() == 0L) {
                outFile.delete()
                return@withContext ImageImportResult.Failure("Failed to encode image as JPEG.")
            }

            ImageImportResult.Success(
                PendingImageAttachment(
                    id = id,
                    filePath = outFile.absolutePath,
                    displayName = displayName,
                    sizeBytes = outFile.length()
                )
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "Permission denied reading URI: $uri", e)
            ImageImportResult.Failure("Permission denied for the selected image.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to import image from URI: $uri", e)
            ImageImportResult.Failure(e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Could not read the selected image.")
        } catch (oom: OutOfMemoryError) {
            Log.e(TAG, "Out of memory importing image from URI: $uri", oom)
            ImageImportResult.Failure("Image is too large to process on this device.")
        } finally {
            tempFile?.delete()
        }
    }

    private fun copyUriToTempFile(context: Context, uri: Uri): File? {
        val cacheDir = context.cacheDir
        if (!cacheDir.exists()) cacheDir.mkdirs()

        val tempFile = File.createTempFile(TEMP_PREFIX, ".img", cacheDir)
        val copied = openInputStreamWithFallbacks(context, uri)?.use { input ->
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output, bufferSize = 16 * 1024)
            }
        } ?: 0L

        return if (copied > 0L && tempFile.length() > 0L) {
            tempFile
        } else {
            tempFile.delete()
            null
        }
    }

    private fun openInputStreamWithFallbacks(context: Context, uri: Uri): InputStream? {
        if (uri.scheme == "file") {
            val path = uri.path
            if (!path.isNullOrBlank()) {
                val file = File(path)
                if (file.exists() && file.canRead()) {
                    return runCatching { FileInputStream(file) }.getOrNull()
                }
            }
        }

        val resolver = context.contentResolver

        // 1. Standard stream open
        val direct = runCatching { resolver.openInputStream(uri) }.getOrNull()
        if (direct != null) return direct

        // 2. AssetFileDescriptor (works for some provider-backed files)
        val afdStream = runCatching {
            resolver.openAssetFileDescriptor(uri, "r")?.createInputStream()
        }.getOrNull()
        if (afdStream != null) return afdStream

        // 3. TypedAssetFileDescriptor (works for virtual/cloud photos that require transcoding)
        val typedStream = runCatching {
            resolver.openTypedAssetFileDescriptor(uri, "image/*", null)?.createInputStream()
        }.getOrNull()
        if (typedStream != null) return typedStream

        // 4. Raw ParcelFileDescriptor fallback
        val pfd = runCatching { resolver.openFileDescriptor(uri, "r") }.getOrNull()
        if (pfd != null) {
            return runCatching { FileInputStream(pfd.fileDescriptor) }.getOrElse {
                runCatching { pfd.close() }
                null
            }
        }

        return null
    }

    private fun decodeBitmap(
        context: Context,
        uri: Uri,
        tempFile: File?,
        maxDim: Int
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // Prefer tempFile source (seekable, single read), fall back to direct Uri source.
            val fileDecoded = tempFile?.let { file ->
                runCatching {
                    decodeWithImageDecoder(ImageDecoder.createSource(file), maxDim)
                }.onFailure { err ->
                    Log.w(TAG, "ImageDecoder failed on temp file; trying fallbacks", err)
                }.getOrNull()
            }
            if (fileDecoded != null) return fileDecoded

            if (tempFile == null) {
                val uriDecoded = runCatching {
                    decodeWithImageDecoder(ImageDecoder.createSource(context.contentResolver, uri), maxDim)
                }.onFailure { err ->
                    Log.w(TAG, "ImageDecoder failed on URI; trying fallbacks", err)
                }.getOrNull()
                if (uriDecoded != null) return uriDecoded
            }
        }

        if (tempFile != null) {
            val factoryDecoded = decodeFileWithBitmapFactory(tempFile, maxDim)
            if (factoryDecoded != null) return factoryDecoded
        }

        // Last-resort direct stream decode (without misusing inJustDecodeBounds return value).
        return runCatching {
            openInputStreamWithFallbacks(context, uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.onFailure { err ->
            Log.w(TAG, "Fallback BitmapFactory.decodeStream failed", err)
        }.getOrNull()
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeWithImageDecoder(
        source: ImageDecoder.Source,
        maxDim: Int
    ): Bitmap {
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = false
            decoder.setOnPartialImageListener { true }

            val width = info.size.width
            val height = info.size.height
            val longest = max(width, height)
            if (longest > maxDim && width > 0 && height > 0) {
                val ratio = maxDim.toFloat() / longest.toFloat()
                val targetW = max(1, (width * ratio).roundToInt())
                val targetH = max(1, (height * ratio).roundToInt())
                decoder.setTargetSize(targetW, targetH)
            }
        }
    }

    private fun decodeFileWithBitmapFactory(file: File, maxDim: Int): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        // NOTE: BitmapFactory.decodeFile always returns null when inJustDecodeBounds = true.
        BitmapFactory.decodeFile(file.absolutePath, boundsOptions)

        val srcWidth = boundsOptions.outWidth
        val srcHeight = boundsOptions.outHeight
        if (srcWidth <= 0 || srcHeight <= 0) {
            return null
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(srcWidth, srcHeight, maxDim)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOptions)
    }

    private fun prepareBitmapForJpeg(bitmap: Bitmap, maxDim: Int): Bitmap {
        val softwareBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        ) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
        } else {
            bitmap
        }

        val scaled = scaleDownIfNeeded(softwareBitmap, maxDim)
        if (scaled !== softwareBitmap && softwareBitmap !== bitmap) {
            softwareBitmap.recycle()
        }

        if (!scaled.hasAlpha()) {
            return scaled
        }

        // Composite transparent images onto white so JPEG backgrounds aren't black.
        val flattened = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(flattened)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(scaled, 0f, 0f, null)
        if (scaled !== bitmap) {
            scaled.recycle()
        }
        return flattened
    }

    fun encodeFileToBase64DataUri(filePath: String): String? {
        val file = File(filePath)
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            val bytes = file.readBytes()
            val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            "data:image/jpeg;base64,$base64"
        }.getOrNull()
    }

    fun deleteAttachmentFile(context: Context, filePath: String) {
        val attachmentsRoot = runCatching {
            File(context.filesDir, ATTACHMENTS_DIR).canonicalFile
        }.getOrNull() ?: return
        val target = runCatching { File(filePath).canonicalFile }.getOrNull() ?: return
        if (target.path.startsWith(attachmentsRoot.path + File.separator)) {
            target.delete()
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    val name = cursor.getString(nameIndex)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "image.jpg"
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        val longest = max(width, height)
        while ((longest / inSampleSize) > maxDim * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val targetW = max(1, (bitmap.width * ratio).roundToInt())
        val targetH = max(1, (bitmap.height * ratio).roundToInt())
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
