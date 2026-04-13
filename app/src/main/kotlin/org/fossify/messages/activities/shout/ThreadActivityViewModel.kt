package org.fossify.messages.activities.shout

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.fossify.commons.models.PhoneNumber
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.gisa.shout.models.ShoutSessionId

// TODO: Double-check phone number is standardized
class ThreadActivityViewModel: ViewModel() {
    lateinit var shoutSessionsDb: ShoutSessionsDao

    private var sessionId: ShoutSessionId? = null

    fun setup(phoneNumber: String, context: Context) {
        shoutSessionsDb = context.sessionsDb

        viewModelScope.launch(Dispatchers.IO) {
            val session = shoutSessionsDb.getShoutSessionWithPhoneNumber(phoneNumber) ?: throw Error("Couldn't retrieve Shout session for $phoneNumber")
            sessionId = session.id
        }
    }

    fun getShoutSessionId(): ShoutSessionId? {
        return sessionId
    }

}
