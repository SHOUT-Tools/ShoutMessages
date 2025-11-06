package org.gisa.shout.services.codec.models

import org.gisa.shout.services.content.handlers.EncodableShoutMessage
import org.gisa.shout.services.content.handlers.ShoutHandshakeCode
import java.security.PublicKey
import java.util.UUID


sealed class ShoutEncodableHandshakeMessage(): EncodableShoutMessage {

    companion object {
        fun decode(byteArray: ByteArray): ShoutEncodableHandshakeMessage? {
            val categoryByte = byteArray.first()
            val category = ShoutHandshakeCode.entries.firstOrNull {
                it.byteValue == categoryByte
            }
            val payload = byteArray.drop(1).toByteArray()

            return when(category) {
                ShoutHandshakeCode.INVITE_TO_SHOUT -> {
                    InvitationToShout.decode(payload)
                }

                ShoutHandshakeCode.ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY -> {
                    AcceptShoutInvitationAndSharePublicKey.decode(payload)
                }

                ShoutHandshakeCode.RECIPROCATE_WITH_PUBLIC_KEY -> {
                    CompleteHandshakeSharingOtherPublicKey.decode(payload)
                }

                null -> throw Exception("Could not categorize incoming Shout handshake")
            }
        }
    }

    class InvitationToShout(var invitationHash: ByteArray?): EncodableShoutMessage, ShoutEncodableHandshakeMessage() {
        val metaByte = byteArrayOf(ShoutHandshakeCode.INVITE_TO_SHOUT.byteValue)

        override fun encode(): ByteArray {
            val data = invitationHash ?: throw Exception("Tried to encode a Shout invitation but it was missing the hash payload.")
            return metaByte + data
        }

        companion object {

            fun decode(byteArray: ByteArray): ShoutEncodableHandshakeMessage {

            }

        }

    }

    class AcceptShoutInvitationAndSharePublicKey(val key: PublicKey, val sessionId: UUID): EncodableShoutMessage, ShoutEncodableHandshakeMessage() {
        val metaByte = byteArrayOf(ShoutHandshakeCode.ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY.byteValue)

        override fun encode(): ByteArray {
            val encodedKeyBytes = key.encoded
            val sessionIdBytes = sessionId.toString().encodeToByteArray()   // TODO: Correct?
            return metaByte + encodedKeyBytes + sessionIdBytes
        }

        companion object {

            fun decode(byteArray: ByteArray): ShoutEncodableHandshakeMessage {

            }

        }
    }

    class CompleteHandshakeSharingOtherPublicKey(val key: PublicKey): EncodableShoutMessage, ShoutEncodableHandshakeMessage() {
        val metaByte = byteArrayOf(ShoutHandshakeCode.RECIPROCATE_WITH_PUBLIC_KEY.byteValue)

        override fun encode(): ByteArray {
            val encodedKeyBytes = key.encoded
            return metaByte + encodedKeyBytes
        }

        companion object {

            fun decode(byteArray: ByteArray): ShoutEncodableHandshakeMessage {

            }

        }
    }
}
