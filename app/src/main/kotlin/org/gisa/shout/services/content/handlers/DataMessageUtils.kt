package org.gisa.shout.services.content.handlers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Bitmap.CompressFormat
import android.graphics.BitmapFactory
import android.media.Image
import android.net.Uri
import org.apache.tika.config.TikaConfig
import org.fossify.messages.models.shout.Shout
import org.apache.tika.io.TikaInputStream
import org.apache.tika.metadata.Metadata
import org.apache.tika.mime.MediaType
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.models.Attachment
import org.fossify.messages.models.MessageAttachment
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Data Message utils
 *
 * Handling content messages that are data. Decode images
 *
 */


class DataMessageUtils(val context: Context): IShoutDecryptHandler {

    override suspend fun handleDecryptedMessage(bytes: ByteArray, shoutConversation: ShoutConversationRecord) {
        val type = getMimetypeFromPayload(bytes) ?: throw Error("Could not assign mimetype to incoming data message")
        val threadId = shoutConversation.threadId

        val conversation = context.conversationsDB.getConversationWithThreadId(threadId)
            ?: throw Error("Couldn't find conversation for handling decrypted data message in threadId ${shoutConversation.threadId}")

        // TODO: Start thinking about implementing photoUri
        val photoUri = conversation.photoUri

        if (!type.isImage()) {
            throw Error("Received a data message but it was not an image and that is all we support for now")
        }

        val inputStream = ByteArrayInputStream(bytes)
        val bitmap = getBitmapFromPayload(inputStream, type) ?: throw Error("Trouble getting bitmap from input stream")

        val newFilename = "${UUID.randomUUID().toString()}.${type.subtype}"
        val uriPath = saveImageToDisk(inputStream, newFilename)

        val plaintext = "" // TODO: Caption as part of our image?

        val imageAttachment = Attachment(
            id = 0,
            messageId = 0,
            uriString = urlPath.toString(),
            mimetype = type.toString(), // TODO: Check
            width = bitmap.width,
            height = bitmap.height,
            filename = newFilename
        )

        val messageAttachment = MessageAttachment(
            id = 0,
            text = plaintext,
            attachments = arrayListOf(imageAttachment)
        )
        
        val newShout = Shout.createNewShout(plaintext, shoutConversation, null, messageAttachment, context)

        updateDbWithNewShout(newShout)
    }

    private fun getMimetypeFromPayload(inputStream: InputStream): MediaType? {
        val tika = TikaConfig() // File Type Detector
        val metadata = Metadata()
        val mimetype = tika.detector.detect(
            TikaInputStream.get(inputStream), metadata
        )
        return mimetype
    }

    private fun getBitmapFromPayload(inputStream: InputStream): Bitmap? {
        return BitmapFactory.decodeStream(inputStream)
    }

    private fun saveImageToDisk(inputStream: InputStream, filename: String): Uri {

    }
}

fun MediaType.isImage(): Boolean {
    return this.type == "image"
}
