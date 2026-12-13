package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.example.ai.configureAppCheck
import com.example.ui.CameraScreen
import com.example.ui.CameraViewModel
import com.example.ui.theme.LensaTheme

class MainActivity : ComponentActivity() {

    private val cameraViewModel: CameraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check before Compose UI or ViewModel operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        cameraViewModel.handleLaunchIntent(intent)

        setContent {
            LensaTheme {
                CameraScreen(
                    viewModel = cameraViewModel,
                    onSystemMediaConfirmed = { completeSystemCaptureResult() },
                    onSystemCancel = {
                        setResult(Activity.RESULT_CANCELED)
                        finish()
                    }
                )
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val state = cameraViewModel.uiState.value
            if (!state.showEditorScreen) {
                val hasAudio = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                cameraViewModel.onShutterPressed(hasAudio)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun completeSystemCaptureResult() {
        val state = cameraViewModel.uiState.value
        val resultIntent = Intent()
        val uri = state.pendingSystemReturnUri
        if (uri != null) {
            resultIntent.data = uri
        }
        val bmp = state.pendingSystemReturnBitmap
        if (state.systemOutputUri == null && bmp != null) {
            val thumb = Bitmap.createScaledBitmap(bmp, 320, (320f * bmp.height / bmp.width).toInt().coerceAtLeast(1), true)
            resultIntent.putExtra("data", thumb)
        }
        setResult(Activity.RESULT_OK, resultIntent)
        finish()
    }
}
