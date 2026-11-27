import com.android.build.api.dsl.ApplicationExtension
import java.util.Properties

plugins {
    alias(libs.plugins.agp.app) apply false
    alias(libs.plugins.compose.compiler) apply false
}

val appVersionName = providers.gradleProperty("nyaterm.versionName").get()
val appVersionCode = providers.gradleProperty("nyaterm.versionCode").get().toInt()
require(appVersionCode in 1..2_100_000_000) { "Invalid nyaterm.versionCode" }

// CI exercises release builds without access to the distribution key.
val unsignedRelease = providers.gradleProperty("unsignedRelease").orNull == "true"
val signingProperties = Properties().apply {
    if (!unsignedRelease) {
        val propertiesFile = rootProject.file("sign.properties")
        if (propertiesFile.isFile) propertiesFile.inputStream().use(::load)
    }
}
val signingValues = listOf("KEYSTORE_FILE", "KEYSTORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD")
    .associateWith { key ->
        if (unsignedRelease) null
        else providers.environmentVariable(key).orNull ?: signingProperties.getProperty(key)
    }
val hasSigning = signingValues.values.all { !it.isNullOrBlank() }
require(signingValues.values.all { it.isNullOrBlank() } || hasSigning) {
    "Release signing requires KEYSTORE_FILE, KEYSTORE_PASSWORD, KEY_ALIAS and KEY_PASSWORD"
}
require(providers.gradleProperty("requireReleaseSigning").orNull != "true" || hasSigning) {
    "Release signing is required but no complete signing configuration was provided"
}

subprojects {
    plugins.withId("com.android.application") {
        extensions.configure<ApplicationExtension> {
            defaultConfig {
                versionName = appVersionName
                versionCode = appVersionCode
            }
            if (hasSigning) {
                val releaseSigning = signingConfigs.create("release") {
                    storeFile = rootProject.file(signingValues.getValue("KEYSTORE_FILE")!!)
                    storePassword = signingValues.getValue("KEYSTORE_PASSWORD")
                    keyAlias = signingValues.getValue("KEY_ALIAS")
                    keyPassword = signingValues.getValue("KEY_PASSWORD")
                }
                buildTypes.named("release") { signingConfig = releaseSigning }
            }
        }
    }
}
