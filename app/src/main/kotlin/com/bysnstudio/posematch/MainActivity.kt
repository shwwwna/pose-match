package com.bysnstudio.posematch

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import com.bysnstudio.posematch.ui.PoseMatchApp

class MainActivity : ComponentActivity() {
    private val model: PoseViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        // Reopening from the recent apps list repeats the old intent, long after access to its picture ended.
        val repeated = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !repeated) openShared(intent)
        setContent { PoseMatchApp(model) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openShared(intent)
    }

    private fun openShared(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND) return
        IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let(model::importReference)
    }

    override fun onStop() {
        super.onStop()
        model.onStop()
    }

    /** The volume buttons take the photo, and so do Bluetooth remotes, which pretend to be volume buttons. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (!isShutter(keyCode)) return super.onKeyDown(keyCode, event)
        if (event.repeatCount == 0) model.shutter()
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean = isShutter(keyCode) || super.onKeyUp(keyCode, event)

    private fun isShutter(keyCode: Int): Boolean {
        val isButton = keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            keyCode == KeyEvent.KEYCODE_CAMERA
        return isButton && !model.comparing && model.camera.isReady
    }
}
