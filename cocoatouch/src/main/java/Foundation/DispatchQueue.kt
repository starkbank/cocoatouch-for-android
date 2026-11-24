package Foundation

import Foundation.android.MonotonicClock
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit


class DispatchQoS(val qosClass: QoSClass) {

    enum class QoSClass {
        userInteractive,
        userInitiated,
        `default`,
        utility,
        background,
        unspecified
    }

    companion object {
        val userInteractive = DispatchQoS(QoSClass.userInteractive)
        val userInitiated = DispatchQoS(QoSClass.userInitiated)
        val `default` = DispatchQoS(QoSClass.`default`)
        val utility = DispatchQoS(QoSClass.utility)
        val background = DispatchQoS(QoSClass.background)
        val unspecified = DispatchQoS(QoSClass.unspecified)
    }
}


// A point in time on the main looper's monotonic clock (MonotonicClock): `DispatchTime.now() + seconds`.
class DispatchTime private constructor(val uptimeNanoseconds: Long) {

    companion object {

        fun now(): DispatchTime {
            return DispatchTime(MonotonicClock.nanoseconds())
        }
    }

    operator fun plus(seconds: Double): DispatchTime {
        return DispatchTime(uptimeNanoseconds + (seconds * 1e9).toLong())
    }

    internal fun delayMilliseconds(): Long {
        return Math.max(0L, (uptimeNanoseconds - MonotonicClock.nanoseconds()) / 1_000_000L)
    }
}


// `DispatchQueue.main` is the Android main looper; under a plain JVM test (no looper) it is one
// thread of its own, so the code that needs "the main thread" still runs. A queue made with a
// label is serial: its blocks run one at a time, in order.
class DispatchQueue private constructor(val label: String, private val runner: (Runnable) -> Unit) {

    constructor(label: String, qos: DispatchQoS = DispatchQoS.default) : this(label, serialRunner(label))

    companion object {

        val main: DispatchQueue = DispatchQueue("com.apple.main-thread") { MainThread.post(0, it) }

        private val globalPool: ExecutorService = Executors.newCachedThreadPool { runnable ->
            java.lang.Thread(runnable, "dispatch-global").also { it.isDaemon = true }
        }

        private val timers = ScheduledThreadPoolExecutor(1) { runnable ->
            java.lang.Thread(runnable, "dispatch-timer").also { it.isDaemon = true }
        }

        private val global = DispatchQueue("com.apple.root.queue") { globalPool.execute(it) }

        fun global(qos: DispatchQoS.QoSClass = DispatchQoS.QoSClass.`default`): DispatchQueue {
            return global
        }

        private fun serialRunner(label: String): (Runnable) -> Unit {
            val executor = Executors.newSingleThreadExecutor { runnable ->
                java.lang.Thread(runnable, label).also { it.isDaemon = true }
            }
            return { executor.execute(it) }
        }
    }

    fun async(execute: () -> Unit) {
        runner(Runnable { execute() })
    }

    fun asyncAfter(deadline: DispatchTime, execute: () -> Unit) {
        if (this === main) {
            MainThread.post(deadline.delayMilliseconds()) { execute() }
            return
        }
        timers.schedule(Runnable { runner(Runnable { execute() }) }, deadline.delayMilliseconds(), TimeUnit.MILLISECONDS)
    }

    // Runs the block and waits for it. On the main queue from the main thread it just runs.
    fun <T> sync(execute: () -> T): T {
        if (this === main && MainThread.isMain()) {
            return execute()
        }
        val task = FutureTask(Callable { execute() })
        runner(task)
        try {
            return task.get()
        } catch (error: java.util.concurrent.ExecutionException) {
            throw error.cause ?: error
        }
    }
}


// The main looper, or its stand-in off Android.
internal object MainThread {

    private val looper: Looper? = try {
        Looper.getMainLooper()
    } catch (error: Throwable) {
        null
    }

    private val handler: Handler? = if (looper == null) null else Handler(looper)

    private var fallbackThread: java.lang.Thread? = null

    private val fallback: ScheduledThreadPoolExecutor by lazy {
        ScheduledThreadPoolExecutor(1) { runnable ->
            java.lang.Thread(runnable, "main").also {
                it.isDaemon = true
                fallbackThread = it
            }
        }
    }

    val isAndroid: Boolean
        get() {
            return handler != null
        }

    fun isMain(): Boolean {
        if (looper != null) {
            return Looper.myLooper() === looper
        }
        return java.lang.Thread.currentThread() === fallbackThread
    }

    fun post(delayMilliseconds: Long, block: Runnable) {
        if (handler != null) {
            handler.postDelayed(block, delayMilliseconds)
            return
        }
        fallback.schedule(block, delayMilliseconds, TimeUnit.MILLISECONDS)
    }
}


object Thread {

    val isMainThread: Boolean
        get() {
            return MainThread.isMain()
        }
}
