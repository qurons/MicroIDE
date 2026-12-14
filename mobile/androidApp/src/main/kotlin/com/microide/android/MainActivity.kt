package com.microide.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.microide.app.App
import com.microide.app.di.AppGraph
import com.microide.core.db.DriverFactory
import com.microide.core.db.newDatabase

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // MI-042f: inject the platform SQLDelight driver so the board cache persists across restarts.
        val graph = AppGraph(
            logger = (application as MicroIdeApplication).logger,
            database = newDatabase(DriverFactory(applicationContext)),
        )
        setContent { App(graph) }
    }
}
