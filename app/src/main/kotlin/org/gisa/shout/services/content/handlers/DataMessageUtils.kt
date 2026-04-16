package org.gisa.shout.services.content.handlers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
//import org.apache.tika.config.TikaConfig
import org.gisa.shout.models.Shout
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutAttachmentsDb
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.helpers.refreshMessages
import org.fossify.messages.models.Attachment
import org.fossify.messages.models.MessageAttachment
import org.gisa.shout.models.ShoutAttachment
import org.gisa.shout.services.UtilMisc
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID

/**
 * Data Message utils
 *
 * Handling images and other file attachments.
 *
 */


// Glide: Show image from bytes, not file.
// https://stackoverflow.com/questions/34588905/how-to-load-image-through-byte-array-using-glide


class DataMessageUtils(val context: Context): IDecryptedContentHandler {

    private val sessionsDb = context.sessionsDb
    private val shoutAttachmentsDb = context.shoutAttachmentsDb

    override suspend fun handleDecryptedMessage(bytes: ByteArray, shoutConversation: ShoutConversationRecord) {
        try {

            // TODO: Handle other mimetypes besides jpg.

            Log.d("SHOUT", "Handling decrypted data message of ${bytes.count()} bytes.")

            val DUMMY_MIME_TYPE = "image/jpeg"

            val newFilename = getNewFilename(DUMMY_MIME_TYPE)

            val encryptedAttachmentId = saveDecryptedAttachment(bytes, DUMMY_MIME_TYPE, newFilename)

            val bitmap = getBitmapFromPayload(inputStream) ?: throw Error("Trouble getting bitmap from input stream")

            Log.d("SHOUT", "Working with bitmap of ${bitmap.width} x ${bitmap.height}")

            val caption = "Caption"

            val messageId = 0L       // TODO: What messageId should we actually use? How is it used later?

            val imageAttachment = Attachment(
                id = encryptedAttachmentId,
                messageId = messageId,
                uriString = "#",
                mimetype = DUMMY_MIME_TYPE,
                width = bitmap.width,
                height = bitmap.height,
                filename = newFilename
            )

            val messageAttachment = MessageAttachment(
                id = 0,
                text = caption,
                attachments = arrayListOf(imageAttachment)
            )

            val threadId = shoutConversation.threadId

            val conversation = context.conversationsDB.getConversationWithThreadId(threadId)
                ?: throw Error("Couldn't find conversation for handling decrypted data message in threadId ${shoutConversation.threadId}")

            val newShout = Shout.
                createNewShout(caption, shoutConversation, conversation.photoUri, messageAttachment, context, true)
            updateDbWithNewShout(newShout)

        } catch(e: Error) {
            Log.d("SHOUT", "Data decryption error: ${e.message}")
            throw e
        }
    }

    fun saveDecryptedAttachment(bytes: ByteArray, mimeType: String, filename: String): Long {
        val newShoutAttachment = ShoutAttachment(
            id = 0,
            filename = filename,
            date = System.currentTimeMillis(),
            bytes = bytes,
            mimetype = mimeType
        )
        return shoutAttachmentsDb.insertOrUpdate(newShoutAttachment)
    }

    private fun getNewFilename(mimeType: String): String {
        val suffix = mimeType.split("/")[1]
        return "${UUID.randomUUID().toString()}.$suffix"
    }

//    private fun getMimetypeFromPayload(inputStream: InputStream): MediaType? {
//        val tika = TikaConfig() // File Type Detector
//        val metadata = Metadata()
//        val mimetype = tika.detector.detect(
//            TikaInputStream.get(inputStream), metadata
//        )
//        return mimetype
//    }

    private fun getBitmapFromPayload(inputStream: InputStream): Bitmap? {
        return BitmapFactory.decodeStream(inputStream)
    }

    private fun saveImageToDisk(bytes: ByteArray, filename: String): File {
        val file = File(context.cacheDir, filename)
        val outputStream = FileOutputStream(file)
        outputStream.write(bytes)
        return file
    }

    suspend fun updateDbWithNewShout(newShout: Shout) {
        context.shoutsDB.insertOrUpdate(newShout)
        updateConversationSnippet(newShout)
        refreshMessages()
    }

    // TODO: Smarter snippet
    suspend fun updateConversationSnippet(newShout: Shout) {
        try {
            val session = sessionsDb.getShoutSession(newShout.sessionId) ?: throw Error("No session found for Shout")
            session.snippet = "Image"
            sessionsDb.insertOrUpdate(session)
        }
        catch(e: Error) {
            print(e.stackTrace)
        }
    }
}
//
//fun MediaType.isImage(): Boolean {
//    return this.type == "image"
//}
