package Foundation.android

import android.os.Build
import android.os.Looper
import android.os.SystemClock


// The one clock of everything that waits or moves with time on the main thread: DispatchTime (so
// asyncAfter and Timer), CACurrentMediaTime and the animation clock. It is the main looper's own
// clock (SystemClock's uptime), the one Handler.postDelayed and Choreographer count in, so a delay
// and the frames an animation sees always agree; a test host that drives that clock (Robolectric)
// drives all of them at once. Off Android (a plain JVM test, no looper) it is System.nanoTime.
internal object MonotonicClock {

    private val hasLooper: Boolean = try {
        Looper.getMainLooper() != null
    } catch (error: Throwable) {
        false
    }

    fun nanoseconds(): Long {
        if (!hasLooper) {
            return System.nanoTime()
        }
        if (Build.VERSION.SDK_INT >= 35) {
            return SystemClock.uptimeNanos()
        }
        return SystemClock.uptimeMillis() * 1_000_000L
    }

    fun seconds(): Double {
        return nanoseconds() / 1e9
    }
}
