import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    // Crash reporting: Google Services provides the Firebase app id resources Crashlytics needs,
    // and the Crashlytics plugin uploads the R8 mapping so crash reports show real code lines.
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
}

// Supabase settings live in local.properties (not committed).
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun localProp(key: String): String = localProps.getProperty(key, "")

// Release signing key lives outside the project (D:\AndroidDev\keys), never in git.
// local.properties: release.signing=D:/AndroidDev/keys/minicoy-release.properties
val signingProps = Properties().apply {
    val path = localProp("release.signing")
    if (path.isNotBlank() && file(path).exists()) file(path).inputStream().use { load(it) }
}

android {
    // Fail the release build on any call that doesn't exist on the oldest supported Android
    // (e.g. Duration.toMinutesPart(), Android 12+ only, which crashed 1.14.1 on Android 11).
    lint {
        fatal += "NewApi"
        checkReleaseBuilds = true
    }
    namespace = "com.minicoy.connect"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.minicoy.connect"
        minSdk = 26
        targetSdk = 37
        versionCode = 20
        versionName = "1.1.0"

        buildConfigField("String", "SUPABASE_URL", "\"${localProp("supabase.url")}\"")
        buildConfigField("String", "SUPABASE_KEY", "\"${localProp("supabase.key")}\"")
        // Firebase client settings (not secrets), read from app/google-services.json at build time,
        // so the app starts Firebase itself without Google's build plugin.
        val gs = file("google-services.json").takeIf { it.exists() }?.let { groovy.json.JsonSlurper().parse(it) as Map<*, *> }
        val client = (gs?.get("client") as? List<*>)?.firstOrNull() as? Map<*, *>
        fun gsField(name: String, value: Any?) = buildConfigField("String", name, "\"${value ?: ""}\"")
        // Google sign-in: the Web client ID from Google Cloud (public, not a secret), set in local.properties.
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${localProp("google.web.client.id")}\"")
        gsField("FIREBASE_PROJECT_ID", (gs?.get("project_info") as? Map<*, *>)?.get("project_id"))
        gsField("FIREBASE_SENDER_ID", (gs?.get("project_info") as? Map<*, *>)?.get("project_number"))
        gsField("FIREBASE_APP_ID", (client?.get("client_info") as? Map<*, *>)?.get("mobilesdk_app_id"))
        gsField("FIREBASE_API_KEY", ((client?.get("api_key") as? List<*>)?.firstOrNull() as? Map<*, *>)?.get("current_key"))
    }

    signingConfigs {
        if (signingProps.getProperty("storeFile") != null) create("release") {
            storeFile = file(signingProps.getProperty("storeFile"))
            storePassword = signingProps.getProperty("storePassword")
            keyAlias = signingProps.getProperty("keyAlias")
            keyPassword = signingProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.exifinterface)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    debugImplementation(libs.compose.ui.tooling)

    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.supabase.storage)
    implementation(libs.supabase.realtime)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play)
    implementation(libs.googleid)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.crashlytics)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
}

// Screen pictures without a phone: gradlew :app:testDebugUnitTest -Pshots
// Kept out of normal builds, so nothing here is ever part of the app.
if (project.hasProperty("shots")) {
    android.sourceSets.getByName("test").kotlin.directories.add("src/shots/java")
    android.testOptions.unitTests.isIncludeAndroidResources = true
    android.testOptions.unitTests.all {
        it.maxHeapSize = "2g"
        it.systemProperty("maven.repo.local", "D:/AndroidDev/m2")
        it.systemProperty("robolectric.graphicsMode", "NATIVE")
        it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
        it.systemProperty("shots.dir", rootProject.file("build/shots").path)
    }
    dependencies {
        "testImplementation"("org.robolectric:robolectric:4.18")
        "testImplementation"(platform(libs.compose.bom))
        "testImplementation"("androidx.compose.ui:ui-test-junit4")
        "debugImplementation"("androidx.compose.ui:ui-test-manifest")
    }
}
