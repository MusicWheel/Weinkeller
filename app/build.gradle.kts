import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Dropbox App-Key: aus local.properties (DROPBOX_APP_KEY=...), Gradle-Property oder Umgebungsvariable
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val dropboxAppKey: String = (localProps.getProperty("DROPBOX_APP_KEY")
    ?: (project.findProperty("DROPBOX_APP_KEY") as String?)
    ?: System.getenv("DROPBOX_APP_KEY")
    ?: "MISSING_APP_KEY").trim()

android {
    namespace = "ch.reinhard.weinkeller"
    compileSdk = 35

    defaultConfig {
        applicationId = "ch.reinhard.weinkeller"
        minSdk = 26
        targetSdk = 35
        // Bei jedem GitHub-Build automatisch hochzählen, damit Updates installierbar sind
        val runNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = runNumber
        versionName = "1.0.$runNumber"

        buildConfigField("String", "DROPBOX_APP_KEY", "\"$dropboxAppKey\"")
        manifestPlaceholders["dropboxKey"] = dropboxAppKey
    }

    // Fester Signaturschlüssel (liegt im privaten Repository): Alle Builds sind gleich signiert,
    // dadurch lassen sich neue Versionen einfach über die alte installieren.
    signingConfigs {
        create("familie") {
            storeFile = file("weinkeller.keystore")
            storePassword = "weinkeller-familie"
            keyAlias = "weinkeller"
            keyPassword = "weinkeller-familie"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("familie")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/*.kotlin_module")
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Dropbox (OAuth PKCE + Files API)
    implementation("com.dropbox.core:dropbox-core-sdk:7.0.0")
    implementation("com.dropbox.core:dropbox-android-sdk:7.0.0")
}
