package com.nyakang.nyaterm.core.terminal

import java.io.ByteArrayInputStream
import java.nio.file.Files
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AgentCommandRunnerTest {
    private class Process(
        stdout: String = "",
        stderr: String = "",
        override var isClosed: Boolean = true,
        override val exitStatus: Int = 0,
    ) : AgentCommandProcess {
        override val stdout = ByteArrayInputStream(stdout.toByteArray())
        override val stderr = ByteArrayInputStream(stderr.toByteArray())
    }

    @Test
    fun silenceDoesNotCompleteARunningCommand() = runBlocking {
        val process = Process(stdout = "started\n", isClosed = false)
        launch { delay(1200); process.isClosed = true }
        assertEquals("started", awaitAgentCommand(process, 3000))
        assertTrue(process.isClosed)
    }

    @Test
    fun silentCommandTimesOutInsteadOfReportingSuccess() = runBlocking {
        try {
            awaitAgentCommand(Process(isClosed = false), 50)
            fail("Expected timeout")
        } catch (_: AgentCommandTimeoutException) { }
    }

    @Test
    fun nonzeroExitAndStderrAreReportedAsFailure() = runBlocking {
        try {
            awaitAgentCommand(Process(stderr = "permission denied", exitStatus = 13), 1000)
            fail("Expected failure")
        } catch (error: AgentCommandFailedException) {
            assertEquals(13, error.status)
            assertEquals("permission denied", error.output)
        }
    }

    @Test
    fun missingExitStatusIsNotSuccess() = runBlocking {
        try {
            awaitAgentCommand(Process(exitStatus = -1), 1000)
            fail("Expected unknown-exit failure")
        } catch (error: AgentCommandFailedException) {
            assertEquals(-1, error.status)
        }
    }

    @Test
    fun cancellationPropagates() = runBlocking {
        val job = async { awaitAgentCommand(Process(isClosed = false), 3000) }
        delay(20)
        job.cancel()
        try {
            job.await()
            fail("Expected cancellation")
        } catch (_: CancellationException) { }
    }

    @Test
    fun largeOutputIsDrainedAndBounded() = runBlocking {
        val result = awaitAgentCommand(Process(stdout = "x".repeat(200_000) + "\nend"), 3000)
        assertTrue(result.endsWith("\nend"))
        assertTrue(result.startsWith("[Earlier output truncated]"))
        assertTrue(result.length < 17_000)
    }

    @Test
    fun directoryQuotingAndCompoundCommandsUseExpectedWorkingDirectory() {
        val directory = Files.createTempDirectory("nya ' quoted ").toFile()
        try {
            val process = ProcessBuilder("sh", "-c", agentExecCommand("pwd; printf done", directory.path))
                .redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            assertEquals(0, process.waitFor())
            assertEquals("${directory.path}\ndone", output)
            val failed = ProcessBuilder("sh", "-c", agentExecCommand("printf SHOULD_NOT_RUN", "${directory.path}/missing"))
                .redirectErrorStream(true).start()
            val failureOutput = failed.inputStream.bufferedReader().readText()
            assertNotEquals(0, failed.waitFor())
            assertFalse(failureOutput.contains("SHOULD_NOT_RUN"))
        } finally {
            directory.delete()
        }
    }
}
