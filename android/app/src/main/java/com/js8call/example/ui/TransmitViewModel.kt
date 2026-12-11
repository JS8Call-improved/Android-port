package com.js8call.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.js8call.example.model.TransmitMessage
import com.js8call.example.service.TransmitQueue
import com.js8call.example.util.CallsignValidator
import com.js8call.example.util.Js8Commands
import java.util.Locale

class TransmitViewModel(application: Application) : AndroidViewModel(application) {
    private val transmitQueue = TransmitQueue.getInstance(application)
    val txState = transmitQueue.txState
    internal val queue = transmitQueue.queue

    fun queueManualMessage(text: String) {
        val upper = text.trim().uppercase(Locale.ROOT)
        transmitQueue.saveAndQueue(upper, null, outgoingSavedMessage(upper, null))
    }

    fun queueThreadMessage(callsign: String, text: String) {
        val addressed = threadText(callsign, text)
        transmitQueue.saveAndQueue(addressed, callsign, callsign to threadBubbleText(callsign, addressed))
    }

    fun cancel(message: TransmitMessage) = transmitQueue.cancel(message)
    fun cancelAll() = transmitQueue.cancelAll()
    fun discard(messageId: Long) = transmitQueue.discard(messageId)
    fun canRetry(messageId: Long) = transmitQueue.canRetry(messageId)
    fun retry(messageId: Long) = transmitQueue.retry(messageId)
}

/** What goes on the air for [text] typed in [callsign]'s thread. */
internal fun threadText(callsign: String, text: String): String {
    // The engine matches the selected call case-sensitively
    val trimmed = text.trim().uppercase(Locale.ROOT)
    // Raw text and text already addressed to the station get no prefix
    if (trimmed.startsWith("`")) return trimmed
    if (trimmed.substringBefore(' ') == callsign.uppercase(Locale.ROOT)) return trimmed
    // The engine drops the selected call before CQ, HB or another callsign.
    return "$callsign $trimmed"
}

/** What [callsign]'s thread shows for [addressed], the text [threadText] sends. */
internal fun threadBubbleText(callsign: String, addressed: String): String {
    outgoingSavedMessage(addressed, callsign)?.let { return it.second }
    val prefix = "$callsign "
    return if (addressed.startsWith(prefix, ignoreCase = true)) addressed.drop(prefix.length) else addressed
}

private val whitespace = Regex("\\s+")
private val callsignAddress = Regex("[A-Z0-9/]*[0-9][A-Z0-9/]*", RegexOption.IGNORE_CASE)

/** Returns the destination and body for a direct saved MSG, if recognizable. */
internal fun outgoingSavedMessage(text: String, directed: String?): Pair<String, String>? {
    val trimmed = text.trim()
    val directCommand = Js8Commands.matchAt(trimmed)
    if (directCommand != null) {
        if (directCommand.command != Js8Commands.CMD_MSG || directCommand.payload.isBlank()) return null
        val target = directed?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return target to directCommand.payload
    }
    // Explicitly addressed messages take precedence over the selected destination.
    val parts = trimmed.split(whitespace, limit = 2)
    if (parts.size != 2) return null
    val address = parts[0]
    if (!CallsignValidator.isGroup(address) &&
        !callsignAddress.matches(address)
    ) return null
    val command = Js8Commands.matchAt(parts[1]) ?: return null
    if (command.command != Js8Commands.CMD_MSG || command.payload.isBlank()) return null
    return address to command.payload
}
