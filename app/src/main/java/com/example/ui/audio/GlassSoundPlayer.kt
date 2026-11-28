package com.example.ui.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class UiSound(val fileName: String, val volume: Float) {
  TAP("ios_tap_v2.wav", 0.36f),
  TOGGLE("ios_toggle_v2.wav", 0.38f),
  TAB_SWITCH("ios_tab_v2.wav", 0.40f),
  SHEET_OPEN("ios_open_v2.wav", 0.40f),
  SHEET_CLOSE("ios_close_v2.wav", 0.36f),
  REFRESH("ios_refresh_v2.wav", 0.40f),
  SNOW_SHED("ios_snow_v2.wav", 0.30f),
}

val LocalPlayUiSound = staticCompositionLocalOf<(UiSound) -> Unit> { {} }

class GlassSoundPlayer(private val context: Context) {

  private val isRobolectric =
    Build.FINGERPRINT.contains("robolectric", ignoreCase = true) ||
      Build.MODEL.contains("robolectric", ignoreCase = true)

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val soundIds = ConcurrentHashMap<UiSound, Int>()
  private val loadedSampleIds = ConcurrentHashMap.newKeySet<Int>()

  @Volatile
  private var soundPool: SoundPool? = null

  @Volatile
  private var lastPlayedAtMs: Long = 0L

  @Volatile
  private var lastPlayedSound: UiSound? = null

  private var pendingSnowJob: Job? = null

  init {
    if (!isRobolectric) {
      initAsync()
    }
  }

  private fun initAsync() {
    scope.launch {
      runCatching {
        val attrs =
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val pool =
          SoundPool.Builder()
            .setMaxStreams(5)
            .setAudioAttributes(attrs)
            .build()
        pool.setOnLoadCompleteListener { _, sampleId, status ->
          if (status == 0) {
            loadedSampleIds.add(sampleId)
          }
        }
        soundPool = pool

        File(context.cacheDir, "glass_sfx_v1").deleteRecursively()
        val dir = File(context.cacheDir, "creamy_sfx_v2").apply { mkdirs() }
        UiSound.entries.forEach { effect ->
          val file = File(dir, effect.fileName)
          if (!file.exists() || file.length() < 64L) {
            val wavBytes = synthesizeWav(effect)
            FileOutputStream(file).use { it.write(wavBytes) }
          }
          val id = pool.load(file.absolutePath, 1)
          if (id != 0) {
            soundIds[effect] = id
          }
        }
      }
    }
  }

  fun play(effect: UiSound, enabled: Boolean = true) {
    if (!enabled) return
    if (effect != UiSound.SNOW_SHED) {
      pendingSnowJob?.cancel()
      pendingSnowJob = null
    }
    if (isRobolectric) return

    val now = android.os.SystemClock.elapsedRealtime()
    if (lastPlayedSound == effect && now - lastPlayedAtMs < 38L) return
    lastPlayedSound = effect
    lastPlayedAtMs = now

    val pool = soundPool ?: return
    val sampleId = soundIds[effect] ?: return
    if (sampleId !in loadedSampleIds) return
    runCatching {
      pool.play(sampleId, effect.volume, effect.volume, 1, 0, 1.0f)
    }
  }

