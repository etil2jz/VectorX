package xyz.blanchot.vectorx.kernel.scalar;

import xyz.blanchot.vectorx.kernel.BiomeZoomKernels;
import xyz.blanchot.vectorx.kernel.SelfDescribing;

import java.util.Objects;

public final class ScalarBiomeZoomKernels implements BiomeZoomKernels, SelfDescribing {

    public static final ScalarBiomeZoomKernels INSTANCE = new ScalarBiomeZoomKernels();

    private ScalarBiomeZoomKernels() {
    }

    @Override
    public void closestCorners(double[] offsets, long[] output) {
        Objects.checkFromIndexSize(0, OFFSETS_LENGTH, offsets.length);
        Objects.checkFromIndexSize(0, OUTPUT_LENGTH, output.length);

        // The squared distance along an axis only depends on one coordinate: 96 of them make up the 512 distances.
        double[] squares = new double[SIZE * OFFSETS_LENGTH];
        for (int corner = 0; corner < CORNERS; corner++) {
            for (int i = 0; i < SIZE; i++) {
                double dx = i / 4.0 - (corner >> 2) + offsets[AXES * corner];
                double dy = i / 4.0 - (corner >> 1 & 1) + offsets[AXES * corner + 1];
                double dz = i / 4.0 - (corner & 1) + offsets[AXES * corner + 2];
                squares[CORNERS * i + corner] = dx * dx;
                squares[CORNERS * (SIZE + i) + corner] = dy * dy;
                squares[CORNERS * (2 * SIZE + i) + corner] = dz * dz;
            }
        }

        for (int z = 0; z < SIZE; z++) {
            for (int x = 0; x < SIZE; x++) {
                for (int y = 0; y < SIZE; y++) {
                    output[BiomeZoomKernels.index(x, y, z)] = closestCorner(squares, CORNERS * x, CORNERS * (SIZE + y), CORNERS * (2 * SIZE + z));
                }
            }
        }
    }

    private static int closestCorner(double[] squares, int x, int y, int z) {
        int closest = 0;
        double minDistanceSqr = Double.POSITIVE_INFINITY;
        for (int corner = 0; corner < CORNERS; corner++) {
            // The order of the additions matters: it decides how the sum is rounded.
            double distanceSqr = squares[x + corner] + squares[y + corner] + squares[z + corner];
            closest = distanceSqr < minDistanceSqr ? corner : closest;
            minDistanceSqr = Math.min(minDistanceSqr, distanceSqr);
        }
        return closest;
    }

    @Override
    public String describe() {
        return "scalar reference backend for the closest corners of a biome cell";
    }
}
