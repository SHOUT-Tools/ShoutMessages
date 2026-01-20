package org.gisa.shout.services.content.handlers

import android.content.Context
import android.media.Image
import org.apache.tika.config.TikaConfig
import org.fossify.messages.models.shout.Shout
import org.fossify.messages.models.shout.ThreadId
import org.apache.tika.detect.Detector
import org.apache.tika.io.TikaInputStream
import org.apache.tika.metadata.Metadata
import org.apache.tika.mime.MediaType
import java.io.ByteArrayInputStream

/**
 * Data Message utils
 *
 * Handling content messages that are data. Decode images
 *
 */

class DataMessageUtils(context: Context): IShoutDecryptHandler {

    override suspend fun handleDecryptedMessage(bytes: ByteArray, shoutConversation: ShoutConversation) {
        val mimetype = getMimetypeFromPayload(bytes)
        val threadId = shoutConversation.threadId

        val conversation = conversationsDb.getConversationWithThreadId(threadId)
            ?: throw Error("Couldn't find conversation for handling decrypted data message in threadId ${shoutConversation.threadId}")

        val photoUri = conversation.photoUri

        val image = getImageFromPayload(bytes)

        // TODO: How do we create a Message or Shout that includes an image resource URL?
        // TODO: Understand how Fossify handles this for attachments.

        val newShout = Shout.createNewShout(plaintext, shoutConversation, photoUri, context)

        updateDbWithNewShout(newShout)

        TODO("Data message not yet implemented")

    }

    private fun getMimetypeFromPayload(bytes: ByteArray): MediaType? {
        val inputStream = ByteArrayInputStream(bytes)
        val tika = TikaConfig() // File Type Detector
        val metadata = Metadata()
        val mimetype = tika.detector.detect(
            TikaInputStream.get(inputStream), metadata
        )
        return mimetype
    }
}
