package UIKit.android

import Foundation.android.MonotonicClock
import android.os.Handler
import android.os.Looper
import android.view.Choreographer


// One frame callback for everything that changes with time (view animations, layer animations,
// display links), registered only while something is running.
internal object AnimationClock : Choreographer.FrameCallback {

    interface Client {

        // Returns false when the client has nothing left to do.
        fun tick(now: Double): Boolean
    }

    private val clients = LinkedHashSet<Client>()
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    // CACurrentMediaTime's clock: seconds, monotonic, the main looper's (MonotonicClock).
    fun now(): Double {
        return MonotonicClock.seconds()
    }

    fun add(client: Client) {
        clients.add(client)
        schedule()
    }

    fun remove(client: Client) {
        clients.remove(client)
    }

    fun post(block: () -> Unit) {
        mainHandler.post(block)
    }

    override fun doFrame(frameTimeNanos: Long) {
        val now = now()
        for (client in clients.toList()) {
            if (!clients.contains(client)) {
                continue
            }
            if (!client.tick(now)) {
                clients.remove(client)
            }
        }
        if (clients.isNotEmpty()) {
            schedule()
        }
    }

    // At most one pending frame callback, without a flag of its own: removing first keeps it single,
    // and a Choreographer that dropped its callbacks (a test host resetting it) is asked again.
    private fun schedule() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            postFrame()
            return
        }
        mainHandler.post { postFrame() }
    }

    private fun postFrame() {
        val choreographer = Choreographer.getInstance()
        choreographer.removeFrameCallback(this)
        choreographer.postFrameCallback(this)
    }
}
