package com.ms.jhaanko.photo

import android.graphics.Bitmap
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** The only file that talks to ML Kit. Everything runs on the phone. */
class PhotoVision {

    /** The biggest face whose eyes were both found. */
    suspend fun findFace(photo: Bitmap): Face? {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .build()
        return try {
            FaceDetection.getClient(options).use { detector ->
                detector.process(InputImage.fromBitmap(photo, 0)).await()
                    .filter { it.getLandmark(FaceLandmark.LEFT_EYE) != null && it.getLandmark(FaceLandmark.RIGHT_EYE) != null }
                    .maxByOrNull { it.boundingBox.width() }
            }
        } catch (e: MlKitException) {
            Log.w(TAG, "Face detection failed", e)
            null
        }
    }

    /**
     * Foreground confidence 0..1 per pixel, or null when the background cannot be removed.
     * Google Play services downloads the model on first use; [onDownloading] is called while waiting.
     */
    suspend fun foregroundMask(photo: Bitmap, onDownloading: () -> Unit): FloatArray? {
        val options = SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build()
        return try {
            SubjectSegmentation.getClient(options).use { segmenter ->
                val image = InputImage.fromBitmap(photo, 0)
                withTimeoutOrNull(DOWNLOAD_TIMEOUT) {
                    var mask: FloatArray? = null
                    var done = false
                    while (!done) {
                        try {
                            mask = segmenter.process(image).await().foregroundConfidenceMask?.let { buffer ->
                                buffer.rewind()
                                FloatArray(photo.width * photo.height).takeIf { buffer.remaining() >= it.size }
                                    ?.also(buffer::get)
                            }
                            done = true
                        } catch (e: MlKitException) {
                            if (e.errorCode != MlKitException.UNAVAILABLE) throw e
                            onDownloading()
                            delay(RETRY_DELAY)
                        }
                    }
                    mask
                }
            }
        } catch (e: MlKitException) {
            Log.w(TAG, "Background removal failed", e)
            null
        }
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { continuation.resume(it) }
        addOnFailureListener { continuation.resumeWithException(it) }
    }

    private companion object {
        const val TAG = "PhotoVision"
        val RETRY_DELAY = 2.seconds
        val DOWNLOAD_TIMEOUT = 60.seconds
    }
}
