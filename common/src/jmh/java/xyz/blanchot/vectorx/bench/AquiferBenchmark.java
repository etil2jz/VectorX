package xyz.blanchot.vectorx.bench;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OperationsPerInvocation;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.infra.Blackhole;
import xyz.blanchot.vectorx.kernel.AquiferKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarAquiferKernels;
import xyz.blanchot.vectorx.kernel.simd.SimdAquiferKernels;

import java.util.Random;
import java.util.concurrent.TimeUnit;

/**
 * Time per slab of 12 blocks. {@code vanilla} is a transliteration of the search of the game, for the 7 blocks per slab
 * that generating the overworld asks for on average, while the kernels always handle all 12.
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@State(Scope.Thread)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class AquiferBenchmark {

    private static final int SLABS = 1024;
    private static final int BLOCKS_ASKED = 7;

    private final int[][] horizontalSqr = new int[SLABS][AquiferKernels.CENTERS];
    private final int[][] centerY = new int[SLABS][AquiferKernels.CENTERS];
    private final int[] output = new int[AquiferKernels.OUTPUT_LENGTH];

    @Setup(Level.Trial)
    public void setup() {
        Random random = new Random(42);
        for (int slab = 0; slab < SLABS; slab++) {
            int offsetX = random.nextInt(16);
            int offsetZ = random.nextInt(16);
            int center = 0;
            for (int x = 0; x <= 1; x++) {
                for (int y = -1; y <= 1; y++) {
                    for (int z = 0; z <= 1; z++) {
                        int dx = 16 * x + random.nextInt(10) - offsetX - 5;
                        int dz = 16 * z + random.nextInt(10) - offsetZ - 5;
                        horizontalSqr[slab][center] = dx * dx + dz * dz;
                        centerY[slab][center++] = 12 * y + random.nextInt(9);
                    }
                }
            }
        }
    }

    @Benchmark
    @OperationsPerInvocation(SLABS)
    public void vanilla(Blackhole blackhole) {
        for (int slab = 0; slab < SLABS; slab++) {
            for (int block = 0; block < BLOCKS_ASKED; block++) {
                blackhole.consume(search(horizontalSqr[slab], centerY[slab], block - 1));
            }
        }
    }

    @Benchmark
    @OperationsPerInvocation(SLABS)
    public void scalar(Blackhole blackhole) {
        for (int slab = 0; slab < SLABS; slab++) {
            ScalarAquiferKernels.INSTANCE.nearestCenters(horizontalSqr[slab], centerY[slab], -1, output);
            blackhole.consume(output);
        }
    }

    @Benchmark
    @OperationsPerInvocation(SLABS)
    public void vector(Blackhole blackhole) {
        for (int slab = 0; slab < SLABS; slab++) {
            SimdAquiferKernels.INSTANCE.nearestCenters(horizontalSqr[slab], centerY[slab], -1, output);
            blackhole.consume(output);
        }
    }

    private static int search(int[] horizontalSqr, int[] centerY, int blockY) {
        int distanceSqr1 = Integer.MAX_VALUE;
        int distanceSqr2 = Integer.MAX_VALUE;
        int distanceSqr3 = Integer.MAX_VALUE;
        int distanceSqr4 = Integer.MAX_VALUE;
        int closestIndex1 = 0;
        int closestIndex2 = 0;
        int closestIndex3 = 0;
        int closestIndex4 = 0;
        for (int index = 0; index < AquiferKernels.CENTERS; index++) {
            int dy = centerY[index] - blockY;
            int newDistance = horizontalSqr[index] + dy * dy;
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
        return distanceSqr1 ^ distanceSqr2 ^ distanceSqr3 ^ distanceSqr4 ^ closestIndex1 ^ closestIndex2 ^ closestIndex3 ^ closestIndex4;
    }
}
