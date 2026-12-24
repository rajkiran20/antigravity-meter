package com.rajkiran20.agymeter.service

import com.rajkiran20.agymeter.model.ProviderGroup
import com.rajkiran20.agymeter.model.QuotaBucket
import com.rajkiran20.agymeter.model.QuotaBucketId
import com.rajkiran20.agymeter.model.QuotaSnapshot
import com.rajkiran20.agymeter.model.QuotaWindow
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.time.Instant
import java.time.OffsetDateTime

object AgyQuotaParser {

    fun parse(rawOutput: String, fetchedAtEpochMs: Long = System.currentTimeMillis()): QuotaSnapshot {
        val jsonText = extractJsonPayload(rawOutput)
            ?: throw IllegalArgumentException("CLI output did not contain a valid JSON object.")

        val root = JsonParser.parseString(jsonText).asJsonObject
        val buckets = mutableMapOf<QuotaBucketId, QuotaBucket>()

        val groupsArray = findGroupsArray(root)
        if (groupsArray != null) {
            parseGroupsArray(groupsArray, buckets)
        } else {
            parseLegacyClientModelConfigs(root, buckets)
        }

        if (buckets.isEmpty()) {
            throw IllegalArgumentException(
                "No recognized Gemini or Claude/OpenAI quota buckets found in agy output."
            )
        }

        return QuotaSnapshot(
            buckets = buckets.toMap(),
            fetchedAtEpochMs = fetchedAtEpochMs,
            rawJson = jsonText
        )
    }

    internal fun extractJsonPayload(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        return trimmed.substring(start, end + 1)
    }

    private fun findGroupsArray(root: JsonObject): JsonArray? {
        root.obj("command")?.obj("data")?.arr("groups")?.let { return it }
        root.obj("data")?.arr("groups")?.let { return it }
        root.arr("groups")?.let { return it }
        root.obj("usage")?.arr("groups")?.let { return it }
        return null
    }

    private fun parseGroupsArray(groups: JsonArray, out: MutableMap<QuotaBucketId, QuotaBucket>) {
        for (groupEl in groups) {
            val groupObj = groupEl.asObjOrNull() ?: continue
            val groupName = groupObj.str("name", "label", "title", "id", "group").orEmpty()
            val groupBuckets = groupObj.arr("buckets", "limits", "windows") ?: continue

            for (bucketEl in groupBuckets) {
                val bucketObj = bucketEl.asObjOrNull() ?: continue
                val bucketIdStr = bucketObj.str("id", "name", "label").orEmpty()
                val windowStr = bucketObj.str("window", "kind", "cadence", "period", "duration").orEmpty()

                val provider = classifyProvider("$groupName $bucketIdStr") ?: continue
                val window = classifyWindow("$windowStr $bucketIdStr") ?: continue
                val key = toBucketId(provider, window)

                val fraction = extractRemainingFraction(bucketObj)
                val resetMs = extractResetEpochMs(bucketObj)
                val availableFlag = bucketObj.bool("available") ?: (fraction != null)

                val existing = out[key]
                val candidate = QuotaBucket(
                    id = key,
                    remainingFraction = fraction,
                    resetAtEpochMs = resetMs,
                    available = availableFlag
                )
                if (existing == null || shouldReplace(existing, candidate)) {
                    out[key] = candidate
                }
            }
        }
    }

    private fun parseLegacyClientModelConfigs(root: JsonObject, out: MutableMap<QuotaBucketId, QuotaBucket>) {
        val configs = root.obj("userStatus")
            ?.obj("cascadeModelConfigData")
            ?.arr("clientModelConfigs")
            ?: return

        for (el in configs) {
            val cfg = el.asObjOrNull() ?: continue
            val label = cfg.str("label", "modelOrAlias", "model").orEmpty()
            val quotaInfo = cfg.obj("quotaInfo") ?: continue
            val provider = classifyProvider(label) ?: continue
            val fraction = extractRemainingFraction(quotaInfo)
            val resetMs = extractResetEpochMs(quotaInfo)

            val key = toBucketId(provider, QuotaWindow.FIVE_HOUR)
            val candidate = QuotaBucket(key, fraction, resetMs, available = fraction != null)
            val existing = out[key]
            if (existing == null || shouldReplace(existing, candidate)) {
                out[key] = candidate
            }
        }
    }

    private fun shouldReplace(existing: QuotaBucket, candidate: QuotaBucket): Boolean {
        val exFrac = existing.remainingFraction
        val candFrac = candidate.remainingFraction
        if (exFrac == null && candFrac != null) return true
        if (exFrac != null && candFrac == null) return false
        if (exFrac != null && candFrac != null) return candFrac < exFrac
        return existing.resetAtEpochMs == null && candidate.resetAtEpochMs != null
    }

