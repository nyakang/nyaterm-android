package com.nyakang.nyaterm.core.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

class Osc7CurrentDirectoryParserTest {
    @Test
    fun parsesBelTerminatedFileUriAcrossChunks() {
        val directories = mutableListOf<String>()
        val parser = Osc7CurrentDirectoryParser(directories::add)

        parser.consume("\u001b]7;file://server/home/nya/proj".toByteArray())
        parser.consume("%20one\u0007".toByteArray())

        assertEquals(listOf("/home/nya/proj one"), directories)
    }

    @Test
    fun parsesStringTerminatedFileUriAndIgnoresOtherOsc() {
        val directories = mutableListOf<String>()
        val parser = Osc7CurrentDirectoryParser(directories::add)

        parser.consume("\u001b]0;title\u0007".toByteArray())
        parser.consume("\u001b]7;file://server/var/log\u001b\\".toByteArray())

        assertEquals(listOf("/var/log"), directories)
    }

    @Test
    fun suppressesDuplicateDirectoryReports() {
        val directories = mutableListOf<String>()
        val parser = Osc7CurrentDirectoryParser(directories::add)
        val sequence = "\u001b]7;file://server/home/nya\u0007".toByteArray()

        parser.consume(sequence)
        parser.consume(sequence)

        assertEquals(listOf("/home/nya"), directories)
    }
}
