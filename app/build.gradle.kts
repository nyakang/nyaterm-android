import java.util.Properties
import java.util.zip.ZipFile

val releaseSigningProperties = Properties().apply {
    val propertiesFile = rootProject.file("sign.properties")
    if (propertiesFile.isFile) {
        propertiesFile.inputStream().use(::load)
    }
}

plugins {
    alias(libs.plugins.agp.app)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.nyakang.nyaterm"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.nyakang.nyaterm"
        minSdk = 31
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0-alpha.1"
    }

    signingConfigs {
        create("release") {
            if (releaseSigningProperties.isNotEmpty()) {
                storeFile = rootProject.file(releaseSigningProperties.getProperty("KEYSTORE_FILE"))
                storePassword = releaseSigningProperties.getProperty("KEYSTORE_PASSWORD")
                keyAlias = releaseSigningProperties.getProperty("KEY_ALIAS")
                keyPassword = releaseSigningProperties.getProperty("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            // NyaTerm owns the SSH/PTTY transport and uses Termux only for
            // terminal emulation/rendering. The Termux JNI library exists for
            // TerminalSession local subprocesses, which NyaTerm never creates.
            // Excluding it also avoids shipping the upstream 4 KiB-aligned
            // libtermux.so on 16 KiB page-size Android devices.
            excludes += "lib/**/libtermux.so"
        }
    }

    androidResources {
        generateLocaleConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.foundation.layout)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)

    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation("junit:junit:4.13.2")

    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigationevent.compose)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.miuix.ui)
    implementation(libs.miuix.nav)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.blur)
    implementation(libs.hiddenapibypass)
    implementation(libs.material.kolor)
    implementation(libs.termux.terminal.view)
    implementation(libs.jsch)
}

val debugApk = layout.buildDirectory.file("outputs/apk/debug/app-debug.apk")

tasks.register("verifyDebugApkNativeLibs") {
    group = "verification"
    description = "Verifies that unused Termux JNI subprocess libraries are not packaged."
    dependsOn("assembleDebug")
    inputs.file(debugApk)

    doLast {
        val apk = debugApk.get().asFile
        check(apk.isFile) { "Debug APK was not produced: $apk" }

        ZipFile(apk).use { zip ->
            val termuxNativeEntries = zip.entries()
                .asSequence()
                .map { it.name }
                .filter { it.endsWith("/libtermux.so") }
                .toList()
            check(termuxNativeEntries.isEmpty()) {
                "Unused Termux JNI libraries were packaged: $termuxNativeEntries"
            }
        }
    }
}
