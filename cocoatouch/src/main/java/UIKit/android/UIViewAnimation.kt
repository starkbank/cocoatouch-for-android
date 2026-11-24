package UIKit.android

import Foundation.*
import UIKit.CALayer
import UIKit.CAMediaTimingFunction
import UIKit.UIView
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt


// UIView.animate as iOS does it: the block runs at once and sets the final (model) values; every
// animatable property of a view's layer that the block changed (layoutIfNeeded inside it included)
// is noted with its value on screen before the block, and then animates from there to the model.
internal object UIViewAnimation {

    const val position = "position"
    const val bounds = "bounds"
    const val transform = "transform"
    const val opacity = "opacity"
    const val cornerRadius = "cornerRadius"
    const val backgroundColor = "backgroundColor"

    var areAnimationsEnabled = true

    private var recording: Recording? = null
    private var withoutAnimationDepth = 0
    private val running = LinkedHashSet<CALayer>()

    // repeats and autoreverses are UIView.AnimationOptions' `repeat` and `autoreverse`: the way there
    // is played again from the start, or there and back, and a repeating one never ends by itself.
    class Timing(
        val duration: Double,
        val delay: Double,
        val curve: (Double) -> Double,
        val repeats: Boolean = false,
        val autoreverses: Boolean = false
    )

    class Group(
        val completion: ((Boolean) -> Unit)?
    ) {
        var pending = 0
        var isFinished = true

        fun end(finished: Boolean) {
            if (!finished) {
                isFinished = false
            }
            pending -= 1
            if (pending > 0) {
                return
            }
            val completion = completion ?: return
            val result = isFinished
            AnimationClock.post { completion(result) }
        }
    }

    class PropertyAnimation(
        val layer: CALayer,
        val key: String,
        val delta: DoubleArray,
        val startTime: Double,
        val timing: Timing,
        val group: Group
    ) {
        fun progress(now: Double): Double {
            val elapsed = now - startTime - timing.delay
            if (elapsed <= 0) {
                return 0.0
            }
            if (isDone(now)) {
                return 1.0
            }
            val turns = elapsed / timing.duration
            val turn = floor(turns)
            val phase = turns - turn
            // The way back is the way there played backwards, curve included.
            val isReturning = timing.autoreverses && turn.toLong() % 2L == 1L
            return timing.curve(if (isReturning) 1 - phase else phase)
        }

        // One that went there and back ends where it began, and the view then shows its model value
        // at once, as on iOS.
        fun isDone(now: Double): Boolean {
            if (timing.duration <= 0) {
                return true
            }
            if (timing.repeats) {
                return false
            }
            val length = if (timing.autoreverses) timing.duration * 2 else timing.duration
            return now - startTime - timing.delay >= length
        }

        fun addRemainder(to: DoubleArray, now: Double) {
            val left = 1.0 - progress(now)
            for (index in to.indices) {
                if (index < delta.size) {
                    to[index] += delta[index] * left
                }
            }
        }
    }

    private class Recording(
        val parent: Recording?
    ) {
        val before = LinkedHashMap<Pair<CALayer, String>, DoubleArray>()
    }

    // Called by every animatable setter before it changes the model. A view in no window is never
    // rendered, so nothing animates there: its change is final at once, as on iOS.
    fun willChange(layer: CALayer, key: String) {
        val recording = recording ?: return
        if (layer.view?.window == null || withoutAnimationDepth > 0 || !areAnimationsEnabled) {
            return
        }
        val id = Pair(layer, key)
        if (recording.before.containsKey(id)) {
            return
        }
        recording.before[id] = layer.presentedVector(key)
    }

    fun animate(
        duration: Double,
        delay: Double,
        curve: (Double) -> Double,
        repeats: Boolean,
        autoreverses: Boolean,
        animations: () -> Unit,
        completion: ((Boolean) -> Unit)?
    ) {
        val recording = Recording(parent = this.recording)
        this.recording = recording
        try {
            animations()
        } finally {
            this.recording = recording.parent
        }
        val group = Group(completion)
        if (!areAnimationsEnabled || withoutAnimationDepth > 0) {
            group.pending = 1
            group.end(true)
            return
        }
        val now = AnimationClock.now()
        val timing = Timing(duration, delay, curve, repeats, autoreverses)
        for ((id, before) in recording.before) {
            val (layer, key) = id
            val after = layer.modelVector(key)
            val delta = DoubleArray(after.size) { index -> (before.getOrNull(index) ?: after[index]) - after[index] }
            if (key == transform && delta.size > 4) {
                delta[4] = shortestTurn(delta[4])
            }
            if (delta.all { abs(it) < 1e-9 }) {
                continue
            }
            group.pending += 1
            layer.viewAnimations.add(PropertyAnimation(layer, key, delta, now, timing, group))
            running.add(layer)
            layer.view?.presentationDidChange()
        }
        if (group.pending == 0) {
            // Nothing moved: the completion still comes, on the next turn of the run loop.
            group.pending = 1
            group.end(true)
            return
        }
        AnimationClock.add(ticker)
    }

