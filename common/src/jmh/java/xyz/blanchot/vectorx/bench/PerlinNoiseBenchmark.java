package xyz.blanchot.vectorx.bench;

import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.synth.GradientNoise;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import net.minecraft.world.level.levelgen.synth.SmearedPerlinNoise;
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
import xyz.blanchot.vectorx.kernel.PerlinGrid;
import xyz.blanchot.vectorx.kernel.scalar.ScalarPerlinNoiseKernels;
import xyz.blanchot.vectorx.kernel.simd.SimdPerlinNoiseKernels;

import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;

/**
 * One octave over the volumes that generating a chunk samples most: 5x49x5 in the overworld, 5x17x5 in the nether. Here
 * vanilla is Minecraft's own class, and the kernels include the setup of the grid.
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@State(Scope.Thread)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class PerlinNoiseBenchmark {

    @Param({"1", "4", "5", "17", "49"})
    public int sizeY;

    /** Cells between two samples along y. */
    @Param({"0.05", "0.3", "5.3"})
    public double cellsPerSample;

    @Param({"false", "true"})
    public boolean smeared;

    private GradientNoise noise;
    private DensityVolume volume;
    private DensityBuffer buffer;
    private byte[] perms;
    private double offsetX;
    private double offsetY;
    private double offsetZ;
    private double scale;
    private double smearY;

    private static Object field(GradientNoise noise, String name) throws ReflectiveOperationException {
        Field field = GradientNoise.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(noise);
    }

    @Setup(Level.Trial)
    public void setup() throws ReflectiveOperationException {
        scale = cellsPerSample / 8.0;
        smearY = smeared ? scale * 8.0 : 0.0;
        noise = smeared ? new SmearedPerlinNoise(new LegacyRandomSource(42), smearY) : new PerlinNoise(new LegacyRandomSource(42));
        volume = new DensityVolume(5, sizeY, 5, 1616, -64, -3232, 4, 8, 4);
        buffer = DensityBuffer.createUnpooled(volume.size());
        perms = (byte[]) field(noise, "perms");
        offsetX = (double) field(noise, "offsetX");
        offsetY = (double) field(noise, "offsetY");
        offsetZ = (double) field(noise, "offsetZ");
    }

    private PerlinGrid grid() {
        return PerlinGrid.create(
                new PerlinGrid.Axis(volume.sizeX(), volume.minBlockX(), volume.stepBlockX(), scale, offsetX),
                new PerlinGrid.Axis(volume.sizeY(), volume.minBlockY(), volume.stepBlockY(), scale, offsetY),
                new PerlinGrid.Axis(volume.sizeZ(), volume.minBlockZ(), volume.stepBlockZ(), scale, offsetZ),
                smearY, Wrap::apply);
    }

    /** Gives access to the protected {@code GradientNoise.wrap}. */
    private abstract static class Wrap extends GradientNoise {

        private Wrap() {
            super(null);
        }

        static double apply(double x) {
            return wrap(x);
        }
    }

    @Benchmark
    public DensityBuffer vanilla() {
        noise.addToVolume(buffer, volume, scale, scale, 0.01F);
        return buffer;
    }

    @Benchmark
    public DensityBuffer scalar() {
        ScalarPerlinNoiseKernels.INSTANCE.addNoise(buffer.asArrayUnsafe(), perms, grid(), 0.01F);
        return buffer;
    }

    @Benchmark
    public DensityBuffer vector() {
        SimdPerlinNoiseKernels.INSTANCE.addNoise(buffer.asArrayUnsafe(), perms, grid(), 0.01F);
        return buffer;
    }
}
