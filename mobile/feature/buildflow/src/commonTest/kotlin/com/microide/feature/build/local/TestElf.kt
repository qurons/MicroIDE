package com.microide.feature.build.local

/** Writes a minimal ELF32 LE file with the given (name, address, data) PROGBITS+ALLOC sections. */
internal fun testElf(entry: Long, sections: List<Triple<String, Long, ByteArray>>): ByteArray {
    val names = StringBuilder("\u0000")
    val nameOffsets = sections.map { (n, _, _) -> names.length.also { names.append(n).append('\u0000') } }
    val shstrOffset = names.length.also { names.append(".shstrtab\u0000") }
    val strtab = names.toString().encodeToByteArray()
    var cursor = 52
    val dataOffsets = sections.map { (_, _, d) -> cursor.also { cursor += d.size } }
    val strtabOffset = cursor
    cursor += strtab.size
    while (cursor % 4 != 0) cursor++
    val shoff = cursor
    val shnum = sections.size + 2
    val out = ByteArray(shoff + shnum * 40)
    fun u16(at: Int, v: Int) { out[at] = v.toByte(); out[at + 1] = (v ushr 8).toByte() }
    fun u32(at: Int, v: Long) { for (i in 0..3) out[at + i] = (v ushr (8 * i)).toByte() }
    out[0] = 0x7F; out[1] = 'E'.code.toByte(); out[2] = 'L'.code.toByte(); out[3] = 'F'.code.toByte()
    out[4] = 1; out[5] = 1; out[6] = 1
    u16(16, 2); u16(18, 94); u32(20, 1); u32(24, entry); u32(32, shoff.toLong())
    u16(40, 52); u16(46, 40); u16(48, shnum); u16(50, shnum - 1)
    sections.forEachIndexed { i, (_, addr, d) ->
        d.copyInto(out, dataOffsets[i])
        val h = shoff + (i + 1) * 40
        u32(h, nameOffsets[i].toLong()); u32(h + 4, 1); u32(h + 8, 0x2 or 0x4); u32(h + 12, addr)
        u32(h + 16, dataOffsets[i].toLong()); u32(h + 20, d.size.toLong())
    }
    strtab.copyInto(out, strtabOffset)
    val h = shoff + (shnum - 1) * 40
    u32(h, shstrOffset.toLong()); u32(h + 4, 3); u32(h + 16, strtabOffset.toLong()); u32(h + 20, strtab.size.toLong())
    return out
}
