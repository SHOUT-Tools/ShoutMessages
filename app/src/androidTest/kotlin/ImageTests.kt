import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.gisa.shout.services.codec.TransportEncodingUtils
import org.gisa.shout.services.content.handlers.DataMessageUtils
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import org.gisa.shout.services.sending.OutgoingShoutUtils
import org.junit.Assert
import org.junit.Test
import java.io.ByteArrayOutputStream

class ImageTests {
    val context = getInstrumentation().targetContext
    val dataMessageUtils = DataMessageUtils(context)
    val transportEncodingUtils = TransportEncodingUtils(context)
    val outgoingShoutUtils = OutgoingShoutUtils(context)


    @Test
    fun deciphersImage() {
        val id = context.resources.getIdentifier("globe_test", "drawable", context.packageName)
        val drawable = context.getDrawable(id)
        val bitmap = drawable!!.toBitmap()
        val outputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 100, outputStream)
        val bytes = outputStream.toByteArray()

        Assert.assertTrue(bytes.isNotEmpty())

        val utils = dataMessageUtils.saveDecryptedAttachment(bytes)

        // TODO: Actual thread ID

        val splitMessages = transportEncodingUtils.encodeAndEncryptData(
            bytes,
            ShoutSMSCategory.DATA,
            0
        )

        print(splitMessages)

        // TODO: Load an image from the resources
        // TODO: Try the Shout image parsing and see if it correctly reforms into a bitmap.

        // TODO: Turn it into a Shout data message split into several chunks. Attempt to decrypt and parse.
    }
}
