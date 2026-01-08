package org.gisa.shout.services.content.handlers

import android.content.Context
import org.fossify.messages.models.shout.ThreadId

/**
 * Data Message utils
 *
 * Handling content messages that are data. Decode images
 *
 */

class DataMessageUtils(context: Context): IShoutDecryptHandler {

    override suspend fun handleDecryptedMessage(bytes: ByteArray, shoutConversation: ShoutConversation) {
        TODO("Data message not yet implemented")

    }
}
