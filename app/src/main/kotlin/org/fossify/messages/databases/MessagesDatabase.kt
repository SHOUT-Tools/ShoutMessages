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
import org.fossify.messages.interfaces.MessageAttachmentsDao
import org.fossify.messages.interfaces.MessagesDao
import org.fossify.messages.interfaces.ShoutAttachmentsDao
import org.fossify.messages.interfaces.ShoutMessageReassemblyBufferDao
import org.fossify.messages.interfaces.ShoutMessageSegmentsDao
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.fossify.messages.interfaces.ShoutsDao
import org.fossify.messages.models.Attachment
import org.fossify.messages.models.Conversation
import org.fossify.messages.models.Draft
import org.fossify.messages.models.Message
import org.fossify.messages.models.MessageAttachment
import org.fossify.messages.models.RecycleBinMessage
import org.gisa.shout.models.Shout
import org.gisa.shout.encryption.KeystoreHelpers.getDatabasePassword
import org.gisa.shout.handshake.ShoutKeystore
import org.gisa.shout.handshake.ShoutKeystoreDAO
import org.gisa.shout.models.Secret
import org.gisa.shout.models.ShoutAttachment
import org.gisa.shout.models.ShoutMessageSegment
import org.gisa.shout.models.ShoutMessageReassemblyBuffer
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.ratchets.RatchetsStates
import org.gisa.shout.ratchets.RatchetsStatesDao
import org.gisa.shout.utils.encryption.DataProtectionUtils

@Database(
    entities = [
        Conversation::class,
        Attachment::class,
        MessageAttachment::class,
        Message::class,
        RecycleBinMessage::class,
        Draft::class,
        ShoutAttachment::class,
        ShoutMessageSegment::class,
        ShoutMessageReassemblyBuffer::class,
        Shout::class,
        ShoutSession::class,
        Secret::class,
        ShoutKeystore::class,
        RatchetsStates::class,
    ],
    version = 5
//    autoMigrations = [AutoMigration(1, 2)]
)
@TypeConverters(Converters::class, DataProtectionUtils::class)
abstract class MessagesDatabase : RoomDatabase() {

    init {
        System.loadLibrary("sqlcipher")
    }

    abstract fun ConversationsDao(): ConversationsDao

    abstract fun ShoutSessionsDao(): ShoutSessionsDao

    abstract fun ShoutMessageSegmentsDao(): ShoutMessageSegmentsDao

    abstract fun ShoutMessageReassemblyBufferDao(): ShoutMessageReassemblyBufferDao

    abstract fun AttachmentsDao(): AttachmentsDao

    abstract fun MessageAttachmentsDao(): MessageAttachmentsDao

    abstract fun MessagesDao(): MessagesDao

    abstract fun ShoutsDao(): ShoutsDao

    abstract fun ShoutAttachmentsDao(): ShoutAttachmentsDao

    abstract fun DraftsDao(): DraftsDao

    abstract fun ShoutKeystoreDAO(): ShoutKeystoreDAO
    abstract fun RatchetsStatesDao(): RatchetsStatesDao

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
                            .fallbackToDestructiveMigration(false)
                            .build()
                    }
                }
            }
            return db!!
        }
    }
}
