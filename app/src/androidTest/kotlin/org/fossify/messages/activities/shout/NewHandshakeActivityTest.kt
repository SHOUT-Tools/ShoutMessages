package org.fossify.messages.activities.shout

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.R
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.helpers.THREAD_TITLE
import android.content.Intent.EXTRA_PHONE_NUMBER
import tools.shout.mobile.Constants.EXTRA_IS_INVITING_PARTY
import tools.shout.mobile.Constants.EXTRA_SESSION_ID
import tools.shout.mobile.handshake.ShoutKeystore
import tools.shout.mobile.models.ShoutSession
import tools.shout.mobile.utils.encryption.EncryptableCurve25519PrivateKey
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.operatorfoundation.madh.MADH

@RunWith(AndroidJUnit4::class)
class NewHandshakeActivityTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val phoneNumber = "+123456789"
    private val contactName = "Test Contact"
    private val sessionId = 1234L

    @Before
    fun setup() {
        // Clear database before each test
        context.sessionsDb.deleteShoutSession(sessionId)
    }

    @After
    fun cleanup() {
        context.sessionsDb.deleteShoutSession(sessionId)
    }

    @Test
    fun testInviterInitialState() {
        val session = ShoutSession(
            id = sessionId,
            createdAt = (System.currentTimeMillis() / 1000).toInt(),
            localUserIsInviter = true,
            phoneNumber = phoneNumber,
            invitationHash = null,
            localSessionNonce = null,
            remoteSessionNonce = null,
            stateLastUpdated = (System.currentTimeMillis() / 1000).toInt()
        )
        context.sessionsDb.insertOrUpdate(session)

        val intent = Intent(context, NewHandshakeActivity::class.java).apply {
            putExtra(THREAD_TITLE, contactName)
            putExtra(EXTRA_PHONE_NUMBER, phoneNumber)
            putExtra(EXTRA_SESSION_ID, sessionId)
            putExtra(EXTRA_IS_INVITING_PARTY, true)
        }

        ActivityScenario.launch<NewHandshakeActivity>(intent).use {
            onView(withId(R.id.text_view_headline)).check(matches(withText("Invite")))
            onView(withId(R.id.text_view_blurb)).check(matches(withText("Invite $contactName to a private chat.")))
            onView(withId(R.id.primary_button)).check(matches(withText("Send invitation")))
            onView(withId(R.id.primary_button)).check(matches(isDisplayed()))
        }
    }

    @Test
    fun testInviteeInitialState() {
        val session = ShoutSession(
            id = sessionId,
            createdAt = (System.currentTimeMillis() / 1000).toInt(),
            localUserIsInviter = false,
            phoneNumber = phoneNumber,
            invitationHash = null,
            localSessionNonce = null,
            remoteSessionNonce = null,
            stateLastUpdated = (System.currentTimeMillis() / 1000).toInt()
        )
        context.sessionsDb.insertOrUpdate(session)

        val intent = Intent(context, NewHandshakeActivity::class.java).apply {
            putExtra(THREAD_TITLE, contactName)
            putExtra(EXTRA_PHONE_NUMBER, phoneNumber)
            putExtra(EXTRA_SESSION_ID, sessionId)
            putExtra(EXTRA_IS_INVITING_PARTY, false)
        }

        ActivityScenario.launch<NewHandshakeActivity>(intent).use {
            onView(withId(R.id.text_view_headline)).check(matches(withText("Accept Invite")))
            onView(withId(R.id.text_view_blurb)).check(matches(withText("Press the button to accept this invitation to a secure Shout chat.")))
            onView(withId(R.id.primary_button)).check(matches(withText("Accept invitation")))
            onView(withId(R.id.primary_button)).check(matches(isDisplayed()))
            onView(withId(R.id.secondary_button)).check(matches(isDisplayed()))
        }
    }

    @Test
    fun testInviterWaitingState() {
        val session = ShoutSession(
            id = sessionId,
            createdAt = (System.currentTimeMillis() / 1000).toInt(),
            localUserIsInviter = true,
            phoneNumber = phoneNumber,
            invitationHash = null,
            localSessionNonce = null,
            remoteSessionNonce = null,
            localUserHasSentInvitation = true,
            remoteUserHasSentPublicKey = false,
            stateLastUpdated = (System.currentTimeMillis() / 1000).toInt()
        )
        context.sessionsDb.insertOrUpdate(session)

        val intent = Intent(context, NewHandshakeActivity::class.java).apply {
            putExtra(THREAD_TITLE, contactName)
            putExtra(EXTRA_PHONE_NUMBER, phoneNumber)
            putExtra(EXTRA_SESSION_ID, sessionId)
            putExtra(EXTRA_IS_INVITING_PARTY, true)
        }

        ActivityScenario.launch<NewHandshakeActivity>(intent).use {
            onView(withId(R.id.text_view_headline)).check(matches(withText("Processing...")))
            onView(withId(R.id.text_view_blurb)).check(matches(withText("You've started a secure chat with $contactName. Waiting for them to accept the invite.")))
            onView(withId(R.id.primary_button)).check(matches(isDisplayed()))
            onView(withId(R.id.primary_button)).check(matches(withText("Resend Invite")))
            onView(withId(R.id.secondary_button)).check(matches(isDisplayed()))
            onView(withId(R.id.secondary_button)).check(matches(withText("Delete session")))
        }
    }

    @Test
    fun testVerificationState() {
        val aliceKeyPair = MADH.generateKeypair()
        val bobKeyPair = MADH.generateKeypair()
        val localNonce = ByteArray(32) { 0 }
        val remoteNonce = ByteArray(32) { 1 }

        val session = ShoutSession(
            id = sessionId,
            createdAt = (System.currentTimeMillis() / 1000).toInt(),
            localUserIsInviter = true,
            phoneNumber = phoneNumber,
            invitationHash = null,
            localSessionNonce = localNonce,
            remoteSessionNonce = remoteNonce,
            localUserHasSentInvitation = true,
            localUserHasSentPublicKey = true,
            remoteUserHasSentPublicKey = true,
            isVerified = false,
            stateLastUpdated = (System.currentTimeMillis() / 1000).toInt()
        )
        context.sessionsDb.insertOrUpdate(session)

        // Setup Keystore for OOB calculation
        val keystore = ShoutKeystore(
            sessionId = sessionId,
            address = phoneNumber,
            publicKey = aliceKeyPair.publicKey.bytes,
            privateKey = EncryptableCurve25519PrivateKey(aliceKeyPair.privateKey.bytes),
            remotePublicKey = bobKeyPair.publicKey.bytes
        )
        keystore.save(context)

        val intent = Intent(context, NewHandshakeActivity::class.java).apply {
            putExtra(THREAD_TITLE, contactName)
            putExtra(EXTRA_PHONE_NUMBER, phoneNumber)
            putExtra(EXTRA_SESSION_ID, sessionId)
            putExtra(EXTRA_IS_INVITING_PARTY, true)
        }

        ActivityScenario.launch<NewHandshakeActivity>(intent).use {
            onView(withId(R.id.verification_holder)).check(matches(isDisplayed()))
            onView(withId(R.id.text_view_verification_code)).check(matches(isDisplayed()))
            onView(withId(R.id.they_match_button)).check(matches(isDisplayed()))
            onView(withId(R.id.they_dont_match_button)).check(matches(isDisplayed()))
        }
    }

    @Test
    fun testFailedVerificationState() {
        val session = ShoutSession(
            id = sessionId,
            createdAt = (System.currentTimeMillis() / 1000).toInt(),
            localUserIsInviter = true,
            phoneNumber = phoneNumber,
            invitationHash = null,
            localSessionNonce = null,
            remoteSessionNonce = null,
            failedVerification = true,
            stateLastUpdated = (System.currentTimeMillis() / 1000).toInt()
        )
        context.sessionsDb.insertOrUpdate(session)

        val intent = Intent(context, NewHandshakeActivity::class.java).apply {
            putExtra(THREAD_TITLE, contactName)
            putExtra(EXTRA_PHONE_NUMBER, phoneNumber)
            putExtra(EXTRA_SESSION_ID, sessionId)
            putExtra(EXTRA_IS_INVITING_PARTY, true)
        }

        ActivityScenario.launch<NewHandshakeActivity>(intent).use {
            onView(withId(R.id.text_view_headline)).check(matches(withText("Codes don't match")))
            onView(withId(R.id.text_view_blurb)).check(matches(withText("The verification code didn't match for both of you, so we couldn't set up a private chat.")))
            onView(withId(R.id.primary_button)).check(matches(withText("Okay")))
            onView(withId(R.id.primary_button)).check(matches(isDisplayed()))
        }
    }
}
