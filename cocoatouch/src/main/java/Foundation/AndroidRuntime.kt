package Foundation

import android.content.Context


// The Android side of Foundation: the one place that holds the application context. The UIKit layer
// sets it when the process starts; a test may set it too. Without it (a plain JVM test) Bundle,
// UserDefaults and FileManager fall back to memory and the temporary folder.
object AndroidRuntime {

    lateinit var context: Context

    val isConfigured: Boolean
        get() {
            return ::context.isInitialized
        }
}
