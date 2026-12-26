package dev.autumn852.kit.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import android.util.LruCache
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream

/**
 * Photo handling sized for 3 to 4 GB phones: never decode a full-resolution camera image. We read the
 * size first, decode at a power-of-two reduction, then scale to at most 1024 px and save a JPEG. That
 * same small file is what's sent to Claude and what's shown in the app.
 */
object Photos {
    private const val MAX_SIDE = 1024
    private const val THUMB_SIDE = 240

    private val thumbs = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** A fresh file and content Uri for the camera app to write into. */
    fun newCaptureTarget(context: Context): Pair<File, Uri> {
        val dir = File(context.cacheDir, "capture").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "meal_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        return file to uri
    }

    private const val TAG = "KitPhoto"

    /** Blocking. Copies any picked or captured photo into app storage as a small, upright JPEG. */
    fun importPhoto(context: Context, source: Uri): File? = try {
        importOrThrow(context, source)
    } catch (e: OutOfMemoryError) {
        Log.e(TAG, "Out of memory importing $source", e)
        null
    } catch (e: Exception) {
        Log.e(TAG, "Couldn't import $source", e)
        null
    }

    private fun importOrThrow(context: Context, source: Uri): File? {
        val resolver = context.contentResolver
        // Reading only the size: decodeStream returns null here by design, the size lands in `bounds`.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val opened = resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds); true }
        if (opened == null) {
            Log.e(TAG, "No input stream for $source")
            return null
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            Log.e(TAG, "Not an image we can read: $source (${bounds.outMimeType})")
            return null
        }

        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, opts) }
        if (decoded == null) {
            Log.e(TAG, "Decode failed for $source (${bounds.outMimeType}, ${bounds.outWidth}x${bounds.outHeight})")
            return null
        }

        // A photo with odd or missing EXIF is still a fine photo, so this never fails the import.
        val rotation = runCatching {
            resolver.openInputStream(source)?.use { stream ->
                when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }
        }.onFailure { Log.w(TAG, "Couldn't read EXIF for $source", it) }.getOrNull() ?: 0f

        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height))
        val matrix = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            if (rotation != 0f) postRotate(rotation)
        }
        val finalBitmap = if (scale < 1f || rotation != 0f) {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else decoded

        val dir = File(context.filesDir, "meals").apply { mkdirs() }
        val out = File(dir, "meal_${System.currentTimeMillis()}.jpg")
        FileOutputStream(out).use { finalBitmap.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        finalBitmap.recycle()
        return out
    }

    /** Blocking. A small, cached bitmap for lists. */
    fun thumbnail(path: String): Bitmap? {
        thumbs.get(path)?.let { return it }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= THUMB_SIDE) sample *= 2
        val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        thumbs.put(path, bmp)
        return bmp
    }

    fun delete(path: String?) {
        if (path == null) return
        thumbs.remove(path)
        File(path).delete()
    }
}
