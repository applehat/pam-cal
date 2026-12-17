# Building

You need a JDK 17 and the Android SDK. Set `JAVA_HOME` to the JDK 17 for the shell you build in; the Gradle wrapper fetches Gradle itself. The SDK is found through `local.properties` (`sdk.dir=...`, not tracked; Android Studio writes it) or `ANDROID_HOME`.

```sh
./gradlew :core:test          # the pure Kotlin module's tests only, in seconds
./gradlew test                # every test; also redraws docs/screenshots/
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
```

There are two modules. `:core` (`core/`) is plain Kotlin on the JVM, packages `com.pamcal.core` and `com.pamcal.data`, with test data in `core/src/test/resources/` (the typed-time cases are `parser-cases.json`). It compiles nothing in `:app`. `:app` (`app/`) is the Android app and depends on `:core`. See [architecture.md](architecture.md).

The screenshot tests write their PNGs into [`docs/screenshots/`](screenshots/), through the `pamcal.builtDir` system property set in `app/build.gradle.kts`. Look at the ones your change affects. `phone-editor.png` there is drawn by `tools/phone-dev/browser-check.js`, not by the tests.

Versions: Gradle 9.9.2 (wrapper), Android Gradle Plugin 9.5.3, Kotlin 2.4.21, compileSdk 37, minSdk and targetSdk 27, JDK 17.

## Fonts

`app/src/main/assets/phone/fonts/` holds the variable Fraunces and Figtree from Google Fonts, with their OFL files, for the phone page. The app uses fixed files in `app/src/main/res/font/`, cut from those with every axis pinned, because variable axes are not relied on under Android 8.1. To cut another face, add a row to `tools/fonts/cut_instances.py` and run it with Python and `fonttools`.
