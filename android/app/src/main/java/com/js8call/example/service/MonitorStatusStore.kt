package com.js8call.example.service

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.preference.PreferenceManager
import com.js8call.example.model.EngineState
import com.js8call.example.model.MonitorStatus

internal class MonitorNotice(val message: String, val showOutsideMonitor: Boolean)

/** The UI can read the latest status even when the service has already stopped. */
internal class MonitorStatusStore(initialStatus: MonitorStatus = MonitorStatus()) {
    private val _status = MutableLiveData(initialStatus)
    val status: LiveData<MonitorStatus> = _status
    val current: MonitorStatus get() = checkNotNull(_status.value)

    private val _notice = MutableLiveData<MonitorNotice?>(null)
    val notice: LiveData<MonitorNotice?> = _notice

    // The service applies updates on the main thread.
    fun update(transform: (MonitorStatus) -> MonitorStatus) {
        val previous = current
        val next = transform(previous)
        if (next != previous) _status.value = next
    }

    fun setEngineState(state: EngineState, rigConnected: Boolean = false) {
        if (state == EngineState.STARTING) _notice.value = null
        update {
            when (state) {
                EngineState.STOPPED, EngineState.ERROR ->
                    it.copy(state = state, rigConnected = false, audioDevice = null)
                else -> it.copy(state = state, rigConnected = rigConnected)
            }
        }
    }

    fun reportNotice(message: String, showOutsideMonitor: Boolean = false) {
        _notice.value = MonitorNotice(message, showOutsideMonitor)
    }

    fun acknowledgeNotice(notice: MonitorNotice) {
        if (_notice.value === notice) _notice.value = null
    }

    companion object {
        @Volatile private var instance: MonitorStatusStore? = null

        fun getInstance(context: Context): MonitorStatusStore =
            instance ?: synchronized(this) {
                instance ?: MonitorStatusStore(
                    MonitorStatus(
                        timeDriftMs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
                            .getLong(JS8EngineService.PREF_TIME_DRIFT_MS, 0L)
                    )
                ).also { instance = it }
            }
    }
}
