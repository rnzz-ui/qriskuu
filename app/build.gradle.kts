import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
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
    // Compose 1.13 butuh compileSdk ≥ 37.1 (versi minor SDK Android 17).
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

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
        targetSdk = 36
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
    buildFeatures { compose = true; buildConfig = true }
}

// jvmTarget Kotlin otomatis mengikuti compileOptions.targetCompatibility (17).

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-messaging")

    implementation("androidx.biometric:biometric:1.4.0")
    implementation("androidx.fragment:fragment-ktx:1.9.2")
    implementation("androidx.glance:glance-appwidget:1.2.0")
    implementation("androidx.glance:glance-material3:1.2.0")

    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    // Ikon Material tidak lagi ikut di BOM Compose terbaru → versi dipatok.
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.compose.animation:animation")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-process:2.11.1")
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    // Hanya untuk membaca API key lama sekali (migrasi ke SecureStore). Hapus setelah semua HP sudah 1.7.0+.
    implementation("androidx.security:security-crypto:1.1.0")
    implementation("androidx.core:core-splashscreen:1.2.0")

    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("com.google.zxing:core:3.5.3")
}
