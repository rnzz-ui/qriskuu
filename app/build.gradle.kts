import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// FCM: plugin google-services hanya dipasang bila app/google-services.json ada,
// supaya build tetap jalan sebelum file Firebase ditambahkan.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

// Versi diambil dari README.md ("Latest Version" / "Version Code"),
// bisa ditimpa dari CI dengan -PappVersionName / -PappVersionCode.
val readmeFile = rootProject.file("README.md")

fun readmeValue(label: String): String? =
    if (!readmeFile.exists()) null
    else Regex("$label\\s*:\\s*([^\\s`]+)")
        .find(readmeFile.readText())?.groupValues?.get(1)

val defaultVersionName = readmeValue("Latest Version") ?: "1.0.0"
val defaultVersionCode = readmeValue("Version Code")?.toIntOrNull() ?: 1

val appVersionName: String =
    (project.findProperty("appVersionName") as String?)?.trim()?.takeIf { it.isNotEmpty() }
        ?: defaultVersionName

val appVersionCode: Int =
    (project.findProperty("appVersionCode") as String?)?.trim()?.toIntOrNull()
        ?: defaultVersionCode

// Signing release: release.properties dibuat oleh workflow dari secrets.
val keystorePropsFile = rootProject.file("release.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) FileInputStream(keystorePropsFile).use { load(it) }
}
val hasValidSigningProps = keystorePropsFile.exists() &&
    listOf("storeFile", "storePassword", "keyAlias", "keyPassword").all { keystoreProps[it] != null }

android {
    namespace = "com.qriskuu"
    compileSdk = 35

    lint {
        checkReleaseBuilds = false
    }

    signingConfigs {
        if (hasValidSigningProps) {
            create("release") {
                storeFile = rootProject.file(keystoreProps["storeFile"] as String)
                storePassword = keystoreProps["storePassword"] as String
                keyAlias = keystoreProps["keyAlias"] as String
                keyPassword = keystoreProps["keyPassword"] as String
            }
        }
    }

    defaultConfig {
        applicationId = "com.qriskuu"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("String", "API_BASE", "\"https://qriskuu.com\"")
        // Certificate pinning qriskuu.com — pin intermediate+root dihitung CI (env QRISKUU_PINS).
        // Pinning otomatis nonaktif 180 hari setelah build supaya aplikasi lama tidak macet bila CA berganti.
        val pins = (System.getenv("QRISKUU_PINS") ?: "").trim()
        buildConfigField("String", "QRISKUU_PINS", "\"$pins\"")
        buildConfigField("long", "PINS_EXPIRE", "${System.currentTimeMillis() + 180L * 24 * 3600 * 1000}L")
        buildConfigField("String", "UPDATE_FEED", "\"https://api.github.com/repos/rnzz-ui/qriskuu/releases/latest\"")
    }

    buildTypes {
        release {
            if (hasValidSigningProps) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
}

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")

    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")

    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("androidx.core:core-splashscreen:1.0.1")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.google.zxing:core:3.5.3")
}
