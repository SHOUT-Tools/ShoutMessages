package tools.shout.mobile.handshake

import android.content.Context
import org.fossify.messages.extensions.emojiDB
import tools.shout.mobile.extensions.bytesToDecimal
import tools.shout.mobile.extensions.hash256
import tools.shout.mobile.extensions.secureCopy
import org.operatorfoundation.madh.Curve25519PublicKey
import tools.shout.mobile.models.Session


enum class OOBTypeEnum {
    EMOJI,
    DECIMAL
}

object OutOfBandCodeCalculation {
    fun getRatchetSessionIdentifier(
        context: Context,
        aliceSessionId: ByteArray,
        bobSessionId: ByteArray
    ): ByteArray {
        val hashIda = context.hash256(aliceSessionId)
        val hashIdb = context.hash256(bobSessionId)
        return hashIda + hashIdb
    }

    fun getRatchetSessionIdentifier(
        context: Context,
        session: Session
    ): ByteArray {
        val localSessionNonce = session.localSessionIdentifier ?: throw Exception("Local session identifier is null")
        val remoteSessionNonce = session.remoteSessionIdentifier ?: throw Exception("Remote session identifier is null")

        val aliceSessionId = if (session.isInviter) {
            localSessionNonce
        } else {
            remoteSessionNonce
        }
        val bobSessionId = if (session.isInviter) {
            remoteSessionNonce
        } else {
            localSessionNonce
        }

        return getRatchetSessionIdentifier(context, aliceSessionId, bobSessionId)
    }

    fun getOobCalculation(
        context: Context,
        isInviter: Boolean,
        aliceSessionId: ByteArray,
        bobSessionId: ByteArray,
        longTermIdentificationPublicKey: Curve25519PublicKey,
        incomingLongTermIdentificationPublicKey: Curve25519PublicKey
    ) : ByteArray {
        val hashSessionIds = getRatchetSessionIdentifier(context, aliceSessionId, bobSessionId)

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
            hashSessionIds +
                hashLongTIPK1 +
                hashLongTIPK2
        ).also {
            return context.secureCopy(it, 24 / 8)
        }
    }


    private fun getLabelForEmoji(emoji: String, context: Context): String {
        return try {
            context.emojiDB.getLabel(emoji)
        } catch (_: IllegalStateException) {
            emoji
        }
    }

    fun getVerificationCodeAsEmoji(hash : ByteArray, context: Context) : OOBVerificationCode {
        val bytes = context.secureCopy(hash, 3)
        require(bytes.size == 3) { "Invalid number of bytes. We were supposed to have three" }

        val combined = ((bytes[0].toInt() and 0xFF) shl 16) or
            ((bytes[1].toInt() and 0xFF) shl 8) or
            ((bytes[2].toInt() and 0xFF))

        val part1 = (combined ushr 18) and 0x3F
        val part2 = (combined ushr 12) and 0X3F
        val part3 = (combined ushr 6) and 0X3F
        val part4 = (combined and 0x3F)

        val parts = listOf(part1, part2, part3, part4)

        var emojis = ""
        val emojiList = mutableListOf<String>()
        val labels = mutableListOf<String>()

        parts.forEach { part ->
            val emoji = EmojiSet.getEmojiForInt(part)
            emojis += emoji
            emojiList.add(emoji)
            val label = getLabelForEmoji(emoji, context)
            labels.add(label)
        }
        return OOBVerificationCode(OOBTypeEnum.EMOJI, emojis, labels, emojiList)
    }

    fun getVerificationCodeAsDecimals(hash: ByteArray, context: Context): OOBVerificationCode {
        val decimals = context.bytesToDecimal(hash)
        val droppedSign = decimals.drop(1)
        val firstSixDigits = droppedSign.take(6)
        val code = StringBuilder(firstSixDigits).insert(3, "-").toString()
        return OOBVerificationCode(OOBTypeEnum.DECIMAL, code, null, null)
    }

}

class OOBVerificationCode(val type: OOBTypeEnum, val secretCode: String, val meta: List<String>?, val emojiList: List<String>? = null)
