// Only three things come from outside: the Android Gradle Plugin, Kotlin, and
// JUnit for tests. PLAN.md says why. Ask the owner before adding a fourth.
plugins {
    id("com.android.application") version "9.5.3" apply false
    // AGP 9 compiles :app's Kotlin itself. Naming the Kotlin plugin here only
    // picks the Kotlin version it uses.
    id("org.jetbrains.kotlin.android") version "2.4.21" apply false
    // :core is a plain Kotlin JVM library.
    id("org.jetbrains.kotlin.jvm") version "2.4.21" apply false
}
