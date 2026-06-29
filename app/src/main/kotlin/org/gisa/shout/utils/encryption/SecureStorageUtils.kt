package org.gisa.shout.services.encryption

import android.content.Context
import org.gisa.shout.handshake.ShoutKeystore
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.utils.encryption.DataProtectionUtils
import org.operatorfoundation.madh.Curve25519KeyPair
import org.operatorfoundation.madh.Curve25519PublicKey


class SecureStorageUtils(val context: Context) {

    fun putLongtermKeypairForConvo(keyPair: Curve25519KeyPair, sessionId: ShoutSessionId, address: String): ShoutKeystore{
        return try {
            ShoutKeystore(
                sessionId = sessionId,
                address = address,
                publicKey = keyPair.publicKey.bytes,
                privateKey = DataProtectionUtils.EncryptableCurve25519PrivateKey(keyPair.privateKey.bytes),
            ).also {
                it.save(context)
//                it.privateKey!!.zeroize()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            throw e
        }
    }

    fun getLongtermLocalPublicKeyForConvo(sessionId: ShoutSessionId): Curve25519PublicKey {
        return ShoutKeystore.get(context, sessionId)?.run {
            Curve25519PublicKey(this.publicKey!!)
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

}
