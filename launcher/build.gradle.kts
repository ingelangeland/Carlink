plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "no.carlink.launcher"
    compileSdk = 35
    defaultConfig {
        applicationId = "no.carlink.launcher"
        minSdk = 24   // Android 7.0+ (many car head units run older Android)
        targetSdk = 35
        // Nytt versjonsnummer for hvert bygg (vises under App-info → versjon)
        val run = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionCode = run
        versionName = rootProject.file("VERSION").readText().trim()   // 2.0.1 = feilretting, 2.1.0 = ny funksjon (eier, 13. desember)
    }
    // Fast signeringsnøkkel, så nye versjoner kan installeres oppå de gamle.
    // Nøkkelen er hemmelig og skal aldri inn i repoet.
    signingConfigs {
        // Hemmelig nøkkel utenfor repoet – se rotens build.gradle.kts
        (rootProject.extra["carlinkKey"] as Map<*, *>?)?.let { k ->
            create("carlink") {
                storeFile = file(k["file"] as String)
                storePassword = k["password"] as String
                keyAlias = "carlink"
                keyPassword = k["password"] as String
            }
        }
    }
    buildTypes {
        getByName("debug") { signingConfigs.findByName("carlink")?.let { signingConfig = it } }
        // Optimalisert versjon: R8 fjerner ubrukt kode og ressurser → mindre og raskere app
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("carlink")?.let { signingConfig = it }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // Kodekontroll (Android Lint): feil stopper bygget, advarsler står i rapporten (build/lint.txt)
    lint {
        abortOnError = true   // 3.0-testregimet: en Lint-feil (ikke advarsel) stopper bygget på GitHub før noe publiseres
        checkDependencies = true   // also check the shared code (core)
        checkReleaseBuilds = false
        textReport = true
        textOutput = file("build/lint.txt")
    }
}
dependencies {
    implementation(project(":core"))
    // Forhåndskompilerer appens kode ved installasjon (baseline-prof.txt) → raskere oppstart og jevnere menyer
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("org.osmdroid:osmdroid-android:6.1.20")
}
