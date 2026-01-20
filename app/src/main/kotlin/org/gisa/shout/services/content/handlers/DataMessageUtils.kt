package org.gisa.shout.services.content.handlers

import android.content.Context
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

        val newFilename = "${UUID.randomUUID().toString()}.${type.subtype}"
        val uriPath = saveImageToDisk(inputStream, newFilename)

        val plaintext = "" // TODO: Look into whether we ever want caption as part of our image

        // TODO: Find out if we ever need attachment IDs.

        val newAttachment = Attachment(
            id = 0,
            messageId = 0,
            uriString = urlPath.toString(),
            mimetype = type.toString(), // TODO: Check
            width = image.width,
            height = image.height,
            filename = filename
        )

        val newShout = Shout.createNewShout(plaintext, shoutConversation, null, newAttachment, context)

        updateDbWithNewShout(newShout)
    }

    private fun getMimetypeFromPayload(bytes: ByteArray): MediaType? {
        val tika = TikaConfig() // File Type Detector
        val metadata = Metadata()
        val mimetype = tika.detector.detect(
            TikaInputStream.get(inputStream), metadata
        )
        return mimetype
    }

    private fun getImageFromPayload(inputStream: InputStream, mediaType: MediaType): Image? {
        val imageType = mediaType.subtype
        when(imageType) {
            "jpeg" -> return getJpgFromPayload(inputStream)
            else -> throw Error("Image type not yet supported")
        }
    }

    private fun getJpgFromPayload(inputStream: InputStream): Image {
        val bitmap = BitmapFactory.decodeStream(inputStream)

        val outputStream = OutputStream(inputStream)

        return bitmap.compress()

        compress(CompressFormat.JPEG, 80, outputStream)
        outputStream.close()
    }

    private fun saveImageToDisk(inputStream: InputStream, filename: String): Uri {

    }
}

fun MediaType.isImage(): Boolean {
    return this.type == "image"
}
