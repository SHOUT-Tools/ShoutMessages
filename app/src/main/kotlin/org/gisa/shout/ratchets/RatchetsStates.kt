package org.gisa.shout.ratchets

import android.content.Context
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.fossify.messages.databases.MessagesDatabase


@Entity
data class RatchetsStates(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val address: String,
    val state: String,
) {
    fun save(context: Context) { // Could delete all keystore keys when this is called
        return MessagesDatabase.getInstance(context).RatchetsStatesDao()
            .insertOrUpdate(this)
    }

    companion object {
        fun fetch(context: Context, address: String): RatchetsStates? {
            return MessagesDatabase.getInstance(context).RatchetsStatesDao().fetch(address)
        }
    }
}
