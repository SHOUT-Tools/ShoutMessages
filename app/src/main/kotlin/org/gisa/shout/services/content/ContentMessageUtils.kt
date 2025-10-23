package org.gisa.shout.services.content

import android.content.Context
import org.fossify.messages.models.shout.Shout
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.gisa.shout.services.codec.ShoutMediaType

/**
 * ContentMessageUtils
 *
 * After a decrypted message has been determined to be a Content type, it is
 * handled here and turned into a chat message.
 */

class ContentMessageUtils(context: Context) {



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
