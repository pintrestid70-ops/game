package com.example.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Original procedural PCM sound synthesizer for Sightline AR weapons and combat feedback.
 * Zero external or copyrighted audio files required.
 */
class WeaponAudioEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sampleRate = 22050

    fun playFire(gunId: String, enabled: Boolean) {
        if (!enabled) return
        scope.launch {
            val samples = when (gunId) {
                "pistol" -> synthShot(durationSec = 0.14, baseFreq = 220.0, pitchDrop = 160.0, noiseMix = 0.55, decay = 22.0, gain = 0.75)
                "smg" -> synthShot(durationSec = 0.085, baseFreq = 320.0, pitchDrop = 220.0, noiseMix = 0.65, decay = 32.0, gain = 0.62)
                "rifle" -> synthShot(durationSec = 0.16, baseFreq = 180.0, pitchDrop = 135.0, noiseMix = 0.68, decay = 18.0, gain = 0.80)
                "shotgun" -> synthShot(durationSec = 0.28, baseFreq = 115.0, pitchDrop = 82.0, noiseMix = 0.85, decay = 11.0, gain = 0.92)
                "sniper" -> synthShot(durationSec = 0.36, baseFreq = 155.0, pitchDrop = 120.0, noiseMix = 0.72, decay = 8.5, gain = 0.95)
                else -> synthShot(durationSec = 0.14, baseFreq = 220.0, pitchDrop = 160.0, noiseMix = 0.55, decay = 22.0, gain = 0.75)
            }
            playPcm(samples)
        }
    }

    fun playHitMarker(isHeadshot: Boolean, enabled: Boolean) {
        if (!enabled) return
        scope.launch {
            val samples = if (isHeadshot) {
                synthChime(durationSec = 0.14, f1 = 1180.0, f2 = 1760.0, gain = 0.55)
            } else {
                synthChime(durationSec = 0.06, f1 = 920.0, f2 = 640.0, gain = 0.42)
            }
            playPcm(samples)
        }
    }

    fun playKill(enabled: Boolean) {
        if (!enabled) return
        scope.launch {
            val samples = synthChime(durationSec = 0.24, f1 = 660.0, f2 = 1320.0, gain = 0.65)
            playPcm(samples)
        }
    }

    fun playReload(enabled: Boolean) {
        if (!enabled) return
        scope.launch {
            val count = (sampleRate * 0.20).toInt()
            val out = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val click1 = if (t < 0.05) sin(2 * PI * 680 * t) * exp(-t * 90) else 0.0
                val click2 = if (t in 0.12..0.18) sin(2 * PI * 1050 * (t - 0.12)) * exp(-(t - 0.12) * 80) else 0.0
                out[i] = ((click1 + click2) * 0.45 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
            }
            playPcm(out)
        }
    }

    fun playEmptyClick(enabled: Boolean) {
        if (!enabled) return
        scope.launch {
            playPcm(synthChime(durationSec = 0.04, f1 = 1400.0, f2 = 1100.0, gain = 0.28))
        }
    }

    fun playDamageTaken(enabled: Boolean) {
        if (!enabled) return
        scope.launch {
            playPcm(synthShot(durationSec = 0.18, baseFreq = 95.0, pitchDrop = 45.0, noiseMix = 0.35, decay = 14.0, gain = 0.65))
        }
    }

    fun playExplosion(isHeavy: Boolean, enabled: Boolean) {
        if (!enabled) return
        scope.launch {
            val dur = if (isHeavy) 0.52 else 0.36
            val count = (sampleRate * dur).toInt()
            val out = ShortArray(count)
            var phase = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val env = exp(-t * (if (isHeavy) 5.2 else 7.4))
                val freq = ((if (isHeavy) 125.0 else 160.0) - 92.0 * (t / dur)).coerceAtLeast(32.0)
                phase += 2.0 * PI * freq / sampleRate
                val sub = sin(phase)
                val crackle = Random.nextDouble(-1.0, 1.0) * exp(-t * 4.0)
                val sample = (sub * 0.45 + crackle * 0.72) * env * (if (isHeavy) 0.96 else 0.86)
                out[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
            }
            playPcm(out)
        }
    }

    fun playWaveClear(enabled: Boolean) {
        if (!enabled) return
        scope.launch {
            val count = (sampleRate * 0.42).toInt()
            val out = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val freq = when {
                    t < 0.12 -> 523.25 // C5
                    t < 0.24 -> 659.25 // E5
                    else -> 783.99     // G5
                }
                val segT = when {
                    t < 0.12 -> t
                    t < 0.24 -> t - 0.12
                    else -> t - 0.24
                }
                val env = exp(-segT * 10.0)
                val s = sin(2.0 * PI * freq * t) * env * 0.50
                out[i] = (s * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
            }
            playPcm(out)
        }
    }

    private fun synthShot(
        durationSec: Double,
        baseFreq: Double,
        pitchDrop: Double,
        noiseMix: Double,
        decay: Double,
        gain: Double,
    ): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * decay)
            val freq = (baseFreq - pitchDrop * (t / durationSec)).coerceAtLeast(36.0)
            phase += 2.0 * PI * freq / sampleRate
            val body = sin(phase)
            val noise = Random.nextDouble(-1.0, 1.0)
            val sample = ((body * (1.0 - noiseMix) + noise * noiseMix) * env * gain)
            out[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthChime(
        durationSec: Double,
        f1: Double,
        f2: Double,
        gain: Double,
    ): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * (5.5 / durationSec))
            val freq = if (t < durationSec * 0.45) f1 else f2
            val s = sin(2.0 * PI * freq * t) * env * gain
            out[i] = (s * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun playPcm(samples: ShortArray) {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val byteSize = samples.size * 2
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(maxOf(minBuf, byteSize))
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        } catch (_: Exception) {
            return
        }
        try {
            track.write(samples, 0, samples.size)
            track.play()
            Thread.sleep((samples.size * 1000L / sampleRate) + 40L)
        } catch (_: Exception) {
            // Audio device unavailable on headless preview
        } finally {
            try {
                track.stop()
                track.release()
            } catch (_: Exception) {
            }
        }
    }

    fun release() {
        scope.cancel()
    }
}
