package com.microide.feature.usb.monitor

/** Direction of a serial log entry. */
enum class RxTx { RX, TX }

/**
 * One framed serial log line (MI-122). Stores the raw bytes so the same entry renders in ASCII or HEX
 * without re-reading the device, plus the capture timestamp for the timestamped log view.
 */
data class SerialLogEntry(
    val timeMillis: Long,
    val direction: RxTx,
    val raw: ByteArray,
) {
    fun ascii(): String = raw.decodeToString()
    fun hex(): String = com.microide.feature.usb.serial.ByteFormatter.toHex(raw)

    override fun equals(other: Any?): Boolean =
        other is SerialLogEntry && timeMillis == other.timeMillis && direction == other.direction &&
            raw.contentEquals(other.raw)

    override fun hashCode(): Int =
        (timeMillis.hashCode() * 31 + direction.hashCode()) * 31 + raw.contentHashCode()
}
