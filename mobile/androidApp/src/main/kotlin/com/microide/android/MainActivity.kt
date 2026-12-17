package com.microide.android

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.microide.app.App

class MainActivity : ComponentActivity() {

    private lateinit var playUpdateHelper: PlayInAppUpdateHelper

    private val updateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode != RESULT_OK) {
            (application as MicroIdeApplication).logger.warn(
                "In-app update flow did not complete",
                mapOf("resultCode" to result.resultCode.toString()),
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        playUpdateHelper = PlayInAppUpdateHelper(this)
        playUpdateHelper.checkAndStartImmediateUpdate(updateLauncher)

        val graph = (application as MicroIdeApplication).appGraph
        setContent {
            val stack by graph.navigator.stack.collectAsState()
            BackHandler(enabled = stack.size > 1) {
                graph.navigator.back()
            }
            App(
                graph = graph,
                onDarkThemeChanged = { isDark ->
                    enableEdgeToEdge(
                        statusBarStyle = if (isDark) {
                            SystemBarStyle.dark(Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                        },
                        navigationBarStyle = if (isDark) {
                            SystemBarStyle.dark(Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                        },
                    )
                },
                onRequestAppUpdate = { storeUrl ->
                    playUpdateHelper.triggerUpdateOrOpenStore(this, updateLauncher, storeUrl)
                },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        if (::playUpdateHelper.isInitialized) {
            playUpdateHelper.checkAndStartImmediateUpdate(updateLauncher)
        }
    }
}
