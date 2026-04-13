package org.gisa.shout.ratchets

import android.R.attr.tag
import android.content.Context
import android.util.Base64
import androidx.room.Entity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import org.checkerframework.checker.units.qual.A
import org.checkerframework.checker.units.qual.s
import org.gisa.shout.handshake.Keystore
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.operatorfoundation.aes.Ciphertext
import org.operatorfoundation.aes.Nonce
import org.operatorfoundation.madh.Curve25519KeyPair
import org.operatorfoundation.madh.Curve25519PrivateKey
import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.ratchet.ChainKey
import org.operatorfoundation.ratchet.MessageKey
import org.operatorfoundation.ratchet.PlaintextMessage
import org.operatorfoundation.ratchet.Ratchet
import org.operatorfoundation.ratchet.RatchetState
import org.operatorfoundation.ratchet.RootKey
import org.operatorfoundation.ratchet.SharedKey

fun Ciphertext.serialize() : ByteArray {
    // ciphertext = nonce (12 bytes), encrypted(variable), tag(16 bytes)
    return this.nonce.bytes + encrypted + tag
}

fun ByteArray.toOperatorCiphertext() : Pair<Curve25519PublicKey, Ciphertext> {
    val publicKey = Curve25519PublicKey(this.take(32).toByteArray())
    val data = this.copyOfRange(32, this.size)
    val ciphertext = Ciphertext(
        nonce = Nonce(data.take(12).toByteArray()),
        encrypted = data.copyOfRange(12, data.size - 16),
        tag = data.takeLast(16).toByteArray()
    )
    return Pair(publicKey, ciphertext)
}

@Serializable
data class OperatorRatchetsStates(
    val localLongtermPublicKey: ByteArray,
    val localLongtermPrivateKey: ByteArray,
    val remoteLongtermPublicKey: ByteArray,
    val rootKey: ByteArray,
    val messageNumber: Int,
    val chainKey: ByteArray?,
    val sharedKey: ByteArray?,
    val messageKey: ByteArray?,
    val localEphemeralPublicKey: ByteArray?,
    val localEphemeralPrivateKey: ByteArray?,
    val remoteEphemeralPublicKey : ByteArray?
) {
    fun deserialize(): RatchetState {
        return RatchetState(
            localLongtermKeypair = Curve25519KeyPair(
                Curve25519PublicKey(localLongtermPublicKey),
                Curve25519PrivateKey(localLongtermPrivateKey)
            ),
            remoteLongtermPublicKey = Curve25519PublicKey(remoteLongtermPublicKey),
            rootKey = RootKey(rootKey),
            messageNumber = messageNumber,
            chainKey = if(chainKey != null) ChainKey(chainKey) else null,
            sharedKey = if(sharedKey != null) SharedKey(sharedKey) else null,
            messageKey = if(messageKey != null) MessageKey(messageKey) else null,
            localEphemeralKeypair = if(localEphemeralPublicKey == null || localEphemeralPrivateKey == null) null
            else Curve25519KeyPair(
                Curve25519PublicKey(localEphemeralPublicKey),
                Curve25519PrivateKey(localEphemeralPrivateKey)
            ),
            remoteEphemeralPublicKey = if(remoteEphemeralPublicKey != null) Curve25519PublicKey(remoteEphemeralPublicKey) else null
        )
    }
}

fun RatchetState.serialize(): OperatorRatchetsStates {
    return OperatorRatchetsStates(
        localLongtermPublicKey = this.localLongtermKeypair.publicKey.bytes,
        localLongtermPrivateKey = this.localLongtermKeypair.privateKey.bytes,
        remoteLongtermPublicKey = this.remoteLongtermPublicKey.bytes,
        rootKey = this.rootKey.bytes,
        messageNumber = this.messageNumber,
        chainKey = this.chainKey?.bytes,
        sharedKey = this.sharedKey?.bytes,
        messageKey = this.messageKey?.bytes,
        localEphemeralPublicKey = this.localEphemeralKeypair?.publicKey?.bytes,
        localEphemeralPrivateKey = this.localEphemeralKeypair?.privateKey?.bytes,
        remoteEphemeralPublicKey = this.remoteEphemeralPublicKey?.bytes
    )
}
class Ratchets(
    private val context: Context,
    private val address: String,
) {
    private val state get(): RatchetState? {
        val state = RatchetsStates.fetch(context, address)?.state ?: return null
        return Json.decodeFromString<OperatorRatchetsStates>(state).deserialize()
    }

    private val stateInit get(): RatchetState {
        val keystore = Keystore.get(context, address) ?: throw Exception("No ongoing sessions for address $address")
        return Ratchet.newRatchetState(
            Keystore.getKeypair(context, address),
            Curve25519PublicKey(keystore.remotePublicKey!!)
        )
    }

    private fun saveStates(context: Context, newState: RatchetState) {
        RatchetsStates(
            address = address,
            state = Json.encodeToString(newState.serialize())
        ).save(context)
    }

    fun forSending(msg: PlaintextMessage) : ByteArray {
        val result = Ratchet.ratchetForSend(state ?: stateInit)
        val cipherText = Ratchet.encrypt(result.state.messageKey!!, msg)
        return (result.ephemeralPublicKeyToSend.bytes + cipherText.serialize()).also {
            CoroutineScope(Dispatchers.IO).launch {
                saveStates(context, result.state)
            }
        }
    }

    /**
     * Expects a ByteArray, the assumption is the message has been decoded
     * from perhaps Base64.
     */
    fun forReceiving(msg: ByteArray) : PlaintextMessage {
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
