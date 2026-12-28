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
import xyz.blanchot.vectorx.kernel.BiomeZoomKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarBiomeZoomKernels;
import xyz.blanchot.vectorx.kernel.simd.SimdBiomeZoomKernels;

import java.util.Random;
import java.util.concurrent.TimeUnit;

/** Time per biome cell of 64 blocks. {@code vanilla} is a transliteration of the comparisons of the game. */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@State(Scope.Thread)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class BiomeZoomBenchmark {

    private static final int CELLS = 1024;

    private final double[][] offsets = new double[CELLS][BiomeZoomKernels.OFFSETS_LENGTH];
    private final long[] output = new long[BiomeZoomKernels.OUTPUT_LENGTH];

    @Setup(Level.Trial)
    public void setup() {
        Random random = new Random(42);
        for (double[] cell : offsets) {
            for (int i = 0; i < cell.length; i++) {
                cell[i] = (random.nextInt(1024) / 1024.0 - 0.5) * 0.9;
            }
        }
    }

    @Benchmark
    @OperationsPerInvocation(CELLS)
    public void vanilla(Blackhole blackhole) {
        for (double[] cell : offsets) {
            for (int x = 0; x < BiomeZoomKernels.SIZE; x++) {
                for (int z = 0; z < BiomeZoomKernels.SIZE; z++) {
                    for (int y = 0; y < BiomeZoomKernels.SIZE; y++) {
                        output[BiomeZoomKernels.index(x, y, z)] = closestCorner(cell, x / 4.0, y / 4.0, z / 4.0);
                    }
                }
            }
            blackhole.consume(output);
        }
    }

    @Benchmark
    @OperationsPerInvocation(CELLS)
    public void scalar(Blackhole blackhole) {
        for (double[] cell : offsets) {
            ScalarBiomeZoomKernels.INSTANCE.closestCorners(cell, output);
            blackhole.consume(output);
        }
    }

    @Benchmark
    @OperationsPerInvocation(CELLS)
    public void vector(Blackhole blackhole) {
        for (double[] cell : offsets) {
            SimdBiomeZoomKernels.INSTANCE.closestCorners(cell, output);
            blackhole.consume(output);
        }
    }

    private static int closestCorner(double[] offsets, double fractX, double fractY, double fractZ) {
        int closest = 0;
        double minDistanceSqr = Double.POSITIVE_INFINITY;
        for (int corner = 0; corner < BiomeZoomKernels.CORNERS; corner++) {
            double dx = ((corner & 4) == 0 ? fractX : fractX - 1.0) + offsets[3 * corner];
            double dy = ((corner & 2) == 0 ? fractY : fractY - 1.0) + offsets[3 * corner + 1];
            double dz = ((corner & 1) == 0 ? fractZ : fractZ - 1.0) + offsets[3 * corner + 2];
            double distanceSqr = dx * dx + dy * dy + dz * dz;
            if (minDistanceSqr > distanceSqr) {
                closest = corner;
                minDistanceSqr = distanceSqr;
            }
        }
        return closest;
    }
}
