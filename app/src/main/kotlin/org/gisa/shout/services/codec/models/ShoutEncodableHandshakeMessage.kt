package org.gisa.shout.services.codec.models

import org.gisa.shout.Constants.UUID_BYTE_LENGTH
import org.gisa.shout.services.content.handlers.EncodableShoutMessage
import org.gisa.shout.services.content.handlers.ShoutHandshakeCode
import org.operatorfoundation.madh.Curve25519PublicKey
import java.util.UUID



sealed class ShoutEncodableHandshakeMessage(): EncodableShoutMessage {

    companion object {

        fun decode(byteArray: ByteArray): ShoutEncodableHandshakeMessage? {
            val categoryByte = byteArray.first()
            if (categoryByte.toInt() == 0x48) {
                throw Error("Improperly received handshake content meta when trying to parse handshake message")
            }

            val category = ShoutHandshakeCode.entries.firstOrNull {
                it.byteValue == categoryByte
            }
            val payload = byteArray.drop(1).toByteArray()

            return when(category) {
                ShoutHandshakeCode.INVITE_TO_SHOUT -> {
                    InvitationToShout.decode(payload)
                }

                ShoutHandshakeCode.ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY -> {
                    OfferPublicKeyAndSessionUUID.decode(payload)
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

        override fun toBytes(): ByteArray {
            val data = invitationHash ?: throw Exception("Tried to encode a Shout invitation but it was missing the hash payload.")
            val merged = metaByte + data
            return merged
        }

        companion object {

            fun decode(byteArray: ByteArray): ShoutEncodableHandshakeMessage {
                return ShoutEncodableHandshakeMessage.InvitationToShout(byteArray)
            }

        }

    }

    class OfferPublicKeyAndSessionUUID(val key: Curve25519PublicKey, val sessionId: UUID): EncodableShoutMessage, ShoutEncodableHandshakeMessage() {
        val metaByte = byteArrayOf(ShoutHandshakeCode.OFFER_PUBLIC_KEY.byteValue)

        override fun toBytes(): ByteArray {
            val encodedKeyBytes = key.bytes
            val sessionIdBytes = sessionId.toString().encodeToByteArray()   // TODO: Correct?
            return metaByte + encodedKeyBytes + sessionIdBytes
        }

        companion object {

            fun decode(byteArray: ByteArray): ShoutEncodableHandshakeMessage {
                val uuidBytes = byteArray.takeLast(UUID_BYTE_LENGTH).toByteArray()
//                val keyBytes = byteArray.dropLast(UUID_BYTE_LENGTH).toByteArray()
                val keyBytes = byteArray.take(32).toByteArray()
//                val spec = X509EncodedKeySpec(keyBytes)
//                val key = KeyFactory.getInstance("X25519").generatePublic(spec) as PublicKey
                val key = Curve25519PublicKey(keyBytes) // <--- issue came from here
                val uuid = UUID.nameUUIDFromBytes(uuidBytes)
                return ShoutEncodableHandshakeMessage.OfferPublicKeyAndSessionUUID(key, uuid)
            }

        }
    }

//    class CompleteHandshakeSharingOtherPublicKey(val key: Curve25519PublicKey): EncodableShoutMessage, ShoutEncodableHandshakeMessage() {
//        val metaByte = byteArrayOf(ShoutHandshakeCode.RECIPROCATE_WITH_PUBLIC_KEY.byteValue)
//
//        override fun toBytes(): ByteArray {
//            val encodedKeyBytes = key.bytes
//            return metaByte + encodedKeyBytes
//        }
//
//        companion object {
//
//            fun decode(byteArray: ByteArray): ShoutEncodableHandshakeMessage {
////                val spec = X509EncodedKeySpec(byteArray)
////                val key = KeyFactory.getInstance("X25519").generatePublic(spec) as PublicKey
//                val key = Curve25519PublicKey(byteArray)
//                return ShoutEncodableHandshakeMessage.CompleteHandshakeSharingOtherPublicKey(key)
//            }
//
//        }
//    }
}
