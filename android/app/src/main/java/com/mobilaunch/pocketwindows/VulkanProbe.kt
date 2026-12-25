package com.mobilaunch.pocketwindows

import android.view.Surface

object VulkanProbe {
    init {
        System.loadLibrary("pocketwindows_vulkan")
    }

    external fun query(): String

    /**
     * Exercises the real Android native-window path. The caller must keep the
     * Surface valid for the duration of this synchronous native call.
     */
    external fun testSurface(surface: Surface): String
}
