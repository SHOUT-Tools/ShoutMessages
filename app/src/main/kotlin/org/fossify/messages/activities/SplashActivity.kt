package org.fossify.messages.activities

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.crashlytics.FirebaseCrashlytics
import org.fossify.messages.BuildConfig
import org.fossify.messages.R

class SplashActivity : AppCompatActivity() {
    val isDebugBuild: Boolean
        get() {
            return BuildConfig.DEBUG
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        setContentView(R.layout.activity_splash)

        Handler(Looper.getMainLooper()).postDelayed({
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }, 300)

//        disableCrashlyticsUnlessDebugBuild()
    }

    private fun disableCrashlyticsUnlessDebugBuild() {
        FirebaseCrashlytics.getInstance().isCrashlyticsCollectionEnabled = isDebugBuild
    }
}
