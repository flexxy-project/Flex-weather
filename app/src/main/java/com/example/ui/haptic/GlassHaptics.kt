package com.example.ui.haptic

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.staticCompositionLocalOf

enum class UiHaptic {
  TAP,
  TOGGLE,
  TAB_SWITCH,
  SHEET_OPEN,
  SHEET_CLOSE,
  REFRESH,
  SNOW_SHED,
  WEATHER_RAIN,
  WEATHER_STORM,
  WEATHER_FROST,
  WEATHER_CLEAR,
}

val LocalPlayUiHaptic = staticCompositionLocalOf<(UiHaptic) -> Unit> { {} }

/**
 * Provides crisp, ultra-brief iOS-style tactile micro-feedback using Android's Vibrator
 * composition primitives (API 30+) with tuned waveform/one-shot fallbacks on older APIs.
 */
class GlassHapticPlayer(context: Context) {

  private val isRobolectric =
    Build.FINGERPRINT.contains("robolectric", ignoreCase = true) ||
      Build.MODEL.contains("robolectric", ignoreCase = true)

  private val vibrator: Vibrator? =
    if (isRobolectric) {
      null
    } else {
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
          @Suppress("DEPRECATION")
          context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
      }.getOrNull()
    }

  private var lastPlayedAtMs: Long = 0L
  private var lastPlayedEffect: UiHaptic? = null

  fun play(effect: UiHaptic, enabled: Boolean = true) {
    if (!enabled) return
    if (isRobolectric) return
    val vib = vibrator ?: return
    if (!vib.hasVibrator()) return

    val now = SystemClock.elapsedRealtime()
    if (lastPlayedEffect == effect && now - lastPlayedAtMs < 40L) return
    lastPlayedEffect = effect
    lastPlayedAtMs = now

    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val vibration = buildVibrationEffect(vib, effect) ?: return@runCatching
        vib.vibrate(vibration)
      } else {
        @Suppress("DEPRECATION")
        vib.vibrate(if (effect == UiHaptic.SNOW_SHED) 6L else 10L)
      }
    }
  }

  fun scheduleSnowShed(enabled: Boolean = true) {
    if (!enabled) return
    // Immediate barely-noticeable single soft pulse on tap-to-clear snow
    play(UiHaptic.SNOW_SHED, enabled = true)
  }

  fun release() = Unit

  private fun buildVibrationEffect(vib: Vibrator, effect: UiHaptic): VibrationEffect? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val composed = tryBuildComposition(vib, effect)
      if (composed != null) return composed
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val hasAmp = vib.hasAmplitudeControl()
      return when (effect) {
        UiHaptic.TAP ->
          VibrationEffect.createOneShot(9L, if (hasAmp) 42 else VibrationEffect.DEFAULT_AMPLITUDE)
        UiHaptic.TOGGLE ->
          VibrationEffect.createOneShot(12L, if (hasAmp) 68 else VibrationEffect.DEFAULT_AMPLITUDE)
        UiHaptic.TAB_SWITCH ->
          VibrationEffect.createOneShot(11L, if (hasAmp) 55 else VibrationEffect.DEFAULT_AMPLITUDE)
        UiHaptic.SHEET_OPEN ->
          VibrationEffect.createOneShot(14L, if (hasAmp) 60 else VibrationEffect.DEFAULT_AMPLITUDE)
        UiHaptic.SHEET_CLOSE ->
          VibrationEffect.createOneShot(9L, if (hasAmp) 38 else VibrationEffect.DEFAULT_AMPLITUDE)
        UiHaptic.REFRESH ->
          if (hasAmp) {
            VibrationEffect.createWaveform(longArrayOf(0, 10, 44, 12), intArrayOf(0, 48, 0, 74), -1)
          } else {
            VibrationEffect.createOneShot(12L, VibrationEffect.DEFAULT_AMPLITUDE)
          }
        UiHaptic.SNOW_SHED ->
          VibrationEffect.createOneShot(
            6L,
            if (hasAmp) 26 else VibrationEffect.DEFAULT_AMPLITUDE,
          )
        UiHaptic.WEATHER_RAIN ->
          if (hasAmp) {
            VibrationEffect.createWaveform(
              longArrayOf(0, 8, 32, 7, 36, 8),
              intArrayOf(0, 44, 0, 30, 0, 40),
              -1,
            )
          } else {
            VibrationEffect.createOneShot(10L, VibrationEffect.DEFAULT_AMPLITUDE)
          }
        UiHaptic.WEATHER_STORM ->
          if (hasAmp) {
            VibrationEffect.createWaveform(
              longArrayOf(0, 18, 50, 24),
              intArrayOf(0, 96, 0, 68),
              -1,
            )
          } else {
            VibrationEffect.createOneShot(22L, VibrationEffect.DEFAULT_AMPLITUDE)
          }
        UiHaptic.WEATHER_FROST ->
          VibrationEffect.createOneShot(8L, if (hasAmp) 36 else VibrationEffect.DEFAULT_AMPLITUDE)
        UiHaptic.WEATHER_CLEAR ->
          VibrationEffect.createOneShot(10L, if (hasAmp) 48 else VibrationEffect.DEFAULT_AMPLITUDE)
      }
    }

    return null
  }

  private fun tryBuildComposition(vib: Vibrator, effect: UiHaptic): VibrationEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    val lowTick = VibrationEffect.Composition.PRIMITIVE_LOW_TICK
    val tick = VibrationEffect.Composition.PRIMITIVE_TICK
    val click = VibrationEffect.Composition.PRIMITIVE_CLICK
    val thud =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        VibrationEffect.Composition.PRIMITIVE_THUD
      } else {
        click
      }

    fun supports(vararg primitives: Int): Boolean =
      vib.areAllPrimitivesSupported(*primitives)

    return when (effect) {
      UiHaptic.TAP ->
        if (supports(lowTick)) {
          VibrationEffect.startComposition().addPrimitive(lowTick, 0.36f).compose()
        } else null

      UiHaptic.TOGGLE ->
        if (supports(tick)) {
          VibrationEffect.startComposition().addPrimitive(tick, 0.56f).compose()
        } else null

      UiHaptic.TAB_SWITCH ->
        if (supports(lowTick)) {
          VibrationEffect.startComposition().addPrimitive(lowTick, 0.48f).compose()
        } else null

      UiHaptic.SHEET_OPEN ->
        if (supports(lowTick, tick)) {
          VibrationEffect.startComposition()
            .addPrimitive(lowTick, 0.32f)
            .addPrimitive(tick, 0.44f, 24)
            .compose()
        } else null

      UiHaptic.SHEET_CLOSE ->
        if (supports(lowTick)) {
          VibrationEffect.startComposition().addPrimitive(lowTick, 0.28f).compose()
        } else null

      UiHaptic.REFRESH ->
        if (supports(lowTick, tick)) {
          VibrationEffect.startComposition()
            .addPrimitive(lowTick, 0.38f)
            .addPrimitive(tick, 0.58f, 42)
            .compose()
        } else null

      UiHaptic.SNOW_SHED ->
        if (supports(lowTick)) {
          VibrationEffect.startComposition()
            .addPrimitive(lowTick, 0.20f)
            .compose()
        } else null

      UiHaptic.WEATHER_RAIN ->
        if (supports(lowTick)) {
          VibrationEffect.startComposition()
            .addPrimitive(lowTick, 0.30f)
            .addPrimitive(lowTick, 0.22f, 32)
            .addPrimitive(lowTick, 0.28f, 36)
            .compose()
        } else null

      UiHaptic.WEATHER_STORM ->
        if (supports(thud, lowTick)) {
          VibrationEffect.startComposition()
            .addPrimitive(thud, 0.65f)
            .addPrimitive(lowTick, 0.42f, 54)
            .compose()
        } else null

      UiHaptic.WEATHER_FROST ->
        if (supports(tick)) {
          VibrationEffect.startComposition().addPrimitive(tick, 0.28f).compose()
        } else null

      UiHaptic.WEATHER_CLEAR ->
        if (supports(lowTick)) {
          VibrationEffect.startComposition().addPrimitive(lowTick, 0.40f).compose()
        } else null
    }
  }
}
