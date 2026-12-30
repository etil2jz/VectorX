package xyz.blanchot.vectorx.kernel;

public interface BiomeZoomKernels {

    int SIZE = 4;
    // far end of the cell along x if i & 4, y if i & 2, z if i & 1
    int CORNERS = 8;
    int AXES = 3;
    int OFFSETS_LENGTH = CORNERS * AXES;
    int OUTPUT_LENGTH = SIZE * SIZE * SIZE;

    // offsets[AXES * corner + axis] is in cell widths. Ties go to the first corner.
    void closestCorners(double[] offsets, long[] output);

    // false if scalar is faster on this CPU
    default boolean isWorthwhile() {
        return true;
    }

    static int index(int x, int y, int z) {
        return (z * SIZE + x) * SIZE + y;
    }
}
