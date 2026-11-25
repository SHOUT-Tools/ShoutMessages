package tools.shout.mobile.ratchets

import android.content.Context
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import org.fossify.messages.databases.MessagesDatabase
import org.fossify.messages.extensions.loggingUtils
import tools.shout.mobile.handshake.SecureKeystore
import org.operatorfoundation.ratchet.models.PlaintextMessage
import org.operatorfoundation.ratchet.Ratchet
import org.operatorfoundation.ratchet.models.RatchetState
import org.operatorfoundation.ratchet.models.keys.EphemeralPublicKey
import org.operatorfoundation.ratchet.utils.Encrypt
import org.operatorfoundation.ratchet.utils.Decrypt
import tools.shout.mobile.helpers.serializeForSending
import tools.shout.mobile.helpers.toCiphertext
import tools.shout.mobile.ratchets.models.EncodedRatchetState
import tools.shout.mobile.ratchets.models.RatchetStateEntity
import tools.shout.mobile.ratchets.models.serialize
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
 * TODO: Add message number to headers and parsing, handle counter in and out
 */

class Ratchets(
    private val context: Context,
    private val address: String,
) {

    private val loggingUtils = context.loggingUtils

    /**
     * Launch
     *
     * Activity calls this to start the ratchet
     */

    fun launch() {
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
            val inboundEphemeralKey = EphemeralPublicKey(publicKey.bytes)
            val newState = Ratchet.ratchetForReceive(state, inboundEphemeralKey)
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
     * getCurrentRatchetState
     *
     * Fetches the current state from the DB, then deserializes it
     */
    @OptIn(ExperimentalSerializationApi::class)
    fun getCurrentRatchetState(): RatchetState? {
        var encodedRatchetState: EncodedRatchetState? = null
        val state = MessagesDatabase.getInstance(context).RatchetsStatesDao().fetch(address)?.encodedState ?: return null
        val stateByteText = state.toString(Charsets.UTF_8)
        loggingUtils.secureLog("Fetching the ratchet state from the DB we find it serialized as $stateByteText")

        try {
            encodedRatchetState = Json.decodeFromStream<EncodedRatchetState>(state.inputStream())
            val state = encodedRatchetState.deserialize()
            return state
        } finally {
            state.fill(0)
            encodedRatchetState?.close()
        }
    }


    /**
     * saveStates
     *
     * Serializes a RatchetState so it can be saved in DB
     *
     */
    @OptIn(ExperimentalSerializationApi::class)
    private fun saveStates(context: Context, state: RatchetState) {
        val outputStream = ByteArrayOutputStream()
        var serializedState = state.serialize()
        var encodedStateBytes: ByteArray? = null

        try {
            serializedState = state.serialize()
            Json.encodeToStream(serializedState, outputStream)
            encodedStateBytes = outputStream.toByteArray()

            try {
                RatchetStateEntity(
                    address = address,
                    encodedState = encodedStateBytes.copyOf()
                ).save(context)
            } finally {
                encodedStateBytes.fill(0)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            throw e
        } finally {
            outputStream.reset()
            encodedStateBytes?.fill(0)
            serializedState.close()
        }
    }


    /**
     * Clear
     *
     * Erase ratchet state when deleting a conversation
     */


    fun clear() {
        loggingUtils.secureLog("Clearing both keystore and ratchet states")
        SecureKeystore.clear(context, address)
        RatchetStateEntity.clear(context, address)
    }


}
