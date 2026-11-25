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
import org.operatorfoundation.ratchet.utils.Encrypt
import org.operatorfoundation.ratchet.utils.Decrypt
import tools.shout.mobile.helpers.serializeForSending
import tools.shout.mobile.helpers.toCiphertext
import java.io.ByteArrayOutputStream


/**
 * Ratchets
 *
 * API for interacting with the Operator Foundation encryption library,
 * allowing the user to start and stop ratchets.
 *
 * @RatchetState Represents the current state of the ratchet on the user's device.
 *  This serializes into CloseableOperatorState
 *
 * @EncodedRatchetState Serializable. Used in serializeForSending.
 *
 * TODO: Add message number to headers and parsing.
 */

class Ratchets(
    private val context: Context,
    private val address: String,
) {

    private val loggingUtils = context.loggingUtils

    /**
     * Start
     *
     * Activity calls this to start the ratchet
     */
    fun start() {
        RatchetStateEntity.clear(context, address)
        getInitialState().use { state ->
            saveStates(context, state)
        }
        SecureKeystore.clear(context, address) // We're done with the handshake keys
    }

    /**
     * forSending
     *
     * Activity calls this. Updates ratchet for sending.
     */

    fun forSending(msg: PlaintextMessage): ByteArray? {
        val state = getCurrentRatchetState() ?: throw IllegalStateException("No state found for ratcheting")
        var ciphertext: ByteArray? = null
        state.use { state ->
            val result = Ratchet.ratchetForSend(state)
            try {
                val cipherText = Encrypt.perform(result.state.messageKey!!, msg)
                ciphertext = (result.newEphemeralPublicKey.copyBytes() + cipherText.serializeForSending())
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
     * Activity calls this. Updates ratchet for receiving.
     *
     * Expects a ByteArray, the assumption is the message has been decoded
     * from Base64.
     */

    fun forReceiving(msg: ByteArray): PlaintextMessage? {
        val state = getCurrentRatchetState() ?: throw Exception("States not found for ratcheting")
        val (publicKey, ciphertext) = msg.toCiphertext()

        var plaintextMessage: PlaintextMessage? = null
        state.use { state ->
            val newState = Ratchet.ratchetForReceive(state, publicKey)
            try {
                plaintextMessage = Decrypt.perform(newState.messageKey!!, ciphertext)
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

    /**
     * EncodedRatchetState
     *
     * TODO: Should these all be ByteArray? Did Wisdom originally use a serializer or what is the deal here
     *
     */

    @Serializable
    data class EncodedRatchetState(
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

        fun use(block: (EncodedRatchetState) -> Unit) {
            if (isClosed) throw IllegalStateException("Cannot use zeroed RatchetState")
            block(this)
        }

    }

    /**
     * getCurrentRatchetState
     *
     * Fetches the current state from the DB, then deserializes it
     */
    @OptIn(ExperimentalSerializationApi::class)
    fun getCurrentRatchetState(): RatchetState? {
            val state = MessagesDatabase.getInstance(context).RatchetsStatesDao().fetch(address)?.state ?: return null
            val stateByteText = state.toString(Charsets.UTF_8)
            loggingUtils.secureLog("Fetching the ratchet state from the DB we find it serialized as $stateByteText")

            try {
                val encodedRatchetState = Json.decodeFromStream<EncodedRatchetState>(state.inputStream())
                encodedRatchetState.use { oStates ->
                    closeableRatchetState = oStates.deserialize()
                }
                return state
            } finally {
                state.fill(0)
            }
        }

    /**
     * stateInit
     *
     * Gets new ratchet state
     *
     */
    fun getInitialState(): RatchetState {
        val entity = MessagesDatabase.getInstance(context).ShoutKeystoreDAO().fetchWithAllFields(address)
            ?: throw Exception("Could not retrieve full state with private key")
        try {
            loggingUtils.secureLog("Setting up fresh ratchet state")

            val handshakeKeys = TODO("Be sure we are ready to go here with our ephemeral keypair, the remote ephemeral, and the session ID used in OOB")
            val state = Ratchet.initRatchetState(
                initialLocalKeypair = TODO(),
                initialRemotePublicKey = TODO(),
                sessionId = TODO()
            )
            return state
        } finally {
            entity.ephemeralPublicKey?.fill(0)
            entity.ephemeralPrivateKey?.fill(0)
            entity.remoteEphemeralPublicKey?.fill(0)
        }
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
                    RatchetStateEntity(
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
    fun RatchetState.serializeForSending(): Ratchets.EncodedRatchetState {
        return Ratchets.EncodedRatchetState(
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

    /**
     * clear
     *
     * Erase ratchet state when deleting a conversation
     */


    fun clear() {
        loggingUtils.secureLog("Clearing both keystore and ratchet states")
        SecureKeystore.clear(context, address)
        RatchetStateEntity.clear(context, address)
    }
}
