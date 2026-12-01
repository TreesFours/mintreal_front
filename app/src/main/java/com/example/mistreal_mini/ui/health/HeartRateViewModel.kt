package com.example.mistreal_mini.ui.health

import androidx.camera.core.ImageProxy
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.sqrt

enum class HeartRateState { IDLE, MEASURING, RESULT, LOW_SIGNAL }

/**
 * Camera + flash heart-rate reader (photoplethysmography) — a fingertip
 * pressed over the rear camera lens and its flash acts as a crude pulse
 * oximeter: blood volume changes with every heartbeat subtly change how
 * much of the flash's light reaches the lens through the fingertip, which
 * shows up as a periodic ripple in the frame's average brightness. This is
 * a well-established hobbyist/consumer technique, not a novel claim — and
 * explicitly not a medical device; the UI must say so.
 *
 * V1 is deliberately a batch measurement, not a live/streaming pulse
 * trace: collect raw luma samples for a fixed window, then run peak
 * detection once over the whole buffer at the end. Far simpler to get
 * right than incremental real-time peak detection, at the cost of the
 * result only appearing once the window completes rather than ticking
 * live — a reasonable v1 trade, not a technical limitation of the method
 * itself.
 */
@HiltViewModel
class HeartRateViewModel @Inject constructor() : ViewModel() {

    companion object {
        const val MEASUREMENT_DURATION_MS = 15_000L
        // Human max resting+exercise heart rate is well under 220bpm; 220bpm
        // = one beat every ~273ms, so anything closer together than this is
        // noise, not a second real beat — the refractory window peak
        // detection enforces below.
        private const val MIN_PEAK_INTERVAL_MS = 280L
        // A real fingertip-over-flash signal has real brightness variation;
        // a flat/near-flat signal means the finger isn't actually covering
        // the lens+flash, not a valid (if noisy) reading.
        private const val MIN_SIGNAL_STD_DEV = 1.5
    }

    private val _state = mutableStateOf(HeartRateState.IDLE)
    val state get() = _state.value

    private val _elapsedMs = mutableStateOf(0L)
    val elapsedMs get() = _elapsedMs.value

    private val _resultBpm = mutableStateOf<Int?>(null)
    val resultBpm get() = _resultBpm.value

    private val samples = mutableListOf<Pair<Long, Double>>() // (elapsedMs, avgLuma)
    private var measurementStartMs = 0L
    private var measuring = false

    fun startMeasurement() {
        samples.clear()
        measurementStartMs = System.currentTimeMillis()
        measuring = true
        _state.value = HeartRateState.MEASURING
        _elapsedMs.value = 0L
        _resultBpm.value = null

        viewModelScope.launch {
            while (measuring) {
                val elapsed = System.currentTimeMillis() - measurementStartMs
                _elapsedMs.value = elapsed
                if (elapsed >= MEASUREMENT_DURATION_MS) {
                    measuring = false
                    finishMeasurement()
                }
                kotlinx.coroutines.delay(100)
            }
        }
    }

    fun cancelMeasurement() {
        measuring = false
        _state.value = HeartRateState.IDLE
        samples.clear()
    }

    /** Called from the ImageAnalysis.Analyzer on its own executor thread — never touch Compose state directly here. */
    fun onFrame(imageProxy: ImageProxy) {
        if (measuring) {
            val luma = averageLuma(imageProxy)
            val elapsed = System.currentTimeMillis() - measurementStartMs
            synchronized(samples) { samples.add(elapsed to luma) }
        }
        imageProxy.close()
    }

    private fun averageLuma(imageProxy: ImageProxy): Double {
        // Plane 0 of YUV_420_888 is the Y (luma) plane — exactly the
        // brightness signal this needs, no color conversion required.
        val buffer = imageProxy.planes[0].buffer
        val data = ByteArray(buffer.remaining())
        buffer.get(data)
        var sum = 0L
        // Sampling every 4th byte is plenty for a signal this slow-changing
        // (heartbeats, not fine detail) and keeps this cheap enough to run
        // on every analyzed frame without falling behind.
        var count = 0
        var i = 0
        while (i < data.size) {
            sum += data[i].toInt() and 0xFF
            count++
            i += 4
        }
        return if (count > 0) sum.toDouble() / count else 0.0
    }

    private fun finishMeasurement() {
        val snapshot = synchronized(samples) { samples.toList() }
        if (snapshot.size < 30) {
            // Not enough frames captured at all — camera likely never
            // started properly; treat the same as a bad signal rather
            // than crashing on an empty/tiny buffer.
            _state.value = HeartRateState.LOW_SIGNAL
            return
        }

        val values = snapshot.map { it.second }
        val mean = values.average()
        val stdDev = sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)

        if (stdDev < MIN_SIGNAL_STD_DEV) {
            _state.value = HeartRateState.LOW_SIGNAL
            return
        }

        // Light smoothing (simple moving average) to suppress single-frame
        // sensor noise before peak-picking, without flattening the real
        // once-per-heartbeat ripple this is actually looking for.
        val windowSize = 5
        val smoothed = snapshot.mapIndexed { idx, (t, _) ->
            val lo = maxOf(0, idx - windowSize / 2)
            val hi = minOf(snapshot.size - 1, idx + windowSize / 2)
            val avg = (lo..hi).sumOf { values[it] } / (hi - lo + 1)
            t to avg
        }

        val peaks = mutableListOf<Long>()
        var lastPeakTime = Long.MIN_VALUE
        for (idx in 2 until smoothed.size - 2) {
            val (t, v) = smoothed[idx]
            val isLocalMax = v > smoothed[idx - 1].second && v > smoothed[idx - 2].second &&
                v > smoothed[idx + 1].second && v > smoothed[idx + 2].second
            val aboveThreshold = v > mean
            if (isLocalMax && aboveThreshold && (t - lastPeakTime) >= MIN_PEAK_INTERVAL_MS) {
                peaks.add(t)
                lastPeakTime = t
            }
        }

        if (peaks.size < 3) {
            _state.value = HeartRateState.LOW_SIGNAL
            return
        }

        val intervals = peaks.zipWithNext { a, b -> b - a }
        val avgIntervalMs = intervals.average()
        val bpm = (60_000.0 / avgIntervalMs).toInt()

        // Sanity bound — a genuinely broken signal can still produce a
        // "peak pattern" that maths out to something physiologically
        // impossible; better to call that a bad reading than show 240bpm.
        if (bpm < 35 || bpm > 220) {
            _state.value = HeartRateState.LOW_SIGNAL
            return
        }

        _resultBpm.value = bpm
        _state.value = HeartRateState.RESULT
    }

    fun reset() {
        _state.value = HeartRateState.IDLE
        _resultBpm.value = null
        samples.clear()
    }
}
