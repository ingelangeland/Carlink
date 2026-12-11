// CarLink Diagnose: egen app på bilskjermen med tester og rapport. Ingen bakgrunnstjenester.
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "no.carlink.diagnose"
    compileSdk = 35
    defaultConfig {
        applicationId = "no.carlink.diagnose"
        minSdk = 24
        targetSdk = 35
        val run = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionCode = run
        versionName = "1.0.$run"
    }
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
    lint {
        abortOnError = false
        checkReleaseBuilds = false
        textReport = true
        textOutput = file("build/lint.txt")
    }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
}
