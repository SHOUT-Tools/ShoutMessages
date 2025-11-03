import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.extensions.shoutMessagePartsDB
import org.fossify.messages.interfaces.ShoutMessagePartsDao
import org.gisa.shout.Constants
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutMessagePart
import org.gisa.shout.services.codec.ReassemblyUtils
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream


// TODO: Get resource

@RunWith(AndroidJUnit4::class)
class MessageReassemblyTests {
    lateinit var context: Context
    lateinit var reassemblyUtils: ReassemblyUtils
    lateinit var messagePartsDb: ShoutMessagePartsDao
    val TEST_BUFFER_ID = 999
    val TEST_PHONE = "8056440275"   // TODO: Standardize phone when used as primary key in Shout funcs
    val TEST_SHORT_STRING = "Hello. I'm Joe Pera."
    val TEST_RES_NAME = "shout_concept"

    @Before
    fun setup() {
        context = getInstrumentation().targetContext
        reassemblyUtils = ReassemblyUtils(context)
        messagePartsDb = context.shoutMessagePartsDB
        messagePartsDb.deleteMessageParts(TEST_BUFFER_ID)
    }

    @Test
    fun reassemblesMessagesFromPartsInDB() {
        val noPartsYet = messagePartsDb.getMessageParts(TEST_BUFFER_ID)
        Assert.assertEquals(noPartsYet.size, 0)

        val originalString = getLongString()

        Assert.assertTrue(originalString.isNotEmpty())

        val chunks = reassemblyUtils.splitIntoChunks(originalString)
        val parts = processChunksIntoMessageParts(chunks)
        for (part in parts) {
            messagePartsDb.insertOrUpdate(part)
        }
        val fetchedParts = reassemblyUtils.queryRecentPartsOfIncomingMessage(TEST_BUFFER_ID)

        Assert.assertEquals(fetchedParts.size, parts.size)

        val reassembledText = reassemblyUtils.reassembleEncryptedStringFromParts(TEST_BUFFER_ID)

        Assert.assertEquals(reassembledText, originalString)
    }

    private fun processChunksIntoMessageParts(chunks: List<String>): List<ShoutMessagePart> {

        return chunks.mapIndexed { i, chunk ->
            ShoutMessagePart(
                bufferId = TEST_BUFFER_ID,
                index = i,
                concludesMessage = ( i == chunks.lastIndex),
                timestamp = UtilMisc.timestamp(),
                content = chunk,
                direction = Constants.MESSAGE_DIRECTION_INCOMING,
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
        messagePartsDb.deleteMessageParts(TEST_BUFFER_ID)
    }


}
