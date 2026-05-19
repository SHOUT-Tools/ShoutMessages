package org.gisa.shout.handshake

import android.content.Context
import org.gisa.shout.extensions.bytesToDecimal
import org.gisa.shout.extensions.hash256
import org.gisa.shout.extensions.secureCopy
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

        val inputHash = context.hash256(
            hashIda +
                hashIdb +
                hashLongTIPK1 +
                hashLongTIPK2
        )
        return context.secureCopy(inputHash, 24 / 8) // 24 bits = 3 bytes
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

    fun getVerificationCodeAsEmoji(hash : ByteArray, context: Context) : String {
        val input = context.secureCopy(hash, 3)

        return input.run {
            var emojis = ""
            this.forEach { byte ->
                emojis += emojiFromByte(byte)
            }
            emojis
        }
    }

    fun getVerificationCodeAsDecimals(hash: ByteArray, context: Context): String {
        val decimals = context.bytesToDecimal(hash)
        val droppedSign = decimals.drop(1)
        val firstSixDigits = droppedSign.take(6)
        return StringBuilder(firstSixDigits).insert(3, "-").toString()
    }

}
