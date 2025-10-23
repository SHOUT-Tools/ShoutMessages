package org.gisa.shout.services.content.handlers

import android.content.Context
import org.fossify.messages.models.shout.Shout
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.gisa.shout.services.codec.ShoutMediaType
import org.gisa.shout.services.codec.ThreadId

/**
 * ContentMessageUtils
 *
 * After a decrypted message has been determined to be a Content type, it is
 * handled here and turned into a chat message. Handles both compressed and
 * uncompressed messages.
 */

class ContentMessageUtils(context: Context): IShoutMessageHandler {

    override fun handleDecryptedMessage(plaintext: String, threadId: ThreadId) {

    }

    fun handleDecryptedMessage() {

    }

    private fun buildAndInsertNewShout(meta: ShoutTransportMeta, reassembledContent: String, mediaType: ShoutMediaType): Shout? {
        val newShout = Shout(
            id = TODO(),
            body = TODO(),
            type = TODO(),
            status = TODO(),
            participants = TODO(),
            date = TODO(),
            read = TODO(),
            threadId = TODO(),
            isMMS = TODO(),
            attachment = TODO(),
            senderPhoneNumber = TODO(),
            senderName = TODO(),
            senderPhotoUri = TODO(),
            subscriptionId = TODO(),
            isScheduled = false,
            bufferId = TODO(),
            isPlaceholder = TODO(),
            numParts = TODO()
        )
        return newShout
    }
}
