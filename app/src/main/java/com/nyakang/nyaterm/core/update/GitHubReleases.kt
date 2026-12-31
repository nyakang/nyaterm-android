package com.nyakang.nyaterm.core.update

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

private const val REPOSITORY = "nyakang/nyaterm-android"
private const val RELEASES = "https://github.com/$REPOSITORY/releases"
private const val NUMBER = "(?:0|[1-9][0-9]*)"
private val stableVersion = Regex("($NUMBER)\\.($NUMBER)\\.($NUMBER)")

@Serializable
internal data class AppRelease(
    val version: String,
    val notes: String = "",
    val apkBytes: Long? = null,
    val publishedAt: String? = null,
) {
    // Always derive destinations locally, including when restoring a cached update.
    val pageUrl get() = "$RELEASES/tag/v$version"
    val apkUrl get() = "$RELEASES/download/v$version/nyaterm-$version.apk"

    fun isNewerThan(installed: String): Boolean {
        val latest = stableVersion.matchEntire(version)?.groupValues ?: return false
        val current = stableVersion.matchEntire(installed.substringBefore('-'))?.groupValues ?: return false
        for (index in 1..3) {
            val difference = compareValuesBy(latest[index], current[index], String::length, { it })
            if (difference != 0) return difference > 0
        }
        // An installed preview can upgrade to its corresponding stable release.
        return '-' in installed
    }
}

@Serializable
private data class ReleaseResponse(
    @SerialName("tag_name") val tag: String,
    val draft: Boolean,
    val prerelease: Boolean,
    val body: String? = null,
    @SerialName("published_at") val publishedAt: String? = null,
    val assets: List<Asset> = emptyList(),
)

@Serializable
private data class Asset(
    val name: String,
    val state: String? = null,
    val size: Long? = null,
    @SerialName("browser_download_url") val url: String? = null,
)

internal object GitHubReleases {
    private val json = Json { ignoreUnknownKeys = true }
    private val client by lazy {
        OkHttpClient.Builder()
            .followRedirects(false)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    fun parse(content: String): AppRelease {
        val response = json.decodeFromString<ReleaseResponse>(content)
        val version = response.tag.removePrefix("v")
        require(!response.draft && !response.prerelease)
        require(response.tag.startsWith("v") && stableVersion.matches(version))
        val release = AppRelease(version, response.body.orEmpty().trim(), publishedAt = response.publishedAt)
        val apk = response.assets.firstOrNull {
            it.name == "nyaterm-$version.apk" && it.state == "uploaded" &&
                it.url == release.apkUrl && (it.size ?: 0) > 0
        }
        return release.copy(apkBytes = apk?.size)
    }

    suspend fun latest(): AppRelease = suspendCancellableCoroutine { continuation ->
        val request = Request.Builder()
            .url("https://api.github.com/repos/$REPOSITORY/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "NyaTerm-Android")
            .build()
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWith(Result.failure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                continuation.resumeWith(runCatching {
                    response.use {
                        if (!it.isSuccessful) throw IOException("GitHub HTTP ${it.code}")
                        parse(it.body?.string().orEmpty())
                    }
                })
            }
        })
    }
}
