package xyz.blanchot.vectorx.material;

import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.OreVeinRule;
import xyz.blanchot.vectorx.mixin.DensityBufferAccessor;

/**
 * The blocks of a chunk where the density of an ore vein lets it place something, which are few: most chunks have none.
 */
final class OreVeinBlocks {

    private final DensityVolume volume;
    private final int minY;
    private final int sizeY;
    /** One bit per block of {@link #volume}, or {@code null} if there are none. */
    private final long[] blocks;

    private boolean hasLastColumn;
    private int columnX;
    private int columnZ;
    /** The index of the lowest block of the column, or {@link DensityVolume#NO_BLOCK} outside the volume. */
    private int columnStart;

    /**
     * @param volume    must have a density for every block
     * @param densities may be longer than the volume, when it comes from a pool
     */
    OreVeinBlocks(DensityVolume volume, float[] densities) {
        this.volume = volume;
        this.minY = volume.minBlockY();
        this.sizeY = volume.sizeY();
        int size = volume.size();
        long[] bits = new long[(size + Long.SIZE - 1) / Long.SIZE];
        boolean empty = true;
        for (int i = 0; i < size; i++) {
            // The exact opposite of what vanilla skips, NaN included.
            if (!(densities[i] <= 0.0F)) {
                bits[i >> 6] |= 1L << i;
                empty = false;
            }
        }
        this.blocks = empty ? null : bits;
    }

    /**
     * @return {@code null} if the densities are not known in advance
     */
    static OreVeinBlocks of(OreVeinRule rule, MaterialRuleContext context) {
        // The same call as the rule when it is compiled, which returns the same instance.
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

    /** Called for each block of a column in turn, hence the memory of the last one. */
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
