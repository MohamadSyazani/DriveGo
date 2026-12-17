package com.utem.drivego.ui

import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Adds top status-bar inset padding cleanly on Android 15+ (edge-to-edge)
 * so headers and toolbars never collide with the system clock or battery icons.
 */
fun View.applyStatusBarTopPadding() {
    val initialTop = paddingTop
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val statusBarHeight = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
        view.setPadding(
            view.paddingLeft,
            initialTop + statusBarHeight,
            view.paddingRight,
            view.paddingBottom
        )
        insets
    }
    ViewCompat.requestApplyInsets(this)
}

/**
 * Adds bottom navigation-bar inset margin so bottom CTA buttons never get hidden
 * behind the Android gesture bar / 3-button navigation bar.
 */
fun View.applyNavBarBottomMargin() {
    val params = layoutParams as? ViewGroup.MarginLayoutParams ?: return
    val initialBottom = params.bottomMargin
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val navBarHeight = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
        val lp = view.layoutParams as? ViewGroup.MarginLayoutParams
        if (lp != null) {
            lp.bottomMargin = initialBottom + navBarHeight
            view.layoutParams = lp
        }
        insets
    }
    ViewCompat.requestApplyInsets(this)
}
