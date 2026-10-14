package tools.shout.mobile.handshake

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fossify.messages.extensions.emojiDB
import tools.shout.mobile.extensions.bytesToDecimal
import tools.shout.mobile.extensions.hash256
import tools.shout.mobile.extensions.secureCopy
import org.operatorfoundation.madh.Curve25519PublicKey

object OOBImpl {
    fun getOobCalculation(
        context: Context,
        isInviter: Boolean,
        aliceSessionNonce: ByteArray,
        bobSessionNonce: ByteArray,
        longTermIdentificationPublicKey: Curve25519PublicKey,
        incomingLongTermIdentificationPublicKey: Curve25519PublicKey
    ) : ByteArray {
        val hashIda = context.hash256(aliceSessionNonce)
        val hashIdb = context.hash256(bobSessionNonce)

        val longTIPK1 = if (isInviter) {
            longTermIdentificationPublicKey
        } else {
            incomingLongTermIdentificationPublicKey
        }
        val longTIPK2 = if (isInviter) {
            incomingLongTermIdentificationPublicKey
        } else {
            longTermIdentificationPublicKey
        }

        val hashLongTIPK1 = context.hash256(longTIPK1.bytes)
        val hashLongTIPK2 = context.hash256(longTIPK2.bytes)

        context.hash256(
            hashIda +
                hashIdb +
                hashLongTIPK1 +
                hashLongTIPK2
        ).also {
            return context.secureCopy(it, 24 / 8)
        }
    }

    val baseEmojis = arrayOf(
        "😀", "✋", "👁️", "🌎", "🌲", "🔑", "❤️", "♠︎", "♣︎",
        "♦️", "✂️", "🍄", "☃️", "⚽️", "🔔", "😺",
        "🐶","🐱","🐭","🐹","🐰","🦊","🐻","🐼","🐨","🐯",
        "🦁","🐮","🐷","🐸","🐵","🙈","🙉","🙊","🐔","🐧",
        "🐦","🐤","🐣","🐥","🦆","🦉","🦅","🦇","🐺","🐗",
        "🐴","🦄","🐝","🐛","🦋","🐌","🐞","🐜","🪲","🐢",
        "🐍","🦎","🦖","🦕","🐙","🦑","🦐","🦞","🦀","🐡",
        "🐠","🐟","🐬","🐳","🐋","🦈","🐊","🐅","🐆","🦓",
        "🦍","🦧","🐘","🦛","🦏","🐪","🐫","🦒","🦘","🦥",
        "🦦","🦨","🦡","🐿️","🦔","🐾","🐉","🐲","🌞","🌝",
        "🌚","⭐","🌟","🌠","☀️","⛅","☁️","🌧️","⛈️","🌩️",
        "🌨️","❄️","💧","💦","☔","🌈","🍏","🍎","🍐","🍊",
        "🍋","🍌","🍉","🍇","🍓","🫐","🍈","🍒","🍑","🥭",
        "🍍","🥥","🥝","🍅","🍆","🥑","🥦","🥬","🥒","🌶️",
        "🫑","🌽","🥕","🫒","🧄","🧅","🥔","🍠","🥐","🥯",
        "🍞","🥖","🫓","🥨","🥞","🧇","🧀","🍗","🍖","🥩",
        "🥓","🍔","🍟","🌭","🥪","🌮","🌯","🫔","🥙","🧆",
        "🥚","🍳","🥘","🍲","🥣","🥗","🍿","🧈","🧂","🥫",
        "🍱","🍘","🍙","🍚","🍛","🍜","🍝","🍠","🍢","🍣",
        "🍤","🍥","🥮","🍡","🥟","🦪","🍦","🍧","🍨","🍩",
        "🍪","🎂","🍰","🧁","🥧","🍫","🍬","🍭","🍯","🍼",
        "🥛","☕","🍵","🫖","🍶","🍺","🍻","🥂","🍷","🥃",
        "🍸","🍹","🧃","🧉","🧊","🎃","🎄","🎁","🎈","🎉",
        "🎊","🎂","🪅","🎃","👑","🎩","🧢","👒","🎓","🪖",
        "🩰","👟","🥾","🥿","👡","👢","🩴","🧦","🧤","🧣",
        "🧥","👕","👖","🩳","🩲","👗","👘","🥻","🩱","🩲",
        "🩳","👔","👙","🩰","🩲","🦺","👚","👛","👜","💼",
        "🎒","🩴","👓","🕶️","🥽","🥼","🦺","🧵","🪡","🧶",
        "🧸","🪀","🪁","🎯","🎳","🎮","🕹️","🎲","🧩","🪄",
        "🪅","🎷","🎸","🎹","🥁","🎺","🪗","🪕","🎻","📯"
    )
    val byteToEmoji = Array(256) { i -> baseEmojis[i] }

    private fun emojiFromByte(b: Byte): String {
        return byteToEmoji[b.toInt() and 0xFF]
    }

    private suspend fun getLabelForEmoji(emoji: String, context: Context): String? {
        var label: String? = null

        withContext(Dispatchers.IO) {
            label = context.emojiDB.getLabel(emoji)
        }
        return label
    }

    suspend fun getVerificationCodeAsEmoji(hash : ByteArray, context: Context) : OOBVerificationCode {
        val input = context.secureCopy(hash, 3)

        return input.run {
            var emojis = ""
            val emojiList = mutableListOf<String>()
            val labels = mutableListOf<String>()
            this.forEach { byte ->
                val emoji = emojiFromByte(byte)
                emojis += emoji
                emojiList.add(emoji)
                val label = getLabelForEmoji(emoji, context)
                labels.add(label ?: "?")
            }
            OOBVerificationCode(OOBEnum.EMOJI, emojis, labels, emojiList)
        }
    }

    fun getVerificationCodeAsDecimals(hash: ByteArray, context: Context): OOBVerificationCode {
        val decimals = context.bytesToDecimal(hash)
        val droppedSign = decimals.drop(1)
        val firstSixDigits = droppedSign.take(6)
        val code = StringBuilder(firstSixDigits).insert(3, "-").toString()
        return OOBVerificationCode(OOBEnum.DECIMAL, code, null, null)
    }

}

class OOBVerificationCode(val type: OOBEnum, val secretCode: String, val meta: List<String>?, val emojiList: List<String>? = null)

enum class OOBEnum {
    EMOJI,
    DECIMAL
}
