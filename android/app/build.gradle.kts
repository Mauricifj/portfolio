plugins {
    id("com.android.application")
    id("kotlin-android")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
}

// RELEASE SIGNING — the Google Play UPLOAD key. Nothing secret lives in the
// repository:
// - the keystore is ~/.config/portfolio/upload-keystore.jks (alias "portfolio");
// - its password lives in the macOS Keychain, generic-password item service
//   "portfolio-android-upload-keystore", account = the login user
//   (override: PORTFOLIO_UPLOAD_KEYSTORE_PASSWORD, for a future CI).
// The key password equals the store password.
// The Keychain is read only by a release build (assembleRelease/bundleRelease),
// never by a debug build, a test or an IDE sync.
val uploadKeystoreFile = file("${System.getProperty("user.home")}/.config/portfolio/upload-keystore.jks")
val uploadKeyAlias = "portfolio"
val uploadKeychainService = "portfolio-android-upload-keystore"

fun readUploadKeystorePassword(): String {
    System.getenv("PORTFOLIO_UPLOAD_KEYSTORE_PASSWORD")?.takeIf { it.isNotEmpty() }?.let { return it }
    val process =
        ProcessBuilder(
            "security", "find-generic-password",
            "-a", System.getProperty("user.name"),
            "-s", uploadKeychainService, "-w",
        ).start()
    val output = process.inputStream.bufferedReader().readText().trim()
    process.errorStream.readBytes()
    if (process.waitFor() != 0 || output.isEmpty()) {
        throw GradleException(
            "Could not read the upload keystore password from the Keychain. Create the item with:\n" +
                "  security add-generic-password -a \"\$USER\" -s $uploadKeychainService -w",
        )
    }
    return output
}

// AGP reads the signing config DURING configuration, so whether this is a
// release build is decided from the task names on the command line.
val requestsRelease =
    gradle.startParameter.taskNames.any {
        val name = it.substringAfterLast(':')
        name == "bundleRelease" || name == "assembleRelease"
    }

gradle.taskGraph.whenReady {
    val buildsRelease = hasTask(":app:assembleRelease") || hasTask(":app:bundleRelease")
    if (buildsRelease && !requestsRelease) {
        throw GradleException(
            "Release build requested through a task name this file does not recognise; " +
                "run `flutter build appbundle` (bundleRelease) or assembleRelease.",
        )
    }
}

android {
    namespace = "dev.mauricifj.portfolio"
    compileSdk = flutter.compileSdkVersion
    ndkVersion = flutter.ndkVersion

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = JavaVersion.VERSION_17.toString()
    }

    defaultConfig {
        applicationId = "dev.mauricifj.portfolio"
        minSdk = flutter.minSdkVersion
        targetSdk = flutter.targetSdkVersion
        versionCode = flutter.versionCode
        versionName = flutter.versionName
    }

    signingConfigs {
        create("release") {
            storeFile = uploadKeystoreFile
            keyAlias = uploadKeyAlias
            // The Keychain is read only when a release build was requested.
            if (requestsRelease) {
                if (!uploadKeystoreFile.exists()) {
                    throw GradleException("Upload keystore missing: $uploadKeystoreFile; release builds need it.")
                }
                val password = readUploadKeystorePassword()
                storePassword = password
                keyPassword = password
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
        }
    }
}

flutter {
    source = "../.."
}
