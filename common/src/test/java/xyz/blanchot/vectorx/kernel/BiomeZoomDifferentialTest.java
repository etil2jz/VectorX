package xyz.blanchot.vectorx.kernel;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import xyz.blanchot.vectorx.kernel.scalar.ScalarBiomeZoomKernels;
import xyz.blanchot.vectorx.kernel.simd.SimdBiomeZoomKernels;
import xyz.blanchot.vectorx.selftest.BiomeZoomSelfTest;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Compares both backends with a transliteration of {@code CachedChunkBiomeResolver.getBiome}. */
class BiomeZoomDifferentialTest {

    private static final BiomeZoomKernels[] BACKENDS = {ScalarBiomeZoomKernels.INSTANCE, SimdBiomeZoomKernels.INSTANCE};

    /** The fewer steps, the more corners at the same distance, or that only differ by how the sum is rounded. */
    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 8, 64, 1024})
    void matchesVanilla(int steps) {
        Random random = new Random(steps);
        long[] output = new long[BiomeZoomKernels.OUTPUT_LENGTH];
        for (int round = 0; round < 5000; round++) {
            double[] offsets = new double[BiomeZoomKernels.OFFSETS_LENGTH];
            for (int i = 0; i < offsets.length; i++) {
                // BiomeManager.getFiddle, with fewer possible values.
                offsets[i] = (random.nextInt(steps) / (double) steps - 0.5) * 0.9;
            }
            for (BiomeZoomKernels kernels : BACKENDS) {
                kernels.closestCorners(offsets, output);
                for (int x = 0; x < BiomeZoomKernels.SIZE; x++) {
                    for (int y = 0; y < BiomeZoomKernels.SIZE; y++) {
                        for (int z = 0; z < BiomeZoomKernels.SIZE; z++) {
                            assertEquals(vanillaClosestCorner(offsets, x, y, z), output[BiomeZoomKernels.index(x, y, z)], () -> kernels.getClass().getSimpleName());
                        }
                    }
                }
            }
        }
    }

    @Test
    void selfTestPasses() {
        BiomeZoomSelfTest.Result result = BiomeZoomSelfTest.run(ScalarBiomeZoomKernels.INSTANCE, SimdBiomeZoomKernels.INSTANCE);
        assertTrue(result.passed(), result.failureDescription());
    }

    @Test
    void shortOrNullArraysThrowIdenticallyOnBothBackends() {
        double[] offsets = new double[BiomeZoomKernels.OFFSETS_LENGTH];
        long[] output = new long[BiomeZoomKernels.OUTPUT_LENGTH];
        for (BiomeZoomKernels kernels : BACKENDS) {
            assertThrows(IndexOutOfBoundsException.class, () -> kernels.closestCorners(new double[BiomeZoomKernels.OFFSETS_LENGTH - 1], output));
            assertThrows(IndexOutOfBoundsException.class, () -> kernels.closestCorners(offsets, new long[BiomeZoomKernels.OUTPUT_LENGTH - 1]));
            assertThrows(NullPointerException.class, () -> kernels.closestCorners(null, output));
            assertThrows(NullPointerException.class, () -> kernels.closestCorners(offsets, null));
        }
    }

    private static int vanillaClosestCorner(double[] fiddle, int x, int y, int z) {
        double fractX = x / 4.0;
        double fractY = y / 4.0;
        double fractZ = z / 4.0;
        int minI = 0;
        double minFiddledDistance = Double.POSITIVE_INFINITY;
        for (int i = 0; i < 8; i++) {
            double distanceX = (i & 4) == 0 ? fractX : fractX - 1.0;
            double distanceY = (i & 2) == 0 ? fractY : fractY - 1.0;
            double distanceZ = (i & 1) == 0 ? fractZ : fractZ - 1.0;
            double next = square(distanceX + fiddle[3 * i]) + square(distanceY + fiddle[3 * i + 1]) + square(distanceZ + fiddle[3 * i + 2]);
            if (minFiddledDistance > next) {
                minI = i;
                minFiddledDistance = next;
            }
        }
        return minI;
    }

    private static double square(double value) {
        return value * value;
    }
}
