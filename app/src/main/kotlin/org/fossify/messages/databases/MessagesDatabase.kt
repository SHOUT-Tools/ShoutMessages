package org.fossify.messages.databases

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.fossify.messages.helpers.Converters
import org.fossify.messages.interfaces.AttachmentsDao
import org.fossify.messages.interfaces.ConversationsDao
import org.fossify.messages.interfaces.DraftsDao
import org.fossify.messages.interfaces.EmojiDao
import org.fossify.messages.interfaces.MessageAttachmentsDao
import org.fossify.messages.interfaces.MessagesDao
import org.fossify.messages.interfaces.ShoutAttachmentsDao
import org.fossify.messages.interfaces.SecureBuffersDao
import org.fossify.messages.interfaces.ShoutLogsDao
import org.fossify.messages.interfaces.ShoutMessageSegmentsDao
import org.fossify.messages.interfaces.ShoutSendingJobsDao
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.fossify.messages.interfaces.ShoutsDao
import org.fossify.messages.models.Attachment
import org.fossify.messages.models.Conversation
import org.fossify.messages.models.Draft
import org.fossify.messages.models.Message
import org.fossify.messages.models.MessageAttachment
import org.fossify.messages.models.RecycleBinMessage
import tools.shout.mobile.models.Shout
import tools.shout.mobile.encryption.KeystoreHelpers.getDatabasePassword
import tools.shout.mobile.handshake.ShoutKeystore
import tools.shout.mobile.handshake.ShoutKeystoreDAO
import tools.shout.mobile.models.Emoji
import tools.shout.mobile.models.Secret
import tools.shout.mobile.models.ShoutAttachment
import tools.shout.mobile.models.ShoutLog
import tools.shout.mobile.models.SecureMessageSegment
import tools.shout.mobile.models.SecureMessageBuffer
import tools.shout.mobile.models.ShoutSendingJob
import tools.shout.mobile.models.ShoutSession
import tools.shout.mobile.ratchets.RatchetsStates
import tools.shout.mobile.ratchets.RatchetsStatesDao
import tools.shout.mobile.utils.encryption.DataProtectionUtils

@Database(
    entities = [
        Conversation::class,
        Attachment::class,
        MessageAttachment::class,
        Message::class,
        RecycleBinMessage::class,
        Draft::class,
        ShoutAttachment::class,
        SecureMessageSegment::class,
        SecureMessageBuffer::class,
        ShoutSendingJob::class,
        Shout::class,
        ShoutSession::class,
        Secret::class,
        ShoutKeystore::class,
        ShoutLog::class,
        RatchetsStates::class,
        Emoji::class
    ],
    version = 17
)
@TypeConverters(Converters::class, DataProtectionUtils::class)

abstract class MessagesDatabase : RoomDatabase() {

    init {
        System.loadLibrary("sqlcipher")
    }

    abstract fun ConversationsDao(): ConversationsDao

    abstract fun ShoutSessionsDao(): ShoutSessionsDao

    abstract fun ShoutMessageSegmentsDao(): ShoutMessageSegmentsDao

    abstract fun ShoutBuffersDao(): SecureBuffersDao

    abstract fun AttachmentsDao(): AttachmentsDao

    abstract fun MessageAttachmentsDao(): MessageAttachmentsDao

    abstract fun MessagesDao(): MessagesDao

    abstract fun ShoutsDao(): ShoutsDao

    abstract fun ShoutAttachmentsDao(): ShoutAttachmentsDao

    abstract fun DraftsDao(): DraftsDao
    abstract fun ShoutSendingJobsDao(): ShoutSendingJobsDao
    abstract fun ShoutKeystoreDAO(): ShoutKeystoreDAO
    abstract fun RatchetsStatesDao(): RatchetsStatesDao
    abstract fun ShoutLogsDao(): ShoutLogsDao
    abstract fun EmojiDao(): EmojiDao

    companion object {
        private var db: MessagesDatabase? = null

        private const val dbKeystoreAlias = "org.gisa.shout.sms_mms_keystore_alias"

        @JvmField
        var databaseName: String = "org.gisa.shout.db"

        @Synchronized
        fun getInstance(context: Context): MessagesDatabase {
            if (db == null) {
                getDatabasePassword(context, dbKeystoreAlias).use { password ->
                    val databaseFile = context.getDatabasePath(databaseName)

                    password.useRaw { rawBytes ->
                        db = Room.databaseBuilder(
                            context = context.applicationContext,
                            klass = MessagesDatabase::class.java,
                            databaseFile.absolutePath,
                        )
                            .openHelperFactory(SupportOpenHelperFactory(rawBytes))
                            .addTypeConverter(DataProtectionUtils(context))
                            .fallbackToDestructiveMigration(true)
                            .build()
                    }
                }
            }
            return db!!
        }
    }
}
