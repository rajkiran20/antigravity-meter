package com.rajkiran20.agymeter.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage

@Service(Service.Level.APP)
@State(
    name = "AntigravityMeterSettings",
    storages = [Storage("antigravity-meter.xml")]
)
class QuotaSettingsState : PersistentStateComponent<QuotaSettingsState.State> {

    data class FiredAlertRecord(
        var resetEpochMs: Long = 0L,
        var firedThresholds: MutableList<Int> = mutableListOf()
    )

    data class State(
        var pollIntervalMinutes: Int = 15,
        var customAgyPath: String = "",
        var notificationsEnabled: Boolean = true,
        var firedAlerts: MutableMap<String, FiredAlertRecord> = mutableMapOf()
    )

    private var currentState = State()

    override fun getState(): State = currentState

    override fun loadState(state: State) {
        currentState = state
    }

    companion object {
        fun getInstance(): QuotaSettingsState =
            ApplicationManager.getApplication().getService(QuotaSettingsState::class.java)
    }
}
