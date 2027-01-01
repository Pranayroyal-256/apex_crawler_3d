package com.apexcrawler.expedition3d.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Low-latency real-time native PCM audio synthesizer.
 * Features distinct engine sound models (I4 / Turbo V6 / Super V8 / Diesel Torq),
 * turbo spool whistle, tire gravel/mud/snow surface noise, NOS jet roar,
 * and crisp SFX chimes/impacts/fanfares.
 */
class EngineAudio {
    private val sampleRate = 22050
    @Volatile private var running = false
    @Volatile private var muted = false
    private var thread: Thread? = null

    @Volatile private var engineActive = false
    @Volatile private var rpmNorm = 0f
    @Volatile private var throttle = 0f
    @Volatile private var nosActive = false
    @Volatile private var pitchBase = 54f
    @Volatile private var grit = 0.55f
    @Volatile private var speedNorm = 0f
    @Volatile private var onMud = false

    // One-shot SFX queue
    @Volatile private var pendingSfx = 0 // 1=fuel, 2=biome, 3=cliff, 4=empty, 5=bump, 6=click
    private var sfxTime = 0f
    private var sfxActive = 0

    fun setEngineProfile(baseHz: Float, gritAmt: Float) {
        pitchBase = baseHz
        grit = gritAmt
    }

    fun updateState(active: Boolean, rpm: Float, gas: Boolean, nos: Boolean, spd: Float, mud: Boolean) {
        engineActive = active
        rpmNorm = rpm.coerceIn(0f, 1.3f)
        throttle = if (gas) 1f else 0f
        nosActive = nos
        speedNorm = spd.coerceIn(0f, 1f)
        onMud = mud
    }

    fun setMuted(m: Boolean) {
        muted = m
    }

    fun isMuted(): Boolean = muted

    fun playFuelPickup() { pendingSfx = 1 }
    fun playBiomeTransition() { pendingSfx = 2 }
    fun playCliffFall() { pendingSfx = 3 }
    fun playOutOfFuel() { pendingSfx = 4 }
    fun playBump() { pendingSfx = 5 }
    fun playClick() { pendingSfx = 6 }

