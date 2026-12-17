package com.microide.feature.usb.upload

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Buffers the bytes a [com.microide.feature.usb.serial.SerialTransport] emits so a bootloader protocol can
 * read them one at a time with a timeout. Feed it from a collector of `transport.incoming`.
 */
internal class SerialByteReader {
    private val channel = Channel<Byte>(Channel.UNLIMITED)

    fun feed(chunk: ByteArray) {
        for (b in chunk) channel.trySend(b)
    }

    /** Next byte (0..255), or -1 when nothing arrives within [timeoutMs]. */
    suspend fun read(timeoutMs: Long): Int =
        withTimeoutOrNull(timeoutMs) { channel.receive().toInt() and 0xFF } ?: -1

    /** Reads exactly [count] bytes or returns null on timeout. */
    suspend fun readExactly(count: Int, timeoutMs: Long): ByteArray? {
        val out = ByteArray(count)
        for (i in 0 until count) {
            val b = read(timeoutMs)
            if (b < 0) return null
            out[i] = b.toByte()
        }
        return out
    }

    /** Discards everything received so far (stale bytes from the running sketch or a previous attempt). */
    fun drain() {
        while (channel.tryReceive().isSuccess) Unit
    }

    fun close() {
        channel.close()
    }
}

/** Typed failure inside an uploader; converted to [UploadResult.Failure] at the boundary. */
internal class UploadAbort(val error: com.microide.core.common.result.AppError) : RuntimeException(error.code)
