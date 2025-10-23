package org.gisa.shout.services.content.handlers

import android.content.Context
import android.provider.Telephony.TextBasedSmsColumns.MESSAGE_TYPE_INBOX
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.getNameAndPhotoFromPhoneNumber
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.messaging.MessagingUtils.Companion.ADDRESS_SEPARATOR
import org.fossify.messages.models.shout.Shout
import org.gisa.shout.Constants
import org.gisa.shout.UtilMisc
import org.gisa.shout.services.codec.ThreadId
import org.gisa.shout.services.content.Plaintext

/**
 * ContentMessageUtils
 *
 * After a decrypted message has been determined to be a Content type, it is
 * handled here and turned into a chat message. Handles both compressed and
 * uncompressed messages.
 */

class ContentMessageUtils(val context: Context): IShoutMessageHandler {
    val conversationsDb = context.conversationsDB
    val shoutsDb = context.shoutsDB


    override fun handleDecryptedMessage(plaintext: String, threadId: ThreadId) {
        val conversation = conversationsDb.getConversationWithThreadId(threadId)
        if (conversation == null) {
            throw Error("Couldn't find conversation for handling decrypted message in thread ${threadId}")
        }
        val phoneNumber = conversation.phoneNumber
        val photoUri = conversation.photoUri

        val newShout = createNewShout(plaintext, threadId, phoneNumber, photoUri)
        if (newShout == null) {
            throw Error("Trouble creating a new Shout to insert into the database")
        }
        shoutsDb.insertOrUpdate(newShout)
    }

    // TODO: Somehow Don't Repeat Yourself this for the other Shout handler
    private fun createNewShout(plaintext: Plaintext, threadId: ThreadId, phoneNumber: String, photoUri: String): Shout? {
        val MESSAGE_TYPE_INBOX = 1
        val STATUS_COMPLETE = 0
        val participants = getParticipants(phoneNumber) as ArrayList<SimpleContact>
        val senderNumber = phoneNumber

        val newShout = Shout(
            id = 0, // In other words, autogenerate
            body = plaintext,
            type = MESSAGE_TYPE_INBOX,
            status = STATUS_COMPLETE,
            participants = participants,
            date = UtilMisc.timestamp().toInt(),
            read = false,
            threadId = threadId,
            isMMS = false,
            attachment = null,
            senderPhoneNumber = senderNumber,
            senderName = senderNumber,
            senderPhotoUri = "#",
            isScheduled = false,
            isPlaceholder = false,
            subscriptionId = 0, // TODO: Figure out what to do with this
            bufferId = 0,
            numParts = 0,
        )
        return newShout
    }

    // Borrowed like many things here from an Android telephony routine
    private fun getParticipants(senderNumber: String): List<SimpleContact> {
        return senderNumber.split(ADDRESS_SEPARATOR).map { number ->
            val phoneNumber = PhoneNumber(number, 0, "", number)
            val participantPhoto = context.getNameAndPhotoFromPhoneNumber(number)
            SimpleContact(
                rawId = 0,
                contactId = 0,
                name = participantPhoto.name,
                photoUri = "",
                phoneNumbers = arrayListOf(phoneNumber),
                birthdays = ArrayList(),
                anniversaries = ArrayList()
            )
        }
    }


    // TODO: Move to a content utils function.

    fun getLengthFromPlaintext(plaintext: String): Int {
        // First byte, per Operator Spec tells us how many bytes to grab for length.

        // val numBytes = getNumberOfLengthBytes(plaintext)
        // val allLengthBytes = getLengthBytesFromPlaintext(plaintext, numBytes)
        // val length = parseLengthBytes(allLengthBytes)
        TODO("Implement length bytes detection")
    }

    private fun getNumberOfLengthBytes(plaintext: String): Int {
        TODO("Not implemented yet")
    }
}
