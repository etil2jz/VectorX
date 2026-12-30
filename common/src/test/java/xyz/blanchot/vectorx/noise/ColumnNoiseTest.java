package xyz.blanchot.vectorx.noise;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseFunctions;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.kernel.PerlinColumn;
import xyz.blanchot.vectorx.kernel.PerlinHashes;
import xyz.blanchot.vectorx.kernel.PerlinNoiseKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarPerlinNoiseKernels;
import xyz.blanchot.vectorx.kernel.simd.SimdPerlinNoiseKernels;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class ColumnNoiseTest {

    // the scalar kernel, but called for many samples at once
    private static final PerlinNoiseKernels BATCHED_SCALAR = new PerlinNoiseKernels() {
        @Override
        public void addNoise(double[] values, PerlinHashes hashes, PerlinColumn column, double amplitude, double factor) {
            ScalarPerlinNoiseKernels.INSTANCE.addNoise(values, hashes, column, amplitude, factor);
        }

        @Override
        public int batchSize() {
            return 5;
        }
    };

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @AfterEach
    void reset() {
        VectorX.PERLIN_NOISE.activate(null);
    }

    @Test
    void matchesVanilla() {
        for (PerlinNoiseKernels kernels : new PerlinNoiseKernels[]{BATCHED_SCALAR, SimdPerlinNoiseKernels.INSTANCE}) {
            VectorX.PERLIN_NOISE.activate(kernels);
            compare(new Random(1));
            assertSame(kernels, VectorX.PERLIN_NOISE.active());
        }
    }

    @Test
    void leavesNoisesToVanillaWhenTheKernelFails() {
        VectorX.PERLIN_NOISE.activate((values, hashes, column, amplitude, factor) -> {
            throw new IllegalStateException("boom");
        });
        compare(new Random(2));
        assertNull(VectorX.PERLIN_NOISE.active());
    }

    // Out of columns, vanilla fills arrays with the blocks of a cell, which the caches of NoiseChunk don't tell apart.
    @Test
    void fillsArraysLikeVanillaWithCachedInputs() {
        VectorX.PERLIN_NOISE.activate(SimdPerlinNoiseKernels.INSTANCE);
        Random random = new Random(3);
        for (DensityFunctions.WeirdScaledSampler.RarityValueMapper mapper : DensityFunctions.WeirdScaledSampler.RarityValueMapper.values()) {
            DensityFunction input = NoiseFunctions.noise(noise(random), 30.0, 30.0);
            DensityFunction.NoiseHolder noise = noise(random);
            for (boolean inputAlreadyCached : new boolean[]{false, true}) {
                for (boolean cell : new boolean[]{false, true}) {
                    double[] expected = fill(input, noise, mapper, cell, inputAlreadyCached, false);
                    double[] actual = fill(input, noise, mapper, cell, inputAlreadyCached, true);
                    assertArrayEquals(expected, actual, () -> "cell=" + cell + " inputAlreadyCached=" + inputAlreadyCached);
                }
            }
        }
        assertSame(SimdPerlinNoiseKernels.INSTANCE, VectorX.PERLIN_NOISE.active());
    }

    private static double[] fill(
            DensityFunction input, DensityFunction.NoiseHolder noise, DensityFunctions.WeirdScaledSampler.RarityValueMapper mapper,
            boolean cell, boolean inputAlreadyCached, boolean wrap
    ) {
        Slice slice = new Slice();
        slice.samples = 49;
        slice.height = 8;
        slice.column = cell ? NoiseSlice.NO_COLUMN : 1;
        DensityFunction cached = new CacheOnce(input, slice);
        DensityFunction sampler = NoiseFunctions.weirdScaled(cached, noise, mapper);
        double[] values = new double[slice.samples];
        if (inputAlreadyCached) {
            cached.fillArray(values, slice);
        }
        (wrap ? ColumnNoise.wrap(sampler, slice) : sampler).fillArray(values, slice);
        return values;
    }

    @Test
    void leavesOtherFunctionsAlone() {
        DensityFunction constant = DensityFunctions.constant(3.0);
        assertSame(constant, ColumnNoise.wrap(constant, new Slice()));
        // not bound to a world yet
        DensityFunction unbound = NoiseFunctions.noise(new DensityFunction.NoiseHolder(Holder.direct(new NormalNoise.NoiseParameters(-3, 1.0))), 1.0, 1.0);
        assertSame(unbound, ColumnNoise.wrap(unbound, new Slice()));
    }

    private static void compare(Random random) {
        for (DensityFunction vanilla : functions(random)) {
            Slice slice = new Slice();
            DensityFunction wrapped = ColumnNoise.wrap(vanilla, slice);
            assertNotSame(vanilla, wrapped);
            assertEquals(vanilla.minValue(), wrapped.minValue());
            assertEquals(vanilla.maxValue(), wrapped.maxValue());
            for (int column = 0; column < 300; column++) {
                slice.column = column % 10 == 9 ? NoiseSlice.NO_COLUMN : column;
                slice.samples = random.nextInt(1, 50);
                slice.height = random.nextInt(1, 9);
                slice.blockX = random.nextInt(-30_000_000, 30_000_000);
                slice.blockZ = random.nextInt(-30_000_000, 30_000_000);
                slice.minY = random.nextInt(-64, 200);
                // vanilla skips the samples it doesn't need, or asks for the same one twice
                for (slice.sample = 0; slice.sample < slice.samples; slice.sample += random.nextInt(8) == 0 ? random.nextInt(12) : 1) {
                    assertBitEquals(vanilla.compute(slice), wrapped.compute(slice), vanilla);
                }
                DensityFunction.FunctionContext elsewhere = new DensityFunction.SinglePointContext(random.nextInt(1000), random.nextInt(100), random.nextInt(1000));
                assertBitEquals(vanilla.compute(elsewhere), wrapped.compute(elsewhere), vanilla);
            }
        }
    }

    private static void assertBitEquals(double expected, double actual, DensityFunction function) {
        assertEquals(Double.doubleToRawLongBits(expected), Double.doubleToRawLongBits(actual), function::toString);
    }

    private static List<DensityFunction> functions(Random random) {
        List<DensityFunction> functions = new ArrayList<>();
        // the overworld, the nether and the end
        functions.add(new BlendedNoise(new LegacyRandomSource(random.nextLong()), 0.25, 0.125, 80.0, 160.0, 8.0));
        functions.add(new BlendedNoise(new LegacyRandomSource(random.nextLong()), 0.25, 0.375, 80.0, 60.0, 8.0));
        functions.add(new BlendedNoise(new LegacyRandomSource(random.nextLong()), 0.25, 0.25, 80.0, 160.0, 4.0));
        functions.add(new BlendedNoise(new LegacyRandomSource(random.nextLong()), 1000.0, 1000.0, 1.0, 1.0, 1.0));
        for (double[] scales : new double[][]{{1.0, 0.0}, {0.25, 0.0}, {1.0, 1.0}, {0.75, 0.5}, {1.0, 0.3}, {1500.0, 8.0}, {1000.0, 1000.0}}) {
            functions.add(NoiseFunctions.noise(noise(random), scales[0], scales[1]));
        }
        for (DensityFunctions.WeirdScaledSampler.RarityValueMapper mapper : DensityFunctions.WeirdScaledSampler.RarityValueMapper.values()) {
            functions.add(NoiseFunctions.weirdScaled(NoiseFunctions.noise(noise(random), 1.0, 1.0), noise(random), mapper));
            // its input changes often
            functions.add(NoiseFunctions.weirdScaled(DensityFunctions.yClampedGradient(-64, 320, -1.0, 1.0), noise(random), mapper));
        }
        return functions;
    }

    private static DensityFunction.NoiseHolder noise(Random random) {
        NormalNoise.NoiseParameters parameters = switch (random.nextInt(4)) {
            case 0 -> new NormalNoise.NoiseParameters(-7, 1.0, 1.0, 0.0, 2.0);
            case 1 -> new NormalNoise.NoiseParameters(-8, 0.5, 1.0, 2.0, 1.0, 2.0, 1.0, 0.0, 2.0, 0.0);
            case 2 -> new NormalNoise.NoiseParameters(-16, 1.0);
            default -> new NormalNoise.NoiseParameters(0, 1.0, 1.5);
        };
        return new DensityFunction.NoiseHolder(Holder.direct(parameters), NormalNoise.create(new LegacyRandomSource(random.nextLong()), parameters));
    }

    // NoiseChunk.CacheOnce
    private static final class CacheOnce implements DensityFunction.SimpleFunction {

        private final DensityFunction function;
        private final Slice slice;
        private double[] lastArray;
        private int lastCounter = -1;
        private double lastValue;

        CacheOnce(DensityFunction function, Slice slice) {
            this.function = function;
            this.slice = slice;
        }

        @Override
        public double compute(FunctionContext context) {
            if (lastArray != null) {
                return lastArray[slice.sample];
            }
            if (lastCounter != slice.counter) {
                lastCounter = slice.counter;
                lastValue = function.compute(context);
            }
            return lastValue;
        }

        @Override
        public void fillArray(double[] values, ContextProvider contextProvider) {
            if (lastArray == null) {
                function.fillArray(values, contextProvider);
                lastArray = values.clone();
            }
            System.arraycopy(lastArray, 0, values, 0, values.length);
        }

        @Override
        public double minValue() {
            return function.minValue();
        }

        @Override
        public double maxValue() {
            return function.maxValue();
        }

        @Override
        public KeyDispatchDataCodec<? extends DensityFunction> codec() {
            throw new UnsupportedOperationException();
        }
    }

    // NoiseChunk, which only counts the samples of columns
    private static final class Slice implements NoiseSlice, DensityFunction.FunctionContext, DensityFunction.ContextProvider {

        private long column;
        private int sample;
        private int samples;
        private int height;
        private int blockX;
        private int minY;
        private int blockZ;
        private int counter;
        // the block, when sample is already the next one
        private int y;

        @Override
        public DensityFunction.FunctionContext forIndex(int index) {
            sample = index;
            y = index;
            if (column != NO_COLUMN) {
                counter++;
            }
            return this;
        }

        @Override
        public void fillAllDirectly(double[] values, DensityFunction function) {
            for (int i = 0; i < values.length; i++) {
                forIndex(i);
                if (column == NO_COLUMN) {
                    // incremented too early by vanilla
                    sample++;
                }
                values[i] = function.compute(this);
            }
        }

        @Override
        public long vectorx$column() {
            return column;
        }

        @Override
        public int vectorx$sample() {
            return sample;
        }

        @Override
        public int vectorx$samplesPerColumn() {
            return samples;
        }

        @Override
        public int vectorx$sampleHeight() {
            return height;
        }

        @Override
        public int blockX() {
            return blockX;
        }

        @Override
        public int blockY() {
            return minY + (column == NO_COLUMN ? y : sample) * height;
        }

        @Override
        public int blockZ() {
            return blockZ;
        }
    }
}
