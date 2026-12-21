import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun readConfig(name: String, defaultValue: String = ""): String {
    val envVal = System.getenv(name)?.trim()
    if (!envVal.isNullOrEmpty()) return envVal
    val propVal = localProps.getProperty(name)?.trim()
    if (!propVal.isNullOrEmpty()) return propVal
    return defaultValue
}

val telegramApiId: Int = readConfig("TELEGRAM_API_ID", "0").toIntOrNull() ?: 0
val telegramApiHash: String = readConfig("TELEGRAM_API_HASH", "")
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")

val keystorePath = System.getenv("KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
val keystorePassword = System.getenv("KEYSTORE_PASSWORD")
val keyAliasEnv = System.getenv("KEY_ALIAS")
val keyPasswordEnv = System.getenv("KEY_PASSWORD")
val hasReleaseSigning = keystorePath != null &&
    file(keystorePath).exists() &&
    !keystorePassword.isNullOrEmpty() &&
    !keyAliasEnv.isNullOrEmpty() &&
    !keyPasswordEnv.isNullOrEmpty()

android {
    namespace = "com.linegram.android"
    compileSdk = 35
    ndkVersion = "27.2.12479018"

    defaultConfig {
        applicationId = "com.linegram.android"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        buildConfigField("int", "TELEGRAM_API_ID", "$telegramApiId")
        buildConfigField("String", "TELEGRAM_API_HASH", "\"$telegramApiHash\"")

        vectorDrawables {
            useSupportLibrary = true
        }

        // Configure CMake strictly for ARM32 (armeabi-v7a) and ARM64 (arm64-v8a).
        // Do NOT set defaultConfig.ndk.abiFilters alongside splits.abi (AGP forbids both).
        externalNativeBuild {
            cmake {
                abiFilters("armeabi-v7a", "arm64-v8a")
                arguments(
                    "-DANDROID_STL=c++_static",
                    "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON"
                )
            }
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(keystorePath!!)
                storePassword = keystorePassword
                keyAlias = keyAliasEnv
                keyPassword = keyPasswordEnv
            }
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a")
            isUniversalApk = true
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    packaging {
        jniLibs {
            // Strip x86/x86_64 native libs coming from tdlib-android:core even from the universal ARM APK.
            excludes += setOf("lib/x86/**", "lib/x86_64/**")
            // Keep .so libraries uncompressed & 16KB page-aligned for Android 15+ zero-copy mmap loading.
            useLegacyPackaging = false
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi"
        )
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// Assign deterministic versionCode offsets per ABI split (armeabi-v7a: +1, arm64-v8a: +2, universal: base).
val abiCodes = mapOf("armeabi-v7a" to 1, "arm64-v8a" to 2)
androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val abiName = output.filters
                .find { it.filterType == com.android.build.api.variant.FilterConfiguration.FilterType.ABI }
                ?.identifier
            val baseCode = output.versionCode.orNull ?: 1
            if (abiName != null) {
                output.versionCode.set(baseCode * 10 + (abiCodes[abiName] ?: 0))
            }
        }
    }
}

dependencies {
    // TDLib 1.8.72 prebuilt AAR with 16KB-aligned libtdjni.so for ARM32 & ARM64
    implementation("io.github.tdlib-android:core:0.1.6")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // AOT Baseline Profile installer for faster cold start & 120Hz scroll
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
}
