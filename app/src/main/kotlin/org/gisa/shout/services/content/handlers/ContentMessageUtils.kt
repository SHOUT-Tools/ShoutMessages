package org.gisa.shout.services.content.handlers

import android.content.Context
import android.provider.Telephony.TextBasedSmsColumns.MESSAGE_TYPE_INBOX
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.extensions.getNameAndPhotoFromPhoneNumber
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

    override fun handleDecryptedMessage(plaintext: String, threadId: ThreadId) {
        // TODO: Get any needed params from thread and then pass them here.
        val newShout = createNewShout(plaintext, threadId)

    }

    // TODO: Somehow Don't Repeat Yourself this for the other Shout handler
    private fun createNewShout(plaintext: Plaintext, threadId: ThreadId): Shout? {
        val MESSAGE_TYPE_INBOX = 1
        val STATUS_COMPLETE = 0
        val senderNumber =
        val participants = getParticipants()

        val newShout = Shout(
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
            senderName = TODO(),
            senderPhotoUri = "#",
            isScheduled = false,
            isPlaceholder = false,
            subscriptionId = TODO(),
            bufferId = 0,
            numParts = 0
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
}
