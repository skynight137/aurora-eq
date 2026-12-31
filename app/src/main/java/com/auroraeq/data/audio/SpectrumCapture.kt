package com.auroraeq.app.data.audio

import android.media.audiofx.Visualizer
import com.auroraeq.app.util.AppLog

private const val TAG = "SpectrumCapture"

/**
 * FFT captures from the output mix (audio session 0) via [Visualizer] — the same session Aurora's
 * DynamicsProcessing attaches to. Requires RECORD_AUDIO (runtime) + MODIFY_AUDIO_SETTINGS. Session
 * 0 data availability is device/OEM dependent; silent captures are reported as-is through [onFft]
 * so the caller can show "no signal" instead of pretending to adapt.
 */
class SpectrumCapture(private val onFft: (fft: ByteArray, samplingRateMilliHz: Int) -> Unit) {

    private var visualizer: Visualizer? = null

    /** Starts capture; false when the platform refuses (no permission / no session 0 access). */
    fun start(): Boolean {
        stop()
        return runCatching {
                val viz = Visualizer(0)
                viz.captureSize = Visualizer.getCaptureSizeRange()[1]
                viz.setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            visualizer: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int,
                        ) = Unit

                        override fun onFftDataCapture(
                            visualizer: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int,
                        ) {
                            if (fft != null) onFft(fft, samplingRate)
                        }
                    },
                    Visualizer.getMaxCaptureRate() / 2,
                    false,
                    true,
                )
                viz.enabled = true
                visualizer = viz
                AppLog.i(TAG, "Visualizer session 0 started, captureSize=${viz.captureSize}")
                true
            }
            .onFailure { AppLog.w(TAG, "Visualizer session 0 unavailable", it) }
            .getOrDefault(false)
    }

    fun stop() {
        visualizer?.let {
            runCatching {
                it.enabled = false
                it.release()
            }
        }
        visualizer = null
    }
}
