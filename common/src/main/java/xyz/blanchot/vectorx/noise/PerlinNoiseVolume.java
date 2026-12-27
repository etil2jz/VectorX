package xyz.blanchot.vectorx.noise;

import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.synth.GradientNoise;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.kernel.PerlinGrid;
import xyz.blanchot.vectorx.kernel.PerlinNoiseKernels;
import xyz.blanchot.vectorx.mixin.DensityBufferAccessor;
import xyz.blanchot.vectorx.mixin.GradientNoiseAccessor;

/** What the {@code addToVolume} hooks of {@code PerlinNoise} and {@code SmearedPerlinNoise} have in common. */
public final class PerlinNoiseVolume {

    /** Below this height, setting up the grid costs about as much as it saves. */
    private static final int MIN_HEIGHT = 4;

    private PerlinNoiseVolume() {
    }

    /**
     * @param smearY {@code SmearedPerlinNoise.fudgeYScale}, or 0 for plain Perlin noise
     * @return whether the noise was added; if not, the buffer is untouched and the vanilla code must run
     */
    public static boolean tryAdd(GradientNoise noise, DensityBuffer buffer, DensityVolume volume, double xzScale, double yScale, double smearY, float amplitude) {
        PerlinNoiseKernels kernels = VectorX.PERLIN_NOISE.active();
        if (kernels == null || volume.sizeY() < MIN_HEIGHT) {
            return false;
        }
        try {
            // Inside the try: the cast fails if the accessor could not be applied, as no Mixin is required.
            GradientNoiseAccessor accessor = (GradientNoiseAccessor) noise;
            PerlinGrid grid = PerlinGrid.create(
                    new PerlinGrid.Axis(volume.sizeX(), volume.minBlockX(), volume.stepBlockX(), xzScale, accessor.vectorx$offsetX()),
                    new PerlinGrid.Axis(volume.sizeY(), volume.minBlockY(), volume.stepBlockY(), yScale, accessor.vectorx$offsetY()),
                    new PerlinGrid.Axis(volume.sizeZ(), volume.minBlockZ(), volume.stepBlockZ(), xzScale, accessor.vectorx$offsetZ()),
                    smearY, GradientNoiseAccessor::vectorx$wrap);
            kernels.addNoise(((DensityBufferAccessor) buffer).vectorx$values(), accessor.vectorx$perms(), grid, amplitude);
            return true;
        } catch (Throwable t) {
            VectorX.PERLIN_NOISE.disable(t);
            return false;
        }
    }
}
