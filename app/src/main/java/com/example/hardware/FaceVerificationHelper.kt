package com.example.hardware

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.PointF
import android.media.FaceDetector
import android.net.Uri
import android.util.Base64
import android.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class FaceRegistrationResult(
    val success: Boolean,
    val photoPath: String = "",
    val signature: String = "",
    val errorMessage: String = ""
)

data class FaceMatchResult(
    val matched: Boolean,
    val similarityScore: Float = 0f,
    val errorMessage: String = ""
)

object FaceVerificationHelper {

    private const val GRID_SIZE = 16
    private const val MATCH_THRESHOLD = 0.62f

    fun extractFaceAndSaveProfile(
        context: Context,
        empId: String,
        sourceBitmap: Bitmap
    ): FaceRegistrationResult {
        val prepared = prepareEvenRgb565(sourceBitmap, maxDim = 640)
        val faceBox = detectPrimaryFace(prepared)
            ?: return FaceRegistrationResult(
                success = false,
                errorMessage = "No face detected. Ensure clear lighting and look straight at the camera."
            )

        val cropped = cropFaceRegion(prepared, faceBox)
        val signature = computeNormalizedSignature(cropped)

        val facesDir = File(context.filesDir, "faces").apply { mkdirs() }
        val safeName = empId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "staff" }
        val outFile = File(facesDir, "$safeName.jpg")
        val canonicalDir = facesDir.canonicalPath + File.separator
        if (!outFile.canonicalPath.startsWith(canonicalDir)) {
            return FaceRegistrationResult(
                success = false,
                errorMessage = "Invalid employee ID for photo storage."
            )
        }
        FileOutputStream(outFile).use { fos ->
            cropped.compress(Bitmap.CompressFormat.JPEG, 88, fos)
        }

        return FaceRegistrationResult(
            success = true,
            photoPath = outFile.absolutePath,
            signature = signature
        )
    }

    fun verifyFaceAgainstSignature(
        probeBitmap: Bitmap,
        registeredSignature: String
    ): FaceMatchResult {
        if (registeredSignature.isBlank()) {
            return FaceMatchResult(
                matched = false,
                errorMessage = "Registered face signature missing."
            )
        }
        val prepared = prepareEvenRgb565(probeBitmap, maxDim = 640)
        val faceBox = detectPrimaryFace(prepared)
            ?: return FaceMatchResult(
                matched = false,
                errorMessage = "No face detected in camera capture. Please look directly into the camera."
            )

        val cropped = cropFaceRegion(prepared, faceBox)
        val probeSig = computeNormalizedSignature(cropped)
        val similarity = cosineSimilarity(registeredSignature, probeSig)

        return if (similarity >= MATCH_THRESHOLD) {
            FaceMatchResult(matched = true, similarityScore = similarity)
        } else {
            FaceMatchResult(
                matched = false,
                similarityScore = similarity,
                errorMessage = "Face verification failed (score ${(similarity * 100).toInt()}%). Please try again."
            )
        }
    }

    fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap? {
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val exif = ExifInterface(bytes.inputStream())
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            }
            if (!matrix.isIdentity) {
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            } else {
                raw
            }
        } catch (_: Exception) {
            null
        }
    }

    private data class FaceBounds(val left: Int, val top: Int, val right: Int, val bottom: Int)

    private fun prepareEvenRgb565(bitmap: Bitmap, maxDim: Int): Bitmap {
        val scale = min(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height).coerceAtMost(1f)
        var targetW = max(64, (bitmap.width * scale).toInt())
        var targetH = max(64, (bitmap.height * scale).toInt())
        if (targetW % 2 != 0) targetW -= 1
        if (targetH % 2 != 0) targetH -= 1
        val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        return if (scaled.config == Bitmap.Config.RGB_565) {
            scaled
        } else {
            scaled.copy(Bitmap.Config.RGB_565, false)
        }
    }

    private fun detectPrimaryFace(rgb565Bitmap: Bitmap): FaceBounds? {
        val detector = FaceDetector(rgb565Bitmap.width, rgb565Bitmap.height, 1)
        val faces = arrayOfNulls<FaceDetector.Face>(1)
        val count = detector.findFaces(rgb565Bitmap, faces)
        val face = (if (count > 0) faces[0] else null) ?: return null
        if (face.confidence() < 0.3f) return null

        val mid = PointF()
        face.getMidPoint(mid)
        val eyeDist = face.eyesDistance().coerceAtLeast(24f)
        val halfW = (eyeDist * 1.45f).toInt()
        val topH = (eyeDist * 1.25f).toInt()
        val bottomH = (eyeDist * 1.85f).toInt()

        val left = (mid.x - halfW).toInt().coerceIn(0, rgb565Bitmap.width - 2)
        val top = (mid.y - topH).toInt().coerceIn(0, rgb565Bitmap.height - 2)
        val right = (mid.x + halfW).toInt().coerceIn(left + 2, rgb565Bitmap.width)
        val bottom = (mid.y + bottomH).toInt().coerceIn(top + 2, rgb565Bitmap.height)
        return FaceBounds(left, top, right, bottom)
    }

    private fun cropFaceRegion(bitmap: Bitmap, box: FaceBounds): Bitmap {
        return Bitmap.createBitmap(
            bitmap,
            box.left,
            box.top,
            (box.right - box.left).coerceAtLeast(2),
            (box.bottom - box.top).coerceAtLeast(2)
        )
    }

    private fun computeNormalizedSignature(faceBitmap: Bitmap): String {
        val tiny = Bitmap.createScaledBitmap(faceBitmap, GRID_SIZE, GRID_SIZE, true)
        val values = FloatArray(GRID_SIZE * GRID_SIZE)
        var sum = 0f
        for (y in 0 until GRID_SIZE) {
            for (x in 0 until GRID_SIZE) {
                val p = tiny.getPixel(x, y)
                val lum = 0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)
                val idx = y * GRID_SIZE + x
                values[idx] = lum
                sum += lum
            }
        }
        val mean = sum / values.size
        var sqSum = 0f
        for (i in values.indices) {
            values[i] -= mean
            sqSum += values[i] * values[i]
        }
        val norm = sqrt(sqSum).coerceAtLeast(1e-5f)
        val bytes = ByteArray(values.size)
        for (i in values.indices) {
            val scaled = ((values[i] / norm) * 127f).toInt().coerceIn(-127, 127)
            bytes[i] = scaled.toByte()
        }
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun cosineSimilarity(sigA: String, sigB: String): Float {
        return try {
            val a = Base64.decode(sigA, Base64.NO_WRAP)
            val b = Base64.decode(sigB, Base64.NO_WRAP)
            if (a.size != b.size || a.isEmpty()) return 0f
            var dot = 0f
            var magA = 0f
            var magB = 0f
            for (i in a.indices) {
                val va = a[i].toFloat()
                val vb = b[i].toFloat()
                dot += va * vb
                magA += va * va
                magB += vb * vb
            }
            val denom = sqrt(magA) * sqrt(magB)
            if (denom <= 1e-5f) 0f else (dot / denom).coerceIn(-1f, 1f)
        } catch (_: Exception) {
            0f
        }
    }
}
