package xyz.blanchot.vectorx.kernel;

import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import xyz.blanchot.vectorx.kernel.scalar.ScalarPerlinNoiseKernels;
import xyz.blanchot.vectorx.kernel.simd.SimdPerlinNoiseKernels;
import xyz.blanchot.vectorx.selftest.PerlinNoiseSelfTest;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// No Mixin here, so ImprovedNoise is unmodified.
class PerlinNoiseDifferentialTest {

    private static final PerlinNoiseKernels[] BACKENDS = {ScalarPerlinNoiseKernels.INSTANCE, SimdPerlinNoiseKernels.INSTANCE};

    private static final double[] FREQUENCIES = {1.0 / 32768.0, 0.0005, 0.03, 0.125, 0.4, 1.0, 85.5515};

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 4, 5, 7, 8, 9, 15, 16, 17, 31, 32, 33, 49, 96, 384})
    void matchesVanilla(int size) {
        Random random = new Random(size);
        for (int round = 0; round < 30; round++) {
            for (double frequency : FREQUENCIES) {
                // BlendedNoise uses 1 to 8 times the y scale, the others are rounding edge cases
                for (double smearY : new double[]{0.0, frequency, frequency * 8.0, 0.1, 1.0E-3}) {
                    compareWithVanilla(random, size, frequency, smearY);
                }
            }
        }
    }

    // On cell borders, and with y = 0 which vanilla smears differently from negative ones.
    @Test
    void matchesVanillaOnIntegers() {
        Random random = new Random(5);
        for (int round = 0; round < 200; round++) {
            ImprovedNoise noise = new ImprovedNoise(new LegacyRandomSource(random.nextLong()));
            PerlinColumn column = new PerlinColumn(49);
            for (int i = 0; i < 49; i++) {
                column.setY(i, i - 24 - noise.yo * (round & 1));
            }
            compareWithVanilla(random, noise, column, random.nextInt(-300, 300) - noise.xo, random.nextInt(-300, 300) - noise.zo, 1.0, round % 3 * 0.25);
        }
    }

    @Test
    void refusesCoordinatesThatVanillaWouldWrap() {
        PerlinColumn column = new PerlinColumn(2);
        for (double y : new double[]{1 << 24, -(1 << 24), Double.NaN, Double.POSITIVE_INFINITY}) {
            column.setY(0, y);
            column.setY(1, 5.0);
            assertFalse(column.setOctave(0.0, 0.0, 1.0, 0.0, 0.0));
        }
        column.setY(0, 1 << 24);
        column.setY(1, 5.0);
        assertTrue(column.setOctave(0.0, 0.0, 0.25, 0.0, 0.0));
        column.setY(0, 5.0);
        column.setY(1, 5.0);
        assertTrue(column.setOctave(0.0, 0.0, 1.0, 0.0, 0.0));
    }

    @Test
    void selfTestPasses() {
        PerlinNoiseSelfTest.Result result = PerlinNoiseSelfTest.run(ScalarPerlinNoiseKernels.INSTANCE, SimdPerlinNoiseKernels.INSTANCE);
        assertTrue(result.passed(), result.failureDescription());
    }

    @Test
    void shortOrNullArgumentsThrowIdenticallyOnBothBackends() {
        PerlinColumn column = new PerlinColumn(9);
        PerlinHashes hashes = new PerlinHashes(new byte[256]);
        for (PerlinNoiseKernels kernels : BACKENDS) {
            double[] tooShort = new double[column.paddedSize() - 1];
            assertThrows(IndexOutOfBoundsException.class, () -> kernels.addNoise(tooShort, hashes, column, 1.0, 1.0));
            assertArrayEquals(new double[tooShort.length], tooShort);
            double[] values = new double[column.paddedSize()];
            assertThrows(NullPointerException.class, () -> kernels.addNoise(null, hashes, column, 1.0, 1.0));
            assertThrows(NullPointerException.class, () -> kernels.addNoise(values, null, column, 1.0, 1.0));
            assertThrows(NullPointerException.class, () -> kernels.addNoise(values, hashes, null, 1.0, 1.0));
        }
    }

    private static void compareWithVanilla(Random random, int size, double frequency, double smearY) {
        ImprovedNoise noise = new ImprovedNoise(new LegacyRandomSource(random.nextLong()));
        PerlinColumn column = new PerlinColumn(size);
        double minY = random.nextInt(-200, 200);
        double step = random.nextInt(1, 9);
        for (int i = 0; i < size; i++) {
            column.setY(i, minY + i * step);
        }
        compareWithVanilla(random, noise, column, random.nextDouble(-1.0E7, 1.0E7), random.nextDouble(-1.0E7, 1.0E7), frequency, smearY);
    }

    @SuppressWarnings("deprecation")
    private static void compareWithVanilla(Random random, ImprovedNoise noise, PerlinColumn column, double x, double z, double frequency, double smearY) {
        double amplitude = random.nextDouble(-2.0, 2.0);
        double factor = random.nextDouble();
        double[] start = random.doubles(column.paddedSize(), -1.0, 1.0).toArray();
        assertTrue(column.setOctave(x + noise.xo, z + noise.zo, frequency, noise.yo, smearY));
        for (PerlinNoiseKernels kernels : BACKENDS) {
            double[] values = start.clone();
            kernels.addNoise(values, new PerlinHashes(noise.p), column, amplitude, factor);
            for (int i = 0; i < column.size(); i++) {
                double y = column.y()[i] * frequency;
                double expected = start[i] + amplitude * noise.noise(x, y, z, smearY, y) * factor;
                int index = i;
                assertEquals(Double.doubleToRawLongBits(expected), Double.doubleToRawLongBits(values[i]),
                        () -> kernels.getClass().getSimpleName() + " at " + x + " " + y + " " + z + " smearY=" + smearY + " index=" + index);
            }
        }
    }
}
