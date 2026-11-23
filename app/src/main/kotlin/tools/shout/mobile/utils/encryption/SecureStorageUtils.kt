package tools.shout.mobile.utils.encryption

import android.content.Context
import tools.shout.mobile.handshake.SecureKeystore
import tools.shout.mobile.models.ShoutSessionId
import org.operatorfoundation.madh.Curve25519KeyPair
import org.operatorfoundation.madh.Curve25519PrivateKey
import org.operatorfoundation.madh.Curve25519PublicKey


// TODO: Add length checks.
class SecureStorageUtils(val context: Context) {

    fun putLongtermKeypair(keypair: Curve25519KeyPair, sessionId: ShoutSessionId, address: String): SecureKeystore {
        return try {
            SecureKeystore(
                sessionId = sessionId,
                address = address,
                longtermPublicKey = keypair.publicKey.bytes,
                longtermPrivateKey = EncryptableCurve25519PrivateKey(keypair.privateKey.bytes),
            ).also {
                it.save(context)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            throw e
        }
    }

    fun putEphemeralKeypair(keypair: Curve25519KeyPair, sessionId: ShoutSessionId) {
        SecureKeystore.get(context, sessionId)?.let {
            it.ephemeralPublicKey = keypair.publicKey.bytes
            it.ephemeralPrivateKey = EncryptableCurve25519PrivateKey(keypair.privateKey.bytes)
        }
    }

    fun getLongtermLocalPublicKey(sessionId: ShoutSessionId): Curve25519PublicKey {
        return SecureKeystore.get(context, sessionId)?.run {
            Curve25519PublicKey(this.longtermPublicKey!!)
        } ?: throw Exception("Cannot find keystore for session id: $sessionId")
    }

    fun getLongtermLocalPrivateKey(sessionId: ShoutSessionId): Curve25519PrivateKey {
        return SecureKeystore.get(context, sessionId)?.run {
            Curve25519PrivateKey(this.longtermPrivateKey!!.bytes())
        } ?: throw Exception("Cannot retrieve private key for session id: $sessionId")
    }

    fun getEphemeralLocalPublicKey(sessionId: ShoutSessionId): Curve25519PublicKey {
        return SecureKeystore.get(context, sessionId)?.run {
            Curve25519PublicKey(this.longtermPublicKey!!)
        } ?: throw Exception("Cannot find keystore for session id: $sessionId")
    }

    fun putSecret(bytes: ByteArray, sessionId: ShoutSessionId) {
        SecureKeystore.get(context, sessionId)?.let {
            it.sharedSecret = bytes.copyOf()
        }
    }

    fun getSecret(sessionId: ShoutSessionId): ByteArray {
        return SecureKeystore.get(context, sessionId)?.run {
            this.sharedSecret
        } ?: throw Exception("Cannot find keystore for session id: $sessionId")
    }

    fun putSecretHandshakeKey(bytes: ByteArray, sessionId: ShoutSessionId) {
        SecureKeystore.get(context, sessionId)?.let {
            it.secretHandshakeKey = bytes.copyOf()
        }
    }

    fun getSecretHandshakeKey(sessionId: ShoutSessionId): ByteArray {
        return SecureKeystore.get(context, sessionId)?.run {
            this.secretHandshakeKey
        } ?: throw Exception("Cannot find keystore for session id: $sessionId")
    }

    fun putRemoteEphemeralKey(bytes: ByteArray, sessionId: ShoutSessionId) {
        SecureKeystore.get(context, sessionId)?.let {
            it.remoteEphemeralPublicKey = bytes
        }
    }

    fun getRemoteEphemeralKey(sessionId: ShoutSessionId): ByteArray {
        return SecureKeystore.get(context, sessionId)?.run {
            this.remoteEphemeralPublicKey
        } ?: throw Exception("Couldn't find remote ephemeral key for session id: $sessionId")
    }



}
