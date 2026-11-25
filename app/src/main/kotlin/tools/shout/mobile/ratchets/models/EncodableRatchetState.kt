package tools.shout.mobile.ratchets.models

import kotlinx.serialization.Serializable
import org.operatorfoundation.madh.Curve25519KeyPair
import org.operatorfoundation.madh.Curve25519PrivateKey
import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.ratchet.models.RatchetState
import org.operatorfoundation.ratchet.models.keys.ChainKey
import org.operatorfoundation.ratchet.models.keys.EphemeralPublicKey
import org.operatorfoundation.ratchet.models.keys.MessageKey
import org.operatorfoundation.ratchet.models.keys.RootKey
import org.operatorfoundation.ratchet.models.keys.SharedKey
import org.operatorfoundation.ratchet.models.keys.secure.EphemeralKeypair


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
    val localEphemeralPublicKey: ByteArray?,
    val localEphemeralPrivateKey: ByteArray?,
    val remoteEphemeralPublicKey: ByteArray,
    val skippedKeys: Map<Int, ByteArray>? = null,   // Future feature
    val counterIn: Int = 0,
    val counterOut: Int = 0
) : AutoCloseable {

    fun deserialize(): RatchetState {
        require(localEphemeralPublicKey != null) { "Local ephemeral public key was null" }
        require(localEphemeralPrivateKey != null) { "Local ephemeral private key was null" }

        return RatchetState(
            sessionId = sessionIdentifier,  // No relation to the IDs in SecureSession
            rootKey = RootKey(rootKey.copyOf()),
            messageNumber = messageNumber,
            chainKey = if (chainKey != null) ChainKey(chainKey.copyOf()) else null,
            sharedKey = if (sharedKey != null) SharedKey(sharedKey.copyOf()) else null,
            messageKey = if (messageKey != null) MessageKey(messageKey.copyOf()) else null,
            localEphemeralKeypair = EphemeralKeypair(
                Curve25519KeyPair(
                    Curve25519PublicKey(localEphemeralPublicKey.copyOf()),
                    Curve25519PrivateKey(localEphemeralPrivateKey.copyOf())
                )
            ),
            remoteEphemeralPublicKey = EphemeralPublicKey(remoteEphemeralPublicKey.copyOf()),
            skippedKeys = skippedKeys,
            counterIn = counterIn,
            counterOut = counterOut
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
        isClosed = true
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
    var localEphemeralPublicKey: ByteArray? = null
    var localEphemeralPrivateKey: ByteArray? = null
    var remoteEphemeralPublicKey: ByteArray? = null

    try {
        localEphemeralKeypair.consume { public, private ->
            localEphemeralPublicKey = public.copyBytes()
            localEphemeralPrivateKey = private.copyBytes()
        }
        remoteEphemeralPublicKey = this.remoteEphemeralPublicKey.copyBytes()

        return EncodedRatchetState(
            sessionIdentifier = this.sessionId,
            rootKey = this.rootKey.copyBytes(),
            messageNumber = this.messageNumber,
            chainKey = this.chainKey?.copyBytes(),
            sharedKey = this.sharedKey?.copyBytes(),
            messageKey = this.messageKey?.copyBytes(),
            localEphemeralPublicKey = localEphemeralPublicKey,
            localEphemeralPrivateKey = localEphemeralPrivateKey,
            remoteEphemeralPublicKey = remoteEphemeralPublicKey,
            skippedKeys = this.skippedKeys,
            counterIn = this.counterIn,
            counterOut = this.counterOut
        )
    }
    catch(e: Exception) {
        throw e
    }
    finally {
        localEphemeralPublicKey?.fill(0)
        localEphemeralPrivateKey?.fill(0)
        remoteEphemeralPublicKey?.fill(0)
    }
}
