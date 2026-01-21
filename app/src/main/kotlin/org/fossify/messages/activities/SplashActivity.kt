package org.fossify.messages.activities

import android.content.Intent
import com.google.firebase.crashlytics.FirebaseCrashlytics
import org.fossify.commons.activities.BaseSplashActivity
import org.gisa.shout.dialogs.SecurityWarningAlphaFragment

class SplashActivity : BaseSplashActivity() {
    override fun initActivity() {

        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
