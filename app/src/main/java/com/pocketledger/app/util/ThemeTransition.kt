package com.pocketledger.app.util

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.ImageView

/**
 * Cross-fade for light/dark switches.
 *
 * Recreating an activity with a new night mode is an instant hard cut: one frame
 * is light, the next is dark. [crossfade] snapshots the screen as it looks right
 * now, then [attach] — called by the recreated activity — lays that snapshot over
 * the new theme and fades it out, so the colours blend instead of snapping.
 */
object ThemeTransition {

    /** How long the old theme lingers over the new one. */
    private const val FADE_MS = 250L

    /**
     * The snapshot waiting to be faded out. It is handed from the outgoing
     * activity to the incoming one through memory: both run in the same process,
     * and a configuration change never kills it.
     */
    private var pendingSnapshot: Bitmap? = null

    /**
     * Snapshots [activity], runs [switch] (which recreates it with the new
     * theme) and lets [attach] dissolve the snapshot afterwards. When the
     * snapshot cannot be taken the switch still happens, just without a fade.
     */
    fun crossfade(activity: Activity, switch: () -> Unit) {
        val snapshot = snapshotOf(activity)
        if (snapshot != null) pendingSnapshot = snapshot
        switch()
    }

    /**
     * Overlays the snapshot captured by [crossfade] on [activity] and fades it
     * away. Safe to call from every activity: it does nothing when no switch is
     * pending, so normal recreations (rotation, process restore) are untouched.
     */
    fun attach(activity: Activity) {
        val snapshot = pendingSnapshot ?: return
        pendingSnapshot = null

        val decor = activity.window.decorView as? ViewGroup ?: return
        val overlay = ImageView(activity).apply {
            setImageBitmap(snapshot)
            scaleType = ImageView.ScaleType.FIT_XY
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        decor.addView(
            overlay,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        // Wait for the first frame of the new theme so the fade reveals it.
        overlay.post {
            if (overlay.width != snapshot.width || overlay.height != snapshot.height) {
                // Orientation or window size changed since the snapshot: it no
                // longer matches the screen, so drop it instead of stretching.
                (overlay.parent as? ViewGroup)?.removeView(overlay)
                return@post
            }
            overlay.animate()
                .alpha(0f)
                .setDuration(FADE_MS)
                .setInterpolator(LinearInterpolator())
                .withEndAction { (overlay.parent as? ViewGroup)?.removeView(overlay) }
                .start()
        }
    }

    private fun snapshotOf(activity: Activity): Bitmap? = try {
        val root = activity.window.decorView.rootView
        val width = root.width
        val height = root.height
        if (width > 0 && height > 0) {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                root.draw(Canvas(bitmap))
            }
        } else {
            null
        }
    } catch (e: Throwable) {
        // Cosmetic only — never let a failed snapshot block the theme switch.
        null
    }
}
