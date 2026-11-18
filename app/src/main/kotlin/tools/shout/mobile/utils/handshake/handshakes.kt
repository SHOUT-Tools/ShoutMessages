package tools.shout.mobile.utils.handshake

import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.madh.SessionIdentifier
import tools.shout.mobile.services.content.handlers.HANDSHAKE_DECLARATION_BYTE
import tools.shout.mobile.services.content.handlers.HandshakeCode
import java.nio.ByteBuffer

/**
 * Revised handshake
 */
sealed interface HandshakeEncodableAsSMS {
    val code: HandshakeCode
    fun toBytes(): ByteArray
    fun fromBytes(bytes: ByteArray): HandshakeMessage

    // TODO: And handler for what to do after we receive it, e.g. create ephemeral keys? Or is that encompassed?
}

const val HANDSHAKE_DECLARATION_BYTE: Byte = 0x48      // "H"

sealed class HandshakeMessage(): HandshakeEncodableAsSMS

val LENGTH_HANDSHAKE_PREFIX = 2
val LENGTH_SESSION_ID = 16
val LENGTH_PUBLIC_KEY = 32

// TODO: The incoming handshake util checks for identifier byte, categorizes handshake, throws error if invalid

class HandshakeInvitation(val sessionId: SessionIdentifier, val longtermPublicKey: Curve25519PublicKey): HandshakeMessage() {
    override val code = HandshakeCode.INVITE

    override fun toBytes(): ByteArray {
        val buffer = ByteBuffer.allocate(
            LENGTH_HANDSHAKE_PREFIX +
            sessionId.bytes.size +
            longtermPublicKey.bytes.size
        )

        buffer.put(getHandshakePrefix(code))
        buffer.put(sessionId.bytes)
        buffer.put(longtermPublicKey.bytes)
        return buffer.array()

    }

    override fun fromBytes(bytes: ByteArray): HandshakeMessage {
        val expectedLength = LENGTH_HANDSHAKE_PREFIX + LENGTH_SESSION_ID + LENGTH_PUBLIC_KEY
        if (bytes.size != expectedLength) {
            throw SecurityException("Did not receive expected byte length")
        }
        val payload = bytes.drop(LENGTH_HANDSHAKE_PREFIX)
        val sessionIdBytes = payload.take(LENGTH_SESSION_ID)
        val longtermPublicKeyBytes = payload.subList(LENGTH_SESSION_ID, payload.size)

        val sessionId = SessionIdentifier(sessionIdBytes.toByteArray())
        val longtermPublicKey = Curve25519PublicKey(longtermPublicKeyBytes.toByteArray())

        return HandshakeInvitation(
            sessionId, longtermPublicKey
        )
    }

}


class HandshakeAcceptance(val sessionId: SessionIdentifier, val publicKey: Curve25519PublicKey, val ephemeralPublicKey: Curve25519PublicKey): HandshakeMessage() {
    override val code = HandshakeCode.ACCEPTANCE

    override fun toBytes(): ByteArray {
        TODO("Not yet implemented")
    }

    override fun fromBytes(bytes: ByteArray): HandshakeMessage {
        TODO("Not yet implemented")
    }
}

class HandshakeCompletion(val ephemeralPublicKey: Curve25519PublicKey): HandshakeMessage() {
    override val code = HandshakeCode.COMPLETION

    override fun toBytes(): ByteArray {
        TODO("Not yet implemented")
    }

    override fun fromBytes(bytes: ByteArray): HandshakeMessage {
        TODO("Not yet implemented")
    }
}

fun getHandshakePrefix(code: HandshakeCode): ByteArray {
    return arrayOf(
        HANDSHAKE_DECLARATION_BYTE,
        code.byteValue
    ).toByteArray()
}


