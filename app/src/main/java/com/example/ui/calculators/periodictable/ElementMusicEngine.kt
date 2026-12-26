package com.example.ui.calculators.periodictable

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Selectable synthesis instrument for Element Music Mode.
 */
enum class ElementInstrument(val label: String) {
    PIANO("Piano"),
    GUITAR("Guitar")
}

/**
 * Selectable musical scale mapping across the Periodic Table (C3..C6).
 */
enum class MusicalScale(val label: String, val semitoneOffsets: IntArray) {
    PENTATONIC("Pentatonic", intArrayOf(0, 2, 4, 7, 9)),
    MAJOR("Major", intArrayOf(0, 2, 4, 5, 7, 9, 11))
}

/**
 * Maps Periodic Table elements onto pleasant MIDI pitches (C3 = 48 .. C6 = 84)
 * strictly quantized to the chosen musical scale.
 */
object ElementPitchMapper {
    private const val MIN_MIDI = 48 // C3
    private const val MAX_MIDI = 84 // C6
    private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    private val pentatonicPitches: IntArray = buildScalePitches(MusicalScale.PENTATONIC)
    private val majorPitches: IntArray = buildScalePitches(MusicalScale.MAJOR)

    private fun buildScalePitches(scale: MusicalScale): IntArray {
        val result = ArrayList<Int>()
        for (midi in MIN_MIDI..MAX_MIDI) {
            if ((midi % 12) in scale.semitoneOffsets) {
                result.add(midi)
            }
        }
        return result.toIntArray()
    }

    private fun pitchesFor(scale: MusicalScale): IntArray = when (scale) {
        MusicalScale.PENTATONIC -> pentatonicPitches
        MusicalScale.MAJOR -> majorPitches
    }

    fun getMidiNote(
        element: Element,
        scale: MusicalScale = MusicalScale.PENTATONIC,
        octaveShift: Int = 0
    ): Int {
        val pitches = pitchesFor(scale)
        val effectiveCol = when (element.category) {
            "Lanthanide" -> (element.atomicNumber - 57).coerceIn(0, 14) + 2
            "Actinide" -> (element.atomicNumber - 89).coerceIn(0, 14) + 2
            else -> (element.group - 1).coerceIn(0, 17)
        }

        // Map period gently so higher periods sound brighter and lower periods warmer
        // while keeping the full 18-column row melodic left-to-right.
        val notesPerOctave = scale.semitoneOffsets.size
        val colStep = if (scale == MusicalScale.PENTATONIC) {
            // Span roughly two octaves smoothly across columns 1..18
            ((effectiveCol / 17f) * (pitches.size - 1)).roundToInt()
        } else {
            effectiveCol.coerceIn(0, pitches.lastIndex)
        }

        val periodBias = when (element.period.coerceIn(1, 7)) {
            1 -> 4
            2 -> 2
            3 -> 1
            4 -> 0
            5 -> -1
            6 -> -2
            else -> -3
        }

        val shiftSteps = octaveShift * (notesPerOctave / 2).coerceAtLeast(1)
        val targetIndex = (colStep + periodBias + shiftSteps).coerceIn(0, pitches.lastIndex)
        return pitches[targetIndex]
    }

    fun midiToFrequencyHz(midi: Int): Double {
        return 440.0 * 2.0.pow((midi - 69) / 12.0)
    }

    fun getFrequencyHz(
        element: Element,
        scale: MusicalScale = MusicalScale.PENTATONIC,
        octaveShift: Int = 0
    ): Double = midiToFrequencyHz(getMidiNote(element, scale, octaveShift))

    fun getNoteName(
        element: Element,
        scale: MusicalScale = MusicalScale.PENTATONIC,
        octaveShift: Int = 0
    ): String {
        val midi = getMidiNote(element, scale, octaveShift)
        val note = NOTE_NAMES[midi % 12]
        val octave = (midi / 12) - 1
        return "$note$octave"
    }

    fun getMidiNoteName(midi: Int): String {
        val note = NOTE_NAMES[((midi % 12) + 12) % 12]
        val octave = (midi / 12) - 1
        return "$note$octave"
    }

