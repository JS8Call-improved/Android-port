package com.js8call.example.model

/**
 * Represents the state of the JS8 engine.
 */
enum class EngineState {
    STOPPED,
    STARTING,
    RUNNING,
    ERROR
}

/** Current monitor state published by the engine service. */
data class MonitorStatus(
    val state: EngineState = EngineState.STOPPED,
    val rigConnected: Boolean = false,
    val dialFrequencyHz: Long? = null,
    val audioDevice: String? = null,
    val timeDriftMs: Long = 0L
) {
    val isRunning: Boolean
        get() = state == EngineState.RUNNING
}

/**
 * Spectrum data for waterfall display.
 */
data class SpectrumData(
    val bins: FloatArray,
    val binHz: Float,
    val powerDb: Float,
    val peakDb: Float,
    val timestamp: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as SpectrumData

        if (!bins.contentEquals(other.bins)) return false
        if (binHz != other.binHz) return false
        if (powerDb != other.powerDb) return false
        if (peakDb != other.peakDb) return false

        return true
    }

    override fun hashCode(): Int {
        var result = bins.contentHashCode()
        result = 31 * result + binHz.hashCode()
        result = 31 * result + powerDb.hashCode()
        result = 31 * result + peakDb.hashCode()
        return result
    }
}

/**
 * Transmit queue item.
 */
data class TransmitMessage(
    val text: String,
    val directed: String? = null,
    val priority: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val messageId: Long? = null
)

/**
 * TX status.
 */
enum class TransmitState {
    IDLE,
    QUEUED,
    TRANSMITTING
}
