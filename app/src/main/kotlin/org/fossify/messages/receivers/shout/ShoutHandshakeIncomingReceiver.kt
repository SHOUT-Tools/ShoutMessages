package org.fossify.messages.receivers.shout

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ShoutHandshakeIncomingReceiver : BroadcastReceiver() {
    override fun onReceive(p0: Context?, p1: Intent?) {
        TODO("Not yet implemented")

        // TODO: Intent goes to appropriate activity, inviter or invitee.
        /**
         *
         * We can build in a switch to take care of this based on actions.
         *
         * This will be safer than an event bus, because we can make sure
         * it only goes to one appropriate activity. It can also filter out
         * situations where the wrong kind of handshake came in or we are
         * in a race condition between Alice and Bob.
         *
         */
    }

}
