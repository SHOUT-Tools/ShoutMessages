package tools.shout.mobile.utils.encryption

import android.content.Context
import tools.shout.mobile.handshake.ShoutKeystore
import tools.shout.mobile.models.ShoutSessionId
import org.operatorfoundation.madh.Curve25519KeyPair
import org.operatorfoundation.madh.Curve25519PrivateKey
import org.operatorfoundation.madh.Curve25519PublicKey


// TODO: Add length checks.
class SecureStorageUtils(val context: Context) {

    fun putLongtermKeypairForConvo(keyPair: Curve25519KeyPair, sessionId: ShoutSessionId, address: String): ShoutKeystore{
        return try {
            ShoutKeystore(
                sessionId = sessionId,
                address = address,
                publicKey = keyPair.publicKey.bytes,
                privateKey = EncryptableCurve25519PrivateKey(keyPair.privateKey.bytes),
            ).also {
                it.save(context)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            throw e
        }
    }

    fun getLongtermLocalPublicKey(sessionId: ShoutSessionId): Curve25519PublicKey {
        return ShoutKeystore.get(context, sessionId)?.run {
            Curve25519PublicKey(this.publicKey!!)
        } ?: throw Exception("Cannot find keystore for session id: $sessionId")
    }

    fun getEncryptedEphemeralLocalPublicKey(sessionId: ShoutSessionId): ByteArray {
        return ShoutKeystore.get(context, sessionId)?.run {
            this.encryptedEphemeralLocalPublicKey
        } ?: throw Exception("Cannot find keystore for session id: $sessionId")
    }

    fun getLongtermRemotePublicKeyForConvo(sessionId: ShoutSessionId): Curve25519PublicKey {
        return ShoutKeystore.get(context, sessionId)?.run {
            Curve25519PublicKey(this.remotePublicKey!!)
        } ?: throw Exception("Cannot find keystore for session id: $sessionId")
    }

    fun putLongtermRemotePublicKeyForConvo(publicKey: Curve25519PublicKey, sessionId: ShoutSessionId) {
        ShoutKeystore.get(context, sessionId)?.let {
            it.remotePublicKey = publicKey.bytes
            it.update(context)
        } ?: throw Exception("Cannot find keystore for session id: $sessionId")
    }

    fun putLocalEphemeralPublicKey(bytes: ByteArray, sessionId: ShoutSessionId) {
        ShoutKeystore.get(context, sessionId)?.let {
            it.encryptedEphemeralLocalPublicKey = bytes
        }
    }

    fun putLocalEphemeralPrivateKey(key: Curve25519PrivateKey, sessionId: ShoutSessionId) {
        ShoutKeystore.get(context, sessionId)?.let {
            it.ephemeralPrivateKey = key.bytes
        }
    }

    fun putSecret(bytes: ByteArray, sessionId: ShoutSessionId) {
        ShoutKeystore.get(context, sessionId)?.let {
            it.secret = bytes
        }
    }

    fun getSecret(sessionId: ShoutSessionId): ByteArray {
        return ShoutKeystore.get(context, sessionId)?.run {
            this.secret
        } ?: throw Exception("Cannot find keystore for session id: $sessionId")
    }

}
