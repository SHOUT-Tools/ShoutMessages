package org.gisa.shout.services.codec.models

import org.gisa.shout.Constants.UUID_BYTE_LENGTH
import org.gisa.shout.services.content.handlers.EncodableShoutMessage
import org.gisa.shout.services.content.handlers.HANDSHAKE_DECLARATION_BYTE
import org.gisa.shout.services.content.handlers.ShoutHandshakeCode
import org.operatorfoundation.madh.Curve25519PublicKey
import java.util.UUID



sealed class ShoutEncodableHandshakeMessage(): EncodableShoutMessage {


    companion object {

        val HANDSHAKE_ANNOUNCEMENT_POS = 0
        val HANDSHAKE_TYPE_POS = 1

        fun decodeIncomingHandshakePayload(byteArray: ByteArray): ShoutEncodableHandshakeMessage? {
            val categoryByte = byteArray[HANDSHAKE_TYPE_POS]

            // Reverse lookup
            val category = ShoutHandshakeCode.entries.firstOrNull {
                it.byteValue == categoryByte
            }

            val payload = byteArray.drop(2).toByteArray()

            return when(category) {
                ShoutHandshakeCode.INVITE_TO_SHOUT -> {
                    InvitationToShout.decode(payload)
                }

                ShoutHandshakeCode.OFFER_PUBLIC_KEY -> {
                    OfferPublicKeyAndSessionUUID.decode(payload)
                }

                else -> throw Error("Could not categorize incoming Shout handshake")
            }
        }
    }

    class InvitationToShout(val invitationHash: ByteArray): EncodableShoutMessage, ShoutEncodableHandshakeMessage() {
        val metaBytes = byteArrayOf(
            HANDSHAKE_DECLARATION_BYTE,
            ShoutHandshakeCode.INVITE_TO_SHOUT.byteValue
        )

        override fun toBytesForSending(): ByteArray {
            val merged = metaBytes + invitationHash
            return merged
        }

        companion object {

            fun decode(byteArray: ByteArray): ShoutEncodableHandshakeMessage {
                return ShoutEncodableHandshakeMessage.InvitationToShout(byteArray)
            }

        }

    }

    class OfferPublicKeyAndSessionUUID(val key: Curve25519PublicKey, val sessionId: UUID): EncodableShoutMessage, ShoutEncodableHandshakeMessage() {
        val metaBytes = byteArrayOf(
            HANDSHAKE_DECLARATION_BYTE,
            ShoutHandshakeCode.OFFER_PUBLIC_KEY.byteValue
        )

        override fun toBytesForSending(): ByteArray {
            val encodedKeyBytes = key.bytes
            val sessionIdBytes = sessionId.toString().encodeToByteArray()   // TODO: Correct?
            return metaBytes + encodedKeyBytes + sessionIdBytes
        }

        companion object {

            fun decode(byteArray: ByteArray): ShoutEncodableHandshakeMessage {
                val uuidBytes = byteArray.takeLast(UUID_BYTE_LENGTH).toByteArray()
                val keyBytes = byteArray.take(32).toByteArray()
                val key = Curve25519PublicKey(keyBytes) // <--- issue came from here
                val uuid = UUID.nameUUIDFromBytes(uuidBytes)
                return ShoutEncodableHandshakeMessage.OfferPublicKeyAndSessionUUID(key, uuid)
            }

        }
    }

}