  fun scheduleSnowShed(enabled: Boolean = true) {
    if (!enabled) return
    pendingSnowJob?.cancel()
    pendingSnowJob =
      scope.launch {
        delay(36L)
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastPlayedAtMs > 60L) {
          play(UiSound.SNOW_SHED, enabled = true)
        }
      }
  }

  fun release() {
    pendingSnowJob?.cancel()
    scope.cancel()
    runCatching { soundPool?.release() }
    soundPool = null
    soundIds.clear()
    loadedSampleIds.clear()
  }

  companion object {
    private const val SAMPLE_RATE = 44_100

    private fun synthesizeWav(effect: UiSound): ByteArray {
      val raw =
        when (effect) {
          UiSound.TAP -> renderCreamyTock()
          UiSound.TOGGLE -> renderCreamyToggle()
          UiSound.TAB_SWITCH -> renderCreamyTab()
          UiSound.SHEET_OPEN -> renderCreamyOpen()
          UiSound.SHEET_CLOSE -> renderCreamyClose()
          UiSound.REFRESH -> renderCreamyRefresh()
          UiSound.SNOW_SHED -> renderSoftSnowPuff()
        }
      val cutoffHz =
        when (effect) {
          UiSound.TAP -> 1050.0
          UiSound.TOGGLE -> 1200.0
          UiSound.TAB_SWITCH -> 1100.0
          UiSound.SHEET_OPEN -> 1250.0
          UiSound.SHEET_CLOSE -> 1000.0
          UiSound.REFRESH -> 1350.0
          UiSound.SNOW_SHED -> 1400.0
        }
      val warm = twoPassLowPass(raw, cutoffHz)
      val samples = ShortArray(warm.size) { i -> floatToPcm16(warm[i]) }
      return encodeWav16Mono(samples)
    }

    /** Ultra-short iOS-style matte wooden/silicone "tock" (26 ms) */
    private fun renderCreamyTock(): DoubleArray {
      val durationSec = 0.026
      val count = (SAMPLE_RATE * durationSec).toInt()
      val out = DoubleArray(count)
      var phase1 = 0.0
      var phase2 = 0.0
      for (i in 0 until count) {
        val t = i.toDouble() / SAMPLE_RATE
        // Tiny organic percussive pitch settle in first 5 ms (like a soft tap on wood/silicone)
        val f1 = 265.0 + 130.0 * exp(-t * 360.0)
        phase1 += 2.0 * PI * f1 / SAMPLE_RATE
        phase2 += 2.0 * PI * (f1 * 1.98) / SAMPLE_RATE
        val env = attackRelease(t, 0.0022, durationSec) * exp(-t * 155.0)
        val body = 0.82 * sin(phase1) + 0.18 * sin(phase2) * exp(-t * 260.0)
        out[i] = body * env * 0.62
      }
      return out
    }

    /** Cozy iOS switch / segmented pill "blop" (34 ms) */
    private fun renderCreamyToggle(): DoubleArray {
      val durationSec = 0.034
      val count = (SAMPLE_RATE * durationSec).toInt()
      val out = DoubleArray(count)
      var phase1 = 0.0
      var phase2 = 0.0
      for (i in 0 until count) {
        val t = i.toDouble() / SAMPLE_RATE
        val settle = 1.0 - exp(-t * 170.0)
        val f1 = 330.0 + 125.0 * settle
        phase1 += 2.0 * PI * f1 / SAMPLE_RATE
        phase2 += 2.0 * PI * (f1 * 1.5) / SAMPLE_RATE
        val env = attackRelease(t, 0.003, durationSec) * exp(-t * 115.0)
        out[i] = (0.85 * sin(phase1) + 0.15 * sin(phase2)) * env * 0.58
      }
      return out
    }

    /** Plush muted double-felt tap for bottom tab gliding (58 ms) */
    private fun renderCreamyTab(): DoubleArray {
      val durationSec = 0.058
      val count = (SAMPLE_RATE * durationSec).toInt()
      val out = DoubleArray(count)
      for (i in 0 until count) {
        val t = i.toDouble() / SAMPLE_RATE
        val n1 = warmFeltNote(t, startSec = 0.0, freq = 329.63, decay = 85.0) // E4
        val n2 = warmFeltNote(t, startSec = 0.014, freq = 440.00, decay = 72.0) // A4
        val tail = attackRelease(t, 0.004, durationSec)
        out[i] = (n1 * 0.45 + n2 * 0.55) * tail * 0.52
      }
      return out
    }

    /** Gentle warm marimba-cushion open (85 ms) */
    private fun renderCreamyOpen(): DoubleArray {
      val durationSec = 0.085
      val count = (SAMPLE_RATE * durationSec).toInt()
      val out = DoubleArray(count)
      for (i in 0 until count) {
        val t = i.toDouble() / SAMPLE_RATE
        val n1 = warmFeltNote(t, startSec = 0.0, freq = 349.23, decay = 55.0) // F4
        val n2 = warmFeltNote(t, startSec = 0.022, freq = 440.00, decay = 48.0) // A4
        val tail = attackRelease(t, 0.005, durationSec)
        out[i] = (n1 * 0.52 + n2 * 0.56) * tail * 0.52
      }
      return out
    }

    /** Gentle downward warm settle on sheet close (68 ms) */
    private fun renderCreamyClose(): DoubleArray {
      val durationSec = 0.068
      val count = (SAMPLE_RATE * durationSec).toInt()
      val out = DoubleArray(count)
      for (i in 0 until count) {
        val t = i.toDouble() / SAMPLE_RATE
        val n1 = warmFeltNote(t, startSec = 0.0, freq = 440.00, decay = 65.0) // A4
        val n2 = warmFeltNote(t, startSec = 0.018, freq = 329.63, decay = 58.0) // E4
        val tail = attackRelease(t, 0.004, durationSec)
        out[i] = (n1 * 0.48 + n2 * 0.56) * tail * 0.50
      }
      return out
    }

    /** Soft cozy confirmation double-drop for weather refresh & city change (112 ms) */
    private fun renderCreamyRefresh(): DoubleArray {
      val durationSec = 0.112
      val count = (SAMPLE_RATE * durationSec).toInt()
      val out = DoubleArray(count)
      for (i in 0 until count) {
        val t = i.toDouble() / SAMPLE_RATE
        val n1 = warmFeltNote(t, startSec = 0.0, freq = 440.00, decay = 58.0) // A4
        val n2 = warmFeltNote(t, startSec = 0.036, freq = 523.25, decay = 42.0) // C5
        val tail = attackRelease(t, 0.005, durationSec)
        out[i] = (n1 * 0.48 + n2 * 0.58) * tail * 0.52
      }
      return out
    }

    /** Soft powdery snow pat / velvet brush without metallic bells (72 ms) */
    private fun renderSoftSnowPuff(): DoubleArray {
      val durationSec = 0.072
      val count = (SAMPLE_RATE * durationSec).toInt()
      val out = DoubleArray(count)
      val rng = Random(2026)
      var pink = 0.0
      for (i in 0 until count) {
        val t = i.toDouble() / SAMPLE_RATE
        val white = rng.nextDouble() * 2.0 - 1.0
        pink = pink * 0.86 + white * 0.14
        val brush = pink * exp(-t * 48.0) * 0.45
        val drop = warmFeltNote(t, startSec = 0.006, freq = 523.25, decay = 78.0) * 0.34
        val tail = attackRelease(t, 0.006, durationSec)
        out[i] = (brush + drop) * tail * 0.55
      }
      return out
    }

    private fun warmFeltNote(t: Double, startSec: Double, freq: Double, decay: Double): Double {
      val dt = t - startSec
      if (dt < 0.0) return 0.0
      val att = (dt / 0.006).coerceIn(0.0, 1.0)
      val smoothAtt = 0.5 - 0.5 * cos(PI * att)
      val env = smoothAtt * exp(-dt * decay)
      // Fundamental + ultra-subtle warm 2nd harmonic (no glassy high shimmer)
      val fInst = freq * (1.0 + 0.035 * exp(-dt * 280.0))
      return (0.88 * sin(2.0 * PI * fInst * dt) + 0.12 * sin(2.0 * PI * fInst * 2.0 * dt) * exp(-dt * decay * 1.8)) *
        env
    }

    private fun twoPassLowPass(samples: DoubleArray, cutoffHz: Double): DoubleArray {
      val dt = 1.0 / SAMPLE_RATE
      val rc = 1.0 / (2.0 * PI * cutoffHz)
      val alpha = dt / (rc + dt)
      val pass1 = DoubleArray(samples.size)
      var prev = 0.0
      for (i in samples.indices) {
        prev += alpha * (samples[i] - prev)
        pass1[i] = prev
      }
      val pass2 = DoubleArray(samples.size)
      var prev2 = 0.0
      for (i in pass1.indices) {
        prev2 += alpha * (pass1[i] - prev2)
        pass2[i] = prev2
      }
      return pass2
    }

    private fun attackRelease(t: Double, attackSec: Double, totalSec: Double): Double {
      val a = (t / attackSec).coerceIn(0.0, 1.0)
      val r = ((totalSec - t) / 0.010).coerceIn(0.0, 1.0)
      val sa = 0.5 - 0.5 * cos(PI * a)
      val sr = 0.5 - 0.5 * cos(PI * r)
      return sa * sr
    }

    private fun floatToPcm16(v: Double): Short {
      val clamped = v.coerceIn(-0.98, 0.98)
      return (clamped * Short.MAX_VALUE).toInt().toShort()
    }

    private fun encodeWav16Mono(samples: ShortArray): ByteArray {
      val dataSize = samples.size * 2
      val totalSize = 36 + dataSize
      val byteRate = SAMPLE_RATE * 2
      val out = ByteArrayOutputStream(44 + dataSize)
      fun writeStr(s: String) = s.forEach { out.write(it.code) }
      fun writeIntLE(v: Int) {
        out.write(v and 0xFF)
        out.write((v shr 8) and 0xFF)
        out.write((v shr 16) and 0xFF)
        out.write((v shr 24) and 0xFF)
      }
      fun writeShortLE(v: Int) {
        out.write(v and 0xFF)
        out.write((v shr 8) and 0xFF)
      }

      writeStr("RIFF")
      writeIntLE(totalSize)
      writeStr("WAVE")
      writeStr("fmt ")
      writeIntLE(16)
      writeShortLE(1) // PCM
      writeShortLE(1) // Mono
      writeIntLE(SAMPLE_RATE)
      writeIntLE(byteRate)
      writeShortLE(2) // Block align
      writeShortLE(16) // Bits per sample
      writeStr("data")
      writeIntLE(dataSize)
      samples.forEach { writeShortLE(it.toInt()) }
      return out.toByteArray()
    }
  }
}
