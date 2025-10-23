package org.gisa.shout.services.content

import android.content.Context
import org.fossify.messages.models.shout.Shout
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.gisa.shout.services.codec.ShoutMediaType

class ContentMessageUtils(context: Context) {
    private val metaDataMessagesUtils = context.metadataMessageUtils

    fun handleDecryptedMessage() {
        // TODO: We can build this into our Shout 1.5 test so that we can handle, at minimum, handshakes.
        val category: ShoutSMSCategory = plaintextMetadataUtils.discernMessageCategory(decryptedString)
        handleMessageBasedOnCategory(decryptedString, category)

        // TODO: Media type switch
        // TODO: Metadata vs. content switch.

        buildAndInsertNewShout(meta, decryptedString, mediaType)

        // TODO: Determine what it is and deal with it
        // TODO: If it is a Metadata Message, handle that in MetadataMessages
        // TODO: Otherwise...
        // 1. text content
        // 2. image
        // 3 then add as Shout.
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
