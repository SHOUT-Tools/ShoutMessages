package org.gisa.shout.services.content.handlers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
//import org.apache.tika.config.TikaConfig
import org.fossify.messages.models.shout.Shout
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.helpers.refreshMessages
import org.fossify.messages.models.Attachment
import org.fossify.messages.models.MessageAttachment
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


class DataMessageUtils(val context: Context): IDecryptedContentHandler {

    private val sessionsDb = context.sessionsDb

    override suspend fun handleDecryptedMessage(bytes: ByteArray, shoutConversation: ShoutConversationRecord) {
        try {

            Log.d("SHOUT", "Handling decrypted data message of ${bytes.count()} bytes.")

            val inputStream = ByteArrayInputStream(bytes)
            val savedFile = saveDecryptedAttachment(bytes)
            val uriString = "file://${savedFile.toString()}"

            Log.d("SHOUT", "Saved file to ${savedFile.toString()}")

            val bitmap = getBitmapFromPayload(inputStream) ?: throw Error("Trouble getting bitmap from input stream")

            Log.d("SHOUT", "Working with bitmap of ${bitmap.width} x ${bitmap.height}")

            val caption = "Caption"

            val messageId = 0L       // TODO: What messageId should we actually use? How is it used later?

            val imageAttachment = Attachment(
                id = 0,
                messageId = messageId,
                uriString = uriString,
                mimetype = "image/jpeg", // TODO: Check
                width = bitmap.width,
                height = bitmap.height,
                filename = savedFile.toString()
            )

            val messageAttachment = MessageAttachment(
                id = 0,
                text = caption,
                attachments = arrayListOf(imageAttachment)
            )

            val threadId = shoutConversation.threadId

            val conversation = context.conversationsDB.getConversationWithThreadId(threadId)
                ?: throw Error("Couldn't find conversation for handling decrypted data message in threadId ${shoutConversation.threadId}")

            // TODO: Start thinking about what photoUri is in context of Shout.
            // TODO: Is photoUri actually not needed in Shout and was mistaken for attachment Uri?

            val newShout = Shout.createNewShout(caption, shoutConversation, conversation.photoUri, messageAttachment, context, true)
            updateDbWithNewShout(newShout)

        } catch(e: Error) {
            Log.d("SHOUT", "Data decryption error: ${e.message}")
            throw e
        }


    }

//    fun getType(inputStream: InputStream): MediaType {
//        return getMimetypeFromPayload(inputStream) ?: throw Error("Could not assign mimetype to incoming data message")
//
//    }

    fun saveDecryptedAttachment(bytes: ByteArray): File? {
        val inputStream = ByteArrayInputStream(bytes)
        val newFilename = "${UUID.randomUUID().toString()}.jpg"
        val file = saveImageToDisk(bytes, newFilename)

        return file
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
