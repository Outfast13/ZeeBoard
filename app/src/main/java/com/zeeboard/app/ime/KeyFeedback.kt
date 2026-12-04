package com.zeeboard.app.ime

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.zeeboard.app.settings.KeyboardSettings

/** Custom key haptics (duration + strength) and key click sounds. Called on touch-down for zero delay. */
class KeyFeedback(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    fun perform(s: KeyboardSettings) {
        if (s.hapticsEnabled) {
            val v = vibrator
            if (v != null && v.hasVibrator()) {
                val amplitude = if (v.hasAmplitudeControl()) s.hapticStrength.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
                v.vibrate(VibrationEffect.createOneShot(s.hapticDurationMs.toLong().coerceAtLeast(1L), amplitude))
            }
        }
        if (s.soundEnabled) {
            audio?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, s.soundVolume)
        }
    }
}
