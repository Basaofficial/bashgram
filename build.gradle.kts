buildscript {
    // GeckoView je kompajliran novijim Kotlinom nego sto ga AGP donosi sam.
    dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.3.10") }
}
plugins {
    id("com.android.application") version "9.2.1" apply false
}
