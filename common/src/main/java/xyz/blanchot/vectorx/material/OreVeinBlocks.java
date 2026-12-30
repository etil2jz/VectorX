package xyz.blanchot.vectorx.material;

import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.OreVeinRule;
import xyz.blanchot.vectorx.mixin.DensityBufferAccessor;

final class OreVeinBlocks {

    private final DensityVolume volume;
    private final int minY;
    private final int sizeY;
    // one bit per block, null if there are none
    private final long[] blocks;

    private boolean hasLastColumn;
    private int columnX;
    private int columnZ;
    private int columnStart;

    // densities can be longer than the volume when it comes from a pool
    OreVeinBlocks(DensityVolume volume, float[] densities) {
        this.volume = volume;
        this.minY = volume.minBlockY();
        this.sizeY = volume.sizeY();
        int size = volume.size();
        long[] bits = new long[(size + Long.SIZE - 1) / Long.SIZE];
        boolean empty = true;
        for (int i = 0; i < size; i++) {
            // not >, NaN has to be kept like in vanilla
            if (!(densities[i] <= 0.0F)) {
                bits[i >> 6] |= 1L << i;
                empty = false;
            }
        }
        this.blocks = empty ? null : bits;
    }

    // null if the densities are not known in advance
    static OreVeinBlocks of(OreVeinRule rule, MaterialRuleContext context) {
        // same call as the compiled rule, which returns the same instance
        if (context.getDensitiesInChunk(rule.density(), true) instanceof PrefilledDensities densities
                && densities.vectorx$buffer() instanceof DensityBufferAccessor buffer
                && hasEveryBlock(densities.vectorx$volume())) {
            return new OreVeinBlocks(densities.vectorx$volume(), buffer.vectorx$values());
        }
        return null;
    }

    private static boolean hasEveryBlock(DensityVolume volume) {
        return volume.stepBlockX() == 1 && volume.stepBlockY() == 1 && volume.stepBlockZ() == 1;
    }

    boolean isEmpty() {
        return blocks == null;
    }

    boolean hasColumn(int blockX, int blockZ) {
        return volume.indexOfBlock(blockX, minY, blockZ) != DensityVolume.NO_BLOCK;
    }

    int minY() {
        return minY;
    }

    int maxY() {
        return volume.maxBlockY();
    }

    boolean mayContain(int blockX, int blockY, int blockZ) {
        if (!hasLastColumn || blockX != columnX || blockZ != columnZ) {
            columnStart = volume.indexOfBlock(blockX, minY, blockZ);
            columnX = blockX;
            columnZ = blockZ;
            hasLastColumn = true;
        }
        int indexY = blockY - minY;
        if (columnStart == DensityVolume.NO_BLOCK || indexY < 0 || indexY >= sizeY) {
            return true;
        }
        int index = columnStart + indexY;
        return blocks != null && (blocks[index >> 6] >>> index & 1) != 0;
    }
}
