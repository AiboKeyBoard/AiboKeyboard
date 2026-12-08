package com.aibokey.keyboard.screen

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Scripts the bundled ML Kit models can read. The CJK and Devanagari models also read Latin text. There is no
 * Sinhala, Tamil, Arabic, Thai or Cyrillic model.
 */
enum class OcrScript { LATIN, JAPANESE, KOREAN, CHINESE, DEVANAGARI }

/** On-device OCR. Images never leave the device. */
interface OcrEngine {
    suspend fun recognize(bitmap: Bitmap, script: OcrScript): List<OcrBlock>
}

class MlKitOcrEngine : OcrEngine {

    override suspend fun recognize(bitmap: Bitmap, script: OcrScript): List<OcrBlock> {
        val recognizer = recognizerFor(script)
        try {
            val text = suspendCancellableCoroutine { cont ->
                recognizer.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }
            return text.textBlocks.mapNotNull { block ->
                val box = block.boundingBox ?: return@mapNotNull null
                OcrBlock(block.text, box.left, box.top, box.right, box.bottom)
            }
        } finally {
            recognizer.close()
        }
    }

    private fun recognizerFor(script: OcrScript): TextRecognizer = when (script) {
        OcrScript.LATIN -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        OcrScript.JAPANESE -> TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
        OcrScript.KOREAN -> TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
        OcrScript.CHINESE -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        OcrScript.DEVANAGARI -> TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }
}
