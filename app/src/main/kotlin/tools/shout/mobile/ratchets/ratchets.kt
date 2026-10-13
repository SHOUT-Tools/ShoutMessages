package tools.shout.mobile.ratchets

import android.content.Context
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import org.fossify.messages.databases.MessagesDatabase
import org.fossify.messages.extensions.loggingUtils
import tools.shout.mobile.handshake.ShoutKeystore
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
import tools.shout.mobile.debugging.LoggingUtils
import java.io.ByteArrayOutputStream

// Prepare outgoing data for AES-GCM output.

// TODO: Add message counter.

fun Ciphertext.serialize() : ByteArray {
    // ciphertext = nonce (12 bytes), encrypted(variable), tag(16 bytes)
    return this.nonce.bytes + encrypted + tag
}

// Parse incoming bytes including ephemeral key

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

fun RatchetState.serialize(): Ratchets.CloseableOperatorState {
    return Ratchets.CloseableOperatorState(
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

fun RatchetState.close() {
    this.localLongtermKeypair.publicKey.bytes.fill(0)
    this.localLongtermKeypair.privateKey.bytes.fill(0)
    this.remoteLongtermPublicKey.bytes.fill(0)
    this.rootKey.bytes.fill(0)
    this.chainKey?.bytes?.fill(0)
    this.sharedKey?.bytes?.fill(0)
    this.messageKey?.bytes?.fill(0)
    this.localEphemeralKeypair?.publicKey?.bytes?.fill(0)
    this.localEphemeralKeypair?.privateKey?.bytes?.fill(0)
    this.remoteEphemeralPublicKey?.bytes?.fill(0)
}

/**
 * Ratchets
 *
 * Wraps the Operator library, allowing the user to start and stop ratchets.
 *
 */

class Ratchets(
    private val context: Context,
    private val address: String,
) {

    private val loggingUtils = context.loggingUtils

    class ClosableRatchetState(private val data: RatchetState) : AutoCloseable {

        fun use(block: (RatchetState) -> Unit) {
            if (isClosed) throw IllegalStateException("Cannot use zeroed RatchetState")
            block(data)
        }

        private var isClosed = false
        override fun close() {
            if(isClosed) return
            data.localLongtermKeypair.privateKey.bytes.fill(0)
            data.localLongtermKeypair.publicKey.bytes.fill(0)

            data.remoteLongtermPublicKey.bytes.fill(0)
            data.rootKey.bytes.fill(0)
            data.chainKey?.bytes?.fill(0)
            data.sharedKey?.bytes?.fill(0)
            data.messageKey?.bytes?.fill(0)

            data.localEphemeralKeypair?.privateKey?.bytes?.fill(0)
            data.localEphemeralKeypair?.publicKey?.bytes?.fill(0)

            data.remoteEphemeralPublicKey?.bytes?.fill(0)
        }
    }

    @Serializable
    data class CloseableOperatorState(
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
    ): AutoCloseable {
        fun deserialize(): ClosableRatchetState {
            val state = RatchetState(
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

            return ClosableRatchetState(state)
        }

        private var isClosed = false
        override fun close() {
            if(isClosed) return
            localLongtermPublicKey.fill(0)
            localLongtermPrivateKey.fill(0)
            remoteLongtermPublicKey.fill(0)
            rootKey.fill(0)
            chainKey?.fill(0)
            sharedKey?.fill(0)
            messageKey?.fill(0)
            localEphemeralPublicKey?.fill(0)
            localEphemeralPrivateKey?.fill(0)
            remoteEphemeralPublicKey?.fill(0)
        }

        fun use(block: (CloseableOperatorState) -> Unit) {
            if (isClosed) throw IllegalStateException("Cannot use zeroed RatchetState")
            block(this)
        }

    }

    @OptIn(ExperimentalSerializationApi::class)
    private val state get(): ClosableRatchetState? {
        val state = MessagesDatabase.getInstance(context).RatchetsStatesDao().fetch(address)?.state ?: return null

        val stateByteText = state.toString(Charsets.UTF_8)
        loggingUtils.secureLog("Fetching the ratchet state from the DB we find it serialized as $stateByteText")

        var closableRatchetState: ClosableRatchetState? = null
        try {
            val closeableOperatorState = Json.decodeFromStream<CloseableOperatorState>(state.inputStream())
            closeableOperatorState.use { oStates ->
                closableRatchetState = oStates.deserialize()
            }
        } finally {
            state.fill(0)
        }
        return closableRatchetState
    }

    private val stateInit get(): ClosableRatchetState {
        val entity = MessagesDatabase.getInstance(context).ShoutKeystoreDAO().fetchWithPrivateKey(address)
            ?: throw Exception("No private key found")
        try {
            loggingUtils.secureLog("Setting up fresh ratchet state")
            val state = Ratchet.newRatchetState(
                Curve25519KeyPair(
                    publicKey = Curve25519PublicKey(entity.publicKey!!.copyOf()),
                    privateKey = Curve25519PrivateKey(entity.privateKey!!.getKeyBytes().copyOf())
                ),
                Curve25519PublicKey(entity.remotePublicKey!!.copyOf())
            )
            return ClosableRatchetState(state)
        } finally {
            entity.privateKey?.fill(0)
            entity.publicKey?.fill(0)
            entity.remotePublicKey?.fill(0)
        }
    }

    fun start() {
        RatchetsStates.clear(context, address)
        stateInit.use { state ->
            saveStates(context, state)
        }
        ShoutKeystore.clear(context, address)
    }

    fun clear() {
        loggingUtils.secureLog("Clearing both keystore and ratchet states")
        ShoutKeystore.clear(context, address)
        RatchetsStates.clear(context, address)
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun saveStates(context: Context, newState: RatchetState) {
        val outputStream = ByteArrayOutputStream()
        try {
            newState.serialize().use { serializedState ->
                Json.encodeToStream(serializedState, outputStream)
                val stateBytes = outputStream.toByteArray()

                try {
                    RatchetsStates(
                        address = address,
                        state = stateBytes
                    ).save(context)
                } finally {
                    stateBytes.fill(0)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            throw e
        } finally {
            outputStream.reset()
        }
    }

    fun forSending(msg: PlaintextMessage) : ByteArray? {
        val closeableState = state ?: throw IllegalStateException("States not found for ratcheting")
        var ciphertext: ByteArray? = null
        closeableState.use { state ->
            val result = Ratchet.ratchetForSend(state)
            try {
                val cipherText = Ratchet.encrypt(result.state.messageKey!!, msg)
                ciphertext = (result.ephemeralPublicKeyToSend.bytes + cipherText.serialize())
                saveStates(context, result.state)
            } catch (e: Exception)  {
                e.printStackTrace()
                throw e
            } finally {
                result.state.close()
            }
        }
        return ciphertext
    }

    /**
     * Expects a ByteArray, the assumption is the message has been decoded
     * from perhaps Base64.
     */
    fun forReceiving(msg: ByteArray) : PlaintextMessage? {
        val closeableState = state ?: throw Exception("States not found for ratcheting")
        val (publicKey, ciphertext) = msg.toOperatorCiphertext()

        var plaintextMessage: PlaintextMessage? = null
        closeableState.use { state ->
            val newState = Ratchet.ratchetForReceive(state, publicKey)
            try {
                plaintextMessage = Ratchet.decrypt(newState.messageKey!!, ciphertext)
                saveStates(context, newState)
            } catch (e: Exception) {
                e.printStackTrace()
                throw e
            } finally {
                newState.close()
            }
        }
        return plaintextMessage
    }
}
