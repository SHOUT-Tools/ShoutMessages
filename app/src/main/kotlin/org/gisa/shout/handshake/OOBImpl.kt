package org.gisa.shout.handshake

import android.content.Context
import org.gisa.shout.extensions.hash256
import org.gisa.shout.extensions.secureCopy
import org.operatorfoundation.madh.Curve25519PublicKey
import java.math.BigInteger

object OOBImpl {

    fun getRawOobHash(
        context: Context,
        aliceSessionNonce: ByteArray,
        bobSessionNonce: ByteArray,
        aliceLongTermIdentificationPublicKey: Curve25519PublicKey,
        bobLongTermIdentificationPublicKey: Curve25519PublicKey
    ) : ByteArray {
        val hashIda = context.hash256(aliceSessionNonce)
        val hashIdb = context.hash256(bobSessionNonce)

        val hashLongTIPK1 = context.hash256(aliceLongTermIdentificationPublicKey.bytes)
        val hashLongTIPK2 = context.hash256(bobLongTermIdentificationPublicKey.bytes)

        val inputHash = context.hash256(
            hashIda +
                hashIdb +
                hashLongTIPK1 +
                hashLongTIPK2
        )

        return inputHash
    }
    val baseEmojis = arrayOf(
        "😀", "✋", "👁️", "🌎", "🌲", "🔑", "❤️", "♠︎", "♣︎", "♦️",
        "✂️", "🍄", "☃️", "⚽️", "🔔", "😺",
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

    // Given 256 bit hash, produce six digit verification code
    fun getVerificationCodeAsSixDigits(hashBytes : ByteArray) : String {
        val integer = BigInteger(1, hashBytes)
        val modulo = integer.mod(BigInteger.valueOf(1000000))
        val rawText = String.format("%06d", modulo)
        return StringBuilder(rawText).insert(3, "-").toString()
    }
}
