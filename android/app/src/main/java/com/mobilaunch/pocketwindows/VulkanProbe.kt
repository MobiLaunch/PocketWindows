package com.mobilaunch.pocketwindows

object VulkanProbe {
    init {
        System.loadLibrary("pocketwindows_vulkan")
    }

    external fun query(): String
}
