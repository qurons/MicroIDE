package com.microide.core.common.logging

import platform.Foundation.NSLog

actual fun platformLogSink(): LogSink = LogSink { event ->
    val error = event.throwable?.let { " error=${it::class.simpleName}" }.orEmpty()
    NSLog("%@", "[${event.level}] MicroIDE/${event.tag}: ${event.formatLine()}$error")
}
