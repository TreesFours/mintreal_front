package com.example.mistreal_mini.util.ar

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import com.example.mistreal_mini.util.VoiceFxProcessor
import com.example.mistreal_mini.util.VoicePreset
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Wraps the existing real-time [VoiceFxProcessor] (already used for live mic
 * chunks and voice notes) as a Media3 [BaseAudioProcessor], so the same
 * pitch-shift/ring-mod/distortion presets can run inside
 * [VideoFilterBaker]'s Transformer `Effects` pipeline and land baked into a
 * recorded AR video's own audio track. Only handles 16-bit PCM — anything
 * else (and [VoicePreset.NONE]) reports [AudioFormat.NOT_SET] from
 * [onConfigure], which Media3 reads as "inactive" and skips this processor
 * entirely, leaving the audio untouched, rather than passing it through a
 * no-op here.
 */
class VoiceFxAudioProcessor(
    private val preset: VoicePreset,
    private val customPitch: Float = 1.0f
) : BaseAudioProcessor() {

    // Running absolute sample count across the whole stream, not just this
    // buffer — keeps ROBOT/ALIEN/TACTICAL's periodic modulation phase
    // continuous across buffer boundaries instead of clicking on every call.
    private var totalSamplesProcessed = 0L

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (preset == VoicePreset.NONE || inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remainingBytes = inputBuffer.remaining()
        if (remainingBytes <= 0) return

        val shortBuffer = inputBuffer.asShortBuffer()
        val length = shortBuffer.remaining()
        val input = ShortArray(length)
        shortBuffer.get(input)
        // asShortBuffer() is a derived view — reading through it never moves
        // the parent buffer's own position, so this has to be done by hand
        // to mark the input as fully consumed.
        inputBuffer.position(inputBuffer.limit())

        val processed = VoiceFxProcessor.processPcmBuffer(
            inputBuffer = input,
            length = length,
            preset = preset,
            sampleRate = inputAudioFormat.sampleRate,
            customPitch = customPitch,
            startIndex = totalSamplesProcessed
        )
        totalSamplesProcessed += length

        val output = replaceOutputBuffer(remainingBytes)
        output.order(ByteOrder.nativeOrder()).asShortBuffer().put(processed)
        // Same deal in reverse: writing through the derived short view never
        // advances output's own position, so it has to be set manually
        // before flip() for getOutput() to see the right bytes.
        output.position(remainingBytes)
        output.flip()
    }

    override fun onReset() {
        totalSamplesProcessed = 0L
    }
}
