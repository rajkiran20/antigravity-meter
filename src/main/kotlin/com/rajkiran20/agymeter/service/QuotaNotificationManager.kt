package com.rajkiran20.agymeter.service

import com.rajkiran20.agymeter.model.IstTimeFormatter
import com.rajkiran20.agymeter.model.QuotaBucket
import com.rajkiran20.agymeter.model.QuotaBucketId
import com.rajkiran20.agymeter.model.QuotaSnapshot
import com.rajkiran20.agymeter.settings.QuotaSettingsState
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType

data class ThresholdAlert(
    val bucket: QuotaBucket,
    val threshold: Int,
    val remainingPercent: Int,
    val isCritical: Boolean
)

class QuotaNotificationManager(
    private val settingsStateProvider: () -> QuotaSettingsState.State = { QuotaSettingsState.getInstance().state },
    private val notifier: (ThresholdAlert) -> Unit = ::showIdeNotification
) {
    companion object {
        val THRESHOLDS = listOf(20, 10, 5)
        private const val NOTIFICATION_GROUP_ID = "Antigravity Meter"

        private fun showIdeNotification(alert: ThresholdAlert) {
            val group = NotificationGroupManager.getInstance().getNotificationGroup(NOTIFICATION_GROUP_ID) ?: return
            val resetText = IstTimeFormatter.formatResetWithCountdown(alert.bucket.resetAtEpochMs)
            val title = if (alert.isCritical) {
                "Critical: ${alert.bucket.id.displayName} Quota at ${alert.remainingPercent}%"
            } else {
                "Low Quota: ${alert.bucket.id.displayName} at ${alert.remainingPercent}%"
            }
            val content = "Remaining quota dropped to ${alert.remainingPercent}% (≤ ${alert.threshold}% threshold). Resets $resetText."
            val type = if (alert.isCritical) NotificationType.ERROR else NotificationType.WARNING
            group.createNotification(title, content, type).notify(null)
        }
    }

    fun evaluate(snapshot: QuotaSnapshot): List<ThresholdAlert> {
        val state = settingsStateProvider()
        if (!state.notificationsEnabled) return emptyList()

        val alertsToFire = mutableListOf<ThresholdAlert>()

        for (id in QuotaBucketId.entries) {
            val bucket = snapshot.buckets[id] ?: continue
            val remaining = bucket.remainingPercent ?: continue
            val cycleKey = bucket.resetAtEpochMs ?: 0L
            val record = state.firedAlerts.getOrPut(id.name) {
                QuotaSettingsState.FiredAlertRecord(resetEpochMs = cycleKey)
            }

            if ((cycleKey != 0L && record.resetEpochMs != cycleKey) || remaining > THRESHOLDS.first()) {
                record.resetEpochMs = cycleKey
                record.firedThresholds.clear()
            }

            val newlyCrossed = THRESHOLDS.filter { threshold ->
                remaining <= threshold && threshold !in record.firedThresholds
            }

            if (newlyCrossed.isNotEmpty()) {
                record.firedThresholds.addAll(newlyCrossed)
                val mostSevere = newlyCrossed.min()
                val alert = ThresholdAlert(
                    bucket = bucket,
                    threshold = mostSevere,
                    remainingPercent = remaining,
                    isCritical = mostSevere <= 5
                )
                alertsToFire += alert
                notifier(alert)
            }
        }

        return alertsToFire
    }
}
