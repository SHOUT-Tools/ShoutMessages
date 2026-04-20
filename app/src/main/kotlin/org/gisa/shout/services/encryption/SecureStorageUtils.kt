package org.gisa.shout.services.encryption

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.fossify.commons.extensions.getSharedPrefs
import org.gisa.shout.handshake.Keystore
import org.gisa.shout.models.ShoutSessionId
import org.operatorfoundation.madh.Curve25519KeyPair
import org.operatorfoundation.madh.Curve25519PrivateKey
import org.operatorfoundation.madh.Curve25519PublicKey
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec


class SecureStorageUtils(val context: Context) {

    fun putLongtermKeypairForConvo(keyPair: Curve25519KeyPair, sessionId: ShoutSessionId, address: String): Keystore{
        return try {
            Keystore(
                sessionId = sessionId,
                address = address,
                publicKey = keyPair.publicKey.bytes,
                privateKey = keyPair.privateKey.bytes,
            ).also {
                it.save(context)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            throw e
        }
    }

    fun getLongtermLocalPublicKeyForConvo(sessionId: ShoutSessionId): Curve25519PublicKey {
        return Keystore.get(context, sessionId)?.run {
            Curve25519PublicKey(this.publicKey!!)
        } ?: throw Exception("Cannot find keystore for session id: $sessionId")
    }

    fun getLongtermRemotePublicKeyForConvo(sessionId: ShoutSessionId): Curve25519PublicKey {
        return Keystore.get(context, sessionId)?.run {
            Curve25519PublicKey(this.remotePublicKey!!)
        } ?: throw Exception("Cannot find keystore for session id: $sessionId")
    }

    fun putLongtermRemotePublicKeyForConvo(publicKey: Curve25519PublicKey, sessionId: ShoutSessionId) {
        Keystore.get(context, sessionId)?.let {
            it.remotePublicKey = publicKey.bytes
            it.update(context)
        } ?: throw Exception("Cannot find keystore for session id: $sessionId")
    }

}
