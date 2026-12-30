package xyz.blanchot.vectorx.noise;

import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import xyz.blanchot.vectorx.kernel.PerlinColumn;
import xyz.blanchot.vectorx.kernel.PerlinNoiseKernels;

// The noises of the game for many y coordinates at once.
public final class NoiseColumns {

    private static final int MAIN_OCTAVES = 8;
    private static final int LIMIT_OCTAVES = 16;

    private NoiseColumns() {
    }

    // BlendedNoise.compute for each y
    // false if vanilla must do it, values are then garbage
    public static boolean fillBlended(PerlinNoiseKernels kernels, BlendedNoise noise, int blockX, int[] blockY, int blockZ, double[] values) {
        double x = blockX * noise.xzMultiplier;
        double z = blockZ * noise.xzMultiplier;
        double mainX = x / noise.xzFactor;
        double mainZ = z / noise.xzFactor;
        double smearY = noise.yMultiplier * noise.smearScaleMultiplier;
        PerlinColumn limitColumn = new PerlinColumn(blockY.length);
        PerlinColumn mainColumn = new PerlinColumn(blockY.length);
        for (int i = 0; i < blockY.length; i++) {
            double y = blockY[i] * noise.yMultiplier;
            limitColumn.setY(i, y);
            mainColumn.setY(i, y / noise.yFactor);
        }

        double[] main = new double[mainColumn.paddedSize()];
        if (!addOctaves(kernels, noise.mainNoise, MAIN_OCTAVES, mainX, mainColumn, mainZ, smearY / noise.yFactor, main)) {
            return false;
        }
        boolean needsMin = false;
        boolean needsMax = false;
        for (int i = 0; i < blockY.length; i++) {
            main[i] = (main[i] / 10.0 + 1.0) / 2.0;
            needsMin |= !(main[i] >= 1.0);
            needsMax |= !(main[i] <= 0.0);
        }
        double[] min = new double[main.length];
        double[] max = new double[main.length];
        if (needsMin && !addOctaves(kernels, noise.minLimitNoise, LIMIT_OCTAVES, x, limitColumn, z, smearY, min)
                || needsMax && !addOctaves(kernels, noise.maxLimitNoise, LIMIT_OCTAVES, x, limitColumn, z, smearY, max)) {
            return false;
        }
        for (int i = 0; i < blockY.length; i++) {
            // vanilla doesn't compute the limit that a sample doesn't use, and rounds with 0
            double minLimit = main[i] >= 1.0 ? 0.0 : min[i];
            double maxLimit = main[i] <= 0.0 ? 0.0 : max[i];
            values[i] = Mth.clampedLerp(minLimit / 512.0, maxLimit / 512.0, main[i]) / 128.0;
        }
        return true;
    }

    private static boolean addOctaves(PerlinNoiseKernels kernels, PerlinNoise noise, int octaves, double x, PerlinColumn column, double z, double smearY, double[] sums) {
        double frequency = 1.0;
        for (int octave = 0; octave < octaves; octave++) {
            ImprovedNoise improved = noise.getOctaveNoise(octave);
            if (improved != null) {
                double octaveX = PerlinNoise.wrap(x * frequency) + improved.xo;
                double octaveZ = PerlinNoise.wrap(z * frequency) + improved.zo;
                if (!column.setOctave(octaveX, octaveZ, frequency, improved.yo, smearY * frequency)) {
                    return false;
                }
                // a power of 2, so this is the same as dividing by the frequency
                kernels.addNoise(sums, HashedNoise.hashes(improved), column, 1.0 / frequency, 1.0);
            }
            frequency /= 2.0;
        }
        return true;
    }

    // NormalNoise.getValue for each y of the first column. The second one must have the same y coordinates times INPUT_FACTOR.
    // values: PerlinColumn.paddedSize elements, which must be 0
    // false if vanilla must do it, values are then garbage
    public static boolean fillNormal(PerlinNoiseKernels kernels, NormalNoise noise, double x, PerlinColumn first, PerlinColumn second, double z, double[] values) {
        double[] secondValues = new double[values.length];
        if (!addOctaves(kernels, noise.first, x, first, z, values)
                || !addOctaves(kernels, noise.second, x * NormalNoise.INPUT_FACTOR, second, z * NormalNoise.INPUT_FACTOR, secondValues)) {
            return false;
        }
        for (int i = 0; i < values.length; i++) {
            values[i] = (values[i] + secondValues[i]) * noise.valueFactor;
        }
        return true;
    }

    private static boolean addOctaves(PerlinNoiseKernels kernels, PerlinNoise noise, double x, PerlinColumn column, double z, double[] sums) {
        double frequency = noise.lowestFreqInputFactor;
        double factor = noise.lowestFreqValueFactor;
        for (int octave = 0; octave < noise.noiseLevels.length; octave++) {
            ImprovedNoise improved = noise.noiseLevels[octave];
            if (improved != null) {
                double octaveX = PerlinNoise.wrap(x * frequency) + improved.xo;
                double octaveZ = PerlinNoise.wrap(z * frequency) + improved.zo;
                if (!column.setOctave(octaveX, octaveZ, frequency, improved.yo, 0.0)) {
                    return false;
                }
                kernels.addNoise(sums, HashedNoise.hashes(improved), column, noise.amplitudes.getDouble(octave), factor);
            }
            frequency *= 2.0;
            factor /= 2.0;
        }
        return true;
    }
}
