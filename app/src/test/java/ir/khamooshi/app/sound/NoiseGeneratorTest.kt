package ir.khamooshi.app.sound

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class NoiseGeneratorTest {
    @Test fun `every sound is audible, never clips and never breaks`() {
        SleepSoundKind.entries.forEach { kind ->
            val g = NoiseGenerator(kind, 22_050, seed = 3)
            val block = FloatArray(22_050 * 20) // 20 seconds, longer than one wave
            g.fill(block)
            assertTrue("$kind has NaN", block.none { it.isNaN() })
            assertTrue("$kind clips", block.all { abs(it) < 1f })
            val rms = sqrt(block.map { it * it }.average())
            assertTrue("$kind rms $rms", rms in 0.03..0.6)
        }
    }
}
