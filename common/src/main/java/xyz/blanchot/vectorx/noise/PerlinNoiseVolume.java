package xyz.blanchot.vectorx.noise;

import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.synth.GradientNoise;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.kernel.PerlinGrid;
import xyz.blanchot.vectorx.kernel.PerlinNoiseKernels;
import xyz.blanchot.vectorx.mixin.DensityBufferAccessor;
import xyz.blanchot.vectorx.mixin.GradientNoiseAccessor;

public final class PerlinNoiseVolume {

    // below this, setting up the grid costs about as much as it saves
    private static final int MIN_HEIGHT = 4;

    private PerlinNoiseVolume() {
    }

    // false = the buffer is untouched and vanilla must run
    public static boolean tryAdd(GradientNoise noise, DensityBuffer buffer, DensityVolume volume, double xzScale, double yScale, double smearY, float amplitude) {
        PerlinNoiseKernels kernels = VectorX.PERLIN_NOISE.active();
        if (kernels == null || volume.sizeY() < MIN_HEIGHT) {
            return false;
        }
        try {
            // in the try: the cast fails if the accessor mixin didn't apply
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
