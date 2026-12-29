package com.example.data

import com.example.model.EditorTextOverlay

data class SrtCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

object SrtParser {
    private val timestampLineRegex = Regex(
        """(\d{1,2}:)?(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}:)?(\d{2}):(\d{2})[,.](\d{1,3})"""
    )
    private val htmlTagRegex = Regex("""<[^>]+>""")

    fun parse(rawContent: String): List<SrtCue> {
        val normalized = rawContent
            .replace("\uFEFF", "")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        if (normalized.isBlank()) return emptyList()

        val blocks = normalized.split(Regex("""\n{2,}"""))
        val cues = mutableListOf<SrtCue>()
        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (lines.isEmpty()) continue
            val firstUpper = lines.first().trim().uppercase()
            if (firstUpper.startsWith("WEBVTT") || firstUpper.startsWith("NOTE")) continue

            val arrowIdx = lines.indexOfFirst { timestampLineRegex.containsMatchIn(it) }
            if (arrowIdx < 0) continue

            val match = timestampLineRegex.find(lines[arrowIdx]) ?: continue
            val startMs = parseTimestampParts(
                hoursGroup = match.groupValues[1],
                minutesGroup = match.groupValues[2],
                secondsGroup = match.groupValues[3],
                millisGroup = match.groupValues[4]
            )
            val endMsRaw = parseTimestampParts(
                hoursGroup = match.groupValues[5],
                minutesGroup = match.groupValues[6],
                secondsGroup = match.groupValues[7],
                millisGroup = match.groupValues[8]
            )
            val endMs = endMsRaw.coerceAtLeast(startMs + 250L)

            val rawBody = lines.drop(arrowIdx + 1).joinToString("\n")
            val cleanBody = htmlTagRegex.replace(rawBody, "").trim()
            if (cleanBody.isBlank()) continue

            cues += SrtCue(startMs = startMs, endMs = endMs, text = cleanBody)
        }

        // Sort chronologically and ensure strictly non-overlapping bounds within the same subtitle track
        val sorted = cues.sortedBy { it.startMs }
        val resolved = mutableListOf<SrtCue>()
        for (cue in sorted) {
            val prevEnd = resolved.lastOrNull()?.endMs ?: 0L
            val safeStart = cue.startMs.coerceAtLeast(prevEnd)
            val safeEnd = cue.endMs.coerceAtLeast(safeStart + 250L)
            resolved += cue.copy(startMs = safeStart, endMs = safeEnd)
        }
        return resolved
    }

    fun toOverlays(cues: List<SrtCue>, trackId: String): List<EditorTextOverlay> =
        cues.map { cue ->
            EditorTextOverlay(
                trackId = trackId,
                text = cue.text,
                startMs = cue.startMs,
                endMs = cue.endMs,
                normalizedY = 0.84f,
                fontSizeSp = 18f,
                colorHex = 0xFFFFFFFFL,
                hasBackgroundPill = true,
                pillColorHex = 0xFF08080AL,
                pillOpacity = 0.78f,
                pillCornerRadiusFactor = 0.30f,
                pillPaddingHFactor = 0.55f,
                pillPaddingVFactor = 0.25f,
                isSubtitle = true
            )
        }

    private fun parseTimestampParts(
        hoursGroup: String,
        minutesGroup: String,
        secondsGroup: String,
        millisGroup: String
    ): Long {
        val hours = hoursGroup.trimEnd(':').toLongOrNull() ?: 0L
        val mins = minutesGroup.toLongOrNull() ?: 0L
        val secs = secondsGroup.toLongOrNull() ?: 0L
        val paddedMillis = millisGroup.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        return ((hours * 3600L + mins * 60L + secs) * 1000L) + paddedMillis
    }
}
