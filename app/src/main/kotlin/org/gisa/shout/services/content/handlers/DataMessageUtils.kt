package org.gisa.shout.services.content.handlers

import android.content.Context
import org.gisa.shout.services.codec.ThreadId

/**
 * Data Message utils
 *
 * Handling content messages that are data. Decode images
 *
 */

class DataMessageUtils(context: Context): IShoutDecryptHandler {

    override fun handleDecryptedMessage(plainBytes: ByteArray, threadId: ThreadId) {
        TODO("Data message yet implemented")

    }
}
