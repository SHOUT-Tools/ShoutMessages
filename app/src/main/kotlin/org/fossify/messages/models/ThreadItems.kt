package org.fossify.messages.models

import tools.shout.mobile.utils.codec.BufferId

/**
 * Thread item representations for the main thread recyclerview. [Message] is also a [ThreadItem]
 */
sealed class ThreadItem {
    data class ThreadLoading(val id: Long) : ThreadItem()

    data class ThreadDateTime(val date: Int, val simID: String, val isShout: Boolean) : ThreadItem()
    data class ThreadError(val messageId: Long, val messageText: String) : ThreadItem()
    data class ThreadSent(val messageId: Long, val delivered: Boolean) : ThreadItem()
    data class ThreadSending(val messageId: Long) : ThreadItem()

    data class ThreadOutgoingProgress(val id: Int, val numPartsSent: Int, val numPartsTotal: Int, val isCanceled: Boolean): ThreadItem()
    data class ThreadIncomingProgress(
        val id: Int,
        val numPartsReceived: Int,
        val numPartsTotal: Int?,
        val isFinalizing: Boolean = false
    ): ThreadItem()
    data class ThreadSecureHeader(val id: Long): ThreadItem()
    data class ThreadInsecureHeader(val id: Long): ThreadItem()
}
