package com.nyakang.nyaterm.ui.agent

import com.nyakang.nyaterm.core.agent.*
import org.junit.Assert.*
import org.junit.Test

class AgentArchiveTest {
    @Test fun markdownExportIncludesCompletedMessagesAndCommandResultsOnly() {
        val complete = AgentMessage(role = AgentMessageRole.ASSISTANT, text = "Diagnosis", command = AgentCommandProposal(
            command = "uname -a", reason = "Identify system", risk = AgentCommandRisk.READ_ONLY, status = AgentCommandStatus.COMPLETED, output = "Linux"))
        val result = exportAgentConversation("alice@host", listOf(complete, complete.copy(text = "unfinished", isStreaming = true)))
        assertTrue(result.contains("alice@host"))
        assertTrue(result.contains("    uname -a"))
        assertTrue(result.contains("    Linux"))
        assertFalse(result.contains("unfinished"))
    }
    @Test fun restorationExpiresOldHistoryAndDisablesUnfinishedCommands() {
        val now = 40L * 86400000
        val pending = AgentMessage(role = AgentMessageRole.ASSISTANT, text = "proposal",
            command = AgentCommandProposal(command = "rm /tmp/a", reason = "test", risk = AgentCommandRisk.MUTATING))
        val archive = AgentArchive(mapOf(
            "old" to AgentConversationSnapshot(updatedAt = 0),
            "recent" to AgentConversationSnapshot(updatedAt = now, messages = listOf(pending, pending.copy(isStreaming = true))),
        ), mapOf("old" to "old host", "recent" to "new host"), "recent").forRestore(now)
        assertEquals(setOf("recent"), archive.conversations.keys)
        assertEquals(setOf("recent"), archive.labels.keys)
        assertEquals(AgentCommandStatus.REJECTED, archive.conversations.getValue("recent").messages.single().command!!.status)
    }
}
