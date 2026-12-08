package com.aibokey.keyboard.screen

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Runs the bundled ML Kit models on rendered text; no network and no screen capture involved. */
@RunWith(AndroidJUnit4::class)
class MlKitOcrEngineTest {

    private val engine = MlKitOcrEngine()

    private fun render(vararg lines: Pair<String, Float>): Bitmap {
        val bitmap = Bitmap.createBitmap(1080, 1200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 64f
            typeface = Typeface.DEFAULT
        }
        for ((text, y) in lines) canvas.drawText(text, 60f, y, paint)
        return bitmap
    }

    private fun normalized(blocks: List<OcrBlock>) = blocks.joinToString(" ") { it.text }.lowercase().replace(Regex("\\s+"), " ")

    @Test
    fun latinTextIsRecognizedInReadingOrder() = runBlocking {
        val bitmap = render("Good morning" to 200f, "See you tomorrow" to 600f)

        val blocks = engine.recognize(bitmap, OcrScript.LATIN)
        val text = normalized(blocks)
        assertTrue("OCR output: $text", "good morning" in text)
        assertTrue("OCR output: $text", "see you tomorrow" in text)

        val segments = ScreenSegmentBuilder.build(blocks).segments
        assertEquals(2, segments.size)
        assertTrue(segments[0].text.lowercase().startsWith("good"))
        assertTrue(segments[1].text.lowercase().startsWith("see"))
    }

    @Test
    fun japaneseModelReadsJapanese() = runBlocking {
        val blocks = engine.recognize(render("ありがとう" to 300f), OcrScript.JAPANESE)
        val text = normalized(blocks)
        assertTrue("OCR output: $text", "ありがとう" in text)
    }

    @Test
    fun blankImageYieldsNoText() = runBlocking {
        val blocks = engine.recognize(render(), OcrScript.LATIN)
        assertTrue(ScreenSegmentBuilder.build(blocks).segments.isEmpty())
    }
}
