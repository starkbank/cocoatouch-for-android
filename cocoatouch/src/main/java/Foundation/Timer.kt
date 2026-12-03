package Foundation


// A timer on the main queue. `repeats` runs it again every interval until `invalidate()`.
// `Timer(timeInterval:repeats:block:)` does not run until `RunLoop.add`, as on Apple; `scheduledTimer` runs it at once.
class Timer(
    val timeInterval: TimeInterval,
    private val repeats: Boolean,
    block: (Timer) -> Unit
) {

    // Let go at invalidation, as the run loop releases a timer's block: what it captured is no longer held.
    private var block: ((Timer) -> Unit)? = block

    @Volatile
    var isValid: Boolean = true
        private set

    companion object {

        fun scheduledTimer(withTimeInterval: TimeInterval, repeats: Boolean, block: (Timer) -> Unit): Timer {
            val timer = Timer(withTimeInterval, repeats, block)
            timer.start()
            return timer
        }
    }

    fun invalidate() {
        isValid = false
        block = null
    }

    // Runs the block now; a timer that does not repeat is invalid afterwards.
    fun fire() {
        if (!isValid) {
            return
        }
        val block = block ?: return
        if (!repeats) {
            invalidate()
        }
        block(this)
    }

    private var isStarted = false

    // Starts the timer once: adding it to a run loop after `scheduledTimer` changes nothing.
    internal fun start() {
        if (isStarted) {
            return
        }
        isStarted = true
        schedule()
    }

    private fun schedule() {
        DispatchQueue.main.asyncAfter(deadline = DispatchTime.now() + timeInterval) {
            if (isValid) {
                fire()
                if (repeats) {
                    schedule()
                }
            }
        }
    }
}


class RunLoop private constructor() {

    enum class Mode {
        `default`,
        common
    }

    companion object {

        val current = RunLoop()
        val main = current

        // What lets the main queue run while a test waits on it, set by the layer that owns the
        // looper (a test host); under a plain JVM the main queue runs on its own thread, so waiting is enough.
        var runHook: ((Date) -> Unit)? = null
    }

    // A timer made by `scheduledTimer` is already on the main queue: adding it again changes nothing.
    fun add(timer: Timer, forMode: Mode) {
        timer.start()
    }

    // Lets queued work run until the date. On the Android main thread there is nothing to do
    // without a hook (or Robolectric, found by name): the looper cannot be entered again.
    fun run(until: Date) {
        val hook = runHook
        if (hook != null) {
            hook(until)
            return
        }
        while (Date().compareTo(until) < 0) {
            if (MainThread.isAndroid && MainThread.isMain()) {
                idleRobolectric(until)
            }
            java.lang.Thread.sleep(5)
        }
    }

    private fun idleRobolectric(until: Date) {
        try {
            val shadow = Class.forName("org.robolectric.shadows.ShadowLooper")
            shadow.getMethod("idleMainLooper", Long::class.javaPrimitiveType, java.util.concurrent.TimeUnit::class.java)
                .invoke(null, 5L, java.util.concurrent.TimeUnit.MILLISECONDS)
        } catch (error: ReflectiveOperationException) {
            return
        }
    }
}
