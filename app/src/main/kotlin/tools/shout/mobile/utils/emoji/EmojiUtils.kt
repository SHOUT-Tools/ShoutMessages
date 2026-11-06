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
import tools.shout.mobile.handshake.OOBImpl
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
            val startTime = System.currentTimeMillis()
            if (emojiDb.getRowCount() > 0) {
                loggingUtils.secureLog("Emoji database already populated (${System.currentTimeMillis() - startTime}ms)")
                return@launch
            }

            val parseStartTime = System.currentTimeMillis()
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
            val parseDuration = System.currentTimeMillis() - parseStartTime

            val dbStartTime = System.currentTimeMillis()
            val emojiObjects = OOBImpl.baseEmojis.map { emojiStr ->
                val desc = emojiMap[emojiStr]
                    ?: emojiMap[emojiStr.removeSuffix("\uFE0F")]
                    ?: emojiMap[emojiStr + "\uFE0F"]
                    ?: emojiStr
                Emoji(content = emojiStr, label = desc)
            }

            emojiObjects.forEach { emojiObj ->
                emojiDb.insertOrUpdate(emojiObj)
            }
            val dbDuration = System.currentTimeMillis() - dbStartTime
            val totalDuration = System.currentTimeMillis() - startTime

            loggingUtils.secureLog("Emoji load completed in ${totalDuration}ms (JSON parse: ${parseDuration}ms, DB insert: ${dbDuration}ms)")
        }
    }

}

