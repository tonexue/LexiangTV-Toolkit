package com.lexiang.tv.tv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.lexiang.tv.tv.core.TvState
import com.lexiang.tv.tv.ui.TvApp

class MainActivity : ComponentActivity() {

    private lateinit var state: TvState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep the panel awake while the manager (or the push QR code) is on screen.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Shared per-process state: survives activity relaunches, destroyed only with the process.
        state = (application as TvApplication).state
        setContent { TvApp(state) }
    }

    override fun onResume() {
        super.onResume()
        state.onResume()
    }

    override fun onDestroy() {
        // The state belongs to the process (TvApplication), so an activity relaunch keeps it.
        // Only closing the manager entirely should take the HTTP push server down with it.
        if (isFinishing) state.stopPushServer()
        super.onDestroy()
    }
}
