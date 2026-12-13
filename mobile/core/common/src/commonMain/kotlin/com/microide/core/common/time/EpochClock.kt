package com.microide.core.common.time

/** Wall-clock source, injectable for tests. */
fun interface EpochClock {
    fun nowMillis(): Long

    companion object {
        val System: EpochClock = EpochClock { platformEpochMillis() }
    }
}

internal expect fun platformEpochMillis(): Long
