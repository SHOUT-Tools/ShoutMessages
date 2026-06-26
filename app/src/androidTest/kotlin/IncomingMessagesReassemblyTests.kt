import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.fossify.messages.interfaces.ShoutMessageSegmentsDao
import org.gisa.shout.MESSAGE_DIRECTION_INCOMING
import org.gisa.shout.models.ShoutMessageSegment
import org.gisa.shout.utils.codec.ReassemblyUtils
import org.gisa.shout.utils.misc.Timestamp
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream


@RunWith(AndroidJUnit4::class)
class IncomingMessagesReassemblyTests {
    val context: Context = getInstrumentation().targetContext
    var reassemblyUtils: ReassemblyUtils? = null
    var messageSegmentsDb: ShoutMessageSegmentsDao? = null
    val TEST_MESSAGE_IDENTIFIER = 999
    val TEST_REASSEMBLY_BUFFER_ID = null
    val TEST_PHONE = "+18056440275"
    val INCORRECT_PHONE_NUMBER = "+15304005588"
    val TEST_RES_NAME = "shout_concept"

    @Before
    fun setup() {
        reassemblyUtils = ReassemblyUtils(context)
        messageSegmentsDb = context.shoutMessageSegmentsDb
        messageSegmentsDb!!.deleteIncomingMessageSegments(TEST_MESSAGE_IDENTIFIER, TEST_PHONE)
    }

    @Test
    fun reassemblesMessagesFromPartsInDB() {
        val noPartsYet = messageSegmentsDb!!.getIncomingMessageSegments(
            TEST_MESSAGE_IDENTIFIER,
            phoneNumber = TEST_PHONE
        )
        Assert.assertEquals(noPartsYet.size, 0)

        val largeDataString = getLongString()

        Assert.assertTrue(largeDataString.isNotEmpty())

        val chunks = reassemblyUtils!!.splitIntoChunks(largeDataString)
        val parts = processChunksIntoMessageSegments(chunks)
        for (part in parts) {
            messageSegmentsDb!!.insertOrUpdate(part)
        }

        val fetchedPartsWithWrongPhoneNumber = reassemblyUtils!!.queryRecentPartsOfIncomingMessage(
            TEST_MESSAGE_IDENTIFIER, INCORRECT_PHONE_NUMBER
        )
        Assert.assertEquals(fetchedPartsWithWrongPhoneNumber.size, 0)

        val fetchedPartsWithCorrectPhoneNumber = reassemblyUtils!!.queryRecentPartsOfIncomingMessage(
            TEST_MESSAGE_IDENTIFIER,
            phoneNumber = TEST_PHONE
        )

        Assert.assertEquals(fetchedPartsWithCorrectPhoneNumber.size, parts.size)

        val appGetsLongSequenceAndDecidesToBuildReassemblyBuffer = fetchedPartsWithCorrectPhoneNumber[0].needsMessageBufferToManageReassembly()

        Assert.assertTrue(appGetsLongSequenceAndDecidesToBuildReassemblyBuffer)

        val reassembledText = reassemblyUtils!!.reassemblePayloadStringFromParts(
            TEST_MESSAGE_IDENTIFIER,
            phoneNumber = TEST_PHONE
        )

        Assert.assertEquals(reassembledText, largeDataString)
    }

    private fun processChunksIntoMessageSegments(chunks: List<String>): List<ShoutMessageSegment> {

        return chunks.mapIndexed { i, chunk ->
            ShoutMessageSegment(
                messageIdentifierId = TEST_MESSAGE_IDENTIFIER,
                index = i,
                concludesMessage = ( i == chunks.lastIndex),
                timestampArrivedMs = Timestamp.inMs(),
                content = chunk,
                direction = MESSAGE_DIRECTION_INCOMING,
                phoneNumber = TEST_PHONE,
                reassemblyBufferId = TEST_REASSEMBLY_BUFFER_ID
            )
        }
    }

    private fun getLongString():String {
        val resId = context.resources.getIdentifier(TEST_RES_NAME, "drawable", context.packageName)
        val bitmap: Bitmap = BitmapFactory.decodeResource(context.resources, resId)
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        val bytes = stream.toByteArray()
        return Base64.encodeToString(bytes, Base64.DEFAULT)
    }

    @After
    fun tearDown() {
        messageSegmentsDb!!.deleteIncomingMessageSegments(TEST_MESSAGE_IDENTIFIER, TEST_PHONE)
    }

}
