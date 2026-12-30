package com.kyant.backdrop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Tracks Activity lifecycle resumes so cached [com.kyant.backdrop.backdrops.LayerBackdrop]
 * snapshots and cached Highlight/Shadow/InnerShadow [androidx.compose.ui.graphics.layer.GraphicsLayer]s
 * automatically re-record fresh GPU backing textures when returning from background
 * (preventing discarded HWUI textures from rendering solid black).
 */
object BackdropLifecycleRegistry {
    var resumeGeneration: Int by mutableIntStateOf(0)
        private set

    fun notifyResume() {
        resumeGeneration++
    }
}
