package com.mobilaunch.pocketwindows

import java.io.File
import java.io.FileInputStream

internal data class PeInfo(
    val machine: Int,
    val architecture: String,
    val bitness: Int,
    val subsystemId: Int,
    val subsystem: String
)

internal object PeInspector {
    private const val MAX_HEADER_READ = 1024 * 1024

    fun inspect(file: File): PeInfo? {
        if (!file.isFile || file.length() < 64) return null
        val length = minOf(file.length(), MAX_HEADER_READ.toLong()).toInt()
        val bytes = ByteArray(length)
        FileInputStream(file).use { input ->
            var offset = 0
            while (offset < bytes.size) {
                val count = input.read(bytes, offset, bytes.size - offset)
                if (count < 0) break
                offset += count
            }
            if (offset < 64) return null
        }
        return inspect(bytes)
    }

    internal fun inspect(bytes: ByteArray): PeInfo? {
        if (bytes.size < 64 || bytes[0] != 0x4D.toByte() || bytes[1] != 0x5A.toByte()) return null
        val peOffset = readU32(bytes, 0x3C) ?: return null
        if (peOffset < 64 || peOffset > (MAX_HEADER_READ - 256).toLong()) return null
        val pe = peOffset.toInt()
        if (pe + 24 > bytes.size) return null
        if (bytes[pe] != 0x50.toByte() || bytes[pe + 1] != 0x45.toByte() ||
            bytes[pe + 2] != 0.toByte() || bytes[pe + 3] != 0.toByte()
        ) return null

        val machine = readU16(bytes, pe + 4) ?: return null
        val optionalHeaderSize = readU16(bytes, pe + 20) ?: return null
        val optionalHeader = pe + 24
        if (optionalHeaderSize < 70 || optionalHeader + optionalHeaderSize > bytes.size) return null
        val magic = readU16(bytes, optionalHeader) ?: return null
        if (magic != 0x10B && magic != 0x20B) return null
        val subsystemId = readU16(bytes, optionalHeader + 68) ?: return null

        val architecture = when (machine) {
            0x014C -> "x86"
            0x8664 -> "x86-64"
            0x01C0, 0x01C2, 0x01C4 -> "ARM"
            0xAA64 -> "ARM64"
            0xA641 -> "ARM64EC"
            0x5032 -> "RISC-V 32"
            0x5064 -> "RISC-V 64"
            0x5128 -> "LoongArch64"
            else -> "Unknown"
        }
        val bitness = when (magic) {
            0x10B -> 32
            0x20B -> 64
            else -> 0
        }
        val subsystem = when (subsystemId) {
            1 -> "Native"
            2 -> "Windows GUI"
            3 -> "Windows console"
            5 -> "OS/2 console"
            7 -> "POSIX console"
            9 -> "Windows CE GUI"
            10 -> "EFI application"
            11 -> "EFI boot service driver"
            12 -> "EFI runtime driver"
            13 -> "EFI ROM"
            14 -> "Xbox"
            16 -> "Windows boot application"
            else -> "Unknown subsystem"
        }
        return PeInfo(machine, architecture, bitness, subsystemId, subsystem)
    }

    private fun readU16(bytes: ByteArray, offset: Int): Int? {
        if (offset < 0 || offset + 2 > bytes.size) return null
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun readU32(bytes: ByteArray, offset: Int): Long? {
        if (offset < 0 || offset + 4 > bytes.size) return null
        return (bytes[offset].toLong() and 0xFF) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFF) shl 24)
    }
}