    fun getMidiNoteSummary(
        symbol: String,
        midi: Int,
        instrument: ElementInstrument = ElementInstrument.PIANO,
        tag: String = ""
    ): String {
        val noteName = getMidiNoteName(midi)
        val freq = midiToFrequencyHz(midi)
        val tagSuffix = if (tag.isNotBlank()) " • $tag" else ""
        return "♪ $symbol • $noteName (${String.format(Locale.US, "%.0f", freq)} Hz) • ${instrument.label}$tagSuffix"
    }

    fun getNoteSummary(
        element: Element,
        instrument: ElementInstrument = ElementInstrument.PIANO,
        scale: MusicalScale = MusicalScale.PENTATONIC,
        octaveShift: Int = 0
    ): String {
        val noteName = getNoteName(element, scale, octaveShift)
        val freq = getFrequencyHz(element, scale, octaveShift)
        val shiftLabel = when {
            octaveShift > 0 -> " [+$octaveShift]"
            octaveShift < 0 -> " [$octaveShift]"
            else -> ""
        }
        return "${element.symbol} • $noteName (${String.format(Locale.US, "%.0f", freq)} Hz) • ${instrument.label}$shiftLabel"
    }
}

/**
 * Synthesis voice contract rendered sample-by-sample on the audio thread.
 */
private interface SynthVoice {
    /** Returns the next mono sample in roughly [-1, 1]. */
    fun nextSample(): Float
    val isFinished: Boolean
}

/**
 * Warm additive-synthesis Piano voice with:
 * - Fundamental + 2nd..5th harmonics with subtle piano inharmonicity
 * - Fast ~5ms raised-cosine hammer attack + faint hammer transient
 * - Natural ~1.6s..2.2s exponential decay (slightly faster on higher pitches)
 * - Gentle one-pole low-pass warmth roll-off that softens over time
 */
private class PianoVoice(
    frequencyHz: Double,
    private val sampleRate: Int,
    velocity: Float = 0.9f,
    maxDurationSec: Double? = null
) : SynthVoice {
    private val totalSamples: Int
    private val attackSamples: Int = (sampleRate * 0.005).toInt().coerceAtLeast(1)
    private val releaseSamples: Int
    private val decayRate: Double
    private val omega: Double = 2.0 * PI * frequencyHz / sampleRate
    private val stretchB = 0.00028 // subtle real-string inharmonicity

    private var sampleIndex = 0
    private var p1 = 0.0
    private var p2 = 0.0
    private var p3 = 0.0
    private var p4 = 0.0
    private var p5 = 0.0
    private val dp1: Double
    private val dp2: Double
    private val dp3: Double
    private val dp4: Double
    private val dp5: Double
    private var lpState = 0.0
    private val gain = velocity.coerceIn(0.18f, 1.0f)

    // Tiny hammer felt thump seed
    private val hammerNoise = Random.nextDouble(-1.0, 1.0)

    init {
        // Higher notes decay slightly faster (~1.5s), bass notes sustain longer (~2.2s)
        val pitchFactor = ((frequencyHz - 130.8) / (1046.5 - 130.8)).coerceIn(0.0, 1.0)
        val naturalDurationSec = 2.25 - 0.70 * pitchFactor
        val durationSec = if (maxDurationSec != null) {
            minOf(naturalDurationSec, maxDurationSec.coerceIn(0.18, 2.5))
        } else {
            naturalDurationSec
        }
        totalSamples = (sampleRate * durationSec).toInt().coerceAtLeast(1)
        releaseSamples = (sampleRate * minOf(0.16, durationSec * 0.35)).toInt().coerceAtLeast(1)
        decayRate = 2.1 + 1.35 * pitchFactor

        dp1 = omega
        dp2 = omega * 2.0 * kotlin.math.sqrt(1.0 + stretchB * 4.0)
        dp3 = omega * 3.0 * kotlin.math.sqrt(1.0 + stretchB * 9.0)
        dp4 = omega * 4.0 * kotlin.math.sqrt(1.0 + stretchB * 16.0)
        dp5 = omega * 5.0 * kotlin.math.sqrt(1.0 + stretchB * 25.0)
    }

    override val isFinished: Boolean
        get() = sampleIndex >= totalSamples

    override fun nextSample(): Float {
        if (sampleIndex >= totalSamples) return 0f

        val t = sampleIndex.toDouble() / sampleRate

        val attack = if (sampleIndex < attackSamples) {
            0.5 * (1.0 - cos(PI * sampleIndex / attackSamples))
        } else {
            1.0
        }
        val tailRemaining = totalSamples - sampleIndex
        val release = if (tailRemaining < releaseSamples) {
            (tailRemaining.toDouble() / releaseSamples).coerceIn(0.0, 1.0)
        } else {
            1.0
        }

        // Individual partial decay rates so upper harmonics fade warmer and faster
        val e1 = exp(-t * decayRate)
        val e2 = exp(-t * decayRate * 1.55)
        val e3 = exp(-t * decayRate * 2.20)
        val e4 = exp(-t * decayRate * 3.00)
        val e5 = exp(-t * decayRate * 3.85)

        val raw =
            0.52 * e1 * sin(p1) +
                0.24 * e2 * sin(p2) +
                0.13 * e3 * sin(p3) +
                0.065 * e4 * sin(p4) +
                0.035 * e5 * sin(p5) +
                (if (sampleIndex < attackSamples * 3) hammerNoise * 0.04 * exp(-t * 280.0) else 0.0)

        p1 += dp1; p2 += dp2; p3 += dp3; p4 += dp4; p5 += dp5

        // Gentle dynamic low-pass warmth roll-off (brighter at attack, mellower on sustain)
        val alpha = (0.48 - 0.24 * (1.0 - e1)).coerceIn(0.16, 0.55)
        lpState += alpha * (raw - lpState)

        sampleIndex++
        return (lpState * attack * release * gain).toFloat()
    }
}

