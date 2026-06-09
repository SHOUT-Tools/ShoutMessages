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
import org.gisa.shout.utils.misc.TimeUtils
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream


@RunWith(AndroidJUnit4::class)
class IncomingMessagesReassemblyTests {
    lateinit var context: Context
    lateinit var reassemblyUtils: ReassemblyUtils
    lateinit var messagePartsDb: ShoutMessageSegmentsDao
    val TEST_BUFFER_ID = 999
    val TEST_PHONE = "8056440275"
    val TEST_RES_NAME = "shout_concept"

    @Before
    fun setup() {
        reassemblyUtils = ReassemblyUtils(context)
        messagePartsDb = context.shoutMessageSegmentsDb
        messagePartsDb.deleteIncomingMessageParts(TEST_BUFFER_ID)
    }

    @Test
    fun reassemblesMessagesFromPartsInDB() {
        val noPartsYet = messagePartsDb.getIncomingMessageParts(TEST_BUFFER_ID)
        Assert.assertEquals(noPartsYet.size, 0)

        val originalString = getLongString()

        Assert.assertTrue(originalString.isNotEmpty())

        val chunks = reassemblyUtils.splitIntoChunks(originalString)
        val parts = processChunksIntoMessageSegments(chunks)
        for (part in parts) {
            messagePartsDb.insertOrUpdate(part)
        }
        val fetchedParts = reassemblyUtils.queryRecentPartsOfIncomingMessage(TEST_BUFFER_ID)

        Assert.assertEquals(fetchedParts.size, parts.size)

        val reassembledText = reassemblyUtils.reassemblePayloadStringFromParts(TEST_BUFFER_ID)

        Assert.assertEquals(reassembledText, originalString)
    }

    private fun processChunksIntoMessageSegments(chunks: List<String>): List<ShoutMessageSegment> {

        return chunks.mapIndexed { i, chunk ->
            ShoutMessageSegment(
                parentId = TEST_BUFFER_ID,
                index = i,
                concludesMessage = ( i == chunks.lastIndex),
                timestampMs = TimeUtils.getNowTimestampMs(),
                content = chunk,
                direction = MESSAGE_DIRECTION_INCOMING,
                phone = TEST_PHONE,
                isResend = false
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
        messagePartsDb.deleteIncomingMessageParts(TEST_BUFFER_ID)
    }

}
