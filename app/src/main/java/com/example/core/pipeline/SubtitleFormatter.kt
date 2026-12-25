package com.example.core.pipeline

import com.example.core.model.TranscriptSegment
import java.util.LinkedHashMap

/**
 * Core subtitle engine guaranteeing:
 * 1) Strict maximum of 2 visible lines in the floating overlay.
 * 2) ZERO ellipsis ("...") truncation — slides a clean window showing the newest 2 complete lines.
 * 3) Preserves chronological order between line 1 and line 2.
 * 4) Prevents flicker/jitter and suppresses duplicate sentences.
 */
object SubtitleFormatter {

    /**
     * Estimates maximum characters per line from container width (dp) and font size (sp).
     * Arabic glyphs average ~0.58 * fontSize in width at comfortable readability.
     */
    fun estimateMaxCharsPerLine(widthDp: Int, fontSizeSp: Float): Int {
        val usableWidth = (widthDp - 28).coerceAtLeast(100).toFloat()
        val avgGlyphWidth = (fontSizeSp * 0.56f).coerceAtLeast(7f)
        return (usableWidth / avgGlyphWidth).toInt().coerceIn(14, 72)
    }

    /**
     * Wraps text cleanly by word boundaries and returns AT MOST the newest 2 lines.
     * NEVER outputs "..." or ellipsis characters!
     */
    fun formatTwoLines(
        text: String,
        maxCharsPerLine: Int
    ): Pair<String, String> {
        val sanitized = text
            .replace("...", " ")
            .replace("…", " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (sanitized.isEmpty()) return "" to ""

        val safeLimit = maxCharsPerLine.coerceAtLeast(10)
        val lines = mutableListOf<String>()
        val words = sanitized.split(" ")
        val current = StringBuilder()

        for (word in words) {
            if (current.isEmpty()) {
                if (word.length <= safeLimit) {
                    current.append(word)
                } else {
                    // Hard-split unusually long single token without ellipsis
                    var start = 0
                    while (start < word.length) {
                        val end = (start + safeLimit).coerceAtMost(word.length)
                        lines.add(word.substring(start, end))
                        start = end
                    }
                }
            } else if (current.length + 1 + word.length <= safeLimit) {
                current.append(' ').append(word)
            } else {
                lines.add(current.toString())
                current.clear()
                if (word.length <= safeLimit) {
                    current.append(word)
                } else {
                    var start = 0
                    while (start < word.length) {
                        val end = (start + safeLimit).coerceAtMost(word.length)
                        lines.add(word.substring(start, end))
                        start = end
                    }
                }
            }
        }
        if (current.isNotEmpty()) {
            lines.add(current.toString())
        }

        return when (lines.size) {
            0 -> "" to ""
            1 -> lines[0] to ""
            else -> lines[lines.size - 2] to lines[lines.size - 1]
        }
    }

    /**
     * Builds the strict 2-line display from the latest ordered transcript segments.
     */
    fun formatFromSegments(
        segments: List<TranscriptSegment>,
        maxCharsPerLine: Int,
        includeEventTags: Boolean
    ): Pair<String, String> {
        if (segments.isEmpty()) return "" to ""
        val latest = segments.sortedBy { it.sequenceId }.takeLast(2)
        val combined = latest.joinToString(" ") { seg ->
            val tag = if (includeEventTags && seg.eventTag != null && seg.eventTag.name != "SPEECH" && seg.eventTag.name != "SILENCE") {
                "[${seg.eventTag.labelAr}] "
            } else {
                ""
            }
            val spk = if (!seg.speakerLabel.isNullOrBlank()) "${seg.speakerLabel}: " else ""
            "$tag$spk${seg.translatedText}".trim()
        }.trim()
        return formatTwoLines(combined, maxCharsPerLine)
    }
}

/**
 * Prevents repeated subtitle lines and duplicate dubbing triggers within a sliding time window.
 */
class DuplicateDetector(
    private val windowMs: Long = 3500L,
    private val maxEntries: Int = 64
) {
    private val seen = LinkedHashMap<String, Long>(maxEntries, 0.75f, true)

    @Synchronized
    fun isDuplicate(text: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val norm = normalize(text)
        if (norm.isEmpty()) return true
        // Purge expired
        val iter = seen.entries.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            if (nowMs - e.value > windowMs) {
                iter.remove()
            }
        }
        val prevTime = seen[norm]
        if (prevTime != null && (nowMs - prevTime) <= windowMs) {
            return true
        }
        seen[norm] = nowMs
        while (seen.size > maxEntries) {
            val eldest = seen.entries.firstOrNull()?.key ?: break
            seen.remove(eldest)
        }
        return false
    }

    @Synchronized
    fun clear() {
        seen.clear()
    }

    private fun normalize(text: String): String =
        text.lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
}
