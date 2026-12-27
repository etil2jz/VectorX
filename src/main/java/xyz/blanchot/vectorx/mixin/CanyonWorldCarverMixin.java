package xyz.blanchot.vectorx.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.CarverOutput;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.carver.CanyonWorldCarver;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.carve.CanyonCarveGeometry;
import xyz.blanchot.vectorx.kernel.CarverSkipKernels;

@Mixin(CanyonWorldCarver.class)
public abstract class CanyonWorldCarverMixin {

    @Unique
    private static void vectorx$vectorizedCarveEllipsoid(CarverSkipKernels kernels, WorldGenerationContext context, ChunkPos chunkPos, double x, double y, double z, double horizontalRadius, double verticalRadius, CarverOutput output, float[] widthFactorPerHeight) {
        CanyonCarveGeometry.sweepVectorized(chunkPos, x, y, z, horizontalRadius, verticalRadius, output.minY(), output.maxY(), context.getMinGenY(), widthFactorPerHeight, kernels, output::carve);
    }

    @Redirect(
            method = "doCarve",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/levelgen/carver/WorldCarver;carveEllipsoid("
                            + "Lnet/minecraft/world/level/ChunkPos;"
                            + "DDDDD"
                            + "Lnet/minecraft/world/level/chunk/CarverOutput;"
                            + "Lnet/minecraft/world/level/levelgen/carver/WorldCarver$CarveSkipChecker;"
                            + ")V"
            )
    )
    private void vectorx$carveEllipsoid(ChunkPos chunkPos, double x, double y, double z, double horizontalRadius, double verticalRadius, CarverOutput output, WorldCarver.CarveSkipChecker skipChecker, @Local(argsOnly = true, name = "context") WorldGenerationContext context, @Local(name = "widthFactorPerHeight") float[] widthFactorPerHeight) {
        CarverSkipKernels kernels = VectorX.CARVER_SKIP.active();
        if (kernels == null) {
            WorldCarver.carveEllipsoid(chunkPos, x, y, z, horizontalRadius, verticalRadius, output, skipChecker);
            return;
        }
        try {
            vectorx$vectorizedCarveEllipsoid(kernels, context, chunkPos, x, y, z, horizontalRadius, verticalRadius, output, widthFactorPerHeight);
        } catch (Throwable t) {
            VectorX.CARVER_SKIP.disable(t);
            // Safe to replay from the start: carving a block twice only sets the same mask bit again.
            WorldCarver.carveEllipsoid(chunkPos, x, y, z, horizontalRadius, verticalRadius, output, skipChecker);
        }
    }
}
