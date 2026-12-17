package com.microide.feature.build.local

/**
 * Minimal ELF32 little-endian reader (Xtensa, RISC-V, AVR firmware). Exposes the entry point and the
 * allocated, loadable sections — what esptool's `elf2image` consumes.
 */
class ElfFile(private val data: ByteArray) {

    data class Section(val name: String, val type: Int, val flags: Int, val address: Long, val data: ByteArray)

    val entry: Long
    val sections: List<Section>

    init {
        require(data.size >= 52) { "not an ELF file (too short)" }
        require(data[0] == 0x7F.toByte() && data[1] == 'E'.code.toByte() && data[2] == 'L'.code.toByte() && data[3] == 'F'.code.toByte()) {
            "not an ELF file (bad magic)"
        }
        require(data[4].toInt() == 1) { "only ELF32 is supported" }
        require(data[5].toInt() == 1) { "only little-endian ELF is supported" }
        entry = u32(24)
        val shoff = u32(32).toInt()
        val shentsize = u16(46)
        val shnum = u16(48)
        val shstrndx = u16(50)
        val headers = (0 until shnum).map { index ->
            val base = shoff + index * shentsize
            SectionHeader(
                nameOffset = u32(base).toInt(),
                type = u32(base + 4).toInt(),
                flags = u32(base + 8).toInt(),
                address = u32(base + 12),
                offset = u32(base + 16).toInt(),
                size = u32(base + 20).toInt(),
            )
        }
        val strtab = headers.getOrNull(shstrndx)
        sections = headers.map { h ->
            val name = strtab?.let { readString(it.offset + h.nameOffset) } ?: ""
            val bytes = if (h.type == SHT_NOBITS || h.size == 0) ByteArray(0) else data.copyOfRange(h.offset, h.offset + h.size)
            Section(name, h.type, h.flags, h.address, bytes)
        }
    }

    /** Sections esptool turns into image segments: PROGBITS/INIT/FINI arrays, allocated, non-empty, non-zero address. */
    fun loadableSections(): List<Section> = sections.filter {
        it.type in LOADABLE_TYPES && (it.flags and SHF_ALLOC) != 0 && it.data.isNotEmpty() && it.address != 0L
    }

    private class SectionHeader(val nameOffset: Int, val type: Int, val flags: Int, val address: Long, val offset: Int, val size: Int)

    private fun u16(at: Int): Int = (data[at].toInt() and 0xFF) or ((data[at + 1].toInt() and 0xFF) shl 8)
    private fun u32(at: Int): Long =
        ((data[at].toLong() and 0xFF) or ((data[at + 1].toLong() and 0xFF) shl 8) or
            ((data[at + 2].toLong() and 0xFF) shl 16) or ((data[at + 3].toLong() and 0xFF) shl 24))

    private fun readString(at: Int): String {
        var end = at
        while (end < data.size && data[end] != 0.toByte()) end++
        return data.copyOfRange(at, end).decodeToString()
    }

    companion object {
        const val SHT_PROGBITS = 1
        const val SHT_NOBITS = 8
        const val SHT_INIT_ARRAY = 14
        const val SHT_FINI_ARRAY = 15
        const val SHT_PREINIT_ARRAY = 16
        const val SHF_ALLOC = 0x2
        private val LOADABLE_TYPES = setOf(SHT_PROGBITS, SHT_INIT_ARRAY, SHT_FINI_ARRAY, SHT_PREINIT_ARRAY)
    }
}
