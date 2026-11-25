package tools.shout.mobile.ratchets

import android.content.Context
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import org.fossify.messages.databases.MessagesDatabase
import org.fossify.messages.extensions.loggingUtils
import tools.shout.mobile.handshake.SecureKeystore
import org.operatorfoundation.madh.Curve25519KeyPair
import org.operatorfoundation.madh.Curve25519PrivateKey
import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.ratchet.models.keys.ChainKey
import org.operatorfoundation.ratchet.models.keys.MessageKey
import org.operatorfoundation.ratchet.models.keys.RootKey
import org.operatorfoundation.ratchet.models.keys.SharedKey
import org.operatorfoundation.ratchet.models.PlaintextMessage
import org.operatorfoundation.ratchet.Ratchet
import org.operatorfoundation.ratchet.models.RatchetState
import org.operatorfoundation.ratchet.models.keys.EphemeralPublicKey
import org.operatorfoundation.ratchet.models.keys.secure.EphemeralKeypair
import tools.shout.mobile.helpers.toCiphertext
import java.io.ByteArrayOutputStream


/**
 * Ratchets
 *
 * @RatchetState Represents the current state of the ratchet on the user's device.
 *  This serializes into CloseableOperatorState
 *
 * @CloseableRatchetState Wraps in Autocloseable the ratchet state from the encryption library
 *  Both get() functions, state and stateInit, get this. (Where?)
 *
 * @CloseableOperatorState Serializable. Used in serializeForSending.
 */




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

    /**
     * Start
     *
     * Called from activity to start the ratchet
     */
    fun start() {
        RatchetsStates.clear(context, address)
        stateInit.use { state ->
            saveStates(context, state)
        }
        SecureKeystore.clear(context, address)
    }

    /**
     * forSending
     *
     * Called from the chat activity. Updates ratchet for sending.
     */

    fun forSending(msg: PlaintextMessage): ByteArray? {
        val closeableState = state ?: throw IllegalStateException("States not found for ratcheting")
        var ciphertext: ByteArray? = null
        closeableState.use { state ->
            val result = Ratchet.ratchetForSend(state)
            try {
                val cipherText = Ratchet.encrypt(result.state.messageKey!!, msg)
                ciphertext = (result.ephemeralPublicKeyToSend.bytes + cipherText.serializeForSending())
                saveStates(context, result.state)
            } catch (e: Exception) {
                e.printStackTrace()
                throw e
            } finally {
                result.state.close()
            }
        }
        return ciphertext
    }

    /**
     * Called from the chat activity. Updates ratchet for receiving.
     *
     * Expects a ByteArray, the assumption is the message has been decoded
     * from Base64.
     */

    fun forReceiving(msg: ByteArray): PlaintextMessage? {
        val closeableState = state ?: throw Exception("States not found for ratcheting")
        val (publicKey, ciphertext) = msg.toCiphertext()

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

//    /**
//     * Closeable ratchet state (wraps RatchetState from the encryption library.)
//     *
//     * TODO: Deprecate this because it's no longer needed!
//     */
//    class CloseableRatchetState(private val data: RatchetState) : AutoCloseable {
//
//        fun use(block: (RatchetState) -> Unit) {
//            if (isClosed) throw IllegalStateException("Ratchet state has been destroyed")
//            block(data)
//        }
//
//        private var isClosed = false
//        override fun close() {
//            if (isClosed) return
//            data.rootKey.bytes.fill(0)
//            data.chainKey?.bytes?.fill(0)
//            data.sharedKey?.bytes?.fill(0)
//            data.messageKey?.bytes?.fill(0)
//
//            data.localEphemeralKeypair?.privateKey?.bytes?.fill(0)
//            data.localEphemeralKeypair?.publicKey?.bytes?.fill(0)
//
//            data.remoteEphemeralPublicKey?.bytes?.fill(0)
//        }
//    }

    /**
     * CloseableOperatorState
     *
     * Represents current state of ratchet
     */

    @Serializable
    data class CloseableOperatorState(
        val sessionIdentifier: ByteArray,
        val rootKey: RootKey,
        val messageNumber: Int = 0,
        val chainKey: ChainKey?,
        val sharedKey: SharedKey?,
        val messageKey: MessageKey?
        val localEphemeralKeypair: EphemeralKeypair,
        val remoteEphemeralPublicKey: EphemeralPublicKey,
        val skippedKeys: Map<Int, ByteArray>? = null,
        val counterIn: Int = 0,
        val counterOut: Int = 0
    ) : AutoCloseable {
        fun deserialize(): RatchetState {
            return RatchetState(
                rootKey = RootKey(rootKey),
                messageNumber = messageNumber,
                chainKey = if (chainKey != null) ChainKey(chainKey) else null,
                sharedKey = if (sharedKey != null) SharedKey(sharedKey) else null,
                messageKey = if (messageKey != null) MessageKey(messageKey) else null,
                localEphemeralKeypair = if (localEphemeralPublicKey == null || localEphemeralPrivateKey == null) null
                else Curve25519KeyPair(
                    Curve25519PublicKey(localEphemeralPublicKey),
                    Curve25519PrivateKey(localEphemeralPrivateKey)
                ),
                remoteEphemeralPublicKey = if (remoteEphemeralPublicKey != null) Curve25519PublicKey(remoteEphemeralPublicKey) else null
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
            remoteEphemeralPublicKey?.fill(0)
        }

        fun use(block: (CloseableOperatorState) -> Unit) {
            if (isClosed) throw IllegalStateException("Cannot use zeroed RatchetState")
            block(this)
        }

    }

    /**
     * get() state
     *
     * Gets closeableratchetstate (TODO: Who calls this and why is it different from the other one)
     */
    @OptIn(ExperimentalSerializationApi::class)
    private val state
        get(): CloseableRatchetState? {
            val state = MessagesDatabase.getInstance(context).RatchetsStatesDao().fetch(address)?.state ?: return null

            val stateByteText = state.toString(Charsets.UTF_8)
            loggingUtils.secureLog("Fetching the ratchet state from the DB we find it serialized as $stateByteText")

            var closeableRatchetState: CloseableRatchetState? = null
            try {
                val closeableOperatorState = Json.decodeFromStream<CloseableOperatorState>(state.inputStream())
                closeableOperatorState.use { oStates ->
                    closeableRatchetState = oStates.deserialize()
                }
            } finally {
                state.fill(0)
            }
            return closeableRatchetState
        }

    /**
     * stateInit
     *
     * Gets new ratchet state (TODO: When is this called and what is the significance)
     */
    private val stateInit
        get(): CloseableRatchetState {
            val entity = MessagesDatabase.getInstance(context).ShoutKeystoreDAO().fetchWithPrivateKey(address)
                ?: throw Exception("Could not retrieve full state with private key")
            try {
                loggingUtils.secureLog("Setting up fresh ratchet state")
                val state = Ratchet.newRatchetState(
                    // TODO: Is this where we stick in the local and remote ephemerals? Check other module
                    // TODO: Pass in ephemerals and bare minimum of whatever is needed here
                )
                return CloseableRatchetState(state)
            } finally {
                entity.ephemeralPublicKey?.fill(0)
                entity.ephemeralPrivateKey?.fill(0)
                entity.remoteEphemeralPublicKey?.fill(0)
            }
        }

    /**
     * clear
     *
     * Erase ratchet state when deleting a conversation
     */


    fun clear() {
        loggingUtils.secureLog("Clearing both keystore and ratchet states")
        SecureKeystore.clear(context, address)
        RatchetsStates.clear(context, address)
    }

    /**
     * saveStates
     *
     * Serializes a RatchetState so it can be saved in DB
     *
     */
    @OptIn(ExperimentalSerializationApi::class)
    private fun saveStates(context: Context, newState: RatchetState) {
        val outputStream = ByteArrayOutputStream()
        try {
            newState.serializeForSending().use { serializedState ->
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


    // TODO: Explain. When is this called
    /**
     * SerializeForSending
     *
     * Extension to encryption library functions, returns CloseableOperatorState
     * from it. Used in saving to DB
     */
    fun RatchetState.serializeForSending(): Ratchets.CloseableOperatorState {
        return Ratchets.CloseableOperatorState(
            sessionIdentifier = this.sessionId,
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

}