    fun performWithoutAnimation(actionsWithoutAnimation: () -> Unit) {
        withoutAnimationDepth += 1
        try {
            actionsWithoutAnimation()
        } finally {
            withoutAnimationDepth -= 1
        }
    }

    // Removes the view animations of layer (for key, or all when null), as removeAnimation does.
    fun remove(layer: CALayer, key: String?) {
        remove(layer, layer.viewAnimations.filter { key == null || it.key == key })
    }

    // The app left the foreground: what repeats would never end, so it ends here with finished
    // false, as iOS removes a layer's animations there. The others run to their end as before.
    fun removeRepeating() {
        for (layer in running.toList()) {
            remove(layer, layer.viewAnimations.filter { it.timing.repeats })
        }
    }

    private fun remove(layer: CALayer, removed: List<PropertyAnimation>) {
        if (removed.isEmpty()) {
            return
        }
        layer.viewAnimations.removeAll(removed)
        if (layer.viewAnimations.isEmpty()) {
            running.remove(layer)
        }
        for (animation in removed) {
            animation.group.end(false)
        }
        layer.view?.presentationDidChange()
    }

    private val ticker = object : AnimationClock.Client {
        override fun tick(now: Double): Boolean {
            for (layer in running.toList()) {
                val done = layer.viewAnimations.filter { it.isDone(now) }
                layer.viewAnimations.removeAll(done)
                if (layer.viewAnimations.isEmpty()) {
                    running.remove(layer)
                }
                layer.view?.presentationDidChange()
                for (animation in done) {
                    animation.group.end(true)
                }
            }
            return running.isNotEmpty()
        }
    }

    //
    // Curves
    //
    fun curve(function: CAMediaTimingFunction): (Double) -> Double {
        return { progress -> function.solve(progress) }
    }

    // A spring that settles within the duration, as UIKit's damping ratio and initial velocity
    // describe it (the velocity in "whole distances per second").
    fun spring(dampingRatio: Double, initialVelocity: Double, duration: Double): (Double) -> Double {
        val ratio = dampingRatio.coerceIn(0.01, 1.0)
        // Settled to within a thousandth of the distance at the end of the duration (time in units of it).
        val omega = ln(1000.0) / ratio
        val velocity = initialVelocity * duration
        if (ratio >= 0.999) {
            return { t -> if (t >= 1) 1.0 else 1 - exp(-omega * t) * (1 + (omega - velocity) * t) }
        }
        val damped = omega * sqrt(1 - ratio * ratio)
        return { t ->
            if (t >= 1) {
                1.0
            } else {
                val envelope = exp(-ratio * omega * t)
                1 - envelope * (cos(damped * t) + (ratio * omega - velocity) / damped * sin(damped * t))
            }
        }
    }

    private fun shortestTurn(angle: Double): Double {
        var turn = angle
        while (turn > Math.PI + 1e-9) {
            turn -= 2 * Math.PI
        }
        while (turn < -Math.PI - 1e-9) {
            turn += 2 * Math.PI
        }
        return turn
    }
}


// A transform as (tx, ty, scale x, scale y, rotation): what is interpolated, so a half turn rotates
// instead of shrinking through zero. UIKit's transforms in the app have no shear.
internal fun decomposeTransform(transform: CGAffineTransform): DoubleArray {
    val scaleX = sqrt(transform.a * transform.a + transform.b * transform.b)
    val rotation = atan2(transform.b, transform.a)
    val determinant = transform.a * transform.d - transform.b * transform.c
    val scaleY = if (scaleX == 0.0) sqrt(transform.c * transform.c + transform.d * transform.d) else determinant / scaleX
    return doubleArrayOf(transform.tx, transform.ty, scaleX, scaleY, rotation)
}

internal fun composeTransform(vector: DoubleArray): CGAffineTransform {
    val cosine = cos(vector[4])
    val sine = sin(vector[4])
    return makeTransform(
        cosine * vector[2],
        sine * vector[2],
        -sine * vector[3],
        cosine * vector[3],
        vector[0],
        vector[1]
    )
}

