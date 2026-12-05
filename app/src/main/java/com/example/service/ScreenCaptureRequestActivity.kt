package com.example.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.example.viewmodel.TradingSessionCoordinator

/**
 * Transparent helper activity. Lets the floating HD logo / card ask for the Android
 * screen-capture permission directly (a Service cannot show that system dialog itself).
 * After the user taps "Start now", the overlay service is promoted to a mediaProjection
 * foreground service and the scan starts automatically.
 */
class ScreenCaptureRequestActivity : ComponentActivity() {

    private val launcher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val (w, h, dpi) = realScreenSize()
            MediaProjectionController.storePermissionGrant(result.resultCode, result.data, w, h, dpi)
            TradingSessionCoordinator.getInstance(applicationContext).autoScanAfterGrant = intent.getBooleanExtra(EXTRA_AUTO_SCAN, true)
            TradingOverlayService.notifyProjectionReady(applicationContext)
            if (intent.getBooleanExtra(EXTRA_OPEN_QUOTEX, false)) {
                // Give the foreground service a moment to start, then switch to Quotex.
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ runCatching { QuotexLauncher.open(applicationContext) } }, 600)
            }
        } else {
            TradingSessionCoordinator.getInstance(applicationContext).onScreenPermissionDenied()
        }
        finish()
        overridePendingTransition(0, 0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            launcher.launch(mgr.createScreenCaptureIntent())
        }
    }

    private fun realScreenSize(): Triple<Int, Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(dm)
        return Triple(dm.widthPixels, dm.heightPixels, dm.densityDpi)
    }

    companion object {
        const val EXTRA_AUTO_SCAN = "auto_scan"
        const val EXTRA_OPEN_QUOTEX = "open_quotex"

        fun launch(context: Context, autoScan: Boolean = true, openQuotex: Boolean = false) {
            val i = Intent(context, ScreenCaptureRequestActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                putExtra(EXTRA_AUTO_SCAN, autoScan)
                putExtra(EXTRA_OPEN_QUOTEX, openQuotex)
            }
            context.startActivity(i)
        }
    }
}
