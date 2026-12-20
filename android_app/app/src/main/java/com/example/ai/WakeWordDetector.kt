package com.example.ai

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Lightweight, 100% on-device DSP wake-word detector for "Rishi" (and accent variants like "Ri-shi", "Reeshi").
 *
 * Privacy & Resource guarantees:
 * - Zero network calls, zero external model files, < 512 KB RAM.
 * - Operates on a fixed in-memory ring buffer; discards non-wake audio immediately.
 * - Combines adaptive noise-floor gating, 2-syllable cadence ("Ri" voiced vowel + "shi" high-frequency
 *   fricative energy), duration bounds (220ms–950ms), and cooldown suppression to minimize false triggers.
 */
class WakeWordDetector(
  private val sampleRate: Int = 16000,
  private val cooldownMs: Long = 1800L
) {

  data class FrameFeatures(
    val rms: Float,
    val zcr: Float,
    val highBandRatio: Float
  )

  private var noiseFloorRms: Float = 0.008f
  private var lastTriggerTimeMs: Long = 0L

  // Rolling window of recent ~40ms frame features (max ~1.2s = 30 frames)
  private val history = ArrayDeque<FrameFeatures>(32)
  private var enrolledProfile: FloatArray? = null

  /**
   * Optional user-voice enrollment: computes a compact 4-dim acoustic signature
   * [meanRms, peakZcr, meanHighBandRatio, durationSec] from a confirmed "Rishi" utterance.
   */
  fun enrollTemplate(pcm16: ShortArray) {
    if (pcm16.size < sampleRate / 5) return
    val frames = extractFrames(pcm16, frameSize = 640)
    val active = frames.filter { it.rms > noiseFloorRms * 1.5f }
    if (active.size < 4) return
    val meanRms = active.map { it.rms }.average().toFloat()
    val peakZcr = active.maxOf { it.zcr }
    val meanHi = active.map { it.highBandRatio }.average().toFloat()
    val dur = active.size * (640f / sampleRate)
    enrolledProfile = floatArrayOf(meanRms, peakZcr, meanHi, dur)
  }

  fun reset() {
    history.clear()
  }

  /**
   * Feed a 16kHz PCM16 frame (recommended 640 samples = 40ms).
   * Returns true if "Rishi" wake phrase is detected.
   */
  fun processFrame(frame: ShortArray, nowMs: Long = System.currentTimeMillis()): Boolean {
    if (frame.isEmpty()) return false
    val feat = computeFrameFeatures(frame)

    // Slowly adapt ambient noise floor on quiet frames
    if (feat.rms < noiseFloorRms * 1.8f) {
      noiseFloorRms = (0.94f * noiseFloorRms + 0.06f * feat.rms).coerceIn(0.004f, 0.05f)
    }

    if (history.size >= 30) history.removeFirst()
    history.addLast(feat)

    if (nowMs - lastTriggerTimeMs < cooldownMs) return false
    if (history.size < 8) return false

    // Require trailing silence/drop so we evaluate a completed word rather than continuous chatter
    val tail = history.last()
    if (tail.rms > noiseFloorRms * 2.2f) return false

    val speechThreshold = (noiseFloorRms * 2.8f).coerceAtLeast(0.022f)
    val activeIndices = history.indices.filter { history.elementAt(it).rms >= speechThreshold }
    if (activeIndices.size !in 5..22) return false // ~200ms to ~880ms

    val startIdx = activeIndices.first()
    val endIdx = activeIndices.last()
    val span = endIdx - startIdx + 1
    if (span > 24) return false

    val segment = (startIdx..endIdx).map { history.elementAt(it) }
    val mid = segment.size / 2
    val firstHalf = segment.subList(0, mid.coerceAtLeast(1))
    val secondHalf = segment.subList(mid.coerceAtLeast(1), segment.size)

    // "Ri-" (voiced, lower ZCR) followed by "-shi" (fricative /sh/, higher ZCR & high-band ratio)
    val firstVoiced = firstHalf.any { it.zcr < 0.22f && it.rms >= speechThreshold }
    val secondFricative = secondHalf.any { it.zcr >= 0.16f && it.highBandRatio >= 0.28f }
    val peakRms = segment.maxOf { it.rms }

    val matched = if (enrolledProfile != null) {
      val prof = enrolledProfile!!
      val segDur = segment.size * 0.04f
      val durOk = abs(segDur - prof[3]) <= 0.35f
      val hiOk = secondHalf.maxOf { it.highBandRatio } >= prof[2] * 0.65f
      firstVoiced && secondFricative && durOk && hiOk && peakRms >= speechThreshold * 1.15f
    } else {
      firstVoiced && secondFricative && peakRms >= speechThreshold * 1.2f
    }

    if (matched) {
      lastTriggerTimeMs = nowMs
      history.clear()
      return true
    }
    return false
  }

  /** Convenience helper for unit testing a full PCM16 clip. */
  fun processAudioBuffer(pcm16: ShortArray, frameSize: Int = 640): Boolean {
    var t = 10_000L
    var idx = 0
    while (idx + frameSize <= pcm16.size) {
      val slice = pcm16.copyOfRange(idx, idx + frameSize)
      if (processFrame(slice, nowMs = t)) return true
      idx += frameSize
      t += 40L
    }
    return false
  }

  fun extractFrames(pcm16: ShortArray, frameSize: Int = 640): List<FrameFeatures> {
    val out = ArrayList<FrameFeatures>(pcm16.size / frameSize + 1)
    var idx = 0
    while (idx + frameSize <= pcm16.size) {
      out.add(computeFrameFeatures(pcm16.copyOfRange(idx, idx + frameSize)))
      idx += frameSize
    }
    return out
  }

  fun computeFrameFeatures(frame: ShortArray): FrameFeatures {
    var sumSq = 0.0
    var zeroCrossings = 0
    var diffSumSq = 0.0
    var prev = frame[0].toInt()
    for (i in frame.indices) {
      val cur = frame[i].toInt()
      val norm = cur / 32768.0
      sumSq += norm * norm
      if ((cur >= 0 && prev < 0) || (cur < 0 && prev >= 0)) {
        zeroCrossings++
      }
      val diff = (cur - prev) / 32768.0
      diffSumSq += diff * diff
      prev = cur
    }
    val rms = sqrt(sumSq / frame.size).toFloat()
    val zcr = zeroCrossings.toFloat() / frame.size
    // First-difference energy ratio approximates high-frequency (>2.5 kHz) fricative energy
    val diffRms = sqrt(diffSumSq / frame.size).toFloat()
    val highBandRatio = if (rms > 1e-5f) (diffRms / (rms * 2.0f)).coerceIn(0f, 1f) else 0f
    return FrameFeatures(rms = rms, zcr = zcr, highBandRatio = highBandRatio)
  }
}
