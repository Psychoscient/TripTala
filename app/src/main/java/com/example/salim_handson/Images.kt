package com.example.salim_handson

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors

class UploadRejected(message: String) : Exception(message)

private const val MAX_SIDE = 1280
private const val QUALITY = 80

private val worker = Executors.newSingleThreadExecutor()
private val main = Handler(Looper.getMainLooper())

fun Context.prepareImage(uri: Uri, onDone: (ByteArray) -> Unit, onFail: (Exception) -> Unit) {
    val resolver = applicationContext.contentResolver
    worker.execute {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: throw UploadRejected("Photo could not be read")
            val orientation = resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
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
            }
            val longSide = maxOf(decoded.width, decoded.height)
            if (longSide > MAX_SIDE) {
                val scale = MAX_SIDE.toFloat() / longSide
                matrix.postScale(scale, scale)
            }
            val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            val out = ByteArrayOutputStream()
            upright.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
            val bytes = out.toByteArray()
            main.post { onDone(bytes) }
        } catch (e: Exception) {
            main.post { onFail(e) }
        } catch (e: OutOfMemoryError) {
            main.post { onFail(UploadRejected("Photo too large to prepare")) }
        }
    }
}

fun Context.uploadImage(bytes: ByteArray, onDone: (String) -> Unit, onFail: (Exception) -> Unit) {
    val cloud = getString(R.string.cloudinary_cloud_name)
    val preset = getString(R.string.cloudinary_upload_preset)
    worker.execute {
        var connection: HttpURLConnection? = null
        try {
            if (cloud.isBlank() || preset.isBlank()) throw UploadRejected("Cloudinary is not set up")
            val boundary = "----TripTala${UUID.randomUUID()}"
            connection = (URL("https://api.cloudinary.com/v1_1/$cloud/image/upload")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15000
                readTimeout = 60000
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            }
            connection.outputStream.use { out ->
                out.write(
                    ("--$boundary\r\nContent-Disposition: form-data; name=\"upload_preset\"\r\n\r\n$preset\r\n" +
                        "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"photo.jpg\"\r\n" +
                        "Content-Type: image/jpeg\r\n\r\n").toByteArray()
                )
                out.write(bytes)
                out.write("\r\n--$boundary--\r\n".toByteArray())
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                Log.w("TripTala", "Cloudinary refused the upload: ${connection.responseCode} $detail")
                throw UploadRejected("Upload refused with ${connection.responseCode}")
            }
            val url = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                .optString("secure_url")
            if (url.isEmpty()) throw UploadRejected("No photo address returned")
            main.post { onDone(url) }
        } catch (e: Exception) {
            main.post { onFail(e) }
        } finally {
            connection?.disconnect()
        }
    }
}
