package com.kerenpandi.porttube

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.util.Rational
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.ui.PlayerView
import java.util.IdentityHashMap

/**
 * Shared Android PiP behavior for the video screen.
 * The system-owned PiP window can be dragged around while the feed remains usable.
 */
open class PipActivity : AppCompatActivity() {

    private val savedVisibility = IdentityHashMap<View, Int>()

    fun minimizeToPip(view: View) {
        enterVideoPip()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Home gesture/button: keep the video in a movable system PiP window.
        enterVideoPip()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (enterVideoPip()) {
            val home = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(home)
            return
        }
        super.onBackPressed()
    }

    private fun enterVideoPip(): Boolean {
        val activePlayer = PlayerHolder.current() ?: return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            isInPictureInPictureMode ||
            !packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE) ||
            !activePlayer.playWhenReady ||
            activePlayer.playbackState == androidx.media3.common.Player.STATE_IDLE ||
            activePlayer.playbackState == androidx.media3.common.Player.STATE_ENDED
        ) return false
        try {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
            return true
        } catch (_: IllegalStateException) {
            // PiP may be disabled by system settings or device policy.
        } catch (_: IllegalArgumentException) {
            // Ignore invalid aspect ratio/window state; normal playback remains available.
        }
        return false
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        findViewById<PlayerView>(R.id.player_view)?.useController = !isInPictureInPictureMode
        val content = findViewById<ViewGroup>(android.R.id.content) ?: return
        val root = content.getChildAt(0) as? ViewGroup ?: return

        if (isInPictureInPictureMode) {
            savedVisibility.clear()
            for (index in 0 until root.childCount) {
                val child = root.getChildAt(index)
                savedVisibility[child] = child.visibility
                child.visibility = if (child.id == R.id.player_view) View.VISIBLE else View.GONE
            }
        } else {
            for ((view, visibility) in savedVisibility) {
                view.visibility = visibility
            }
            savedVisibility.clear()
        }
    }
}
