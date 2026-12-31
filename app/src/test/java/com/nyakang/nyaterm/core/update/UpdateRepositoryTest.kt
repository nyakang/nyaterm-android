package com.nyakang.nyaterm.core.update

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class UpdateRepositoryTest {
    private val apk = "https://github.com/nyakang/nyaterm-android/releases/download/v0.1.10/nyaterm-0.1.10.apk"
    private val response = """
        {
          "tag_name":"v0.1.10", "prerelease":false, "draft":false, "body":"Notes", "id":123,
          "assets":[
            {"name":"SHA256SUMS"},
            {"name":"nyaterm-0.1.10.apk","state":"uploaded","size":1024,"browser_download_url":"$apk"}
          ]
        }
    """.trimIndent()

    @Test fun versions_compareNumericComponentsAndInstalledPreviews() {
        assertTrue(AppRelease("0.1.10").isNewerThan("0.1.9"))
        assertTrue(AppRelease("0.2.0").isNewerThan("0.1.11"))
        assertTrue(AppRelease("1.0.0").isNewerThan("0.99.99"))
        assertTrue(AppRelease("1.0.0").isNewerThan("1.0.0-alpha.1"))
        assertFalse(AppRelease("1.0.0").isNewerThan("1.0.0"))
        assertFalse(AppRelease("1.0.0").isNewerThan("1.0.1-beta"))
        assertFalse(AppRelease("1.0.1-rc.1").isNewerThan("1.0.0"))
    }

    @Test fun parse_matchesMainApkAndDerivesOfficialDestinations() {
        val release = GitHubReleases.parse(response)
        assertEquals(AppRelease("0.1.10", "Notes", 1024), release)
        assertEquals(apk, release.apkUrl)
        assertEquals("https://github.com/nyakang/nyaterm-android/releases/tag/v0.1.10", release.pageUrl)
    }

    @Test fun parse_unavailableOrUntrustedApkFallsBackToReleasePage() {
        for (invalid in listOf(
            response.replace(apk, "https://example.com/file.apk"),
            response.replace("https://", "http://"),
            response.replace("nyaterm-0.1.10.apk", "bridge.apk"),
            response.replace("uploaded", "open"),
            response.replace("1024", "0"),
            response.substringBefore(", \"body\"") + "}",
        )) {
            assertNull(GitHubReleases.parse(invalid).apkBytes)
        }
    }

    @Test fun parse_rejectsNonStableOrMalformedResponses() {
        for (invalid in listOf(
            "not json", "{}", response.replace("false", "true"),
            response.replace("v0.1.10", "v0.1.10-alpha.2"),
            response.replace("v0.1.10", "v0.01.10"),
            response.replace("v0.1.10", "v0.1.10/../other"),
        )) {
            assertThrows(IllegalArgumentException::class.java) { GitHubReleases.parse(invalid) }
        }
    }

    private var now = 1_000L
    private var calls = 0
    private var saved = UpdateHistory()
    private var next = AppRelease("0.1.10")
    private val day = 86_400_000L
    private fun open(
        installed: String = "0.1.9",
        fetch: suspend () -> AppRelease = { next },
    ) = UpdateRepository(
        installed, saved,
        save = { saved = Json.decodeFromString(Json.encodeToString(it)) },
        fetch = { calls++; fetch() },
        now = { now },
    )

    @Test fun automaticChecks_throttleAcrossRestartsAndRespectPreferences() = runTest {
        open().check(false)
        now += day - 1
        open().check(false)
        assertEquals(1, calls)
        now++
        open().check(false)
        assertEquals(2, calls)
        open().setAutomatic(false)
        now += day
        open().check(false)
        assertEquals(2, calls)
        open().check(true)
        open().setAutomatic(true)
        open().check(false)
        assertEquals(3, calls)
        now = 100L
        open().check(false)
        assertEquals(4, calls)
    }

    @Test fun check_flowsFromUnreadToViewedToNewReleaseAndInstalled() = runTest {
        val repo = open()
        repo.check(true)
        assertTrue(saved.unread)
        repo.markViewed(next.version)
        open().check(true)
        assertFalse(saved.unread)
        assertEquals(next, saved.available)
        next = AppRelease("0.2.0")
        repo.check(true)
        repo.markViewed("0.1.10")
        assertTrue(saved.unread)
        assertNull(open(installed = next.version).state.value.history.available)
        assertFalse(saved.unread)
    }

    @Test fun failure_keepsCacheAndThrottlesAutomaticRequestsOnly() = runTest {
        open().check(true)
        val previous = saved
        now += day
        val repo = open { throw IOException("HTTP 403") }
        repo.check(false)
        repo.check(false)
        assertFalse(repo.state.value.failed)
        assertEquals(2, calls)
        repo.check(true)
        assertTrue(repo.state.value.failed)
        assertEquals(3, calls)
        assertEquals(previous.copy(lastAttempt = now), saved)
        next = AppRelease("0.1.9")
        open().check(true)
        assertNull(saved.available)
    }

    @Test fun concurrentChecks_shareRequestAndPreserveUserChanges() = runTest {
        val result = CompletableDeferred<AppRelease>()
        val repo = open { result.await() }
        val pending = launch { repo.check(false) }
        testScheduler.runCurrent()
        assertTrue(repo.state.value.checking)
        repo.setAutomatic(false)
        repo.check(true)
        result.complete(next)
        pending.join()
        assertEquals(1, calls)
        assertFalse(saved.automatic)
        assertTrue(saved.unread)
        assertFalse(repo.state.value.checking)
    }

    @Test fun cancellation_releasesInFlightStateWithoutReportingAnError() = runTest {
        val repo = open { kotlinx.coroutines.awaitCancellation() }
        val cancelled = launch { repo.check(true) }
        testScheduler.runCurrent()
        assertTrue(repo.state.value.checking)
        cancelled.cancelAndJoin()
        assertFalse(repo.state.value.checking)
        assertFalse(repo.state.value.failed)
    }
}
