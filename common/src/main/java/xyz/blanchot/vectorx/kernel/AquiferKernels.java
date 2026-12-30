package xyz.blanchot.vectorx.kernel;

public interface AquiferKernels {

    int BLOCKS = 12;
    // 2 grid cells along x, 3 along y, 2 along z
    int CENTERS = 12;
    int NEAREST = 3;
    // BLOCKS, padded to write whole vectors
    int STRIDE = 16;
    int OUTPUT_LENGTH = NEAREST * STRIDE;

    // output[rank * STRIDE + i] is the key of the rank-th closest center to block minBlockY + i.
    // Squared distances must stay below 2^27.
    void nearestCenters(int[] horizontalSqr, int[] centerY, int minBlockY, int[] output);

    // Orders the centers like vanilla: closest first, and the last one searched wins ties.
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
