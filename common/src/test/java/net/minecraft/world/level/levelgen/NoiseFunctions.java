package net.minecraft.world.level.levelgen;

// In this package for the protected constructors of the classes it uses.
public final class NoiseFunctions {

    private NoiseFunctions() {
    }

    public static DensityFunctions.Noise noise(DensityFunction.NoiseHolder noise, double xzScale, double yScale) {
        return new DensityFunctions.Noise(noise, xzScale, yScale);
    }

    public static DensityFunctions.WeirdScaledSampler weirdScaled(
            DensityFunction input, DensityFunction.NoiseHolder noise, DensityFunctions.WeirdScaledSampler.RarityValueMapper mapper
    ) {
        return new DensityFunctions.WeirdScaledSampler(input, noise, mapper);
    }
}
