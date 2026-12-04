package com.kerenpandi.porttube

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.View
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.constraintlayout.widget.ConstraintSet
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Handles the in-player fullscreen layout without recreating or replacing the
 * Media3 player. The player remains attached to the same PlayerView so playback
 * position and background playback state are preserved during rotation.
 */
class PlayerFullscreenController(
    private val activity: Activity,
    private val root: ConstraintLayout,
    private val playerView: View,
    private val fullscreenButton: TextView,
    private val rotateButton: TextView,
    private val viewsHiddenInFullscreen: List<View>
) {
    var isFullscreen: Boolean = false
        private set

    private val normalConstraints = ConstraintSet().apply { clone(root) }
    private val originalVisibility = viewsHiddenInFullscreen.associateWith { it.visibility }
    private var originalRequestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

    init {
        fullscreenButton.setOnClickListener { toggleFullscreen() }
        rotateButton.setOnClickListener { rotate() }
        rotateButton.visibility = View.GONE
        updateFullscreenButton()
    }

    fun toggleFullscreen() {
        if (isFullscreen) exitFullscreen() else enterFullscreen()
    }

    fun enterFullscreen() {
        if (isFullscreen) return

        originalRequestedOrientation = activity.requestedOrientation
        isFullscreen = true
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_USER

        viewsHiddenInFullscreen.forEach { it.visibility = View.GONE }
        rotateButton.visibility = View.VISIBLE
        updateFullscreenButton()
        applyFullscreenWindowMode()
        applyFullscreenConstraints()
    }

    fun exitFullscreen(): Boolean {
        if (!isFullscreen) return false

        isFullscreen = false
        activity.requestedOrientation = originalRequestedOrientation
        normalConstraints.applyTo(root)

        originalVisibility.forEach { (view, visibility) -> view.visibility = visibility }
        rotateButton.visibility = View.GONE
        updateFullscreenButton()
        WindowCompat.setDecorFitsSystemWindows(activity.window, true)
        WindowInsetsControllerCompat(activity.window, activity.window.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
        return true
    }

    /**
     * A physical rotation is followed when the device allows auto-rotate.
     * This button also provides a manual portrait/landscape switch when the
     * system's auto-rotate setting is disabled.
     */
    fun rotate() {
        if (!isFullscreen) return

        val targetOrientation =
            if (activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
        activity.requestedOrientation = targetOrientation
    }

    fun onConfigurationChanged() {
        if (isFullscreen) applyFullscreenConstraints()
    }

    private fun applyFullscreenWindowMode() {
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        WindowInsetsControllerCompat(activity.window, activity.window.decorView).apply {
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun applyFullscreenConstraints() {
        val constraints = ConstraintSet().apply {
            clone(root)
            clear(playerView.id, ConstraintSet.START)
            clear(playerView.id, ConstraintSet.END)
            clear(playerView.id, ConstraintSet.TOP)
            clear(playerView.id, ConstraintSet.BOTTOM)
            constrainWidth(playerView.id, ConstraintSet.MATCH_CONSTRAINT)
            constrainHeight(playerView.id, ConstraintSet.MATCH_CONSTRAINT)
            setDimensionRatio(playerView.id, null)
            connect(playerView.id, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START)
            connect(playerView.id, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
            connect(playerView.id, ConstraintSet.TOP, ConstraintSet.PARENT_ID, ConstraintSet.TOP)
            connect(playerView.id, ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM)
        }
        constraints.applyTo(root)
    }

    private fun updateFullscreenButton() {
        fullscreenButton.text = if (isFullscreen) "×" else "⛶"
        fullscreenButton.contentDescription =
            if (isFullscreen) "Keluar dari layar penuh" else "Layar penuh"
    }
}
