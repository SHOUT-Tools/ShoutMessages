package org.fossify.messages.models

import org.fossify.commons.models.SimpleContact

interface IChatMessage {
    val id: Long
    val body: String
    val type: Int
    val status: Int
    val participants: List<SimpleContact>
    val date: Int // Unix time in seconds
    val read: Boolean
    val threadId: Long
    val isMMS: Boolean
    val attachment: MessageAttachment?
    val senderPhoneNumber: String
    val senderName: String
    val senderPhotoUri: String
    val subscriptionId: Int
    val isScheduled: Boolean
    fun millis(): Long
    fun isReceivedMessage(): Boolean
}
