package com.js8call.example.service

import android.content.Context
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.js8call.example.data.MessageEntity
import com.js8call.example.data.MessageRepository
import com.js8call.example.model.TransmitMessage
import com.js8call.example.model.TransmitState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** In-memory queue shared by the service and UI. All state changes run on the main thread. */
internal class TransmitQueue(context: Context) {
    data class QueueItem(val message: TransmitMessage, val sending: Boolean)

    private val _txState = MutableLiveData(TransmitState.IDLE)
    val txState: LiveData<TransmitState> = _txState

    private val _queue = MutableLiveData<List<QueueItem>>(emptyList())
    val queue: LiveData<List<QueueItem>> = _queue

    private val messages = mutableListOf<TransmitMessage>()
    private var activeMessage: TransmitMessage? = null
    private var activeOnAir = false
    private val failedMessages = mutableMapOf<Long, TransmitMessage>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sendOrder = Mutex()
    private val repository by lazy { MessageRepository.getInstance(context.applicationContext) }

    // Installed while the engine service exists; a waiting send never starts the service.
    var onEnqueued: (() -> Unit)? = null
    var offsetHz = 1500f

    fun queueMessage(text: String, directed: String? = null, priority: Int = 0): Boolean {
        if (text.isBlank()) return false
        enqueue(TransmitMessage(text.trim(), directed?.takeIf { it.isNotBlank() }, priority))
        return true
    }

    private fun enqueue(message: TransmitMessage) {
        messages.add(message)
        messages.sortByDescending { it.priority }
        if (_txState.value == TransmitState.IDLE) _txState.value = TransmitState.QUEUED
        publishQueue()
        onEnqueued?.invoke()
    }

    fun saveAndQueue(text: String, directed: String?, saved: Pair<String, String>?) {
        if (text.isBlank()) return
        scope.launch {
            sendOrder.withLock {
                val id = saved?.let { (to, body) -> insertOutgoing(to, body) }
                enqueue(TransmitMessage(text.trim(), directed, messageId = id))
            }
        }
    }

    private suspend fun insertOutgoing(to: String, body: String): Long? = try {
        repository.insertOutgoingMessage(to, body)
    } catch (e: SQLiteException) {
        Log.e("TransmitQueue", "Couldn't save outgoing message", e)
        null
    }

    private fun updateStatus(message: TransmitMessage, status: Int) {
        message.messageId?.let { id ->
            scope.launch {
                sendOrder.withLock { repository.updateMessageStatus(id, status) }
            }
        }
    }

    private fun publishQueue() {
        _queue.value = messages.map { QueueItem(it, it === activeMessage) }
    }

    private fun settleState() {
        _txState.value = if (messages.isEmpty()) TransmitState.IDLE else TransmitState.QUEUED
        publishQueue()
    }

    fun cancel(message: TransmitMessage) {
        if (message === activeMessage || !messages.removeAll { it === message }) return
        message.messageId?.let { deleteBubble(it) }
        if (activeMessage == null && _txState.value != TransmitState.TRANSMITTING) {
            settleState()
        } else {
            publishQueue()
        }
    }

    fun cancelAll() {
        messages.filter { it !== activeMessage }.forEach { cancel(it) }
    }

    fun discard(messageId: Long): Boolean {
        if (activeMessage?.messageId == messageId) return false
        failedMessages.remove(messageId)
        val queued = messages.firstOrNull { it.messageId == messageId }
        if (queued != null) cancel(queued) else deleteBubble(messageId)
        return true
    }

    private fun deleteBubble(messageId: Long) {
        scope.launch {
            sendOrder.withLock { repository.deleteMessage(messageId) }
        }
    }

    fun canRetry(messageId: Long): Boolean = messageId in failedMessages

    fun retry(messageId: Long) {
        scope.launch {
            sendOrder.withLock {
                val message = failedMessages[messageId] ?: return@withLock
                repository.updateMessageStatus(messageId, MessageEntity.STATUS_PENDING)
                if (failedMessages.remove(messageId) != null) {
                    enqueue(message.copy(timestamp = System.currentTimeMillis()))
                }
            }
        }
    }

    fun beginNextTransmission(): TransmitMessage? {
        if (activeMessage != null) return null
        val next = messages.firstOrNull() ?: return null
        activeMessage = next
        activeOnAir = false
        publishQueue()
        return next
    }

    fun hasActiveTransmission(): Boolean = activeMessage != null

    fun markActiveOnAir() {
        if (activeMessage != null) activeOnAir = true
    }

    fun startTransmitting(message: TransmitMessage?) {
        if (activeMessage !== message) return
        markActiveOnAir()
        _txState.value = TransmitState.TRANSMITTING
    }

    fun setQueued() {
        _txState.value = TransmitState.QUEUED
    }

    fun transmissionComplete(message: TransmitMessage?) {
        if (activeMessage !== message) return
        if (message != null) {
            messages.removeAll { it === message }
            updateStatus(message, MessageEntity.STATUS_SENT)
        }
        activeMessage = null
        settleState()
    }

    /** Returns true when the engine can try the next entry. */
    fun transmissionFailed(message: TransmitMessage?, permanent: Boolean = false): Boolean {
        if (activeMessage !== message) return false
        activeMessage = null
        val retryLater = message != null && !activeOnAir && !permanent
        if (message != null && !retryLater) {
            messages.removeAll { it === message }
            message.messageId?.let { failedMessages[it] = message }
            updateStatus(message, MessageEntity.STATUS_FAILED)
        }
        settleState()
        return !retryLater
    }

    fun engineStopped() {
        transmissionFailed(activeMessage)
    }

    companion object {
        @Volatile private var instance: TransmitQueue? = null

        fun getInstance(context: Context): TransmitQueue =
            instance ?: synchronized(this) {
                instance ?: TransmitQueue(context.applicationContext).also { instance = it }
            }
    }
}
