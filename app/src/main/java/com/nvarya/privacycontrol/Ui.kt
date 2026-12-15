package com.nvarya.privacycontrol

import android.view.View

/**
 * targetSdk 35 enforces edge-to-edge: content is laid out behind the status and
 * navigation bars, so pad this view by the system bar insets on top of [base].
 * systemWindowInsets* is deprecated since API 30; the replacement
 * (WindowInsets.getInsets) needs API 30+ and minSdk is 26.
 */
@Suppress("DEPRECATION")
fun View.padForSystemBars(base: Int) {
    setPadding(base, base, base, base)
    setOnApplyWindowInsetsListener { v, insets ->
        v.setPadding(
            base,
            base + insets.systemWindowInsetTop,
            base,
            base + insets.systemWindowInsetBottom
        )
        insets
    }
}
