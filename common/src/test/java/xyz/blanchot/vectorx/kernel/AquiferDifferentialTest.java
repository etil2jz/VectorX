package xyz.blanchot.vectorx.kernel;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import xyz.blanchot.vectorx.aquifer.AquiferSlab;
import xyz.blanchot.vectorx.kernel.scalar.ScalarAquiferKernels;
import xyz.blanchot.vectorx.kernel.simd.SimdAquiferKernels;
import xyz.blanchot.vectorx.selftest.AquiferSelfTest;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Compares both backends with a transliteration of the search in {@code NoiseBasedAquifer.computeSubstance}. */
class AquiferDifferentialTest {

    private static final AquiferKernels[] BACKENDS = {ScalarAquiferKernels.INSTANCE, SimdAquiferKernels.INSTANCE};

    /** The smaller the spread, the more centers at the same distance, whose order comes from the vanilla comparisons. */
    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 5, 10, 24, 200, 4095})
    void matchesVanilla(int spread) {
        Random random = new Random(spread);
        int[] output = new int[AquiferKernels.OUTPUT_LENGTH];
        for (int round = 0; round < 2000; round++) {
            int minBlockY = random.nextInt(-2048, 2048);
            int[] horizontalSqr = new int[AquiferKernels.CENTERS];
            int[] centerY = new int[AquiferKernels.CENTERS];
            for (int center = 0; center < AquiferKernels.CENTERS; center++) {
                horizontalSqr[center] = random.nextInt(Math.min(spread * spread, 2048));
                centerY[center] = minBlockY + random.nextInt(-spread, spread + 1);
            }
            for (AquiferKernels kernels : BACKENDS) {
                kernels.nearestCenters(horizontalSqr, centerY, minBlockY, output);
                for (int block = 0; block < AquiferKernels.BLOCKS; block++) {
                    int[] actual = new int[2 * AquiferKernels.NEAREST];
                    for (int rank = 0; rank < AquiferKernels.NEAREST; rank++) {
                        int key = output[rank * AquiferKernels.STRIDE + block];
                        actual[rank] = AquiferKernels.distanceSqr(key);
                        actual[AquiferKernels.NEAREST + rank] = AquiferKernels.center(key);
                    }
                    int[] distancesSqr = new int[AquiferKernels.CENTERS];
                    for (int center = 0; center < AquiferKernels.CENTERS; center++) {
                        int dy = centerY[center] - (minBlockY + block);
                        distancesSqr[center] = horizontalSqr[center] + dy * dy;
                    }
                    assertArrayEquals(vanillaSearch(distancesSqr), actual, () -> kernels.getClass().getSimpleName());
                }
            }
        }
    }

    @Test
    void slabFindsTheCellsAroundABlock() {
        Random random = new Random(11);
        AquiferSlab slab = new AquiferSlab();
        for (AquiferKernels kernels : BACKENDS) {
            for (int round = 0; round < 500; round++) {
                int blockX = random.nextInt(-29_999_984, 29_999_984);
                int blockZ = random.nextInt(-29_999_984, 29_999_984);
                int minBlockY = random.nextInt(-64, 320);
                BlockPos[] centers = new BlockPos[AquiferKernels.CENTERS];
                slab.moveTo(blockX, minBlockY, blockZ);
                assertFalse(slab.contains(blockX, minBlockY, blockZ));
                for (int center = 0; center < centers.length; center++) {
                    centers[center] = new BlockPos(blockX + random.nextInt(-20, 21), minBlockY + random.nextInt(-12, 33), blockZ + random.nextInt(-20, 21));
                    slab.setCenter(center, 100 + center, centers[center].asLong());
                }
                slab.compute(kernels);

                assertFalse(slab.contains(blockX, minBlockY - 1, blockZ));
                assertFalse(slab.contains(blockX, minBlockY + AquiferKernels.BLOCKS, blockZ));
                assertFalse(slab.contains(blockX + 1, minBlockY, blockZ));
                assertFalse(slab.contains(blockX, minBlockY, blockZ + 1));
                for (int blockY = minBlockY; blockY < minBlockY + AquiferKernels.BLOCKS; blockY++) {
                    assertTrue(slab.contains(blockX, blockY, blockZ));
                    int[] distancesSqr = new int[centers.length];
                    for (int center = 0; center < centers.length; center++) {
                        distancesSqr[center] = (int) centers[center].distSqr(new BlockPos(blockX, blockY, blockZ));
                    }
                    int[] expected = vanillaSearch(distancesSqr);
                    for (int rank = 0; rank < AquiferKernels.NEAREST; rank++) {
                        int key = slab.nearest(rank, blockY);
                        assertEquals(expected[rank], AquiferKernels.distanceSqr(key));
                        assertEquals(100 + expected[AquiferKernels.NEAREST + rank], slab.cell(key));
                    }
                }
            }
        }
    }

    @Test
    void slabIsNotReadyWhenTheKernelThrows() {
        AquiferSlab slab = new AquiferSlab();
        slab.moveTo(0, 0, 0);
        slab.compute(ScalarAquiferKernels.INSTANCE);
        slab.moveTo(0, 12, 0);
        assertThrows(IllegalStateException.class, () -> slab.compute((horizontalSqr, centerY, minBlockY, output) -> {
            throw new IllegalStateException("boom");
        }));
        assertFalse(slab.contains(0, 12, 0));
    }

    @Test
    void selfTestPasses() {
        AquiferSelfTest.Result result = AquiferSelfTest.run(ScalarAquiferKernels.INSTANCE, SimdAquiferKernels.INSTANCE);
        assertTrue(result.passed(), result.failureDescription());
    }

    @Test
    void shortOrNullArraysThrowIdenticallyOnBothBackends() {
        int[] centers = new int[AquiferKernels.CENTERS];
        int[] output = new int[AquiferKernels.OUTPUT_LENGTH];
        for (AquiferKernels kernels : BACKENDS) {
            assertThrows(IndexOutOfBoundsException.class, () -> kernels.nearestCenters(new int[11], centers, 0, output));
            assertThrows(IndexOutOfBoundsException.class, () -> kernels.nearestCenters(centers, new int[11], 0, output));
            assertThrows(IndexOutOfBoundsException.class, () -> kernels.nearestCenters(centers, centers, 0, new int[AquiferKernels.OUTPUT_LENGTH - 1]));
            assertThrows(NullPointerException.class, () -> kernels.nearestCenters(null, centers, 0, output));
            assertThrows(NullPointerException.class, () -> kernels.nearestCenters(centers, null, 0, output));
            assertThrows(NullPointerException.class, () -> kernels.nearestCenters(centers, centers, 0, null));
        }
    }

    /** @return the 4 smallest distances, then the 4 centers they belong to */
    private static int[] vanillaSearch(int[] distancesSqr) {
        int distanceSqr1 = Integer.MAX_VALUE;
        int distanceSqr2 = Integer.MAX_VALUE;
        int distanceSqr3 = Integer.MAX_VALUE;
        int distanceSqr4 = Integer.MAX_VALUE;
        int closestIndex1 = 0;
        int closestIndex2 = 0;
        int closestIndex3 = 0;
        int closestIndex4 = 0;
        for (int index = 0; index < distancesSqr.length; index++) {
            int newDistance = distancesSqr[index];
            if (distanceSqr1 >= newDistance) {
                closestIndex4 = closestIndex3;
                closestIndex3 = closestIndex2;
                closestIndex2 = closestIndex1;
                closestIndex1 = index;
                distanceSqr4 = distanceSqr3;
                distanceSqr3 = distanceSqr2;
                distanceSqr2 = distanceSqr1;
                distanceSqr1 = newDistance;
            } else if (distanceSqr2 >= newDistance) {
                closestIndex4 = closestIndex3;
                closestIndex3 = closestIndex2;
                closestIndex2 = index;
                distanceSqr4 = distanceSqr3;
                distanceSqr3 = distanceSqr2;
                distanceSqr2 = newDistance;
            } else if (distanceSqr3 >= newDistance) {
                closestIndex4 = closestIndex3;
                closestIndex3 = index;
                distanceSqr4 = distanceSqr3;
                distanceSqr3 = newDistance;
            } else if (distanceSqr4 >= newDistance) {
                closestIndex4 = index;
                distanceSqr4 = newDistance;
            }
        }
        return new int[]{distanceSqr1, distanceSqr2, distanceSqr3, distanceSqr4, closestIndex1, closestIndex2, closestIndex3, closestIndex4};
    }
}
