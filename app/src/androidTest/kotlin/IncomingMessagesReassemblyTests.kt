import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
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
    lateinit var context: Context
    var reassemblyUtils: ReassemblyUtils? = null
    var messageSegmentsDb: ShoutMessageSegmentsDao? = null
    val TEST_BUFFER_ID = 999
    val TEST_PHONE = "+18056440275"
    val TEST_RES_NAME = "shout_concept"

    @Before
    fun setup() {
        reassemblyUtils = ReassemblyUtils(context)
        messageSegmentsDb = context.shoutMessageSegmentsDb
        messageSegmentsDb!!.deleteIncomingMessageSegments(TEST_BUFFER_ID, TEST_PHONE)
    }

    @Test
    fun reassemblesMessagesFromPartsInDB() {
        val noPartsYet = messageSegmentsDb!!.getIncomingMessageSegments(
            TEST_BUFFER_ID,
            phoneNumber = TEST_PHONE
        )
        Assert.assertEquals(noPartsYet.size, 0)

        val originalString = getLongString()

        Assert.assertTrue(originalString.isNotEmpty())

        val chunks = reassemblyUtils!!.splitIntoChunks(originalString)
        val parts = processChunksIntoMessageSegments(chunks)
        for (part in parts) {
            messageSegmentsDb!!.insertOrUpdate(part)
        }
        val fetchedParts = reassemblyUtils!!.queryRecentPartsOfIncomingMessage(
            TEST_BUFFER_ID,
            phoneNumber = TEST_PHONE
        )

        Assert.assertEquals(fetchedParts.size, parts.size)

        val reassembledText = reassemblyUtils!!.reassemblePayloadStringFromParts(
            TEST_BUFFER_ID,
            phoneNumber = TEST_PHONE
        )

        Assert.assertEquals(reassembledText, originalString)
    }

    private fun processChunksIntoMessageSegments(chunks: List<String>): List<ShoutMessageSegment> {

        return chunks.mapIndexed { i, chunk ->
            ShoutMessageSegment(
                messageIdentityId = TEST_BUFFER_ID,
                index = i,
                concludesMessage = ( i == chunks.lastIndex),
                timestampMs = Timestamp.inMs(),
                content = chunk,
                direction = MESSAGE_DIRECTION_INCOMING,
                phone = TEST_PHONE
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
        messageSegmentsDb!!.deleteIncomingMessageSegments(TEST_BUFFER_ID, TEST_PHONE)
    }

}
