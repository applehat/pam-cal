// Pure Kotlin: no Android plugin, no Android imports. `gradlew :core:test`
// builds and tests this module without compiling anything in :app.
plugins {
    id("org.jetbrains.kotlin.jvm")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
