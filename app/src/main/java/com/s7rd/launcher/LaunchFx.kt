package com.s7rd.launcher

import android.app.ActivityOptions
import android.graphics.Rect
import android.os.Bundle
import android.view.View

/** Remembers which icon was just tapped so the app can open with an animation that grows out of it. */
object LaunchFx {
    private var view: View? = null
    private var rect: Rect? = null
    private var at = 0L

    fun tapped(v: View, r: Rect) { view = v; rect = r; at = System.currentTimeMillis() }

    /** Bounds + options for LauncherApps.startMainActivity, or nulls if no recent tap. */
    fun take(anim: OpenAnim): Pair<Rect?, Bundle?> {
        val v = view; val r = rect
        view = null; rect = null
        if (v == null || r == null || System.currentTimeMillis() - at > 1500) return null to null
        val opts = runCatching {
            when (anim) {
                OpenAnim.Zoom -> ActivityOptions.makeScaleUpAnimation(v, r.left, r.top, r.width(), r.height()).toBundle()
                OpenAnim.Reveal -> ActivityOptions.makeClipRevealAnimation(v, r.left, r.top, r.width(), r.height()).toBundle()
                OpenAnim.Off -> null
            }
        }.getOrNull()
        return r to opts
    }
}
