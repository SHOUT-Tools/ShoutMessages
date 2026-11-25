package tools.shout.mobile.ratchets.models

import kotlinx.serialization.Serializable
import org.operatorfoundation.madh.Curve25519KeyPair
import org.operatorfoundation.madh.Curve25519PrivateKey
import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.ratchet.models.RatchetState
import org.operatorfoundation.ratchet.models.keys.ChainKey
import org.operatorfoundation.ratchet.models.keys.MessageKey
import org.operatorfoundation.ratchet.models.keys.RootKey
import org.operatorfoundation.ratchet.models.keys.SharedKey
import tools.shout.mobile.ratchets.Ratchets


/**
 * EncodedRatchetState
 *
 */

@Serializable
class EncodedRatchetState(
    val sessionIdentifier: ByteArray,
    val rootKey: ByteArray,
    val messageNumber: Int = 0,
    val chainKey: ByteArray?,
    val sharedKey: ByteArray?,
    val messageKey: ByteArray?,
    val localEphemeralKeypair: ByteArray,
    val remoteEphemeralPublicKey: ByteArray,
    val skippedKeys: Map<Int, ByteArray>? = null,   // Future feature
    val counterIn: Int = 0,
    val counterOut: Int = 0
) : AutoCloseable {

    fun deserialize(): RatchetState {
        return RatchetState(
            sessionId = sessionIdentifier,  // No relation to the IDs in SecureSession
            rootKey = RootKey(rootKey),
            messageNumber = messageNumber,
            chainKey = if (chainKey != null) ChainKey(chainKey) else null,
            sharedKey = if (sharedKey != null) SharedKey(sharedKey) else null,
            messageKey = if (messageKey != null) MessageKey(messageKey) else null,
            localEphemeralKeypair = if (localEphemeralPublicKey == null || localEphemeralPrivateKey == null) null
            else Curve25519KeyPair(
                Curve25519PublicKey(localEphemeralPublicKey),
                Curve25519PrivateKey(localEphemeralPrivateKey)
            ),
            remoteEphemeralPublicKey = if (remoteEphemeralPublicKey != null) Curve25519PublicKey(remoteEphemeralPublicKey) else null
        )
    }

    private var isClosed = false
    override fun close() {
        if (isClosed) return
        rootKey.fill(0)
        chainKey?.fill(0)
        sharedKey?.fill(0)
        messageKey?.fill(0)
        localEphemeralPublicKey?.fill(0)
        localEphemeralPrivateKey?.fill(0)
        remoteEphemeralPublicKey.fill(0)
    }

    fun use(block: (EncodedRatchetState) -> Unit) {
        if (isClosed) throw IllegalStateException("Cannot use zeroed RatchetState")
        block(this)
    }

    override fun equals(other: Any?): Boolean {
        throw SecurityException("Equals function disabled for security purposes")
    }

    override fun hashCode(): Int {
        throw SecurityException("Hash code disabled for security purposes")
    }

}



/**
 * Serialize()
 *
 * Extension to encryption library functions. Encode into something we can save to the DB
 */

fun RatchetState.serialize(): EncodedRatchetState {
    return EncodedRatchetState(
        sessionIdentifier = this.sessionId,
        rootKey = this.rootKey.bytes,
        messageNumber = this.messageNumber,
        chainKey = this.chainKey?.bytes,
        sharedKey = this.sharedKey?.bytes,
        messageKey = this.messageKey?.bytes,
        localEphemeralKeypair = TODO("Implement this!"),
        localEphemeralPublicKey = this.localEphemeralKeypair?.publicKey?.bytes,
        localEphemeralPrivateKey = this.localEphemeralKeypair?.privateKey?.bytes,
        remoteEphemeralPublicKey = this.remoteEphemeralPublicKey?.bytes
    )
}
