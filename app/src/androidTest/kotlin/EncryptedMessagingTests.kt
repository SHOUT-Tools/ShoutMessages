import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import kotlinx.coroutines.test.runTest
import org.fossify.messages.extensions.sessionsDb
import org.gisa.shout.handshake.ShoutKeystore
import org.gisa.shout.ratchets.Ratchets
import org.gisa.shout.utils.codec.SHOUT_PREFIX_BYTES_LENGTH
import org.gisa.shout.utils.codec.TransportDecodingUtils
import org.gisa.shout.utils.codec.TransportEncodingUtils
import org.gisa.shout.utils.content.handlers.ShoutSMSCategory
import org.gisa.shout.utils.encryption.EncryptableCurve25519PrivateKey
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.operatorfoundation.madh.MADH


// TODO: Get test to pass with ratchets.

class EncryptedMessagingTests {
    val context: Context = getInstrumentation().targetContext
    val transportEncodingUtils = TransportEncodingUtils(context)
    val transportDecodingUtils = TransportDecodingUtils(context)
    val relationshipsDb = context.sessionsDb


    val aliceAddress = "+237123456789"
    val bobAddress = "+237223456789"
    val aliceSessionId = 9999.toLong()
    val bobSessionId = 10000.toLong()

    @Before
    fun setupMockShoutRelationship() {
        val aliceKeyPair = MADH.generateKeypair()
        val bobKeyPair = MADH.generateKeypair()

        ShoutKeystore(
            sessionId = aliceSessionId,
            address = bobAddress,
            publicKey = aliceKeyPair.publicKey.bytes,
            privateKey = EncryptableCurve25519PrivateKey(aliceKeyPair.privateKey.bytes),
            remotePublicKey = bobKeyPair.publicKey.bytes
        ).save(context)

        ShoutKeystore(
            sessionId = bobSessionId,
            address = aliceAddress,
            publicKey = bobKeyPair.publicKey.bytes,
            privateKey = EncryptableCurve25519PrivateKey(bobKeyPair.privateKey.bytes),
            remotePublicKey = aliceKeyPair.publicKey.bytes
        ).save(context)
    }

    @Test
    fun sendEncryptedMessage() = runTest {
        val simpleTextAliceIsSending = "Hello. I'm Joe Pera."

        val readyToSend = transportEncodingUtils.encodeAndEncryptText(
            simpleTextAliceIsSending,
            ShoutSMSCategory.CONTENT_UNCOMPRESSED,
            bobAddress
        )

        // Meanwhile on Bob's phone...


        val payload = readyToSend.joinToString("") { it.drop(SHOUT_PREFIX_BYTES_LENGTH) }

        Ratchets(context, aliceAddress).start()
        Ratchets(context, bobAddress).start()

        val decoded = transportDecodingUtils.decryptReassembledString(
            payload,
            bobSessionId,
            aliceAddress
        )

        val numBytesInContentMetadata = 2
        val minusContentMetadata = decoded.drop(numBytesInContentMetadata)
        val text = String(minusContentMetadata.toByteArray(), Charsets.UTF_8)

        assert(text == simpleTextAliceIsSending)
    }

    @After
    fun teardown() {
        relationshipsDb.deleteShoutSession(aliceSessionId)
        relationshipsDb.deleteShoutSession(bobSessionId)
    }
}
