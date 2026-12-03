package com.kerenpandi.porttube

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.Build
import android.util.Rational
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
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
        // Covers the Home gesture/button path; Android keeps this Activity in a movable PiP window.
        enterVideoPip()
    }

    private fun enterVideoPip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || isInPictureInPictureMode) return
        try {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        } catch (_: IllegalStateException) {
            // PiP may be disabled by system settings or device policy.
        } catch (_: IllegalArgumentException) {
            // Ignore invalid aspect ratio/window state; normal playback remains available.
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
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
