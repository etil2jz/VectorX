package xyz.blanchot.vectorx.mixin;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.CachedChunkBiomeResolver;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.blanchot.vectorx.VectorX;
import xyz.blanchot.vectorx.kernel.BiomeZoomKernels;

@Mixin(CachedChunkBiomeResolver.class)
public abstract class CachedChunkBiomeResolverMixin {

    @Shadow
    @Final
    private Holder<Biome>[] noiseBiomes;

    @Shadow
    @Final
    private double[] fiddle;

    @Shadow
    @Final
    private int minQuartX;

    @Shadow
    @Final
    private int minQuartY;

    @Shadow
    @Final
    private int minQuartZ;

    @Shadow
    private int getIndex(int quartX, int quartY, int quartZ) {
        throw new AssertionError("replaced by Mixin");
    }

    /** The blocks to fill all belong to the same cell, at most 4 blocks wide, so they share the same 8 corners. */
    @Inject(method = "fillWithQuery", at = @At("HEAD"), cancellable = true)
    private void vectorx$fillWithQuery(
            PalettedContainer<Holder<Biome>> newBiomes, int offsetX, int offsetY, int offsetZ, int fromX, int fromY, int fromZ, int toX, int toZ, int toY, CallbackInfo ci
    ) {
        BiomeZoomKernels kernels = VectorX.BIOME_ZOOM.active();
        if (kernels == null) {
            return;
        }
        // Cells start 2 blocks before the noise sample they are named after.
        int cellX = (offsetX + fromX - 2 >> 2) - this.minQuartX;
        int cellY = (offsetY + fromY - 2 >> 2) - this.minQuartY;
        int cellZ = (offsetZ + fromZ - 2 >> 2) - this.minQuartZ;
        // Not kept in a field: nothing in this class prevents several threads from filling sections with it.
        long[] closestCorners = new long[BiomeZoomKernels.OUTPUT_LENGTH];
        int[] corners = new int[BiomeZoomKernels.CORNERS];
        try {
            double[] offsets = new double[BiomeZoomKernels.OFFSETS_LENGTH];
            for (int corner = 0; corner < BiomeZoomKernels.CORNERS; corner++) {
                int index = this.getIndex(cellX + (corner >> 2), cellY + (corner >> 1 & 1), cellZ + (corner & 1));
                corners[corner] = index;
                System.arraycopy(this.fiddle, BiomeZoomKernels.AXES * index, offsets, BiomeZoomKernels.AXES * corner, BiomeZoomKernels.AXES);
            }
            kernels.closestCorners(offsets, closestCorners);
        } catch (Throwable t) {
            // Nothing has been written yet: the vanilla code fills the cell from the start.
            VectorX.BIOME_ZOOM.disable(t);
            return;
        }

        // Same order as vanilla, since a biome gets its palette index the first time it is written.
        for (int x = fromX; x <= toX; x++) {
            for (int z = fromZ; z <= toZ; z++) {
                for (int y = fromY; y <= toY; y++) {
                    int corner = (int) closestCorners[BiomeZoomKernels.index(x - 2 & 3, y - 2 & 3, z - 2 & 3)];
                    newBiomes.setUnchecked(x, y, z, this.noiseBiomes[corners[corner]]);
                }
            }
        }
        ci.cancel();
    }
}
