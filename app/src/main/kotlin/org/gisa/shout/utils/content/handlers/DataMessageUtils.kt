package org.gisa.shout.utils.content.handlers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
//import org.apache.tika.config.TikaConfig
import org.gisa.shout.models.Shout
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.shoutAttachmentsDb
import org.fossify.messages.extensions.shoutsDB
import org.fossify.messages.helpers.refreshMessages
import org.fossify.messages.models.Attachment
import org.fossify.messages.models.MessageAttachment
import org.gisa.shout.models.ShoutAttachment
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
    private val shoutAttachmentsDb = context.shoutAttachmentsDb

    override suspend fun handleDecryptedMessage(bytes: ByteArray, phoneNumber: String) {
        try {
            val mimeType = "image/webp"
            val newFilename = getNewFilename(mimeType)

            val encryptedAttachmentId = saveDecryptedAttachment(bytes, mimeType, newFilename)
            val caption = "Image"
            val messageId = 0L

            val imageAttachment = Attachment(
                id = encryptedAttachmentId,
                messageId = messageId,
                uriString = "#",
                mimetype = mimeType,
                width = 0,          // This was originally calculated from a bitmap but we can do it later
                height = 0,
                filename = newFilename
            )

            val messageAttachment = MessageAttachment(
                id = 0,
                text = caption,
                attachments = arrayListOf(imageAttachment)
            )


            val session = sessionsDb.getShoutSessionWithPhoneNumber(phoneNumber)?.id ?: throw Error("No session found for Shout")
            val subId = context.getHandshakeSubId(phoneNumber)

            val newShout = Shout.
                createNewShout(caption, phoneNumber, session, true, "#", messageAttachment, subId, context)
            updateDbWithNewShout(newShout)

        } catch(e: Error) {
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
