package org.gisa.shout.ratchets

import android.content.Context
import android.util.Base64
import androidx.room.Entity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.checkerframework.checker.units.qual.A
import org.gisa.shout.handshake.Keystore
import org.operatorfoundation.aes.Ciphertext
import org.operatorfoundation.aes.Nonce
import org.operatorfoundation.madh.Curve25519KeyPair
import org.operatorfoundation.madh.Curve25519PrivateKey
import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.ratchet.PlaintextMessage
import org.operatorfoundation.ratchet.Ratchet
import org.operatorfoundation.ratchet.RatchetState
import org.operatorfoundation.ratchet.RootKey

fun Ciphertext.serialize() : ByteArray {
    // ciphertext = nonce (12 bytes), encrypted(variable), tag(16 bytes)
    return this.nonce.bytes + encrypted + tag
}

fun String.toOperatorCiphertext() : Ciphertext {
    // ciphertext = nonce (12 bytes), encrypted(variable), tag(16 bytes)
    val data = this.encodeToByteArray()
    return Ciphertext(
        nonce = Nonce(data.take(12).toByteArray()),
        encrypted = data.copyOfRange(12, data.size - 12 - 16),
        tag = data.takeLast(16).toByteArray()
    )
}

class Ratchets(
    private val context: Context,
    private val address: String,
    private val sessionId: Int,
) {
    private val state get(): RatchetState? {
        val state = RatchetsStates.fetch(context, address)?.state ?: return null
        return Json.decodeFromString<RatchetState>(state)
    }

    private val stateInit get(): RatchetState {
        val keystore = Keystore.get(context, sessionId) ?: throw Exception("No ongoing sessions for id $sessionId")
        return Ratchet.newRatchetState(
            Curve25519KeyPair(
                Curve25519PublicKey(keystore.publicKey!!),
                Curve25519PrivateKey(keystore.privateKey!!)
            ),
            Curve25519PublicKey(keystore.remotePublicKey!!)
        )
    }

    private fun saveStates(context: Context, newState: RatchetState) {
        RatchetsStates(
            address = address,
            state = Json.encodeToString(newState)
        ).save(context)
    }

    fun forSending(msg: PlaintextMessage) : String? {
        val state = state ?: stateInit
        val result = Ratchet.ratchetForSend(state)
        val cipherText = Ratchet.encrypt(result.state.messageKey!!, msg)
        CoroutineScope(Dispatchers.IO).launch {
            saveStates(context, result.state)
        }
        return Base64.encodeToString(cipherText.serialize(), Base64.DEFAULT)
    }

    fun forReceiving(msg: String, incomingEphemeralKey: Curve25519PublicKey) : PlaintextMessage {
        val state = state ?: stateInit
        val newState = Ratchet.ratchetForReceive(state, incomingEphemeralKey)
        CoroutineScope(Dispatchers.IO).launch {
            saveStates(context, newState)
        }
        return Ratchet.decrypt(newState.messageKey!!, msg.toOperatorCiphertext())
    }
}
