import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.gisa.shout.services.codec.TransportEncodingUtils
import org.gisa.shout.services.content.handlers.DataMessageUtils
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import org.gisa.shout.services.sending.OutgoingShoutUtils
import org.junit.Test
import java.io.ByteArrayOutputStream

class ImageTests {
    val context = getInstrumentation().targetContext
    val dataMessageUtils = DataMessageUtils(context)
    val transportEncodingUtils = TransportEncodingUtils(context)
    val outgoingShoutUtils = OutgoingShoutUtils(context)


    @Test
    fun sendsAndReconstructsImage() {
        val id = context.resources.getIdentifier("paddington", "drawable", context.packageName)
        val drawable = context.getDrawable(id)
        val bitmap = drawable!!.toBitmap()
        val outputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 0, outputStream)
        val bytes = outputStream.toByteArray()

//        Assert.assertTrue(bytes.isNotEmpty())

        val utils = dataMessageUtils.saveDecryptedAttachment(bytes)

        // TODO: Actual thread ID

        val splitMessages = transportEncodingUtils.encodeAndEncryptData(
            bytes,
            ShoutSMSCategory.DATA,
            0,
            TODO()
        )

        print(splitMessages)

    }
}
