plugins {
    id("com.android.application")
}

android {
    namespace = "com.nyakang.nyaterm.hyperosbridge"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.nyakang.nyaterm.hyperosbridge"
        minSdk = 31
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }

    packaging {
        resources {
            merges += "META-INF/xposed/*"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

dependencies {
    implementation("io.github.d4viddf:hyperisland_kit:0.4.5")
    compileOnly("io.github.libxposed:api:102.0.0")
    testImplementation("junit:junit:4.13.2")
}
