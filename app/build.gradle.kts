plugins {
    id("com.android.application")
}

val runNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
val gecko = "162.0.20261218144139"

android {
    namespace = "com.basa.bashgram"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "com.basa.bashgram"
        minSdk = 30
        // 35 bi iskljucio adjustResize, pa bi tastatura prekrila polje za poruku.
        targetSdk = 34
        versionCode = runNumber
        versionName = "1.0.$runNumber"
    }

    // Galaxy Watch Ultra (Exynos W1000) ima 32-bitni korisnicki sistem, zato arm32.
    // x86 sluzi samo za test u emulatoru sata.
    flavorDimensions += "abi"
    productFlavors {
        create("arm32") { dimension = "abi" }
        create("x86") { dimension = "abi" }
    }

    // Kljuc nije u repou: GitHub Actions ga pravi iz tajne BASHGRAM_KEY (signing-key.sh).
    // Bez njega se potpisuje debug kljucem, sto je dovoljno samo za test.
    val key = System.getenv("BASHGRAM_KEYSTORE")
    signingConfigs {
        if (key != null) create("bash") {
            storeFile = file(key)
            storePassword = System.getenv("BASHGRAM_PASSWORD")
            keyAlias = "bashgram"
            keyPassword = System.getenv("BASHGRAM_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName(if (key != null) "bash" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Komprimovane biblioteke: upola manji download preko Wi-Fi-ja na sat.
    packaging { jniLibs { useLegacyPackaging = true } }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    implementation("androidx.wear:wear-remote-interactions:1.2.0") // link na telefon
    "arm32Implementation"("org.mozilla.geckoview:geckoview-armeabi-v7a:$gecko")
    "x86Implementation"("org.mozilla.geckoview:geckoview-x86_64:$gecko")
}
