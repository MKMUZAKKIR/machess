package com.example.chess.media

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class ChessSoundEvent {
    MOVE,
    CAPTURE,
    CASTLE,
    CHECK,
    GAME_END
}

/**
 * Synthesizes crisp, tactile chess sound effects into memory-cached WAVs loaded
 * via SoundPool for <10ms offline latency, paired with Android haptic patterns.
 */
class ChessFeedbackManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val soundIds = mutableMapOf<ChessSoundEvent, Int>()
    private var soundPool: SoundPool? = null
    @Volatile
    private var initialized = false

    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    init {
        initSoundsAsync()
    }

    private fun initSoundsAsync() {
        scope.launch {
            try {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val pool = SoundPool.Builder()
                    .setMaxStreams(4)
                    .setAudioAttributes(attrs)
                    .build()
                soundPool = pool

                val cacheDir = File(context.cacheDir, "chess_sfx").apply { mkdirs() }
                soundIds[ChessSoundEvent.MOVE] = loadWav(pool, File(cacheDir, "move.wav"), synthMove())
                soundIds[ChessSoundEvent.CAPTURE] = loadWav(pool, File(cacheDir, "capture.wav"), synthCapture())
                soundIds[ChessSoundEvent.CASTLE] = loadWav(pool, File(cacheDir, "castle.wav"), synthCastle())
                soundIds[ChessSoundEvent.CHECK] = loadWav(pool, File(cacheDir, "check.wav"), synthCheck())
                soundIds[ChessSoundEvent.GAME_END] = loadWav(pool, File(cacheDir, "end.wav"), synthGameEnd())
                initialized = true
            } catch (_: Exception) {
                // Gracefully ignore in non-audio test environments
            }
        }
    }

    fun play(event: ChessSoundEvent, soundEnabled: Boolean, hapticsEnabled: Boolean) {
        if (soundEnabled && initialized) {
            val id = soundIds[event]
            if (id != null && id != 0) {
                soundPool?.play(id, 0.85f, 0.85f, 1, 0, 1.0f)
            }
        }
        if (hapticsEnabled) {
            triggerHaptic(event)
        }
    }

    private fun triggerHaptic(event: ChessSoundEvent) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = when (event) {
                    ChessSoundEvent.MOVE -> VibrationEffect.createOneShot(18, 80)
                    ChessSoundEvent.CAPTURE -> VibrationEffect.createOneShot(32, 160)
                    ChessSoundEvent.CASTLE -> VibrationEffect.createWaveform(longArrayOf(0, 18, 45, 22), intArrayOf(0, 90, 0, 110), -1)
                    ChessSoundEvent.CHECK -> VibrationEffect.createWaveform(longArrayOf(0, 28, 50, 36), intArrayOf(0, 180, 0, 220), -1)
                    ChessSoundEvent.GAME_END -> VibrationEffect.createWaveform(longArrayOf(0, 40, 60, 60), intArrayOf(0, 160, 0, 210), -1)
                }
                vib.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(if (event == ChessSoundEvent.MOVE) 16L else 32L)
            }
        } catch (_: Exception) {
        }
    }

    fun release() {
        try {
            soundPool?.release()
        } catch (_: Exception) {
        }
        soundPool = null
    }

    private fun loadWav(pool: SoundPool, file: File, samples: ShortArray): Int {
        writeWavFile(file, samples, SAMPLE_RATE)
        return pool.load(file.absolutePath, 1)
    }

    private fun synthMove(): ShortArray {
        val len = (SAMPLE_RATE * 0.065).toInt()
        val out = ShortArray(len)
        val rng = Random(42)
        for (i in 0 until len) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 68.0)
            val wood = sin(2.0 * PI * (185.0 - 70.0 * t * 10.0) * t) * 0.72 +
                sin(2.0 * PI * 420.0 * t) * 0.18
            val tapNoise = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 240.0) * 0.45
            val v = (wood * env + tapNoise) * 0.85
            out[i] = (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthCapture(): ShortArray {
        val len = (SAMPLE_RATE * 0.095).toInt()
        val out = ShortArray(len)
        val rng = Random(99)
        for (i in 0 until len) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 50.0)
            val thud = sin(2.0 * PI * 145.0 * t) * 0.65 + sin(2.0 * PI * 320.0 * t) * 0.35
            val crack = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 170.0) * 0.65
            val v = (thud * env + crack) * 0.92
            out[i] = (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthCastle(): ShortArray {
        val tap = synthMove()
        val gap = (SAMPLE_RATE * 0.065).toInt()
        val out = ShortArray(tap.size + gap)
        for (i in tap.indices) {
            out[i] = (tap[i] * 0.85f).toInt().toShort()
            val j = i + gap
            if (j < out.size) {
                val sum = out[j].toInt() + tap[i].toInt()
                out[j] = sum.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }
        return out
    }

    private fun synthCheck(): ShortArray {
        val len = (SAMPLE_RATE * 0.18).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 20.0)
            val tone = sin(2.0 * PI * 784.0 * t) * 0.55 +
                sin(2.0 * PI * 1174.66 * t) * 0.35 +
                sin(2.0 * PI * 1568.0 * t) * 0.15
            val v = tone * env * 0.8
            out[i] = (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthGameEnd(): ShortArray {
        val len = (SAMPLE_RATE * 0.34).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 10.5)
            val chord = sin(2.0 * PI * 523.25 * t) * 0.4 +
                sin(2.0 * PI * 659.25 * t) * 0.3 +
                sin(2.0 * PI * 783.99 * t) * 0.3
            val v = chord * env * 0.85
            out[i] = (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun writeWavFile(file: File, samples: ShortArray, sampleRate: Int) {
        val dataSize = samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray())
            putInt(dataSize)
        }.array()

        val pcmBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) pcmBytes.putShort(s)

        FileOutputStream(file).use { fos ->
            fos.write(header)
            fos.write(pcmBytes.array())
        }
    }

    companion object {
        private const val SAMPLE_RATE = 22050
    }
}
