package UIKit.android

import Foundation.*
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager


// The feedback generators' taps, through the system's predefined effects where it has them.
internal object Haptics {

    enum class Strength {
        tick,
        light,
        medium,
        heavy
    }

    fun play(strength: Strength, intensity: Double) {
        val vibrator = vibrator() ?: return
        if (!vibrator.hasVibrator()) {
            return
        }
        runCatching { vibrator.vibrate(effect(strength, intensity)) }
    }

    private fun effect(strength: Strength, intensity: Double): VibrationEffect {
        if (Build.VERSION.SDK_INT >= 29) {
            val id = when (strength) {
                Strength.tick, Strength.light -> VibrationEffect.EFFECT_TICK
                Strength.medium -> VibrationEffect.EFFECT_CLICK
                Strength.heavy -> VibrationEffect.EFFECT_HEAVY_CLICK
            }
            return VibrationEffect.createPredefined(id)
        }
        val amplitude = (intensity.coerceIn(0.1, 1.0) * when (strength) {
            Strength.tick -> 60
            Strength.light -> 100
            Strength.medium -> 170
            Strength.heavy -> 255
        }).toInt().coerceIn(1, 255)
        return VibrationEffect.createOneShot(12, amplitude)
    }

    private fun vibrator(): Vibrator? {
        if (!AndroidRuntime.isConfigured) {
            return null
        }
        val context = AndroidRuntime.context
        if (Build.VERSION.SDK_INT >= 31) {
            return (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        }
        @Suppress("DEPRECATION")
        return context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
}
