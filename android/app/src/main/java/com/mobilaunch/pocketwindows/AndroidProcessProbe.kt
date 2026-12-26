package com.mobilaunch.pocketwindows

/** Tests ptrace only between this app and a child process it creates itself. */
internal object AndroidProcessProbe {
    init {
        System.loadLibrary("pocketwindows_vulkan")
    }

    external fun ptraceTracemeChild(): String
}
