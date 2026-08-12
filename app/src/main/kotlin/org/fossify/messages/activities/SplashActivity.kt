package org.fossify.messages.activities

import android.content.Intent
import androidx.appcompat.app.AppCompatDelegate
import org.fossify.commons.activities.BaseSplashActivity

class SplashActivity : BaseSplashActivity() {
    override fun initActivity() {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