    fun start() {
        if (running) return
        running = true
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        thread = Thread {
            val chunkSize = 512
            val pcm = ShortArray(chunkSize)
            var phase1 = 0.0
            var phase2 = 0.0
            var phaseTurbo = 0.0
            var lp = 0.0
            var lpNoise = 0.0
            var smoothRpm = 0f
            var smoothGain = 0f
            val invSr = 1.0 / sampleRate
            var sfxPhase = 0.0

            try {
                track.play()
                while (running) {
                    val req = pendingSfx
                    if (req != 0) {
                        sfxActive = req
                        sfxTime = 0f
                        sfxPhase = 0.0
                        pendingSfx = 0
                    }

                    val tgtGain = if (!muted && engineActive) (0.12f + 0.14f * throttle + if (nosActive) 0.08f else 0f) else 0f
                    for (i in 0 until chunkSize) {
                        smoothRpm += (rpmNorm - smoothRpm) * 0.0028f
                        smoothGain += (tgtGain - smoothGain) * 0.0035f

                        var sample = 0.0
                        if (smoothGain > 0.001f) {
                            val freq = (pitchBase + smoothRpm * (115f + pitchBase * 0.65f) + (if (nosActive) 34f else 0f)).toDouble()
                            phase1 += freq * invSr
                            phase2 += (freq * 1.503) * invSr
                            if (phase1 > 1.0) phase1 -= 1.0
                            if (phase2 > 1.0) phase2 -= 1.0

                            // Saw/pulse blend with soft saturation for authentic growl
                            val s1 = sin(phase1 * 2.0 * PI) + 0.55 * sin(phase1 * 4.0 * PI) + grit * 0.45 * sin(phase1 * 6.0 * PI)
                            val s2 = sin(phase2 * 2.0 * PI) * 0.35
                            val rawEng = tanh((s1 + s2) * (1.2 + grit * 0.9))

                            // Low-pass filter opens up under throttle!
                            val cutoff = 0.08 + smoothRpm * 0.18 + throttle * 0.10
                            lp += (rawEng - lp) * cutoff
                            sample += lp * smoothGain

                            // Turbo spool whistle (V6 / Diesel)
                            if (grit >= 0.52f && smoothRpm > 0.35f) {
                                val tFreq = 1250.0 + smoothRpm * 2400.0
                                phaseTurbo += tFreq * invSr
                                if (phaseTurbo > 1.0) phaseTurbo -= 1.0
                                sample += sin(phaseTurbo * 2.0 * PI) * (smoothRpm - 0.35f) * 0.032 * smoothGain * 4.0
                            }

                            // Road / mud tire rumble + NOS jet roar
                            val white = Random.nextFloat() * 2.0 - 1.0
                            val nCut = if (nosActive) 0.35 else if (onMud) 0.05 else 0.12
                            lpNoise += (white - lpNoise) * nCut
                            val roadVol = speedNorm * 0.09 + if (nosActive) 0.19 else 0.0
                            sample += lpNoise * roadVol * (if (muted) 0f else 1f)
                        }

                        // One-shot SFX mixer
                        if (sfxActive != 0 && !muted) {
                            sfxTime += invSr.toFloat()
                            when (sfxActive) {
                                1 -> { // Fuel rising chime (two-tone!)
                                    val dur = 0.34f
                                    if (sfxTime < dur) {
                                        val f = if (sfxTime < 0.11f) 587.0 else 880.0
                                        sfxPhase += f * invSr
                                        val env = (1f - sfxTime / dur) * 0.24f
                                        sample += sin(sfxPhase * 2.0 * PI) * env
                                    } else sfxActive = 0
                                }
                                2 -> { // Biome transition heroic chord!
                                    val dur = 0.58f
                                    if (sfxTime < dur) {
                                        val f = when {
                                            sfxTime < 0.14f -> 440.0
                                            sfxTime < 0.28f -> 554.37
                                            else -> 659.25
                                        }
                                        sfxPhase += f * invSr
                                        val env = (1f - sfxTime / dur) * 0.22f
                                        sample += (sin(sfxPhase * 2.0 * PI) + 0.35 * sin(sfxPhase * 4.0 * PI)) * env
                                    } else sfxActive = 0
                                }
                                3 -> { // Cliff fall descending rumble
                                    val dur = 0.55f
                                    if (sfxTime < dur) {
                                        val f = (190.0 - sfxTime * 220.0).coerceAtLeast(42.0)
                                        sfxPhase += f * invSr
                                        val env = (1f - sfxTime / dur) * 0.26f
                                        sample += tanh(sin(sfxPhase * 2.0 * PI) * 2.0) * env
                                    } else sfxActive = 0
                                }
                                4 -> { // Out of fuel stall
                                    val dur = 0.42f
                                    if (sfxTime < dur) {
                                        val f = (175.0 - sfxTime * 190.0).coerceAtLeast(50.0)
                                        sfxPhase += f * invSr
                                        val env = (1f - sfxTime / dur) * 0.20f
                                        sample += (if (sin(sfxPhase * 2.0 * PI) > 0) 0.5 else -0.5) * env
                                    } else sfxActive = 0
                                }
                                5 -> { // Boulder thud impact
                                    val dur = 0.14f
                                    if (sfxTime < dur) {
                                        val env = (1f - sfxTime / dur) * 0.28f
                                        sfxPhase += 82.0 * invSr
                                        sample += sin(sfxPhase * 2.0 * PI) * env
                                    } else sfxActive = 0
                                }
                                6 -> { // Crisp UI click tick
                                    val dur = 0.045f
                                    if (sfxTime < dur) {
                                        sfxPhase += 720.0 * invSr
                                        sample += sin(sfxPhase * 2.0 * PI) * (1f - sfxTime / dur) * 0.09f
                                    } else sfxActive = 0
                                }
                            }
                        }

                        pcm[i] = (sample.coerceIn(-0.95, 0.95) * 32000.0).toInt().toShort()
                    }
                    track.write(pcm, 0, chunkSize)
                }
            } catch (_: Throwable) {
            } finally {
                try { track.stop(); track.release() } catch (_: Throwable) {}
            }
        }.apply {
            name = "ApexEngineAudio"
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        try { thread?.join(250) } catch (_: Throwable) {}
        thread = null
    }
}
