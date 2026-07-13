package tools.shout.mobile.utils.events

import android.content.Context
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.shoutSessionUtils

class EventUtils(val context: Context) {
    private val shoutSessionUtils = context.shoutSessionUtils
    private val outgoingHandshakeUtils = context.outgoingHandshakeUtils



//    suspend fun handleEvent(event: Any, callback: ()->Unit) {
//        when (event) {
//            is HandshakeEvent -> {
//                withContext(Dispatchers.IO) {
//                    shoutSessionUtils.updateSessionForEvent(event)
//                    outgoingHandshakeUtils.replyIfNeeded(event)
//                }
//                callback()
//            }
//            else -> {
//                throw Error("Unhandled event")
//            }
//        }
//    }


}
