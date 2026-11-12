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
        coroutineScope.launch(Dispatchers.IO) {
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
                    emojiList.associateNotNull { item ->
                        val normalizedKey = item.emoji?.normalizeEmojiKey() ?: return@associateNotNull null
                        val desc = item.description?.takeIf { it.isNotBlank() }
                            ?: throw IllegalStateException("Missing description in R.raw.emojis for '$normalizedKey'")
                        normalizedKey to desc
                    }
                }
            }
            val parseDuration = System.currentTimeMillis() - parseStartTime

            val dbStartTime = System.currentTimeMillis()
            val emojiObjects = OOBImpl.baseEmojis.map { emojiStr ->
                val normalizedKey = emojiStr.normalizeEmojiKey()
                val desc = emojiMap[normalizedKey]
                    ?: throw IllegalStateException(
                        "Trouble getting emoji description for '$emojiStr' (${emojiStr.toCodePointsString()})"
                    )
                Emoji(content = emojiStr, label = desc)
            }

            emojiObjects.forEach { emojiObj ->
                emojiDb.insertOrUpdate(emojiObj)
            }
            val dbDuration = System.currentTimeMillis() - dbStartTime
            val totalDuration = System.currentTimeMillis() - startTime

            loggingUtils.secureLog(
                "Emoji load completed in ${totalDuration}ms (JSON parse: ${parseDuration}ms, DB insert: ${dbDuration}ms)"
            )
        }
    }


    private inline fun <T, K, V> Iterable<T>.associateNotNull(transform: (T) -> Pair<K, V>?): Map<K, V> {
        val destination = LinkedHashMap<K, V>()
        for (element in this) {
            val pair = transform(element) ?: continue
            destination[pair.first] = pair.second
        }
        return destination
    }

    private fun String.toCodePointsString(): String =
        codePoints().toArray().joinToString(" ") { "U+%04X".format(it) }


    private fun String.normalizeEmojiKey(): String =
        replace("\uFE0E", "").replace("\uFE0F", "")

}