    private fun classifyProvider(text: String): ProviderGroup? {
        val lower = text.lowercase()
        return when {
            lower.contains("gemini") -> ProviderGroup.GEMINI
            lower.contains("claude") || lower.contains("openai") || lower.contains("gpt") ||
                lower.contains("third-party") || lower.contains("third_party") || lower.contains("anthropic") ->
                ProviderGroup.CLAUDE_OPENAI
            else -> null
        }
    }

    private fun classifyWindow(text: String): QuotaWindow? {
        val lower = text.lowercase()
        return when {
            lower.contains("week") || lower.contains("7d") || lower.contains("7_day") -> QuotaWindow.WEEKLY
            lower.contains("5h") || lower.contains("5-h") || lower.contains("5_h") ||
                lower.contains("five") || lower.contains("hour") || lower.contains("session") -> QuotaWindow.FIVE_HOUR
            else -> null
        }
    }

    private fun toBucketId(group: ProviderGroup, window: QuotaWindow): QuotaBucketId =
        when (group) {
            ProviderGroup.GEMINI -> if (window == QuotaWindow.FIVE_HOUR) QuotaBucketId.GEMINI_5H else QuotaBucketId.GEMINI_WEEKLY
            ProviderGroup.CLAUDE_OPENAI -> if (window == QuotaWindow.FIVE_HOUR) QuotaBucketId.CLAUDE_OPENAI_5H else QuotaBucketId.CLAUDE_OPENAI_WEEKLY
        }

    private fun extractRemainingFraction(obj: JsonObject): Double? {
        obj.dbl("remaining_fraction", "remainingFraction")?.let { return it.coerceIn(0.0, 1.0) }
        obj.dbl("remaining_percent", "remainingPercent", "remainingPct")?.let { return (it / 100.0).coerceIn(0.0, 1.0) }
        obj.dbl("used_fraction", "usedFraction")?.let { return (1.0 - it).coerceIn(0.0, 1.0) }
        return null
    }

    private fun extractResetEpochMs(obj: JsonObject): Long? {
        val rawStr = obj.str("reset_time", "resetTime", "resetAt", "reset_at", "resetsAt", "resets_at")
        if (!rawStr.isNullOrBlank()) {
            parseTimestamp(rawStr)?.let { return it }
        }
        val rawNum = obj.lng("reset_time_ms", "resetTimeMs", "resetAtMs", "reset_epoch_ms", "reset_time", "resetTime")
        if (rawNum != null && rawNum > 0L) {
            return if (rawNum < 1_000_000_000_000L) rawNum * 1000L else rawNum
        }
        val resetsInSec = obj.lng("resets_in_seconds", "resetsInSeconds")
        if (resetsInSec != null && resetsInSec >= 0L) {
            return System.currentTimeMillis() + resetsInSec * 1000L
        }
        return null
    }

    private fun parseTimestamp(value: String): Long? {
        return try {
            Instant.parse(value).toEpochMilli()
        } catch (_: Exception) {
            try {
                OffsetDateTime.parse(value).toInstant().toEpochMilli()
            } catch (_: Exception) {
                value.toLongOrNull()?.let { if (it < 1_000_000_000_000L) it * 1000L else it }
            }
        }
    }

    private fun JsonElement?.asObjOrNull(): JsonObject? =
        if (this != null && this.isJsonObject) this.asJsonObject else null

    private fun JsonObject.obj(key: String): JsonObject? =
        get(key)?.takeIf { it.isJsonObject }?.asJsonObject

    private fun JsonObject.arr(vararg keys: String): JsonArray? {
        for (k in keys) {
            val el = get(k)
            if (el != null && el.isJsonArray) return el.asJsonArray
        }
        return null
    }

    private fun JsonObject.str(vararg keys: String): String? {
        for (k in keys) {
            val el = get(k)
            if (el != null && el.isJsonPrimitive && el.asJsonPrimitive.isString) {
                return el.asString
            }
        }
        return null
    }

    private fun JsonObject.dbl(vararg keys: String): Double? {
        for (k in keys) {
            val el = get(k)
            if (el != null && el.isJsonPrimitive && el.asJsonPrimitive.isNumber) {
                val v = el.asDouble
                if (v.isFinite()) return v
            }
        }
        return null
    }

    private fun JsonObject.lng(vararg keys: String): Long? {
        for (k in keys) {
            val el = get(k)
            if (el != null && el.isJsonPrimitive && el.asJsonPrimitive.isNumber) {
                return el.asLong
            }
        }
        return null
    }

    private fun JsonObject.bool(key: String): Boolean? {
        val el = get(key)
        return if (el != null && el.isJsonPrimitive && el.asJsonPrimitive.isBoolean) el.asBoolean else null
    }
}