/**
 * Acoustic Guitar plucked-string voice using the Karplus-Strong algorithm:
 * - Short burst of warm low-pass-filtered noise into a delay line of length sampleRate / f0
 * - Weighted two-point averaging low-pass feedback loop with damping factor ~0.996
 */
private class GuitarVoice(
    frequencyHz: Double,
    sampleRate: Int,
    velocity: Float = 0.92f,
    maxDurationSec: Double? = null
) : SynthVoice {
    private val delayLine: FloatArray
    private val delayLen: Int
    private var readIndex = 0
    private var sampleIndex = 0
    private val totalSamples: Int
    private val fadeOutSamples: Int
    private val damping: Float
    private var prevDcIn = 0f
    private var prevDcOut = 0f
    private val gain = velocity.coerceIn(0.18f, 1.0f)

    init {
        val exactPeriod = (sampleRate.toDouble() / frequencyHz.coerceIn(60.0, 2200.0))
        delayLen = exactPeriod.roundToInt().coerceAtLeast(4)
        delayLine = FloatArray(delayLen)

        // Fill delay line with a warm, double-smoothed noise burst (nylon acoustic pluck)
        var smooth1 = 0f
        var smooth2 = 0f
        val pluckAlpha = 0.24f
        for (i in 0 until delayLen) {
            val white = (Random.nextFloat() * 2f) - 1f
            smooth1 += pluckAlpha * (white - smooth1)
            smooth2 += pluckAlpha * (smooth1 - smooth2)
            delayLine[i] = smooth2
        }

        // Gentle pluck-position comb filtering (~1/7 from bridge) without boosting high-end harshness
        val pickOffset = (delayLen / 7).coerceAtLeast(1)
        val copy = delayLine.copyOf()
        for (i in 0 until delayLen) {
            val other = (i + pickOffset) % delayLen
            delayLine[i] = (copy[i] - 0.22f * copy[other])
        }

        // Compensate damping slightly by pitch so bass and treble ring evenly with warm sustain
        val pitchNorm = ((frequencyHz - 130.8) / (1046.5 - 130.8)).coerceIn(0.0, 1.0)
        damping = (0.9952 - 0.0020 * pitchNorm).toFloat()
        val naturalDurationSec = 2.35 - 0.55 * pitchNorm
        val durationSec = if (maxDurationSec != null) {
            minOf(naturalDurationSec, maxDurationSec.coerceIn(0.20, 2.5))
        } else {
            naturalDurationSec
        }
        totalSamples = (sampleRate * durationSec).toInt().coerceAtLeast(1)
        fadeOutSamples = (sampleRate * minOf(0.20, durationSec * 0.35)).toInt().coerceAtLeast(1)
    }

    override val isFinished: Boolean
        get() = sampleIndex >= totalSamples

    override fun nextSample(): Float {
        if (sampleIndex >= totalSamples) return 0f

        val nextIdx = if (readIndex + 1 >= delayLen) 0 else readIndex + 1
        val current = delayLine[readIndex]
        val next = delayLine[nextIdx]

        // Balanced two-point averaging low-pass feedback loop (warm nylon Karplus-Strong)
        val filtered = (0.50f * current + 0.50f * next) * damping
        delayLine[readIndex] = filtered
        readIndex = nextIdx

        // High-pass DC blocker to keep chords crystal clean
        val dcOut = current - prevDcIn + 0.995f * prevDcOut
        prevDcIn = current
        prevDcOut = dcOut

        // Soft ~3ms attack ramp prevents pluck transient clicks
        val attackSamples = (delayLen / 2).coerceIn(32, 132)
        val attack = if (sampleIndex < attackSamples) {
            sampleIndex.toFloat() / attackSamples
        } else {
            1f
        }

        val remaining = totalSamples - sampleIndex
        val tailFade = if (remaining < fadeOutSamples) {
            remaining.toFloat() / fadeOutSamples
        } else {
            1f
        }

        sampleIndex++
        return (dcOut * attack * tailFade * gain * 1.05f)
    }
}

