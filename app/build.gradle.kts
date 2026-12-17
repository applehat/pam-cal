plugins {
    id("com.android.application")
}

android {
    namespace = "com.pamcal"
    // There is no API 27 platform on the build machine. Compile against 37,
    // run on the frame's Android 8.1.
    compileSdk = 37

    defaultConfig {
        applicationId = "com.pamcal"
        minSdk = 27
        targetSdk = 27
        versionCode = 1
        versionName = "1.0.0"
        // For app/src/androidTest on the frame, see the note in SqlitePlanStoreTest: install the
        // test APK and use am instrument. connectedDebugAndroidTest uninstalls the app afterwards,
        // which erases the owner's plans.
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // When this APK was built, to the hour, from the build computer's clock. A frame clock
        // earlier than this is plainly wrong (clock/FrameClock). Rounded so it changes at most
        // hourly; a stale value from a cache is only an earlier floor, which is still safe.
        buildConfigField("long", "BUILD_TIME_MS", "${System.currentTimeMillis() / 3_600_000L * 3_600_000L}L")
    }

    buildTypes {
        release {
            // Signed with the same key as the debug builds (the build computer's
            // ~/.android/debug.keystore) so it installs over what is on the calendar with
            // `adb install -r` and the plans stay. A different key would need an uninstall,
            // which erases them. Keep a copy of that keystore: later updates need it.
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        // The screenshot test (src/test, Robolectric with native graphics)
        // loads the real res/font and res/drawable files.
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            // The killStep cases end the process on purpose: they are for the frame only.
            test.filter.excludeTestsMatching("com.pamcal.data.SqlitePlanStoreTest.killStep*")
            test.systemProperty("pamcal.builtDir", rootProject.file("docs/screenshots").absolutePath)
            test.maxHeapSize = "2g"
        }
    }

    // SqlitePlanStoreTest is written for the frame (androidTest), and also runs on the desktop
    // under Robolectric, which has Android's own SQLite. It also passed on the frame on 2026-12-16.
    sourceSets["test"].kotlin.directories.add("src/androidTest/java")

    lint {
        // targetSdk 27 is on purpose: the app is only sideloaded onto one
        // Android 8.1 frame. See docs/architecture.md.
        disable += setOf("ExpiredTargetSdkVersion", "OldTargetApi")
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":core"))
    // The one outside library in the APK: draws the two QR codes on the phone screen.
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
    // Screenshot test only, never in the APK: renders the home screen on the
    // desktop with Android's real text and Canvas code. See HomeScreenshotTest.
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("androidx.test:core:1.6.1")
    // Instrumented tests on the frame only (SqlitePlanStoreTest), never in the APK.
    androidTestImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}
