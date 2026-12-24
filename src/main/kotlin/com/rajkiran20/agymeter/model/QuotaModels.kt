package com.rajkiran20.agymeter.model

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

enum class ProviderGroup(val displayName: String) {
    GEMINI("Gemini"),
    CLAUDE_OPENAI("Claude / OpenAI")
}

enum class QuotaWindow(val displayName: String) {
    FIVE_HOUR("5-Hour Quota"),
    WEEKLY("Weekly Quota")
}

enum class QuotaBucketId(
    val group: ProviderGroup,
    val window: QuotaWindow,
    val displayName: String,
    val shortCode: String
) {
    GEMINI_5H(ProviderGroup.GEMINI, QuotaWindow.FIVE_HOUR, "Gemini 5-Hour", "G 5h"),
    GEMINI_WEEKLY(ProviderGroup.GEMINI, QuotaWindow.WEEKLY, "Gemini Weekly", "G Wk"),
    CLAUDE_OPENAI_5H(ProviderGroup.CLAUDE_OPENAI, QuotaWindow.FIVE_HOUR, "Claude/OpenAI 5-Hour", "C/O 5h"),
    CLAUDE_OPENAI_WEEKLY(ProviderGroup.CLAUDE_OPENAI, QuotaWindow.WEEKLY, "Claude/OpenAI Weekly", "C/O Wk")
}

data class QuotaBucket(
    val id: QuotaBucketId,
    val remainingFraction: Double?,
    val resetAtEpochMs: Long?,
    val available: Boolean = true
) {
    val remainingPercent: Int?
        get() = remainingFraction?.let { (it.coerceIn(0.0, 1.0) * 100.0).roundToInt() }
}

data class QuotaSnapshot(
    val buckets: Map<QuotaBucketId, QuotaBucket>,
    val fetchedAtEpochMs: Long,
    val rawJson: String
) {
    fun bucket(id: QuotaBucketId): QuotaBucket =
        buckets[id] ?: QuotaBucket(id = id, remainingFraction = null, resetAtEpochMs = null, available = false)

    fun lowestKnownBucket(): QuotaBucket? =
        QuotaBucketId.entries
            .mapNotNull { buckets[it] }
            .filter { it.remainingPercent != null }
            .minByOrNull { it.remainingPercent!! }

    fun earliestUpcomingResetEpochMs(nowMs: Long = System.currentTimeMillis()): Long? =
        buckets.values
            .mapNotNull { it.resetAtEpochMs }
            .filter { it > nowMs }
            .minOrNull()
}

sealed interface QuotaState {
    data object Loading : QuotaState
    data class Loaded(val snapshot: QuotaSnapshot) : QuotaState
    data class Error(
        val message: String,
        val detail: String? = null,
        val lastSnapshot: QuotaSnapshot? = null
    ) : QuotaState
}

object IstTimeFormatter {
    val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")

    private val resetFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd MMM, hh:mm a 'IST'", Locale.ENGLISH).withZone(IST_ZONE)

    private val updatedFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("hh:mm:ss a 'IST'", Locale.ENGLISH).withZone(IST_ZONE)

    fun formatResetTime(epochMs: Long?): String {
        if (epochMs == null) return "Reset time unavailable"
        return resetFormatter.format(Instant.ofEpochMilli(epochMs))
    }

    fun formatCountdown(epochMs: Long?, nowMs: Long = System.currentTimeMillis()): String {
        if (epochMs == null) return ""
        val diffSeconds = (epochMs - nowMs) / 1000L
        if (diffSeconds <= 0L) return "resetting soon"

        val totalMinutes = (diffSeconds + 59L) / 60L
        val days = totalMinutes / (24L * 60L)
        val hours = (totalMinutes % (24L * 60L)) / 60L
        val minutes = totalMinutes % 60L

        return buildString {
            append("in ")
            if (days > 0L) append("${days}d ")
            if (hours > 0L || days > 0L) append("${hours}h ")
            append("${minutes}m")
        }
    }

    fun formatResetWithCountdown(epochMs: Long?, nowMs: Long = System.currentTimeMillis()): String {
        if (epochMs == null) return "Reset time unavailable"
        val formatted = formatResetTime(epochMs)
        val countdown = formatCountdown(epochMs, nowMs)
        return if (countdown.isNotEmpty()) "$formatted ($countdown)" else formatted
    }

    fun formatLastUpdated(epochMs: Long): String =
        updatedFormatter.format(Instant.ofEpochMilli(epochMs))
}