/**
 * Simple harmonic chime/cue voice for SMILES structural tokens (bonds, rings, ions, branches).
 */
private class StructuralCueVoice(
    private val sampleRate: Int,
    private val durationSec: Double,
    private val generator: (t: Double) -> Double
) : SynthVoice {
    private val totalSamples = (sampleRate * durationSec).toInt().coerceAtLeast(1)
    private var sampleIndex = 0

    override val isFinished: Boolean
        get() = sampleIndex >= totalSamples

    override fun nextSample(): Float {
        if (sampleIndex >= totalSamples) return 0f
        val t = sampleIndex.toDouble() / sampleRate
        val value = generator(t)
        sampleIndex++
        return value.toFloat()
    }
}

/**
 * Low-latency polyphonic streaming AudioTrack synthesizer for Element Music Mode.
 *
 * Lifecycle:
 * - Call [start] when Music Mode is enabled (or inside DisposableEffect).
 * - Call [stopAndRelease] on Dispose or when Music Mode is disabled.
 * - Up to 16 concurrent voices mix smoothly with dynamic headroom scaling and soft clipping (tanh).
 */
class PolyphonicElementSynth(
    private val sampleRate: Int = 44100,
    private val maxVoices: Int = 16
) {
    private val isRunning = AtomicBoolean(false)
    private val clearRequested = AtomicBoolean(false)
    private val pendingVoices = ConcurrentLinkedQueue<SynthVoice>()
    private var synthThread: Thread? = null
    private var audioTrack: AudioTrack? = null

    fun start() {
        if (isRunning.getAndSet(true)) return

        val thread = Thread({
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
            val chunkFrames = 256 // ~5.8ms per buffer chunk for low-latency feel
            val pcmChunk = ShortArray(chunkFrames)
            val activeVoices = ArrayList<SynthVoice>(maxVoices)
            var smoothedHeadroom = 0.42f

            val track = createStreamingTrack(chunkFrames)
            if (track == null) {
                isRunning.set(false)
                return@Thread
            }
            audioTrack = track
            runCatching { track.play() }

            try {
                while (isRunning.get()) {
                    // Clean click-free fade-out when Stop is pressed during playback
                    if (clearRequested.getAndSet(false)) {
                        pendingVoices.clear()
                        if (activeVoices.isNotEmpty()) {
                            for (i in 0 until chunkFrames) {
                                val fade = 1f - (i.toFloat() / chunkFrames)
                                var mixed = 0f
                                for (v in activeVoices) {
                                    mixed += v.nextSample()
                                }
                                val normalized = tanh((mixed * fade * smoothedHeadroom).toDouble()).toFloat()
                                pcmChunk[i] = (normalized * Short.MAX_VALUE)
                                    .toInt()
                                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                    .toShort()
                            }
                            activeVoices.clear()
                            smoothedHeadroom = 0.42f
                            runCatching { track.write(pcmChunk, 0, chunkFrames) }
                        }
                        continue
                    }

                    // Drain newly queued notes lock-free
                    while (true) {
                        val incoming = pendingVoices.poll() ?: break
                        if (activeVoices.size >= maxVoices) {
                            activeVoices.removeAt(0)
                        }
                        activeVoices.add(incoming)
                    }

                    if (activeVoices.isEmpty()) {
                        smoothedHeadroom = 0.42f
                        pcmChunk.fill(0)
                        runCatching { track.write(pcmChunk, 0, chunkFrames) }
                        continue
                    }

                    for (i in 0 until chunkFrames) {
                        val voiceCount = activeVoices.size.coerceAtLeast(1)
                        val targetHeadroom = 0.42f / (1f + 0.16f * (voiceCount - 1))
                        smoothedHeadroom += 0.02f * (targetHeadroom - smoothedHeadroom)

                        var mixed = 0f
                        var vIdx = activeVoices.lastIndex
                        while (vIdx >= 0) {
                            val voice = activeVoices[vIdx]
                            mixed += voice.nextSample()
                            if (voice.isFinished) {
                                activeVoices.removeAt(vIdx)
                            }
                            vIdx--
                        }
                        // Dynamic headroom + soft clipping so chords ring cleanly without harshness
                        val normalized = tanh((mixed * smoothedHeadroom).toDouble()).toFloat()
                        pcmChunk[i] = (normalized * Short.MAX_VALUE)
                            .toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            .toShort()
                    }

                    runCatching { track.write(pcmChunk, 0, chunkFrames) }
                }
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.stop()
                    track.release()
                }
                if (audioTrack === track) {
                    audioTrack = null
                }
            }
        }, "ElementMusicSynthThread").apply {
            isDaemon = true
        }

        synthThread = thread
        thread.start()
    }

    fun stopAndRelease() {
        if (!isRunning.getAndSet(false)) return
        pendingVoices.clear()
        runCatching { synthThread?.join(350L) }
        synthThread = null
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
    }

    /**
     * Immediately drops queued notes and smoothly fades out any ringing voices.
     */
    fun silenceAll() {
        pendingVoices.clear()
        clearRequested.set(true)
    }

    /**
     * Plays a single MIDI pitch on the active [instrument] with expressive [velocity] and [sustainMs].
     */
    fun triggerMidiNote(
        midi: Int,
        instrument: ElementInstrument,
        velocity: Float,
        sustainMs: Long? = null
    ) {
        if (!isRunning.get()) return
        val freq = ElementPitchMapper.midiToFrequencyHz(midi)
        val durationSec = sustainMs?.let { (it / 1000.0).coerceIn(0.22, 2.2) }
        val voice = when (instrument) {
            ElementInstrument.PIANO -> PianoVoice(freq, sampleRate, velocity = velocity, maxDurationSec = durationSec)
            ElementInstrument.GUITAR -> GuitarVoice(freq, sampleRate, velocity = velocity, maxDurationSec = durationSec)
        }
        pendingVoices.offer(voice)
    }

    fun triggerElement(
        element: Element,
        instrument: ElementInstrument,
        scale: MusicalScale,
        octaveShift: Int = 0
    ) {
        if (!isRunning.get()) {
            // Safe fallback if triggered from ElementDetailSheet outside Music Mode
            ElementPreviewPlayer.playOneShot(element, instrument, scale, octaveShift)
            return
        }
        val freq = ElementPitchMapper.getFrequencyHz(element, scale, octaveShift)
        val voice = when (instrument) {
            ElementInstrument.PIANO -> PianoVoice(freq, sampleRate, velocity = 0.92f)
            ElementInstrument.GUITAR -> GuitarVoice(freq, sampleRate, velocity = 0.95f)
        }
        pendingVoices.offer(voice)
    }

    fun triggerBondChord(bondToken: String, octaveShift: Int = 0) {
        if (!isRunning.get()) return
        val baseHz = 329.63 * 2.0.pow((octaveShift.coerceIn(-2, 4) * 3) / 12.0) // E4
        val isTriple = bondToken == "#"
        pendingVoices.offer(
            StructuralCueVoice(sampleRate, 0.22) { t ->
                val env = exp(-t * 11.5)
                val punch = sin(2.0 * PI * (baseHz * 0.5) * t) * exp(-t * 32.0) * 0.30
                val root = sin(2.0 * PI * baseHz * t) * 0.38
                val fifth = sin(2.0 * PI * (baseHz * 1.4983) * t) * 0.26
                val extra = if (isTriple) {
                    sin(2.0 * PI * (baseHz * 1.2599) * t) * 0.22 +
                        sin(2.0 * PI * (baseHz * 2.0) * t) * 0.16
                } else {
                    0.0
                }
                (punch + root + fifth + extra) * env
            }
        )
    }

    fun triggerRingClosure(ringNumber: Int = 1) {
        if (!isRunning.get()) return
        val targetBassHz = 65.41 + (ringNumber.coerceIn(1, 9) - 1) * 6.0
        pendingVoices.offer(
            StructuralCueVoice(sampleRate, 0.24) { t ->
                val instFreq = targetBassHz + 95.0 * exp(-t * 26.0)
                val subEnv = exp(-t * 9.0)
                val fund = sin(2.0 * PI * instFreq * t) * 0.72
                val second = sin(2.0 * PI * (targetBassHz * 2.0) * t) * exp(-t * 14.0) * 0.22
                (fund + second) * subEnv
            }
        )
    }

    fun triggerIonChime(token: String) {
        if (!isRunning.get()) return
        val baseChimeHz = when (token) {
            "+" -> 1567.98 // G6
            "-" -> 1318.51 // E6
            "[" -> 1174.66 // D6
            else -> 1760.0 // A6
        }
        pendingVoices.offer(
            StructuralCueVoice(sampleRate, 0.20) { t ->
                val env = exp(-t * 15.0)
                val shimmer = 0.52 * sin(2.0 * PI * baseChimeHz * t) +
                    0.28 * sin(2.0 * PI * (baseChimeHz * 1.5) * t) +
                    0.18 * sin(2.0 * PI * (baseChimeHz * 2.0) * t)
                shimmer * env * 0.58
            }
        )
    }

    fun triggerBranchShift(isOpening: Boolean, octaveShift: Int) {
        if (!isRunning.get()) return
        val startHz = (440.0 * 2.0.pow((octaveShift.coerceIn(-2, 4) * 2) / 12.0)).coerceIn(220.0, 1400.0)
        val endHz = if (isOpening) startHz * 1.25 else startHz * 0.80
        pendingVoices.offer(
            StructuralCueVoice(sampleRate, 0.14) { t ->
                val progress = (t / 0.14).coerceIn(0.0, 1.0)
                val freq = startHz + (endHz - startHz) * progress
                sin(2.0 * PI * freq * t) * exp(-t * 18.0) * 0.45
            }
        )
    }

    private fun createStreamingTrack(chunkFrames: Int): AudioTrack? = runCatching {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(chunkFrames * 4)
        val bufferBytes = maxOf(minBuf, chunkFrames * 2 * 4)

        val builder = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }
        builder.build()
    }.getOrNull()
}

