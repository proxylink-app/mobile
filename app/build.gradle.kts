plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.proxylink"
    compileSdk = 34
    defaultConfig {
        applicationId = "dev.proxylink"
        minSdk = 33
        targetSdk = 33
        versionCode = 6
        versionName = "2.2.3"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.navigation:navigation-compose:2.8.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("androidx.camera:camera-view:1.3.4")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    // makes the QR codes of this app (error correction H, about 30 %, any size the text needs); the old fixed-size maker held 106 bytes at level L only
    implementation("com.google.zxing:core:3.5.3")
    // BiometricPrompt (system fingerprint / face / screen lock dialog); the app never sees or stores biometric data
    implementation("androidx.biometric:biometric:1.1.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    // unit tests of the file parsers (theme schema 2, layout file): only for the tests, nothing of it goes into the app. org.json is listed
    // because the Android one inside the unit-test jar does nothing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
