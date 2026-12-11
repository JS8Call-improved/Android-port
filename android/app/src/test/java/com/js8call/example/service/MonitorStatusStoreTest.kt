package com.js8call.example.service

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.js8call.example.model.EngineState
import com.js8call.example.model.MonitorStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MonitorStatusStoreTest {
    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    @Test
    fun newActivityReceivesCurrentStatusWithoutAnotherEngineEvent() {
        val store = MonitorStatusStore()
        val firstActivity = TestActivity()
        store.status.observe(firstActivity) {}
        firstActivity.lifecycle.currentState = Lifecycle.State.DESTROYED

        store.setEngineState(EngineState.STARTING)
        store.update { it.copy(dialFrequencyHz = 7_078_000L, audioDevice = "USB Audio", timeDriftMs = 50L) }
        store.setEngineState(EngineState.RUNNING, rigConnected = true)

        var rendered: MonitorStatus? = null
        store.status.observe(TestActivity()) { rendered = it }

        assertEquals(
            MonitorStatus(
                state = EngineState.RUNNING,
                rigConnected = true,
                dialFrequencyHz = 7_078_000L,
                audioDevice = "USB Audio",
                timeDriftMs = 50L
            ),
            rendered
        )
    }

    @Test
    fun backgroundFailureClearsRunningStateAndRetainsTheReason() {
        val store = MonitorStatusStore(MonitorStatus(audioDevice = "USB Audio"))
        store.setEngineState(EngineState.RUNNING, rigConnected = true)
        val activity = TestActivity()
        var rendered = store.current
        var notice: MonitorNotice? = null
        store.status.observe(activity) { rendered = it }
        store.notice.observe(activity) { notice = it }

        activity.lifecycle.currentState = Lifecycle.State.CREATED
        store.setEngineState(EngineState.ERROR)
        store.reportNotice("USB audio device disconnected", showOutsideMonitor = true)
        assertTrue(rendered.isRunning)
        assertNull(notice)

        activity.lifecycle.currentState = Lifecycle.State.STARTED
        assertEquals(EngineState.ERROR, rendered.state)
        assertFalse(rendered.rigConnected)
        assertNull(rendered.audioDevice)
        assertEquals("USB audio device disconnected", notice?.message)
    }

    @Test
    fun transmitWarningDoesNotChangeEngineState() {
        val store = MonitorStatusStore()
        store.setEngineState(EngineState.RUNNING, rigConnected = true)
        store.reportNotice("Failed to start transmit")
        val firstNotice = checkNotNull(store.notice.value)
        store.reportNotice("Second warning")
        val latestNotice = checkNotNull(store.notice.value)

        store.acknowledgeNotice(firstNotice)
        assertSame(latestNotice, store.notice.value)
        store.acknowledgeNotice(latestNotice)
        assertNull(store.notice.value)
        assertTrue(store.current.isRunning)
        assertTrue(store.current.rigConnected)
    }

    private class TestActivity : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this).apply { currentState = Lifecycle.State.STARTED }
    }
}
