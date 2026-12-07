package com.fb.adfree.engine

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.webkit.WebView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Real-time On-Device AI Video Subtitle OCR Engine.
 *
 * Captures the live playing video frame region via Android `PixelCopy` (works across cross-origin
 * `fbcdn.net` video surfaces with zero screen-recording permission), recognizes burned-in foreign
 * subtitles (English/Latin, Japanese, Korean, CJK) via Play Services ML Kit, filters Facebook UI
 * chrome, and translates into the user's selected app language.
 */
class VideoFrameAiSubtitleEngine {

    private val latinRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val japaneseRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
    }
    private val koreanRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
    }

    private var lastRecognizedRaw: String = ""

    fun resetSession() {
        lastRecognizedRaw = ""
    }

    suspend fun captureAndTranslateVideoFrame(
        activity: Activity,
        webView: WebView,
        targetLang: String
    ): Pair<String, String>? {
        val bitmap = captureVideoCropBitmap(activity, webView) ?: return null
        return try {
            val rawText = recognizeSubtitleLines(bitmap)
            if (rawText.isBlank()) return null
            if (rawText.equals(lastRecognizedRaw, ignoreCase = true)) return null
            if (!needsTranslationForTarget(rawText, targetLang)) return null

            val translated = withContext(Dispatchers.IO) {
                FacebookTranslatorHelper.translateToLanguage(rawText, targetLang)
            } ?: return null

            lastRecognizedRaw = rawText
            rawText to translated
        } finally {
            runCatching { bitmap.recycle() }
        }
    }

    private suspend fun captureVideoCropBitmap(activity: Activity, webView: WebView): Bitmap? =
        withContext(Dispatchers.Main) {
            val window = activity.window ?: return@withContext null
            val w = webView.width
            val h = webView.height
            if (w < 180 || h < 240) return@withContext null

            val loc = IntArray(2)
            webView.getLocationInWindow(loc)
            // Crop middle-to-lower video area (22%..78% height, 4%..84% width) to capture burned-in
            // subtitles while excluding top Reels header, right Like/Comment/Share buttons, and bottom caption!
            val cropLeft = (loc[0] + (w * 0.04f).toInt()).coerceAtLeast(0)
            val cropTop = (loc[1] + (h * 0.22f).toInt()).coerceAtLeast(0)
            val cropRight = (loc[0] + (w * 0.84f).toInt()).coerceAtLeast(cropLeft + 64)
            val cropBottom = (loc[1] + (h * 0.78f).toInt()).coerceAtLeast(cropTop + 64)
            val cropW = (cropRight - cropLeft).coerceAtLeast(64)
            val cropH = (cropBottom - cropTop).coerceAtLeast(64)

            val bitmap = runCatching {
                Bitmap.createBitmap(cropW, cropH, Bitmap.Config.ARGB_8888)
            }.getOrNull() ?: return@withContext null

            val rect = Rect(cropLeft, cropTop, cropRight, cropBottom)
            val ok = suspendCancellableCoroutine<Boolean> { cont ->
                try {
                    PixelCopy.request(
                        window,
                        rect,
                        bitmap,
                        { result ->
                            if (cont.isActive) cont.resume(result == PixelCopy.SUCCESS)
                        },
                        Handler(Looper.getMainLooper())
                    )
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(false)
                }
            }
            if (ok) bitmap else {
                runCatching { bitmap.recycle() }
                null
            }
        }

    private suspend fun recognizeSubtitleLines(bitmap: Bitmap): String = withContext(Dispatchers.Default) {
        val image = InputImage.fromBitmap(bitmap, 0)
        // Run Japanese (covers Japanese + Chinese CJK + Latin) first, then Latin fallback for cleaner English spacing
        val jpText = runRecognizerSafely(japaneseRecognizer, image)
        val hasCjkOrKana = jpText.any { ch ->
            ch in '\u3040'..'\u30ff' || ch in '\u3400'..'\u9fff'
        }
        val bestRaw = when {
            hasCjkOrKana -> jpText
            else -> {
                val latinText = runRecognizerSafely(latinRecognizer, image)
                if (latinText.isNotBlank()) {
                    latinText
                } else {
                    runRecognizerSafely(koreanRecognizer, image)
                }
            }
        }
        filterOcrSubtitleText(bestRaw)
    }

    private suspend fun runRecognizerSafely(recognizer: TextRecognizer, image: InputImage): String {
        return suspendCancellableCoroutine { cont ->
            try {
                recognizer.process(image)
                    .addOnSuccessListener { result: Text ->
                        if (cont.isActive) cont.resume(result.text.orEmpty())
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume("")
                    }
            } catch (_: Exception) {
                if (cont.isActive) cont.resume("")
            }
        }
    }

    fun close() {
        runCatching { latinRecognizer.close() }
        runCatching { japaneseRecognizer.close() }
        runCatching { koreanRecognizer.close() }
    }

    companion object {
        private val VI_DIACRITICS_RE =
            Regex("[àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđ]", RegexOption.IGNORE_CASE)
        private val JA_KANA_RE = Regex("[\\u3040-\\u30ff]")
        private val KO_HANGUL_RE = Regex("[\\uac00-\\ud7af]")
        private val CJK_RE = Regex("[\\u3400-\\u9fff]")
        private val NON_LATIN_RE = Regex("[\\u3040-\\u30ff\\u3400-\\u9fff\\uac00-\\ud7af\\u0e00-\\u0e7f\\u0400-\\u04ff\\u0600-\\u06ff]")
        private val NOISE_LINE_RE = Regex(
            "^(?:reels|facebook|theo dõi|đang theo dõi|follow|following|thích|like|bình luận|comment|chia sẻ|share|xem thêm|see more|\\d+[.,]?\\d*[kKmM]?|15\\+|\\d{1,2}:\\d{2})$",
            RegexOption.IGNORE_CASE
        )

        fun filterOcrSubtitleText(raw: String): String {
            if (raw.isBlank()) return ""
            val kept = raw.lines()
                .map { it.replace(Regex("\\s+"), " ").trim() }
                .filter { line ->
                    line.length >= 2 &&
                        !NOISE_LINE_RE.matches(line) &&
                        !line.startsWith("http", ignoreCase = true) &&
                        line.any { it.isLetter() }
                }
                .distinct()
                .take(3)
            val joined = kept.joinToString(" · ").trim()
            return joined.take(260)
        }

        fun needsTranslationForTarget(text: String, targetLang: String): Boolean {
            if (text.isBlank()) return false
            val hasNonLatin = NON_LATIN_RE.containsMatchIn(text)
            if (!hasNonLatin && text.length < 3) return false
            return when (targetLang.lowercase()) {
                "vi" -> !VI_DIACRITICS_RE.containsMatchIn(text) && (hasNonLatin || text.count { it.isLetter() } >= 3)
                "en" -> VI_DIACRITICS_RE.containsMatchIn(text) || hasNonLatin
                "ja" -> !JA_KANA_RE.containsMatchIn(text) && (VI_DIACRITICS_RE.containsMatchIn(text) || hasNonLatin || text.count { it.isLetter() } >= 3)
                "ko" -> !KO_HANGUL_RE.containsMatchIn(text) && (VI_DIACRITICS_RE.containsMatchIn(text) || hasNonLatin || text.count { it.isLetter() } >= 3)
                "zh" -> !(CJK_RE.containsMatchIn(text) && !JA_KANA_RE.containsMatchIn(text) && !KO_HANGUL_RE.containsMatchIn(text))
                else -> hasNonLatin
            }
        }
    }
}
