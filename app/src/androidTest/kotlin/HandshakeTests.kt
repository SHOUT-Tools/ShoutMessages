import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import junit.framework.TestCase.assertTrue
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.keyDerivationUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.junit.Test
import org.operatorfoundation.madh.MADH
import org.operatorfoundation.madh.SessionIdentifier
import tools.shout.mobile.utils.handshake.HandshakeAcceptance
import tools.shout.mobile.utils.handshake.HandshakeCompletion
import tools.shout.mobile.utils.handshake.HandshakeInvitation
import java.security.SecureRandom

class HandshakeTests() {
    val context = getInstrumentation().targetContext
    val incomingHandshakeMessagesUtils = context.incomingHandshakeMessagesUtils
    val outgoingHandshakeTests = context.outgoingHandshakeUtils
    val keyAgreementUtils = context.keyAgreementUtils
    val keyDerivationUtils = context.keyDerivationUtils
    val encryptionUtils = context.encryptionUtils
    
    @Test
    fun setupAliceAndBobKeysOK() {
        val random = SecureRandom()

        // The two partners generate their longterm public and private keys.
        val aliceKeyPair = MADH.generateKeypair()
        val aliceSessionId = generateSessionIdentifier(random)

        val bobKeyPair = MADH.generateKeypair()
        val bobSessionId = generateSessionIdentifier(random)

        // 1. Step one: Alice sends her invitation to Bob
        val invitationBytes = HandshakeInvitation(
            aliceSessionId,
            aliceKeyPair.publicKey
        ).toBytes()

        // 2. Step two: Bob prepares to accept her invitation
        val invitationReceivedByBob = HandshakeInvitation.fromBytes(invitationBytes)

        val bobEphemeralKey = MADH.generateKeypair()
        val bobReachesSharedSecret = keyAgreementUtils.reachSecretAgreement(bobKeyPair.privateKey, invitationReceivedByBob.publicKey)
        val bobDerivesKey = keyDerivationUtils.deriveFromSecret(bobReachesSharedSecret)
        val bobEncryptsOtherKey = encryptionUtils.encryptEphemeralKey(
            bobEphemeralKey.publicKey, bobDerivesKey)

        val acceptanceBytes = HandshakeAcceptance(
            bobSessionId,
            bobKeyPair.publicKey,
            bobEncryptsOtherKey
        ).toBytes()

        val acceptanceReceivedByAlice = HandshakeAcceptance.fromBytes(acceptanceBytes)
        val aliceEphemeralKey = MADH.generateKeypair()
        val aliceReachesSameSharedSecret = keyAgreementUtils.reachSecretAgreement(aliceKeyPair.privateKey, acceptanceReceivedByAlice.publicKey)
        val aliceDerivesKey = keyDerivationUtils.deriveFromSecret(aliceReachesSameSharedSecret)

        assertTrue(aliceReachesSameSharedSecret.contentEquals(bobReachesSharedSecret))
        assertTrue(aliceDerivesKey.contentEquals(aliceDerivesKey))

        val aliceEncryptsKey = encryptionUtils.encryptEphemeralKey(aliceEphemeralKey.publicKey, aliceDerivesKey)

        val completionBytes = HandshakeCompletion(
            aliceEncryptsKey
        ).toBytes()

        val completionReceivedByBob = HandshakeCompletion.fromBytes(completionBytes)

        val aliceDecryptsKey = encryptionUtils.decryptEphemeralKey(acceptanceReceivedByAlice.encryptedKey!!, aliceDerivesKey)
        val bobDecryptsKey = encryptionUtils.decryptEphemeralKey(completionReceivedByBob.encryptedKey!!, bobDerivesKey)

    }

    /**
     * Helper function to generate a unique session identifier.
     * In practice, this could be a sequential counter, UUID, or random bytes.
     */
    private fun generateSessionIdentifier(random: SecureRandom): SessionIdentifier {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return SessionIdentifier(bytes)
    }
}
