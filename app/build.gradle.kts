import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.agp.app)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.nyakang.nyaterm"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.nyakang.nyaterm"
        minSdk = 31
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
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
    implementation(libs.okhttp)
    implementation("androidx.window:window:1.5.0")
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.sora.editor)
    implementation(libs.sora.textmate)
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
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.json:json:20250517")

    // Lightweight Argon2id and JSch EdDSA/XDH APIs; keep Android's platform JCA providers.
    implementation("org.bouncycastle:bcprov-jdk18on:1.80.2")

    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigationevent.compose)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.miuix.ui)
    implementation(libs.miuix.glass)
    implementation(libs.miuix.icons.symbol)
    implementation(libs.miuix.nav)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.blur)
    implementation(libs.miuix.material)
    implementation(libs.hiddenapibypass)
    implementation(libs.material.color.utilities)
    implementation(libs.termux.terminal.view)
    implementation(libs.jsch)
}

listOf("Debug", "Release").forEach { variant ->
    tasks.register("verify${variant}ApkNativeLibs") {
        group = "verification"
        description = "Verifies that unused Termux JNI subprocess libraries are not packaged."
        dependsOn("assemble$variant")
        val apks = fileTree(layout.buildDirectory.dir("outputs/apk/${variant.lowercase()}")) {
            include("*.apk")
        }
        inputs.files(apks)

        doLast {
            check(!apks.isEmpty) { "$variant APK was not produced" }
            apks.forEach { apk ->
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
    }
}
