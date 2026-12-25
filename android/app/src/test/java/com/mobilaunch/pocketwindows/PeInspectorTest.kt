package com.mobilaunch.pocketwindows

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PeInspectorTest {
    @Test
    fun parsesX64GuiExecutable() {
        val info = PeInspector.inspect(peFixture(machine = 0x8664, optionalMagic = 0x20B, subsystem = 2))
        requireNotNull(info)
        assertEquals("x86-64", info.architecture)
        assertEquals(64, info.bitness)
        assertEquals("Windows GUI", info.subsystem)
    }

    @Test
    fun parsesX86ConsoleExecutable() {
        val info = PeInspector.inspect(peFixture(machine = 0x014C, optionalMagic = 0x10B, subsystem = 3))
        requireNotNull(info)
        assertEquals("x86", info.architecture)
        assertEquals(32, info.bitness)
        assertEquals("Windows console", info.subsystem)
    }

    @Test
    fun rejectsDosStubWithoutPeHeader() {
        val bytes = ByteArray(256)
        bytes[0] = 0x4D
        bytes[1] = 0x5A
        assertNull(PeInspector.inspect(bytes))
    }

    @Test
    fun rejectsTruncatedOptionalHeader() {
        val bytes = peFixture(machine = 0x8664, optionalMagic = 0x20B, subsystem = 2)
        bytes[0x80 + 20] = 10
        bytes[0x80 + 21] = 0
        assertNull(PeInspector.inspect(bytes))
    }

    private fun peFixture(machine: Int, optionalMagic: Int, subsystem: Int): ByteArray {
        val bytes = ByteArray(0x200)
        bytes[0] = 0x4D
        bytes[1] = 0x5A
        putU32(bytes, 0x3C, 0x80)
        bytes[0x80] = 0x50
        bytes[0x81] = 0x45
        putU16(bytes, 0x84, machine)
        putU16(bytes, 0x94, 0xF0)
        putU16(bytes, 0x98, optionalMagic)
        putU16(bytes, 0x98 + 68, subsystem)
        return bytes
    }

    private fun putU16(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = value.toByte()
        bytes[offset + 1] = (value ushr 8).toByte()
    }

    private fun putU32(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = value.toByte()
        bytes[offset + 1] = (value ushr 8).toByte()
        bytes[offset + 2] = (value ushr 16).toByte()
        bytes[offset + 3] = (value ushr 24).toByte()
    }
}
