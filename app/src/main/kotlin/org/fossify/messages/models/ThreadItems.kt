package org.fossify.messages.models

import org.gisa.shout.utils.codec.SequenceId

/**
 * Thread item representations for the main thread recyclerview. [Message] is also a [ThreadItem]
 */
sealed class ThreadItem {
    data class ThreadLoading(val id: Long) : ThreadItem()

    // We've added an isShout parameter so that we can display padlock icons
    data class ThreadDateTime(val date: Int, val simID: String, val isShout: Boolean) : ThreadItem()
    data class ThreadError(val messageId: Long, val messageText: String) : ThreadItem()
    data class ThreadSent(val messageId: Long, val delivered: Boolean) : ThreadItem()
    data class ThreadSending(val messageId: Long) : ThreadItem()

    data class ThreadOutgoingPlaceholder(val messageId: Long): ThreadItem()
    data class ThreadIncomingPlaceholder(val id: SequenceId, val numPartsReceived: Int?, val numPartsTotal: Int?): ThreadItem()

}
