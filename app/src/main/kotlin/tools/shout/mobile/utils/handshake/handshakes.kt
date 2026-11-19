package tools.shout.mobile.utils.handshake

import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.madh.SessionIdentifier
import tools.shout.mobile.services.content.handlers.HandshakeStep
import java.nio.ByteBuffer

/**
 * Revised handshake
 */


sealed interface HandshakeEncodableAsSMS {
    val code: HandshakeStep
    fun toBytes(): ByteArray
}

const val HANDSHAKE_DECLARATION_BYTE: Byte = 0x48      // "H"
const val HANDSHAKE_TYPE_POS = 1

sealed class HandshakeMessage(): HandshakeEncodableAsSMS {

    companion object {
        fun categorize(smsMessage: ByteArray): HandshakeStep? {
            return HandshakeStep.entries.firstOrNull {
                it.byteValue == smsMessage[HANDSHAKE_TYPE_POS]
            }
        }
    }
}

val LENGTH_HANDSHAKE_PREFIX = 2
val LENGTH_SESSION_ID = 16
val LENGTH_PUBLIC_KEY = 32
val LENGTH_ENCRYPTED_KEY = 32 // TODO: Right?

// TODO: The incoming handshake util checks for identifier byte, categorizes handshake, throws error if invalid

class HandshakeInvitation(val sessionId: SessionIdentifier, val longtermPublicKey: Curve25519PublicKey): HandshakeMessage() {
    override val code = HandshakeStep.INVITE

    override fun toBytes(): ByteArray {
        val sessionId = sessionId

        val buffer = ByteBuffer.allocate(
            LENGTH_HANDSHAKE_PREFIX +
            sessionId.bytes.size +
            longtermPublicKey.bytes.size
        )
        buffer.put(getHandshakePrefix(code))
            .put(sessionId.bytes)
            .put(longtermPublicKey.bytes)
        return buffer.array()

    }

    companion object {
        fun fromBytes(bytes: ByteArray): HandshakeMessage {
            val expectedLength = LENGTH_HANDSHAKE_PREFIX + LENGTH_SESSION_ID + LENGTH_PUBLIC_KEY
            require(bytes.size != expectedLength) { throw SecurityException("Did not receive expected byte array length") }
            val payload = bytes.drop(LENGTH_HANDSHAKE_PREFIX)
            val sessionIdBytes = payload.take(LENGTH_SESSION_ID).toByteArray()
            val longtermPublicKeyBytes = payload.subList(LENGTH_SESSION_ID, payload.size).toByteArray()

            val sessionId = SessionIdentifier(sessionIdBytes)
            val longtermPublicKey = Curve25519PublicKey(longtermPublicKeyBytes)

            return HandshakeInvitation(
                sessionId, longtermPublicKey
            )
        }
    }
}


// TODO: Be thinking about where in the code we set up a secure ephemeral key
// TODO: Can this all be DRY with each initiated with an array of codes and fields

class HandshakeAcceptance(val sessionIdentifier: SessionIdentifier, val publicKey: Curve25519PublicKey, val encryptedEphemeralKey: ByteArray?): HandshakeMessage() {
    override val code = HandshakeStep.ACCEPTANCE

    override fun toBytes(): ByteArray {
        require(encryptedEphemeralKey != null) { "No ephemeral key found" }
        val sessionId = sessionIdentifier.bytes

        val buffer = ByteBuffer.allocate(
            LENGTH_HANDSHAKE_PREFIX +
            sessionId.size +
            publicKey.bytes.size +
            encryptedEphemeralKey.size
        )
        buffer
            .put(getHandshakePrefix(code))
            .put(sessionIdentifier.bytes)
            .put(publicKey.bytes)
            .put(encryptedEphemeralKey)
        return buffer.array()
    }

    companion object {

        fun fromBytes(bytes: ByteArray): HandshakeMessage {
            val expectedLength = LENGTH_HANDSHAKE_PREFIX + LENGTH_SESSION_ID + LENGTH_PUBLIC_KEY + LENGTH_ENCRYPTED_KEY
            require(bytes.size != expectedLength) { throw SecurityException("Did not receive expected byte array length") }

            val payload = bytes.drop(LENGTH_HANDSHAKE_PREFIX)
            val sessionIdBytes = payload.take(LENGTH_SESSION_ID).toByteArray()
            val longtermPublicKeyBytes = payload.subList(LENGTH_SESSION_ID, payload.size).toByteArray()
            val encryptedEphemeralKeyBytes = payload.subList(LENGTH_SESSION_ID + LENGTH_PUBLIC_KEY, payload.size).toByteArray()

            val sessionId = SessionIdentifier(sessionIdBytes)
            val longtermPublicKey = Curve25519PublicKey(longtermPublicKeyBytes)

            return HandshakeAcceptance(
                sessionId, longtermPublicKey, encryptedEphemeralKeyBytes
            )
        }
    }


}

class HandshakeCompletion(val encryptedEphemeralKey: ByteArray?): HandshakeMessage() {
    override val code = HandshakeStep.COMPLETION

    override fun toBytes(): ByteArray {
        require(encryptedEphemeralKey != null) { "No ephemeral key found" }
        val buffer = ByteBuffer.allocate(
            LENGTH_HANDSHAKE_PREFIX +
                encryptedEphemeralKey.size
        )
        buffer
            .put(getHandshakePrefix(code))
            .put(encryptedEphemeralKey)
        return buffer.array()
    }

    companion object {
        fun fromBytes(bytes: ByteArray): HandshakeMessage {
            val expectedLength = LENGTH_HANDSHAKE_PREFIX + LENGTH_ENCRYPTED_KEY
            require(bytes.size != expectedLength) { throw SecurityException("Did not receive expected byte array length") }

            val payload = bytes.drop(LENGTH_HANDSHAKE_PREFIX)
            val encryptedEphemeralKey = payload.take(LENGTH_ENCRYPTED_KEY).toByteArray()

            return HandshakeCompletion(
                encryptedEphemeralKey
            )
        }
    }
}

fun getHandshakePrefix(code: HandshakeStep): ByteArray {
    return arrayOf(
        HANDSHAKE_DECLARATION_BYTE,
        code.byteValue
    ).toByteArray()
}
