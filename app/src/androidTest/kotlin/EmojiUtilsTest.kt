//package org.fossify.messages
//
//import android.content.Context
//import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
//import org.fossify.messages.extensions.emojiDB
//import org.fossify.messages.extensions.emojiUtils
//import org.junit.Assert.assertTrue
//import org.junit.Before
//import org.junit.Test
//
//class EmojiUtilsTest {
//
//    private lateinit var context: Context
//
//    @Before
//    fun setup() {
//        context = getInstrumentation().targetContext
//    }
//
//    @Test
//    fun testEnsureEmojisAreReady() {
//        // Ensure emojis are populated
//        context.emojiUtils.ensureEmojisAreReady()
//
//        // Verify database is populated
//        assertTrue(context.emojiUtils.emojiDBIsPopulated())
//
//        // Verify row count is greater than 0
//        val count = context.emojiDB.getRowCount()
//        assertTrue(count > 0)
//    }
//}
