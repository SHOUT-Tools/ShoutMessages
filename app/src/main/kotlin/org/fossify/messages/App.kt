package org.fossify.messages

//import org.bouncycastle.jce.provider.BouncyCastleProvider
import com.google.firebase.analytics.FirebaseAnalytics
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.fossify.commons.FossifyApp
import tools.shout.mobile.debugging.LoggingUtils
import java.security.Security

class App : FossifyApp() {
    override val isAppLockFeatureAvailable = true

    override fun onCreate() {
        super.onCreate()
        FirebaseAnalytics.getInstance(this)
        LoggingUtils(this).secureLog("Shout Messages starts up")
    }
}
