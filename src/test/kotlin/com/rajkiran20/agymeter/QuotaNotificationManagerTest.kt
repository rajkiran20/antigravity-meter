package com.rajkiran20.agymeter

import com.rajkiran20.agymeter.model.QuotaBucket
import com.rajkiran20.agymeter.model.QuotaBucketId
import com.rajkiran20.agymeter.model.QuotaSnapshot
import com.rajkiran20.agymeter.service.QuotaNotificationManager
import com.rajkiran20.agymeter.service.ThresholdAlert
import com.rajkiran20.agymeter.settings.QuotaSettingsState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class QuotaNotificationManagerTest {

    private fun snapshotWith(percent: Int, resetMs: Long): QuotaSnapshot = QuotaSnapshot(
        buckets = mapOf(
            QuotaBucketId.GEMINI_5H to QuotaBucket(
                id = QuotaBucketId.GEMINI_5H,
                remainingFraction = percent / 100.0,
                resetAtEpochMs = resetMs
            )
        ),
        fetchedAtEpochMs = 1_000L,
        rawJson = "{}"
    )

    @Test
    fun `fires once per threshold per cycle and deduplicates threshold jumps`() {
        val state = QuotaSettingsState.State()
        val fired = mutableListOf<ThresholdAlert>()
        val manager = QuotaNotificationManager(settingsStateProvider = { state }, notifier = { fired += it })

        assertTrue(manager.evaluate(snapshotWith(24, resetMs = 10_000L)).isEmpty())

        val firstDrop = manager.evaluate(snapshotWith(8, resetMs = 10_000L))
        assertEquals(1, firstDrop.size)
        assertEquals(10, firstDrop.first().threshold)
        assertFalse(firstDrop.first().isCritical)

        assertTrue(manager.evaluate(snapshotWith(7, resetMs = 10_000L)).isEmpty())

        val criticalDrop = manager.evaluate(snapshotWith(5, resetMs = 10_000L))
        assertEquals(1, criticalDrop.size)
        assertEquals(5, criticalDrop.first().threshold)
        assertTrue(criticalDrop.first().isCritical)

        val nextCycle = manager.evaluate(snapshotWith(19, resetMs = 20_000L))
        assertEquals(1, nextCycle.size)
        assertEquals(20, nextCycle.first().threshold)
    }
}
