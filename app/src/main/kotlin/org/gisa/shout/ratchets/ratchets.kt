package org.gisa.shout.ratchets

import android.R.attr.tag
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

fun String.toOperatorCiphertext() : Pair<Curve25519PublicKey, Ciphertext> {
    // ciphertext = nonce (12 bytes), encrypted(variable), tag(16 bytes)
    var data = Base64.decode(this, Base64.DEFAULT)
    val publicKey = Curve25519PublicKey(data.take(32).toByteArray())
    data = data.copyOfRange(32, data.size)
    val ciphertext = Ciphertext(
        nonce = Nonce(data.take(12).toByteArray()),
        encrypted = data.copyOfRange(12, data.size - 16),
        tag = data.takeLast(16).toByteArray()
    )
    return Pair(publicKey, ciphertext)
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
        val result = Ratchet.ratchetForSend(state ?: stateInit)
        val cipherText = Ratchet.encrypt(result.state.messageKey!!, msg)
        val content = result.ephemeralPublicKeyToSend.bytes + cipherText.serialize()
        return Base64.encodeToString( content, Base64.DEFAULT ).also {
            CoroutineScope(Dispatchers.IO).launch {
                saveStates(context, result.state)
            }
        }
    }

    fun forReceiving(msg: String) : PlaintextMessage {
        val state = state ?: stateInit
        val (publicKey, ciphertext) = msg.toOperatorCiphertext()
        val newState = Ratchet.ratchetForReceive(state, publicKey)
        return Ratchet.decrypt(newState.messageKey!!, ciphertext).also {
            CoroutineScope(Dispatchers.IO).launch {
                saveStates(context, newState)
            }
        }
    }
}
