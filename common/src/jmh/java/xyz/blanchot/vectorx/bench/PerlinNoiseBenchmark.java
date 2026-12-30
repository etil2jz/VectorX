package xyz.blanchot.vectorx.bench;

import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;
import xyz.blanchot.vectorx.kernel.PerlinColumn;
import xyz.blanchot.vectorx.kernel.PerlinHashes;
import xyz.blanchot.vectorx.kernel.PerlinNoiseKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarPerlinNoiseKernels;
import xyz.blanchot.vectorx.kernel.simd.SimdPerlinNoiseKernels;

import java.util.concurrent.TimeUnit;

// One octave of a column.
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@State(Scope.Thread)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class PerlinNoiseBenchmark {

    private static final int SAMPLE_HEIGHT = 8;
    private static final double X = 12.3;
    private static final double Z = -45.6;

    @Param({"8", "16", "49"})
    public int size;

    // cells between two samples
    @Param({"0.05", "5.3"})
    public double cellsPerSample;

    @Param({"false", "true"})
    public boolean smeared;

    private final ImprovedNoise noise = new ImprovedNoise(new LegacyRandomSource(42));
    private final PerlinHashes hashes = new PerlinHashes(noise.p);
    private double frequency;
    private double smearY;
    private double[] values;
    private PerlinColumn column;

    @Setup(Level.Trial)
    public void setup() {
        frequency = cellsPerSample / SAMPLE_HEIGHT;
        smearY = smeared ? frequency * 8.0 : 0.0;
        column = new PerlinColumn(size);
        values = new double[column.paddedSize()];
        for (int i = 0; i < size; i++) {
            column.setY(i, -64 + SAMPLE_HEIGHT * i);
        }
    }

    @Benchmark
    @SuppressWarnings("deprecation")
    public double[] vanilla() {
        for (int i = 0; i < size; i++) {
            double y = (-64 + SAMPLE_HEIGHT * i) * frequency;
            values[i] += noise.noise(X, y, Z, smearY, y) * 0.5;
        }
        return values;
    }

    @Benchmark
    public double[] scalar() {
        return kernel(ScalarPerlinNoiseKernels.INSTANCE);
    }

    @Benchmark
    public double[] vector() {
        return kernel(SimdPerlinNoiseKernels.INSTANCE);
    }

    private double[] kernel(PerlinNoiseKernels kernels) {
        column.setOctave(X + noise.xo, Z + noise.zo, frequency, noise.yo, smearY);
        kernels.addNoise(values, hashes, column, 0.5, 1.0);
        return values;
    }
}
