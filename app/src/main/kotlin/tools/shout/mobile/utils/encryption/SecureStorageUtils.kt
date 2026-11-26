package tools.shout.mobile.utils.encryption

import android.content.Context
import tools.shout.mobile.handshake.SecureKeystore
import tools.shout.mobile.models.SessionId
import org.operatorfoundation.madh.Curve25519KeyPair
import org.operatorfoundation.madh.Curve25519PrivateKey
import org.operatorfoundation.madh.Curve25519PublicKey


// TODO: Add length checks.
class SecureStorageUtils(val context: Context) {

    fun createKeystoreAndPutLongtermKeypair(keypair: Curve25519KeyPair, sessionId: SessionId, address: String): SecureKeystore {
        return try {
            val existing = SecureKeystore.getWithPrivateKeys(context, sessionId)
            SecureKeystore(
                id = existing?.id ?: 0,
                sessionId = sessionId,
                address = address,
                longtermPublicKey = keypair.publicKey.bytes,
                longtermPrivateKey = EncryptableCurve25519PrivateKey(keypair.privateKey.bytes),
                remoteLongtermPublicKey = existing?.remoteLongtermPublicKey,
                ephemeralPublicKey = existing?.ephemeralPublicKey,
                ephemeralPrivateKey = existing?.ephemeralPrivateKey,
                remoteEphemeralPublicKey = existing?.remoteEphemeralPublicKey,
                sharedSecret = existing?.sharedSecret,
                secretHandshakeKey = existing?.secretHandshakeKey
            ).also {
                it.save(context)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            throw e
        }
    }

    fun putEphemeralKeypair(keypair: Curve25519KeyPair, sessionId: SessionId) {
        SecureKeystore.getWithPrivateKeys(context, sessionId)?.let {
            it.ephemeralPublicKey = keypair.publicKey.bytes
            it.ephemeralPrivateKey = EncryptableCurve25519PrivateKey(keypair.privateKey.bytes)
            it.update(context)
        }
    }

    fun getLongtermLocalPublicKey(sessionId: SessionId): Curve25519PublicKey {
        return SecureKeystore.getLimited(context, sessionId)?.run {
            Curve25519PublicKey(this.longtermPublicKey!!)
        } ?: throw Exception("Cannot retrieve longterm local public key for session id: $sessionId")
    }

    fun getLongtermLocalPrivateKey(sessionId: SessionId): Curve25519PrivateKey {
        return SecureKeystore.getWithPrivateKeys(context, sessionId)?.run {
            Curve25519PrivateKey(this.longtermPrivateKey!!.bytes())
        } ?: throw Exception("Cannot retrieve private key for session id: $sessionId")
    }

    fun getEphemeralLocalPublicKey(sessionId: SessionId): Curve25519PublicKey {
        return SecureKeystore.getLimited(context, sessionId)?.run {
            Curve25519PublicKey(this.ephemeralPublicKey!!)
        } ?: throw Exception("Cannot retrieve ephemeral public key for session id: $sessionId")
    }

    fun putSecret(bytes: ByteArray, sessionId: SessionId) {
        SecureKeystore.getWithPrivateKeys(context, sessionId)?.let {
            it.sharedSecret = bytes.copyOf()
            it.update(context)
        }
    }

    fun getSecret(sessionId: SessionId): ByteArray {
        return SecureKeystore.getWithPrivateKeys(context, sessionId)?.run {
            this.sharedSecret
        } ?: throw Exception("Cannot find keystore for session id: $sessionId")
    }

    fun putSecretHandshakeKey(bytes: ByteArray, sessionId: SessionId) {
        SecureKeystore.getWithPrivateKeys(context, sessionId)?.let {
            it.secretHandshakeKey = bytes.copyOf()
            it.update(context)
        }
    }

    fun getSharedHandshakeKey(sessionId: SessionId): ByteArray {
        return SecureKeystore.getWithPrivateKeys(context, sessionId)?.run {
            this.secretHandshakeKey
        } ?: throw Exception("Cannot retrieve secret-derived handshake key for session id: $sessionId")
    }

    fun putRemoteLongtermPublicKey(bytes: ByteArray, sessionId: SessionId) {
        SecureKeystore.getWithPrivateKeys(context, sessionId)?.let {
            it.remoteLongtermPublicKey = bytes
            it.update(context)
        }
    }

    fun getRemoteLongtermPublicKey(sessionId: SessionId): Curve25519PublicKey {
        return SecureKeystore.getLimited(context, sessionId)?.run {
            Curve25519PublicKey(this.remoteLongtermPublicKey!!)
        } ?: throw Exception("Cannot retrieve remote longterm public key for session id: $sessionId")
    }

    fun putRemoteEphemeralKey(bytes: ByteArray, sessionId: SessionId) {
        SecureKeystore.getWithPrivateKeys(context, sessionId)?.let {
            it.remoteEphemeralPublicKey = bytes
            it.update(context)
        }
    }

    fun getRemoteEphemeralKey(sessionId: SessionId): ByteArray {
        return SecureKeystore.getLimited(context, sessionId)?.run {
            this.remoteEphemeralPublicKey
        } ?: throw Exception("Couldn't find remote ephemeral key for session id: $sessionId")
    }

}
