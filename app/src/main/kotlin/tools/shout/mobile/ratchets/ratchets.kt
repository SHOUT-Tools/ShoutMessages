package tools.shout.mobile.ratchets

import android.content.Context
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import org.fossify.messages.databases.MessagesDatabase
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.sessionsDb
import tools.shout.mobile.handshake.OutOfBandCodeCalculation
import tools.shout.mobile.handshake.SecureKeystore
import org.operatorfoundation.ratchet.models.PlaintextMessage
import org.operatorfoundation.ratchet.Ratchet
import org.operatorfoundation.ratchet.models.RatchetState
import org.operatorfoundation.ratchet.models.keys.EphemeralPublicKey
import tools.shout.mobile.helpers.serializeForSending
import tools.shout.mobile.helpers.toCiphertext
import tools.shout.mobile.ratchets.models.EncodedRatchetState
import tools.shout.mobile.ratchets.models.RatchetStateEntity
import tools.shout.mobile.ratchets.models.serialize
import org.operatorfoundation.madh.Curve25519KeyPair
import org.operatorfoundation.madh.Curve25519PrivateKey
import org.operatorfoundation.madh.Curve25519PublicKey
import org.operatorfoundation.ratchet.models.keys.secure.EphemeralKeypair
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
 */

class RatchetEncryptResult(
    val ciphertext: ByteArray,
    val messageNumber: Int
)

class RatchetsApi(
    private val context: Context,
    private val address: String,
) {

    private val sessionsDb = context.sessionsDb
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

    fun forSending(msg: PlaintextMessage): RatchetEncryptResult? {
        val state = getCurrentRatchetState() ?: throw IllegalStateException("No state found for ratcheting")
        var resultOutput: RatchetEncryptResult? = null
        state.use { state ->
            val result = Ratchet.ratchetForSend(state)
            try {
                val messageNumber = result.state.messageNumber
                val cipherText = Ratchet.encrypt(result.state.messageKey!!, msg)
                val ciphertextBytes = (result.newEphemeralPublicKey.copyBytes() + cipherText.serializeForSending())
                resultOutput = RatchetEncryptResult(ciphertextBytes, messageNumber)
                saveStates(context, result.state)
            } catch (e: Exception) {
                e.printStackTrace()
                throw e
            } finally {
                result.state.close()
            }
        }
        return resultOutput
    }

    /**
     * Activity calls this. Updates ratchet for receiving.
     *
     * Expects a ByteArray, the assumption is the message has been decoded
     * from Base64.
     */

    fun forReceiving(msg: ByteArray, incomingCounter: Int): PlaintextMessage? {
        val state = getCurrentRatchetState() ?: throw Exception("States not found for ratcheting")
        val (publicKey, ciphertext) = msg.toCiphertext()

        var plaintextMessage: PlaintextMessage? = null
        state.use { state ->
            val inboundEphemeralKey = EphemeralPublicKey(publicKey.bytes)
            val newState = Ratchet.ratchetForReceive(state, inboundEphemeralKey, incomingCounter)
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

    /**
     * stateInit
     *
     * Gets new ratchet state
     *
     */
    fun getInitialState(): RatchetState {
        val session = sessionsDb.getSessionWithPhoneNumber(address)
            ?: throw Exception("Could not find session for address $address")
        val sessionId = session.id
            ?: throw Exception("Session ID is null for address $address")
        val entity = MessagesDatabase.getInstance(context).ShoutKeystoreDAO().fetchWithAllFields(sessionId)
            ?: throw Exception("Could not retrieve full state with private key for session $sessionId")
        try {
            loggingUtils.secureLog("Setting up fresh ratchet state")

            val localPublicKey = entity.ephemeralPublicKey ?: throw Exception("Ephemeral public key is null")
            val localPrivateKey = entity.ephemeralPrivateKey?.bytes() ?: throw Exception("Ephemeral private key is null")
            val remotePublicKey = entity.remoteEphemeralPublicKey ?: throw Exception("Remote ephemeral public key is null. Handshake may not be complete.")

            val sessionIdentifierBytes = OutOfBandCodeCalculation.getRatchetSessionIdentifier(context, session)

            val localKeypair = EphemeralKeypair(
                Curve25519KeyPair(
                    Curve25519PublicKey(localPublicKey),
                    Curve25519PrivateKey(localPrivateKey)
                )
            )
            val remoteEphemeralPublicKey = EphemeralPublicKey(remotePublicKey)

            val state = Ratchet.initRatchetState(
                initialLocalKeypair = localKeypair,
                initialRemotePublicKey = remoteEphemeralPublicKey,
                sessionId = sessionIdentifierBytes,
            )
            return state
        } finally {
            entity.ephemeralPublicKey?.fill(0)
            entity.ephemeralPrivateKey?.bytes()?.fill(0)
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
        val stateEntityBytes = MessagesDatabase.getInstance(context).RatchetsStatesDao().fetch(address)?.encodedState ?: return null
        loggingUtils.secureLog("Fetching the ratchet state from the DB")

        try {
            encodedRatchetState = Json.decodeFromStream<EncodedRatchetState>(stateEntityBytes.inputStream())
            val deserializedState = encodedRatchetState.deserialize()
            return deserializedState
        } finally {
            stateEntityBytes.fill(0)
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
        var serializedState: EncodedRatchetState? = null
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
            serializedState?.close()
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
