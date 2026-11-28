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

    @Test fun unicodeDirectoriesSurviveEveryByteBoundary() {
        for (terminator in listOf("\u0007", "\u001b\\")) {
            val sequence = ("\u001b]7;file://server/home/项目😀" + terminator).toByteArray()
            for (split in 0..sequence.size) {
                val paths = mutableListOf<String>()
                val parser = Osc7CurrentDirectoryParser(paths::add)
                parser.consume(sequence.copyOfRange(0, split))
                parser.consume(sequence.copyOfRange(split, sequence.size))
                assertEquals(listOf("/home/项目😀"), paths)
            }
        }
    }

    @Test fun malformedOversizeAndControlCharacterPathsAreIgnored() {
        val paths = mutableListOf<String>()
        val parser = Osc7CurrentDirectoryParser(paths::add)
        parser.consume("\u001b]7;file://server/".toByteArray() + byteArrayOf(0xc3.toByte(), 0x28, 7))
        parser.consume(("\u001b]7;file://server/" + "x".repeat(9000) + "\u0007").toByteArray())
        parser.consume("\u001b]7;file://server/bad%0Apath\u0007".toByteArray())
        parser.consume("\u001b]7;file://server/%E9%A1%B9%E7%9B%AE\u0007".toByteArray())
        assertEquals(listOf("/项目"), paths)
    }
}
