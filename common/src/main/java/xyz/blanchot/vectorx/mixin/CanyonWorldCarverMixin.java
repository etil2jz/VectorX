package xyz.blanchot.vectorx.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.carver.CanyonCarverConfiguration;
import net.minecraft.world.level.levelgen.carver.CanyonWorldCarver;
import net.minecraft.world.level.levelgen.carver.CarverConfiguration;
import net.minecraft.world.level.levelgen.carver.CarvingContext;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import org.apache.commons.lang3.mutable.MutableBoolean;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.carve.CanyonCarveGeometry;
import xyz.blanchot.vectorx.kernel.CarverSkipKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarCarverSkipKernels;

import java.util.function.Function;

@Mixin(CanyonWorldCarver.class)
public abstract class CanyonWorldCarverMixin extends WorldCarver<CanyonCarverConfiguration> {

    private CanyonWorldCarverMixin(Codec<CanyonCarverConfiguration> codec) {
        super(codec);
    }

    /**
     * Blocks are already being carved when a kernel fails, so vanilla cannot simply start over: the scalar twin
     * finishes the ellipsoid instead, and the disabled hook leaves the next ones to vanilla.
     */
    @Unique
    private static void vectorx$skipMask(double horizSum, double y, double verticalRadius, float[] widthFactorPerHeight, int minGenY, int minY, int maxY, boolean[] output) {
        CarverSkipKernels kernels = VectorX.CARVER_SKIP.active();
        if (kernels != null) {
            try {
                kernels.canyonSkipMask(horizSum, y, verticalRadius, widthFactorPerHeight, minGenY, minY, maxY, output);
                return;
            } catch (Throwable t) {
                VectorX.CARVER_SKIP.disable(t);
            }
        }
        ScalarCarverSkipKernels.INSTANCE.canyonSkipMask(horizSum, y, verticalRadius, widthFactorPerHeight, minGenY, minY, maxY, output);
    }

    @WrapOperation(
            method = "doCarve",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/levelgen/carver/CanyonWorldCarver;carveEllipsoid("
                            + "Lnet/minecraft/world/level/levelgen/carver/CarvingContext;"
                            + "Lnet/minecraft/world/level/levelgen/carver/CarverConfiguration;"
                            + "Lnet/minecraft/world/level/chunk/ChunkAccess;"
                            + "Ljava/util/function/Function;"
                            + "Lnet/minecraft/world/level/levelgen/Aquifer;"
                            + "DDDDD"
                            + "Lnet/minecraft/world/level/chunk/CarvingMask;"
                            + "Lnet/minecraft/world/level/levelgen/carver/WorldCarver$CarveSkipChecker;"
                            + ")Z"
            )
    )
    private boolean vectorx$carveEllipsoid(CanyonWorldCarver instance, CarvingContext context, CarverConfiguration configuration, ChunkAccess chunk, Function<BlockPos, Holder<Biome>> biomeGetter, Aquifer aquifer, double x, double y, double z, double horizontalRadius, double verticalRadius, CarvingMask mask, WorldCarver.CarveSkipChecker skipChecker, Operation<Boolean> original, @Local float[] widthFactorPerHeight) {
        // A subclass may override carveEllipsoid, which the sweep below would bypass.
        if (VectorX.CARVER_SKIP.active() == null || instance.getClass() != CanyonWorldCarver.class) {
            return original.call(instance, context, configuration, chunk, biomeGetter, aquifer, x, y, z, horizontalRadius, verticalRadius, mask, skipChecker);
        }

        ChunkPos chunkPos = chunk.getPos();
        BlockPos.MutableBlockPos blockPos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos helperPos = new BlockPos.MutableBlockPos();
        MutableBoolean hasGrass = new MutableBoolean(false);
        int[] lastColumn = {-1};

        return CanyonCarveGeometry.sweepVectorized(chunkPos, x, y, z, horizontalRadius, verticalRadius, context.getMinGenY(), context.getGenDepth(), chunk.isUpgrading(), configuration.debugSettings.isDebugMode(), widthFactorPerHeight, CanyonWorldCarverMixin::vectorx$skipMask, mask, (xIndex, worldY, zIndex) -> {
            // Columns are visited one after the other, and vanilla starts each of them without grass.
            int column = xIndex << 4 | zIndex;
            if (lastColumn[0] != column) {
                lastColumn[0] = column;
                hasGrass.setFalse();
            }
            blockPos.set(chunkPos.getBlockX(xIndex), worldY, chunkPos.getBlockZ(zIndex));
            return this.carveBlock(context, (CanyonCarverConfiguration) configuration, chunk, biomeGetter, mask, blockPos, helperPos, aquifer, hasGrass);
        });
    }
}
