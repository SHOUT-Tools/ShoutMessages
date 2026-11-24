import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.extensions.incomingHandshakeMessagesUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.junit.Test
import org.operatorfoundation.madh.MADH
import org.operatorfoundation.madh.SessionIdentifier
import tools.shout.mobile.utils.handshake.HandshakeAcceptance
import tools.shout.mobile.utils.handshake.HandshakeInvitation
import java.security.SecureRandom

class HandshakeTests() {
    val context = getInstrumentation().targetContext
    val incomingHandshakeMessagesUtils = context.incomingHandshakeMessagesUtils
    val outgoingHandshakeTests = context.outgoingHandshakeUtils
    
    @Test
    fun setupAliceAndBobKeysOK() {
        val random = SecureRandom()

        // The two partners generate their longterm public and private keys.
        val aliceKeyPair = MADH.generateKeypair()
        val aliceSessionId = generateSessionIdentifier(random)

        val bobKeyPair = MADH.generateKeypair()
        val bobSessionId = generateSessionIdentifier(random)

        val invitationFromAlice = HandshakeInvitation(
            aliceSessionId,
            aliceKeyPair.publicKey
        )

        // TODO: Bob processes in some very modular and testable way!!



        // TODO: Get encrypted key in some very modular and testable way!!

        val acceptanceFromBob = HandshakeAcceptance(
            bobSessionId,
            aliceKeyPair.publicKey,
            encryptedKey
        )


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
