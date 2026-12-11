package com.js8call.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.js8call.example.model.SpectrumData
import com.js8call.example.service.MonitorNotice
import com.js8call.example.service.MonitorStatusStore
import com.js8call.example.service.TransmitQueue

class MonitorViewModel(application: Application) : AndroidViewModel(application) {
    private val monitor = MonitorStatusStore.getInstance(application)
    val status = monitor.status
    val isRunning: Boolean get() = monitor.current.isRunning
    internal val notice = monitor.notice

    private val _spectrum = MutableLiveData<SpectrumData?>()
    val spectrum: LiveData<SpectrumData?> = _spectrum

    private val transmitQueue = TransmitQueue.getInstance(application)
    val txOffsetHz: Float get() = transmitQueue.offsetHz
    private val waterfallRenderer = WaterfallRenderer()

    fun updateSpectrum(bins: FloatArray, binHz: Float, powerDb: Float, peakDb: Float) {
        if (!isRunning) return
        waterfallRenderer.updateSpectrum(bins, binHz)
        _spectrum.value = SpectrumData(bins, binHz, powerDb, peakDb)
    }

    fun clearSpectrum() {
        waterfallRenderer.clear()
        _spectrum.value = null
    }

    fun setTxOffset(offsetHz: Float) {
        transmitQueue.offsetHz = offsetHz
    }

    internal fun acknowledgeNotice(notice: MonitorNotice) = monitor.acknowledgeNotice(notice)

    fun getWaterfallRenderer(): WaterfallRenderer = waterfallRenderer

    override fun onCleared() {
        super.onCleared()
        waterfallRenderer.release()
    }
}
