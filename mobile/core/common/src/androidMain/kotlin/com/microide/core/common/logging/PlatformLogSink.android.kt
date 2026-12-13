package com.microide.core.common.logging

import android.util.Log

actual fun platformLogSink(): LogSink = LogSink { event ->
    val line = event.formatLine()
    val tag = "MicroIDE/${event.tag}".take(MAX_TAG_LENGTH)
    when (event.level) {
        LogLevel.DEBUG -> Log.d(tag, line, event.throwable)
        LogLevel.INFO -> Log.i(tag, line, event.throwable)
        LogLevel.WARN -> Log.w(tag, line, event.throwable)
        LogLevel.ERROR -> Log.e(tag, line, event.throwable)
    }
}

private const val MAX_TAG_LENGTH = 64