/**
 * Lightweight one-shot preview helper used when previewing an element sound
 * from the ElementDetailSheet while continuous Music Mode is turned off.
 */
object ElementPreviewPlayer {
    private const val SAMPLE_RATE = 44100
    private val previewScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun playOneShot(
        element: Element,
        instrument: ElementInstrument = ElementInstrument.PIANO,
        scale: MusicalScale = MusicalScale.PENTATONIC,
        octaveShift: Int = 0
    ) {
        previewScope.launch {
            runCatching {
                val freq = ElementPitchMapper.getFrequencyHz(element, scale, octaveShift)
                val voice: SynthVoice = when (instrument) {
                    ElementInstrument.PIANO -> PianoVoice(freq, SAMPLE_RATE, velocity = 0.9f)
                    ElementInstrument.GUITAR -> GuitarVoice(freq, SAMPLE_RATE, velocity = 0.92f)
                }
                val durationMs = 1350
                val numSamples = (SAMPLE_RATE * durationMs) / 1000
                val pcmBuffer = ShortArray(numSamples)
                for (i in 0 until numSamples) {
                    val s = tanh((voice.nextSample() * 0.55f).toDouble())
                    pcmBuffer[i] = (s * Short.MAX_VALUE)
                        .toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcmBuffer.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(pcmBuffer, 0, pcmBuffer.size)
                track.play()
                delay(durationMs.toLong() + 60L)
                runCatching {
                    track.stop()
                    track.release()
                }
            }
        }
    }
}
