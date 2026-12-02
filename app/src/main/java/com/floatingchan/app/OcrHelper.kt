package com.floatingchan.app

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** OCR offline memakai ML Kit Text Recognition (model Latin ter-bundle). */
object OcrHelper {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    fun recognize(bitmap: Bitmap, callback: (String?) -> Unit) {
        try {
            recognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { callback(it.text) }
                .addOnFailureListener { callback(null) }
        } catch (e: Exception) {
            callback(null)
        }
    }
}
