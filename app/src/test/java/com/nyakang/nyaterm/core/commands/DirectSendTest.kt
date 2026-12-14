package com.nyakang.nyaterm.core.commands

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class DirectSendTest {
    @Test fun directSend_requiresOptInAndNoVariables() {
        val original = QuickCommand(buildJsonObject { put("command", "pwd") })
        assertNull(QuickCommandTemplate.directPayload(original))
        val direct = original.edit("direct_send" to JsonPrimitive(true))
        assertEquals("pwd\r", QuickCommandTemplate.directPayload(direct)!!.decodeToString())
        assertEquals("pwd", QuickCommandTemplate.directPayload(
            direct.edit("execution_mode" to JsonPrimitive("append")))!!.decodeToString())
        assertNull(QuickCommandTemplate.directPayload(direct.edit("command" to JsonPrimitive("cd {{path}}"))))
    }
}
