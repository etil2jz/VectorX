package xyz.blanchot.vectorx.kernel;

/**
 * Finds the aquifer centers closest to each block of a slab: {@link #BLOCKS} blocks on top of each other that share the
 * same {@link #CENTERS} candidate centers.
 */
public interface AquiferKernels {

    /** Height of an aquifer grid cell, so of the run of blocks that share the same candidates. */
    int BLOCKS = 12;
    /** Candidates per block: 2 grid cells along x, 3 along y, 2 along z. */
    int CENTERS = 12;
    /** How many of the closest centers are kept. */
    int NEAREST = 4;
    /** Slots of {@code output} per rank: {@link #BLOCKS}, padded so that whole vectors can be written. */
    int STRIDE = 16;
    int OUTPUT_LENGTH = NEAREST * STRIDE;

    /**
     * For the block at {@code minBlockY + i}, writes its {@code rank}-th closest center to
     * {@code output[rank * STRIDE + i]}, to be read with {@link #distanceSqr} and {@link #center}. Slots past
     * {@link #BLOCKS} in each rank hold unspecified values.
     *
     * @param horizontalSqr for each center, its squared distance to the column of blocks; squared distances must stay
     *                      below 2^27, which leaves a lot of room: they do not exceed 2^24 + 2^11 in a Minecraft world
     */
    void nearestCenters(int[] horizontalSqr, int[] centerY, int minBlockY, int[] output);

    /**
     * Packs a distance and its center so that comparing two keys orders the centers like vanilla: closest first and, at
     * the same distance, the one that comes last in the search first.
     */
    static int key(int distanceSqr, int center) {
        return distanceSqr << 4 | (CENTERS - 1 - center);
    }

    static int distanceSqr(int key) {
        return key >> 4;
    }

    static int center(int key) {
        return CENTERS - 1 - (key & 15);
    }
}
