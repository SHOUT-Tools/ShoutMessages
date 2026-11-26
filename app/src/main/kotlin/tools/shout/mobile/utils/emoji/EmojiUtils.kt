package tools.shout.mobile.utils.emoji

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.fossify.messages.R
import org.fossify.messages.extensions.emojiDB
import org.fossify.messages.extensions.loggingUtils
import tools.shout.mobile.handshake.OutOfBoundsCodeCalculation
import tools.shout.mobile.models.Emoji

class EmojiUtils(private val context: Context) {
    val emojiDb = context.emojiDB
    val loggingUtils = context.loggingUtils
    val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    data class EmojiJSONItem(
        val emoji: String? = null,
        val description: String? = null
    )

    fun load() {
        coroutineScope.launch {
            if (emojiDb.getRowCount() > 0) {
                return@launch
            }

            val listType = object : TypeToken<List<EmojiJSONItem>>() {}.type

            val emojiMap: Map<String, String> = context.resources.openRawResource(R.raw.emojis).use { inputStream ->
                inputStream.bufferedReader().use { reader ->
                    val emojiList: List<EmojiJSONItem> = Gson().fromJson(reader, listType) ?: emptyList()
                    emojiList.mapNotNull { item ->
                        val char = item.emoji ?: return@mapNotNull null
                        val desc = item.description ?: ""
                        char to desc
                    }.toMap()
                }
            }

            val emojiObjects = OutOfBoundsCodeCalculation.baseEmojis.map { emojiStr ->
                Emoji(content = emojiStr, label = emojiMap[emojiStr] ?: "")
            }

            emojiObjects.forEach { emojiObj ->
                emojiDb.insertOrUpdate(emojiObj)
            }
        }
    }

}

