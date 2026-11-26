package tools.shout.mobile.ratchets.models

import android.content.Context
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.fossify.messages.databases.MessagesDatabase


@Entity
data class RatchetStateEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val address: String,
    val encodedState: ByteArray,
) {
    fun save(context: Context) { // Could delete all keystore keys when this is called
        MessagesDatabase.getInstance(context).RatchetsStatesDao()
            .insertOrUpdate(this)
    }

    companion object {
        fun clear(context: Context, address: String) {
            MessagesDatabase.getInstance(context).RatchetsStatesDao()
                .delete(address)
        }
    }
}
