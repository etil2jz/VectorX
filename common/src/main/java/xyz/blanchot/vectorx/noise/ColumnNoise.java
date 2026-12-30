package xyz.blanchot.vectorx.noise;

import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.kernel.PerlinColumn;
import xyz.blanchot.vectorx.kernel.PerlinNoiseKernels;

// Computes the next samples of a column along with the one asked for.
// Vanilla asks for them one by one, because it skips those it doesn't need.
public abstract sealed class ColumnNoise implements DensityFunction {

    private final DensityFunction vanilla;
    private final NoiseSlice slice;
    private double[] values;
    private long column = NoiseSlice.NO_COLUMN;
    private int firstSample;
    private int samples;
    private double divisor;

    private ColumnNoise(DensityFunction vanilla, NoiseSlice slice) {
        this.vanilla = vanilla;
        this.slice = slice;
    }

    // slice: the NoiseChunk
    public static DensityFunction wrap(DensityFunction function, NoiseSlice slice) {
        return switch (function) {
            case BlendedNoise noise -> new Blended(noise, slice);
            case DensityFunctions.Noise noise when noise.noise().noise() != null -> new Plain(noise, slice);
            case DensityFunctions.WeirdScaledSampler sampler when sampler.noise().noise() != null -> new WeirdScaled(sampler, slice);
            default -> function;
        };
    }

    // The noise at the coordinates of the context, divided by the divisor. NaN if vanilla must compute it.
    final double sample(FunctionContext context, double divisor) {
        if (context != slice) {
            return Double.NaN;
        }
        long column = slice.vectorx$column();
        if (column == NoiseSlice.NO_COLUMN) {
            return Double.NaN;
        }
        int sample = slice.vectorx$sample();
        int offset = sample - firstSample;
        if (column == this.column && offset >= 0 && offset < samples && divisor == this.divisor) {
            return values[offset];
        }
        PerlinNoiseKernels kernels = VectorX.PERLIN_NOISE.active();
        if (kernels == null) {
            return Double.NaN;
        }

        this.column = NoiseSlice.NO_COLUMN;
        this.firstSample = sample;
        this.samples = Math.min(kernels.batchSize(), slice.vectorx$samplesPerColumn() - sample);
        this.divisor = divisor;
        try {
            int[] blockY = new int[samples];
            for (int i = 0; i < samples; i++) {
                blockY[i] = context.blockY() + i * slice.vectorx$sampleHeight();
            }
            this.values = new double[PerlinColumn.paddedSize(samples)];
            if (!fill(kernels, context.blockX(), blockY, context.blockZ(), divisor, values)) {
                return Double.NaN;
            }
        } catch (Throwable t) {
            VectorX.PERLIN_NOISE.disable(t);
            return Double.NaN;
        }
        this.column = column;
        return values[0];
    }

    // false if vanilla must compute the samples
    abstract boolean fill(PerlinNoiseKernels kernels, int blockX, int[] blockY, int blockZ, double divisor, double[] values);

    static boolean fillNormal(PerlinNoiseKernels kernels, NormalNoise noise, double x, int[] blockY, double yScale, double z, double divisor, double[] values) {
        PerlinColumn first = new PerlinColumn(blockY.length);
        PerlinColumn second = new PerlinColumn(blockY.length);
        for (int i = 0; i < blockY.length; i++) {
            double y = blockY[i] * yScale / divisor;
            first.setY(i, y);
            second.setY(i, y * NormalNoise.INPUT_FACTOR);
        }
        return NoiseColumns.fillNormal(kernels, noise, x / divisor, first, second, z / divisor, values);
    }

    @Override
    public void fillArray(double[] values, ContextProvider contextProvider) {
        contextProvider.fillAllDirectly(values, this);
    }

    @Override
    public final DensityFunction mapAll(Visitor visitor) {
        return vanilla.mapAll(visitor);
    }

    @Override
    public final double minValue() {
        return vanilla.minValue();
    }

    @Override
    public final double maxValue() {
        return vanilla.maxValue();
    }

    @Override
    public final KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return vanilla.codec();
    }

    private static final class Blended extends ColumnNoise {

        private final BlendedNoise vanilla;

        Blended(BlendedNoise vanilla, NoiseSlice slice) {
            super(vanilla, slice);
            this.vanilla = vanilla;
        }

        @Override
        public double compute(FunctionContext context) {
            double value = sample(context, 1.0);
            return Double.isNaN(value) ? vanilla.compute(context) : value;
        }

        @Override
        boolean fill(PerlinNoiseKernels kernels, int blockX, int[] blockY, int blockZ, double divisor, double[] values) {
            return NoiseColumns.fillBlended(kernels, vanilla, blockX, blockY, blockZ, values);
        }
    }

    private static final class Plain extends ColumnNoise {

        private final DensityFunctions.Noise vanilla;

        Plain(DensityFunctions.Noise vanilla, NoiseSlice slice) {
            super(vanilla, slice);
            this.vanilla = vanilla;
        }

        @Override
        public double compute(FunctionContext context) {
            double value = sample(context, 1.0);
            return Double.isNaN(value) ? vanilla.compute(context) : value;
        }

        @Override
        boolean fill(PerlinNoiseKernels kernels, int blockX, int[] blockY, int blockZ, double divisor, double[] values) {
            return fillNormal(kernels, vanilla.noise().noise(), blockX * vanilla.xzScale(), blockY, vanilla.yScale(), blockZ * vanilla.xzScale(), divisor, values);
        }
    }

    // The rarity comes from a slow noise, so it rarely changes along a column.
    private static final class WeirdScaled extends ColumnNoise {

        private final DensityFunctions.WeirdScaledSampler vanilla;

        WeirdScaled(DensityFunctions.WeirdScaledSampler vanilla, NoiseSlice slice) {
            super(vanilla, slice);
            this.vanilla = vanilla;
        }

        @Override
        public double compute(FunctionContext context) {
            return transform(context, vanilla.input().compute(context));
        }

        // The whole input first, like vanilla: caches in the input give wrong values otherwise.
        @Override
        public void fillArray(double[] values, ContextProvider contextProvider) {
            vanilla.input().fillArray(values, contextProvider);
            for (int i = 0; i < values.length; i++) {
                values[i] = transform(contextProvider.forIndex(i), values[i]);
            }
        }

        private double transform(FunctionContext context, double input) {
            double rarity = vanilla.rarityValueMapper().mapper.get(input);
            double value = sample(context, rarity);
            return Double.isNaN(value) ? vanilla.transform(context, input) : rarity * Math.abs(value);
        }

        @Override
        boolean fill(PerlinNoiseKernels kernels, int blockX, int[] blockY, int blockZ, double divisor, double[] values) {
            return fillNormal(kernels, vanilla.noise().noise(), blockX, blockY, 1.0, blockZ, divisor, values);
        }
    }
}
