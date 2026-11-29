package com.apkorbit.store.system

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.View
import com.apkorbit.store.R

/** Little touches: a tick on taps, a buzz and APKOrbit's own chime when an install finishes. */
object Feedback {
    @Volatile
    var hapticsOn = true

    /** A light tick for a tap. */
    fun tap(view: View) {
        if (hapticsOn) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** A short, firm buzz for "done". */
    fun success(context: Context) {
        if (!hapticsOn) return
        val vibrator = context.getSystemService(Vibrator::class.java) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK))
            } else {
                vibrator.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    /** APKOrbit's two-note chime. */
    fun chime(context: Context) {
        runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                context.resources.openRawResourceFd(R.raw.orbit_chime).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                setOnCompletionListener { it.release() }
                setOnErrorListener { mp, _, _ -> mp.release(); true }
                prepare()
                start()
            }
        }
    }
}
