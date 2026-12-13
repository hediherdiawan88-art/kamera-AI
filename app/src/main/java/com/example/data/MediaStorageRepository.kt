package com.example.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MediaStorageRepository(private val context: Context) {

    private val resolver: ContentResolver = context.contentResolver

    fun hasEnoughStorage(minBytesRequired: Long = 50L * 1024L * 1024L): Boolean {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            if (stat.totalBytes <= 0L) true else stat.availableBytes > minBytesRequired
        } catch (_: Exception) {
            true
        }
    }

    fun createPhotoOutputUri(extension: String = "jpg", mimeType: String = "image/jpeg"): Uri? {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "LENSA_$timestamp.$extension")
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Lensa")
            }
        }
        return resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
    }

    fun createVideoContentValues(): ContentValues {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "LENSA_VID_$timestamp.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Lensa")
            }
        }
    }

    suspend fun saveBitmapToGallery(
        bitmap: Bitmap,
        isPngTransparent: Boolean = false,
        externalTargetUri: Uri? = null,
        quality: Int = 95
    ): Uri? = withContext(Dispatchers.IO) {
        val targetUri = externalTargetUri ?: createPhotoOutputUri(
            extension = if (isPngTransparent) "png" else "jpg",
            mimeType = if (isPngTransparent) "image/png" else "image/jpeg"
        ) ?: return@withContext null

        val format = if (isPngTransparent) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val saved = resolver.openOutputStream(targetUri)?.use { out ->
            bitmap.compress(format, quality, out)
        } ?: false

        if (!saved) return@withContext null

        if (!isPngTransparent && externalTargetUri == null) {
            stripGpsMetadata(targetUri)
        }
        targetUri
    }

    suspend fun saveVideoFileToGallery(
        sourceFile: File,
        externalTargetUri: Uri? = null
    ): Uri? = withContext(Dispatchers.IO) {
        if (!sourceFile.exists()) return@withContext null
        val targetUri = externalTargetUri ?: resolver.insert(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            createVideoContentValues()
        ) ?: return@withContext null

        resolver.openOutputStream(targetUri)?.use { out ->
            FileInputStream(sourceFile).use { input ->
                input.copyTo(out)
            }
        } ?: return@withContext null

        targetUri
    }

    suspend fun stripGpsMetadata(uri: Uri) = withContext(Dispatchers.IO) {
        runCatching {
            resolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                val exif = ExifInterface(pfd.fileDescriptor)
                exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, null)
                exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, null)
                exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, null)
                exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, null)
                exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE, null)
                exif.setAttribute(ExifInterface.TAG_GPS_TIMESTAMP, null)
                exif.setAttribute(ExifInterface.TAG_GPS_DATESTAMP, null)
                exif.saveAttributes()
            }
        }
    }

    suspend fun loadBitmapFromUri(uri: Uri, maxEdge: Int = 2048): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }

            val longest = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            var sampleSize = 1
            while (longest / sampleSize > maxEdge) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val rawBitmap = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return@withContext null

            val orientation = resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL

            rotateBitmapByExif(rawBitmap, orientation)
        }.getOrNull()
    }

    private fun rotateBitmapByExif(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) bitmap.recycle()
        return rotated
    }
}
