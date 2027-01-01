plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
}
android {
    namespace = "at.wortgitter"
    compileSdk = 36
    defaultConfig {
        applicationId = "at.wortgitter"
        minSdk = 26
        targetSdk = 36
        versionCode = 47
        versionName = "0.47"
        // Where content/trends.txt is published daily, e.g. a raw.githubusercontent.com link. Empty = bundled copy only.
        buildConfigField("String", "TREND_FEED_URL", "\"${findProperty("trendFeedUrl") ?: ""}\"")
        // Firebase project for accounts. These values are public identifiers, not secrets. Empty = the app works without accounts.
        buildConfigField("String", "LEGAL_URL", "\"${findProperty("legalUrl") ?: ""}\"")
        buildConfigField("String", "FIREBASE_API_KEY", "\"${findProperty("firebaseApiKey") ?: ""}\"")
        buildConfigField("String", "FIREBASE_PROJECT", "\"${findProperty("firebaseProject") ?: ""}\"")
    }
    // R8 removes unused code and makes the rest smaller and faster.
    buildTypes.getByName("release") {
        isMinifyEnabled = true; isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
    // The permanent signing key is never in the repository. Its values belong in ~/.gradle/gradle.properties.
    findProperty("wortgitterKeyFile")?.let { key ->
        signingConfigs.create("release") {
            storeFile = file(key); storePassword = findProperty("wortgitterKeyPassword") as String
            keyAlias = "wortgitter"; keyPassword = storePassword
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("release")
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    sourceSets["main"].assets.srcDir(rootDir.resolve("content"))
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.systemProperty("roborazzi.test.record", "true"); it.maxHeapSize = "2g"; it.maxParallelForks = 2; findProperty("robolectricRepo")?.let { r -> it.systemProperty("robolectric.dependency.repo.url", r) } } } }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(project(":core"))
    implementation(platform("androidx.compose:compose-bom:2025.10.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.50.0")
    testImplementation(platform("androidx.compose:compose-bom:2025.10.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
