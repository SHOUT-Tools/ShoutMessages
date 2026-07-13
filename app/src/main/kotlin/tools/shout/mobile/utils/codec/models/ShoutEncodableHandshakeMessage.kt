package tools.shout.mobile.utils.codec.models

import tools.shout.mobile.Constants.IDENTIFIER_BYTE_LENGTH
import tools.shout.mobile.Constants.PUBLIC_KEY_BYTE_LENGTH
import tools.shout.mobile.services.content.handlers.HANDSHAKE_DECLARATION_BYTE
import tools.shout.mobile.services.content.handlers.ShoutHandshakeCode
import tools.shout.mobile.utils.content.handlers.EncodableShoutMessage
import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.madh.SessionIdentifier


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
                    OfferPublicKeyAndSessionIdentifier.decode(payload)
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

    class OfferPublicKeyAndSessionIdentifier(val key: Curve25519PublicKey, val sessionIdentifier: SessionIdentifier): EncodableShoutMessage, ShoutEncodableHandshakeMessage() {
        val metaBytes = byteArrayOf(
            HANDSHAKE_DECLARATION_BYTE,
            ShoutHandshakeCode.OFFER_PUBLIC_KEY.byteValue
        )

        override fun toBytesForSending(): ByteArray {
            val encodedKeyBytes = key.bytes
            val sessionIdBytes = sessionIdentifier.bytes
            return metaBytes + encodedKeyBytes + sessionIdBytes
        }

        companion object {

            fun decode(byteArray: ByteArray): ShoutEncodableHandshakeMessage {
                val identifierBytes = byteArray.takeLast(IDENTIFIER_BYTE_LENGTH).toByteArray()
                val keyBytes = byteArray.take(PUBLIC_KEY_BYTE_LENGTH).toByteArray()

                val identifier = SessionIdentifier(identifierBytes)
                val key = Curve25519PublicKey(keyBytes) // <--- issue came from here

                return ShoutEncodableHandshakeMessage.OfferPublicKeyAndSessionIdentifier(key, identifier)
            }

        }
    }

}
