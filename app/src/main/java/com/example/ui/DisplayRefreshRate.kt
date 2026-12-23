package com.example.ui

import android.app.Activity
import android.hardware.display.DisplayManager
import android.view.Display

/**
 * Requests the highest supported display refresh rate (such as 120 Hz or 90 Hz)
 * at the current physical resolution so scrolling and animations run smoothly.
 * Devices without high-refresh displays gracefully remain at their native mode.
 */
fun Activity.enableHighRefreshRate() {
    val displayManager = getSystemService(DisplayManager::class.java) ?: return
    val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return
    val currentMode = display.mode ?: return

    val sameResolutionModes = display.supportedModes.filter { mode ->
        mode.physicalWidth == currentMode.physicalWidth &&
            mode.physicalHeight == currentMode.physicalHeight
    }

    val bestMode = sameResolutionModes.maxByOrNull { it.refreshRate } ?: return
    if (bestMode.refreshRate <= currentMode.refreshRate &&
        window.attributes.preferredDisplayModeId == bestMode.modeId
    ) {
        return
    }

    val params = window.attributes
    if (params.preferredDisplayModeId != bestMode.modeId) {
        params.preferredDisplayModeId = bestMode.modeId
        window.attributes = params
    }
}
