package com.microide.core.db

import app.cash.sqldelight.db.SqlDriver

/**
 * Platform SQLDelight driver factory (MI-042f). Android's actual takes a [android.content.Context]; iOS's is
 * no-arg (the native driver needs none). Callers build a [MicroIdeDatabase] via [newDatabase] and inject it
 * into the app graph so the board cache persists across restarts.
 */
expect class DriverFactory {
    fun createDriver(): SqlDriver
}

/** Convenience: a ready [MicroIdeDatabase] over the platform driver. */
fun newDatabase(factory: DriverFactory): MicroIdeDatabase = MicroIdeDatabase(factory.createDriver())
