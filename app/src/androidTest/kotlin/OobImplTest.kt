import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import tools.shout.mobile.extensions.bytesToDecimal
import tools.shout.mobile.extensions.hash256
import tools.shout.mobile.extensions.secureCopy
import tools.shout.mobile.handshake.OutOfBandCodeCalculation
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.operatorfoundation.madh.Curve25519PublicKey

class OobImplTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = getInstrumentation().targetContext
    }

    @Test
    fun testHash() {
        val expected = "5feceb66ffc86f38d952786c6d696c79c2dbc239dd4e91b46729d73a27fb57e9".hexToByteArray()
        val output = context.hash256("0".encodeToByteArray())
        assertArrayEquals(expected, output)
    }

    @Test
    fun testHashConcat() {
        val hSessionId = "5feceb66ffc86f38d952786c6d696c79c2dbc239dd4e91b46729d73a27fb57e9".hexToByteArray()
        val hIncomingSid = "5feceb66ffc86f38d952786c6d696c79c2dbc239dd4e91b46729d73a27fb57e9".hexToByteArray()

        val hLongTermIPK = "84e0c0eafaa95a34c293f278ac52e45ce537bab5e752a00e6959a13ae103b65a".hexToByteArray()
        val hIncomingLongTermIPK = "84e0c0eafaa95a34c293f278ac52e45ce537bab5e752a00e6959a13ae103b65a".hexToByteArray()

        val expected = "6430ae8085ac76ec525a29d78dad223b51cd90a5e8c2cd997dc4af19b23c887a".hexToByteArray()

        val output = context.hash256(hSessionId + hIncomingSid + hLongTermIPK + hIncomingLongTermIPK)
        assertArrayEquals(expected, output)
    }

    @Test
    fun testSecureCopy() {
        val expected = "6430ae".hexToByteArray()
        val output = context.secureCopy(
            "6430ae8085ac76ec525a29d78dad223b51cd90a5e8c2cd997dc4af19b23c887a".hexToByteArray(), 3
        )
        assertArrayEquals(expected, output)
    }

    @Test
    fun testOobComputation() {
        val aliceSessionNonce = "0".encodeToByteArray()
        val bobSessionNonce = "0".encodeToByteArray()
        val longTermIdentificationPublicKey = "00000000000000000000000000000000".encodeToByteArray()
        val incomingLongTermIdentificationPublicKey = "00000000000000000000000000000000".encodeToByteArray()

        val expected = "6566062"
        val output = OutOfBandCodeCalculation.getOobCalculation(
            context = context,
            isInviter = true,
            aliceSessionId = aliceSessionNonce,
            bobSessionId = bobSessionNonce,
            longTermIdentificationPublicKey = Curve25519PublicKey(longTermIdentificationPublicKey),
            incomingLongTermIdentificationPublicKey = Curve25519PublicKey(incomingLongTermIdentificationPublicKey),
        )

        assertEquals(expected, context.bytesToDecimal(output))
    }

    @Test
    fun testEmojis() {
        val emojisExpected = "😀😀😀😀"
        val emojisOutput = OutOfBandCodeCalculation.getVerificationCodeAsEmoji(byteArrayOf(0, 0, 0), context)
        assertEquals(emojisExpected, emojisOutput.secretCode)
    }

}

