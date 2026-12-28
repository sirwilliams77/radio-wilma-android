// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Where the analyser leaves the latest levels for the screen (the player and the screen live in one process). */
object SpectrumBus {
    const val BANDS = 15

    /** 15 levels, 0..1, from the low to the high frequencies. */
    @Volatile var bands: FloatArray = FloatArray(BANDS)
        private set

    @Volatile private var stamp = 0L

    /** False when the current stream has a format the analyser cannot read (then the screen animates the bars for decoration). */
    @Volatile var supported: Boolean = true

    fun publish(levels: FloatArray) {
        bands = levels
        stamp = System.nanoTime()
    }

    /** True when the player has delivered audio a moment ago. */
    fun isLive(): Boolean = System.nanoTime() - stamp < 400_000_000L
}

/** Tuning of the level scale. If the bars look too low or too high on real stations, change only these numbers. */
object SpectrumTuning {
    const val DB_FLOOR = -68f      // below this the bar is empty
    const val DB_CEIL = -20f       // at and above this the bar is full
    const val TILT_DB_PER_OCTAVE = 3f  // lifts the high bands, which are quieter in music
    const val F_LOW = 60f
    const val F_HIGH = 14000f
}

/**
 * Passes the sound through unchanged and, on the side, computes 15 band levels with an FFT (2048 samples, hop 1024).
 * It needs no microphone permission: it reads the decoded audio inside the player.
 */
@OptIn(UnstableApi::class)
class SpectrumProcessor : BaseAudioProcessor() {
    private val n = 2048
    private val hop = 1024
    private val mask = n - 1
    private val window = FloatArray(n) { (0.5 - 0.5 * cos(2.0 * PI * it / (n - 1))).toFloat() }
    private val cosT = FloatArray(n / 2) { cos(2.0 * PI * it / n).toFloat() }
    private val sinT = FloatArray(n / 2) { sin(2.0 * PI * it / n).toFloat() }
    private val ring = FloatArray(n)
    private val re = FloatArray(n)
    private val im = FloatArray(n)
    private var writePos = 0
    private var collected = 0
    private var since = 0
    private var channels = 2
    private var edges = IntArray(SpectrumBus.BANDS + 1)
    private var tilt = FloatArray(SpectrumBus.BANDS)

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount < 1) {
            SpectrumBus.supported = false
            return AudioFormat.NOT_SET // the processor stays inactive and the sound is not touched
        }
        SpectrumBus.supported = true
        channels = inputAudioFormat.channelCount
        buildBands(inputAudioFormat.sampleRate)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        analyse(inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN))
        out.put(inputBuffer)
        out.flip()
    }

    override fun onFlush() {
        writePos = 0
        collected = 0
        since = 0
        ring.fill(0f)
    }

    override fun onReset() {
        onFlush()
    }

    private fun buildBands(sampleRate: Int) {
        val binHz = sampleRate.toFloat() / n
        val fHigh = min(SpectrumTuning.F_HIGH, sampleRate * 0.45f)
        val ratio = fHigh / SpectrumTuning.F_LOW
        val bands = SpectrumBus.BANDS
        val e = IntArray(bands + 1)
        val t = FloatArray(bands)
        for (b in 0..bands) {
            val f = SpectrumTuning.F_LOW * ratio.pow(b.toFloat() / bands)
            e[b] = max(1, (f / binHz).roundToInt())
        }
        for (b in 0 until bands) {
            val fc = SpectrumTuning.F_LOW * ratio.pow((b + 0.5f) / bands)
            t[b] = SpectrumTuning.TILT_DB_PER_OCTAVE * (ln(fc / 500f) / ln(2f))
        }
        edges = e
        tilt = t
    }

    private fun analyse(buf: ByteBuffer) {
        val ch = channels
        val frames = buf.remaining() / (2 * ch)
        val scale = 1f / (32768f * ch)
        for (f in 0 until frames) {
            var s = 0
            for (c in 0 until ch) s += buf.short.toInt()
            ring[writePos] = s * scale
            writePos = (writePos + 1) and mask
            if (collected < n) collected++
            if (++since >= hop) {
                since = 0
                if (collected >= n) computeBands()
            }
        }
    }

    private fun computeBands() {
        for (i in 0 until n) {
            re[i] = ring[(writePos + i) and mask] * window[i]
            im[i] = 0f
        }
        fft()
        val bands = SpectrumBus.BANDS
        val out = FloatArray(bands)
        val norm = n / 4f // a full-scale sine with this window gives n/4 in its bin
        for (b in 0 until bands) {
            val start = min(edges[b], n / 2 - 1)
            val end = min(max(edges[b + 1], start + 1), n / 2)
            var peak = 0f
            for (k in start until end) {
                val p = re[k] * re[k] + im[k] * im[k]
                if (p > peak) peak = p
            }
            val db = 20f * log10(sqrt(peak) / norm + 1e-9f) + tilt[b]
            out[b] = ((db - SpectrumTuning.DB_FLOOR) / (SpectrumTuning.DB_CEIL - SpectrumTuning.DB_FLOOR)).coerceIn(0f, 1f)
        }
        SpectrumBus.publish(out)
    }

    /** In-place radix-2 FFT of re/im (length n). */
    private fun fft() {
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val half = len shr 1
            val step = n / len
            var i = 0
            while (i < n) {
                for (k in 0 until half) {
                    val wr = cosT[k * step]
                    val wi = -sinT[k * step]
                    val a = i + k
                    val b = a + half
                    val vr = re[b] * wr - im[b] * wi
                    val vi = re[b] * wi + im[b] * wr
                    re[b] = re[a] - vr
                    im[b] = im[a] - vi
                    re[a] = re[a] + vr
                    im[a] = im[a] + vi
                }
                i += len
            }
            len = len shl 1
        }
    }
}
