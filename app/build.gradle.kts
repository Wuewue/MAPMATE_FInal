plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    id("com.google.gms.google-services")
}

android {
    namespace = "com.mapmate"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.mapmate"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // demo mode -> seeded MapMateEngine simulation. real mode -> MapMateRepository + firebase.
        // flipped to false once the real-mode ViewModel lands (P2); kept as a test/fallback path.
        buildConfigField("boolean", "DEMO_MODE", "false")
        // when true the app points every firebase sdk at the local emulator suite (no billing).
        // 10.0.2.2 is the host loopback as seen from inside the android emulator.
        buildConfigField("boolean", "USE_EMULATOR", "false")
        buildConfigField("String", "EMULATOR_HOST", "\"10.0.2.2\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        // mike's privacy lib uses java.time, desugaring backports it to minSdk 24
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.bundles.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.play.services.location)
    // play-services-maps + maps-compose dropped -> the NavX design draws its own stylized
    // canvas map (com.mapmate.ui.map.StylizedMapCanvas), so no google maps key is needed to run
    implementation(libs.kotlinx.coroutines.play.services)

    implementation("org.osmdroid:osmdroid-android:6.1.20")

    implementation(platform("com.google.firebase:firebase-bom:34.14.0"))
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-database")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-functions")
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.google.firebase:firebase-storage")

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}
