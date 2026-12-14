package com.microide.feature.usb.serial

/**
 * TX line terminator appended to user input (MI-121 / MI-122 Serial Monitor). Kept as data (not a raw
 * string) so both framing and the "send with newline" behaviour are unit-testable.
 */
enum class LineEnding(val terminator: ByteArray, val label: String) {
    NONE(ByteArray(0), "None"),
    LF(byteArrayOf('\n'.code.toByte()), "\\n (LF)"),
    CRLF(byteArrayOf('\r'.code.toByte(), '\n'.code.toByte()), "\\r\\n (CRLF)"),
    CR(byteArrayOf('\r'.code.toByte()), "\\r (CR)");

    fun appendTo(payload: ByteArray): ByteArray =
        if (terminator.isEmpty()) payload else payload + terminator
}
