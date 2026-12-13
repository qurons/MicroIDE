package com.microide.core.common.logging

/** Platform log output (Logcat on Android, NSLog on iOS). Wired by the app, not by domain code. */
expect fun platformLogSink(): LogSink
