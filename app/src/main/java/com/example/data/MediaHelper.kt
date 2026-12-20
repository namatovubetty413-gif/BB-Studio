package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.MimeTypeMap
import com.example.model.BbCatalog
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PickedFileInfo(
  val displayName: String,
  val sizeBytes: Long,
  val mimeType: String,
)

class MediaHelper(private val context: Context) {
  private val resolver = context.contentResolver

  val audioCacheDir: File by lazy {
    File(context.cacheDir, "bb_audio_cache").apply { mkdirs() }
  }

  fun queryFileInfo(uri: Uri, fallbackName: String, fallbackMime: String): PickedFileInfo {
    var name = fallbackName
    var size = -1L
    try {
      resolver
        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (nameIdx >= 0) {
              cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
            }
            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
              size = cursor.getLong(sizeIdx)
            }
          }
        }
    } catch (_: Throwable) {
      // Fall back to URI metadata below.
    }
    if (name == fallbackName) {
      uri.lastPathSegment
        ?.substringAfterLast('/')
        ?.substringAfterLast(':')
        ?.takeIf { it.isNotBlank() }
        ?.let { name = it }
    }
    val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() } ?: fallbackMime
    return PickedFileInfo(
      displayName = name.take(BbCatalog.MAX_FILENAME_LEN),
      sizeBytes = size,
      mimeType = mime.take(BbCatalog.MAX_MIME_LEN),
    )
  }

  fun openInputStream(uri: Uri): InputStream? = resolver.openInputStream(uri)

  suspend fun compressImageToBase64(uriString: String?): String =
    withContext(Dispatchers.IO) {
      if (uriString.isNullOrBlank()) return@withContext ""
      val uri = Uri.parse(uriString)
      val bitmap =
        decodeScaledBitmap(uri, BbCatalog.MAX_IMAGE_DIMENSION)
          ?: throw IllegalArgumentException("Could not read the selected image.")
      try {
        val jpegBytes = compressWithinBudget(bitmap, BbCatalog.MAX_IMAGE_RAW_BYTES)
        Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
      } finally {
        bitmap.recycle()
      }
    }

  private fun decodeScaledBitmap(uri: Uri, maxDim: Int): Bitmap? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      try {
        val source = ImageDecoder.createSource(resolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
          decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
          val w = info.size.width
          val h = info.size.height
          val largest = max(w, h)
          if (largest > maxDim && largest > 0) {
            val scale = maxDim.toFloat() / largest.toFloat()
            decoder.setTargetSize(
              (w * scale).roundToInt().coerceAtLeast(1),
              (h * scale).roundToInt().coerceAtLeast(1),
            )
          }
        }
      } catch (_: Throwable) {
        decodeScaledBitmapLegacy(uri, maxDim)
      }
    } else {
      decodeScaledBitmapLegacy(uri, maxDim)
    }
  }

  private fun decodeScaledBitmapLegacy(uri: Uri, maxDim: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val width = bounds.outWidth
    val height = bounds.outHeight
    if (width <= 0 || height <= 0) return null

    var sampleSize = 1
    while (width / (sampleSize * 2) >= maxDim || height / (sampleSize * 2) >= maxDim) {
      sampleSize *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val sampled =
      resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
        ?: return null

    val largest = max(sampled.width, sampled.height)
    if (largest <= maxDim) return sampled
    val scale = maxDim.toFloat() / largest.toFloat()
    val scaled =
      Bitmap.createScaledBitmap(
        sampled,
        (sampled.width * scale).roundToInt().coerceAtLeast(1),
        (sampled.height * scale).roundToInt().coerceAtLeast(1),
        true,
      )
    if (scaled !== sampled) sampled.recycle()
    return scaled
  }

  private fun compressWithinBudget(bitmap: Bitmap, maxBytes: Int): ByteArray {
    val out = ByteArrayOutputStream()
    for (quality in listOf(82, 70, 58, 46, 34)) {
      out.reset()
      bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
      if (out.size() <= maxBytes) return out.toByteArray()
    }
    val smaller =
      Bitmap.createScaledBitmap(
        bitmap,
        (bitmap.width * 0.65f).roundToInt().coerceAtLeast(64),
        (bitmap.height * 0.65f).roundToInt().coerceAtLeast(64),
        true,
      )
    try {
      out.reset()
      smaller.compress(Bitmap.CompressFormat.JPEG, 45, out)
      val bytes = out.toByteArray()
      if (bytes.size > maxBytes) {
        throw IllegalArgumentException("Selected image is too large even after compression.")
      }
      return bytes
    } finally {
      if (smaller !== bitmap) smaller.recycle()
    }
  }

  fun extractAudioDurationSeconds(file: File): Int {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(file.absolutePath)
      val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
      if (ms != null && ms > 0L) (ms / 1000L).toInt().coerceIn(0, 36000) else 0
    } catch (_: Throwable) {
      0
    } finally {
      runCatching { retriever.release() }
    }
  }

  fun extractAudioDurationSeconds(uri: Uri): Int {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)
      val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
      if (ms != null && ms > 0L) (ms / 1000L).toInt().coerceIn(0, 36000) else 0
    } catch (_: Throwable) {
      0
    } finally {
      runCatching { retriever.release() }
    }
  }

  fun resolveAudioExtension(fileName: String, mimeType: String): String {
    val fromName = fileName.substringAfterLast('.', "").lowercase(Locale.US)
    if (fromName.matches(Regex("^[a-z0-9]{2,5}$"))) return fromName
    val fromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)?.lowercase(Locale.US)
    if (!fromMime.isNullOrBlank() && fromMime.matches(Regex("^[a-z0-9]{2,5}$"))) return fromMime
    return "mp3"
  }

  fun cachedAudioFile(trackId: String, fileName: String, mimeType: String): File {
    val ext = resolveAudioExtension(fileName, mimeType)
    return File(audioCacheDir, "$trackId.$ext")
  }

  fun deleteCachedAudioForTrack(trackId: String) {
    val prefix = "$trackId."
    audioCacheDir.listFiles()?.forEach { file ->
      if (file.name.startsWith(prefix)) {
        runCatching { file.delete() }
      }
    }
  }

  fun pruneAudioCache(maxBytes: Long = BbCatalog.MAX_CACHE_BYTES) {
    val files =
      audioCacheDir
        .listFiles()
        ?.filter { it.isFile && !it.name.contains(".dl.") && !it.name.endsWith(".uploading") }
        ?.sortedBy { it.lastModified() }
        ?: return
    var total = files.sumOf { it.length() }
    for (file in files) {
      if (total <= maxBytes) break
      val len = file.length()
      if (runCatching { file.delete() }.getOrDefault(false)) {
        total -= len
      }
    }
  }

  companion object {
    fun readChunkFully(input: InputStream, buffer: ByteArray): Int {
      var total = 0
      while (total < buffer.size) {
        val read = input.read(buffer, total, buffer.size - total)
        if (read == -1) break
        total += read
      }
      return total
    }

    fun formatFileSize(bytes: Long): String {
      if (bytes <= 0L) return ""
      val mb = bytes / (1024.0 * 1024.0)
      return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
      else String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    }
  }
}
