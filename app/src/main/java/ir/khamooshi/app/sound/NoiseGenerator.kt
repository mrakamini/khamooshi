package ir.khamooshi.app.sound

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.random.Random

/** The calm sounds the app can play. All are made in code, so nothing is recorded or downloaded. */
enum class SleepSoundKind(val label: String) {
    RAIN("باران"),
    WAVES("موج دریا"),
    WATERFALL("آبشار"),
}

/**
 * Makes an endless calm sound, a block at a time. Pure Kotlin, so it is unit-tested.
 * Output samples are in -1..1.
 */
class NoiseGenerator(private val kind: SleepSoundKind, private val sampleRate: Int, seed: Int = 1) {
    private val random = Random(seed)

    // Pink noise filter state (Paul Kellet's economy filter).
    private var b0 = 0f; private var b1 = 0f; private var b2 = 0f
    // Brown noise state.
    private var brown = 0f
    // Rain: low-passed hiss, drop envelope and drop tone.
    private var lowHiss = 0f
    private var dropEnv = 0f
    private var dropTone = 0f
    private val dropDecay = Math.pow(0.001, 1.0 / (0.025 * sampleRate)).toFloat() // ~25 ms drops
    private val dropChance = 14f / sampleRate
    // Waves: position in the current wave and its length.
    private var wavePos = 0
    private var waveLen = nextWaveLength()

    private fun white() = random.nextFloat() * 2f - 1f

    private fun pink(w: Float): Float {
        b0 = 0.99765f * b0 + w * 0.0990460f
        b1 = 0.96300f * b1 + w * 0.2965164f
        b2 = 0.57000f * b2 + w * 1.0526913f
        return (b0 + b1 + b2 + w * 0.1848f) * 0.18f
    }

    private fun brown(w: Float): Float {
        brown = (brown + 0.02f * w) / 1.02f
        return brown * 3.2f
    }

    private fun nextWaveLength() = ((7f + random.nextFloat() * 5f) * sampleRate).toInt()

    fun next(): Float {
        val w = white()
        val x = when (kind) {
            SleepSoundKind.WATERFALL -> pink(w)
            SleepSoundKind.RAIN -> {
                val p = pink(w)
                lowHiss += 0.08f * (p - lowHiss)
                dropEnv *= dropDecay
                if (random.nextFloat() < dropChance) dropEnv += 0.15f + random.nextFloat() * 0.35f
                dropTone += 0.35f * (white() - dropTone)
                (p - lowHiss) * 0.9f + lowHiss * 0.5f + dropEnv * dropTone
            }
            SleepSoundKind.WAVES -> {
                if (++wavePos >= waveLen) { wavePos = 0; waveLen = nextWaveLength() }
                val phase = wavePos.toFloat() / waveLen
                val swell = (0.5f - 0.5f * cos(2f * PI.toFloat() * phase))
                val env = 0.2f + 0.8f * swell * swell
                brown(w) * env + pink(white()) * 0.25f * swell * swell * swell
            }
        }
        // Soft limit so loud moments never clip harshly.
        return x / (1f + abs(x))
    }

    fun fill(block: FloatArray) {
        for (i in block.indices) block[i] = next()
    }
}
