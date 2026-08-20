plugins {
    alias(libs.plugins.android).apply(false)
    alias(libs.plugins.kotlinAndroid).apply(false)
    alias(libs.plugins.kotlinSerialization).apply(false)
    alias(libs.plugins.ksp).apply(false)
    alias(libs.plugins.detekt).apply(false)
    alias(libs.plugins.googleServices).apply(false)
    id("com.google.firebase.crashlytics") version "3.0.8" apply false

}

tasks.register<Delete>("clean") {
    delete {
        rootProject.buildDir
    }
}


// Test Logging
tasks.withType<Test> {
    testLogging {
        events("standardOut", "started", "passed", "skipped", "failed")
    }
}

