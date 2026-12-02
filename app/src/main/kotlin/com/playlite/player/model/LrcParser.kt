package com.playlite.player.model

data class LrcLine(
    val timeMs: Long,
    val text: String
)

/**
 * Lightweight parser for synchronized .lrc lyric files (and plain-text fallback).
 * Supports [mm:ss.xx], [mm:ss.xxx], [mm:ss], and multiple timestamps per line.
 */
object LrcParser {

    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun parse(rawText: String): List<LrcLine> {
        if (rawText.isBlank()) return emptyList()
        val timedLines = mutableListOf<LrcLine>()
        val plainFallback = mutableListOf<String>()

        rawText.lineSequence().forEach { originalLine ->
            val trimmed = originalLine.trim()
            if (trimmed.isEmpty()) return@forEach

            val matches = TIMESTAMP_REGEX.findAll(trimmed).toList()
            if (matches.isEmpty()) {
                // Ignore metadata tags like [ti:Title], [ar:Artist], [al:Album]
                if (!(trimmed.startsWith("[") && trimmed.endsWith("]") && trimmed.contains(":"))) {
                    plainFallback.add(trimmed)
                }
                return@forEach
            }

            val lyricText = TIMESTAMP_REGEX.replace(trimmed, "").trim()
            if (lyricText.isEmpty()) return@forEach

            for (match in matches) {
                val minutes = match.groupValues[1].toLongOrNull() ?: continue
                val seconds = match.groupValues[2].toLongOrNull() ?: continue
                val fractionRaw = match.groupValues[3]
                val millis = when (fractionRaw.length) {
                    0 -> 0L
                    1 -> (fractionRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fractionRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fractionRaw.take(3).toLongOrNull() ?: 0L
                }
                val totalMs = minutes * 60_000L + seconds * 1_000L + millis
                timedLines.add(LrcLine(timeMs = totalMs, text = lyricText))
            }
        }

        if (timedLines.isNotEmpty()) {
            return timedLines.sortedBy { it.timeMs }
        }

        return plainFallback.map { LrcLine(timeMs = -1L, text = it) }
    }

    /**
     * Binary search for the active lyric line at [positionMs].
     * Returns -1 if lyrics are unsynced or playback is before the first timestamp.
     */
    fun findActiveIndex(lines: List<LrcLine>, positionMs: Long): Int {
        if (lines.isEmpty() || lines.first().timeMs < 0L) return -1
        var low = 0
        var high = lines.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }
}
