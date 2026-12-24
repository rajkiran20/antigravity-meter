package com.rajkiran20.agymeter.service

import com.rajkiran20.agymeter.model.QuotaSnapshot
import com.rajkiran20.agymeter.model.QuotaState
import com.rajkiran20.agymeter.settings.QuotaSettingsState
import com.intellij.openapi.application.ApplicationActivationListener
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.wm.IdeFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Service(Service.Level.APP)
class QuotaPollingService(private val cs: CoroutineScope) {

    private val client = AgyQuotaClient()
    private val notificationManager = QuotaNotificationManager()
    private val fetchMutex = Mutex()

    private val _state = MutableStateFlow<QuotaState>(QuotaState.Loading)
    val state: StateFlow<QuotaState> = _state.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    @Volatile
    private var lastFetchAttemptMs: Long = 0L

    @Volatile
    private var lastSuccessfulFetchMs: Long = 0L

    private var pollingJob: Job? = null
    private var resetTimerJob: Job? = null

    init {
        registerFocusListener()
        startPollingLoop()
    }

    private fun registerFocusListener() {
        val connection = ApplicationManager.getApplication().messageBus.connect(cs)
        connection.subscribe(ApplicationActivationListener.TOPIC, object : ApplicationActivationListener {
            override fun applicationActivated(ideFrame: IdeFrame) {
                val ageMs = System.currentTimeMillis() - lastSuccessfulFetchMs
                if (ageMs >= FOCUS_REFRESH_THRESHOLD_MS) {
                    refreshNow(force = false)
                }
            }
        })
    }

    private fun startPollingLoop() {
        pollingJob?.cancel()
        pollingJob = cs.launch(Dispatchers.IO) {
            performFetch(force = true)

            while (isActive) {
                val intervalMinutes = QuotaSettingsState.getInstance().state.pollIntervalMinutes.coerceIn(5, 60)
                val waitMs = if (_state.value is QuotaState.Error) {
                    ERROR_BACKOFF_MS
                } else {
                    intervalMinutes * 60_000L
                }
                delay(waitMs)
                performFetch(force = false)
            }
        }
    }

    fun onSettingsChanged() {
        startPollingLoop()
    }

    fun refreshNow(force: Boolean = true) {
        cs.launch(Dispatchers.IO) {
            performFetch(force = force)
        }
    }

    private suspend fun performFetch(force: Boolean) {
        fetchMutex.withLock {
            val now = System.currentTimeMillis()
            if (!force && (now - lastFetchAttemptMs) < CLICK_DEBOUNCE_MS) {
                return
            }
            lastFetchAttemptMs = now
            _isRefreshing.value = true

            try {
                val previousSnapshot = currentSnapshot()
                val customPath = QuotaSettingsState.getInstance().state.customAgyPath
                val result = client.fetchQuota(customPath)

                result.onSuccess { snapshot ->
                    lastSuccessfulFetchMs = System.currentTimeMillis()
                    _state.value = QuotaState.Loaded(snapshot)
                    notificationManager.evaluate(snapshot)
                    scheduleResetBoundaryRefresh(snapshot)
                }.onFailure { error ->
                    _state.value = QuotaState.Error(
                        message = error.message ?: "Unable to retrieve Antigravity quota.",
                        detail = error.cause?.message,
                        lastSnapshot = previousSnapshot
                    )
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private fun scheduleResetBoundaryRefresh(snapshot: QuotaSnapshot) {
        resetTimerJob?.cancel()
        val now = System.currentTimeMillis()
        val earliestReset = snapshot.earliestUpcomingResetEpochMs(now) ?: return
        val delayMs = (earliestReset - now) + RESET_BOUNDARY_BUFFER_MS
        val pollIntervalMs = QuotaSettingsState.getInstance().state.pollIntervalMinutes * 60_000L

        if (delayMs in 1_000L..pollIntervalMs) {
            resetTimerJob = cs.launch(Dispatchers.IO) {
                delay(delayMs)
                performFetch(force = true)
            }
        }
    }

    private fun currentSnapshot(): QuotaSnapshot? =
        when (val st = _state.value) {
            is QuotaState.Loaded -> st.snapshot
            is QuotaState.Error -> st.lastSnapshot
            is QuotaState.Loading -> null
        }

    companion object {
        private const val FOCUS_REFRESH_THRESHOLD_MS = 60_000L
        private const val CLICK_DEBOUNCE_MS = 8_000L
        private const val ERROR_BACKOFF_MS = 5 * 60_000L
        private const val RESET_BOUNDARY_BUFFER_MS = 5_000L

        fun getInstance(): QuotaPollingService =
            ApplicationManager.getApplication().getService(QuotaPollingService::class.java)
    }
}
