package xyz.blanchot.vectorx.kernel;

/**
 * Finds which of its 8 corners each block of a biome cell takes its biome from: the closest one, once each corner has
 * been moved by its own random offset. A cell is 4 blocks wide, and its corners are the samples of the noise biomes.
 */
public interface BiomeZoomKernels {

    /** Width of a cell, in blocks. */
    int SIZE = 4;
    /** Corner {@code i} is at the far end of the cell along x if {@code i & 4}, along y if {@code i & 2}, along z if {@code i & 1}. */
    int CORNERS = 8;
    /** Offsets per corner: along x, y and z, in this order. */
    int AXES = 3;
    int OFFSETS_LENGTH = CORNERS * AXES;
    int OUTPUT_LENGTH = SIZE * SIZE * SIZE;

    /**
     * Writes the closest corner to the block at {@code (x, y, z)} in the cell to {@code output[index(x, y, z)]}. At the
     * same distance, the first corner wins.
     *
     * @param offsets the offset of {@code corner} along {@code axis} is at {@code AXES * corner + axis}, in cell widths
     */
    void closestCorners(double[] offsets, long[] output);

    /** @return false if the scalar backend is faster than this one on the current CPU */
    default boolean isWorthwhile() {
        return true;
    }

    static int index(int x, int y, int z) {
        return (z * SIZE + x) * SIZE + y;
    }
}
