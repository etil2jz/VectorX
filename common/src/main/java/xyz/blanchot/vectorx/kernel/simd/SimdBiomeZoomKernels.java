package xyz.blanchot.vectorx.kernel.simd;

import jdk.incubator.vector.DoubleVector;
import jdk.incubator.vector.LongVector;
import jdk.incubator.vector.VectorMask;
import jdk.incubator.vector.VectorOperators;
import jdk.incubator.vector.VectorSpecies;
import xyz.blanchot.vectorx.kernel.BiomeZoomKernels;
import xyz.blanchot.vectorx.kernel.SelfDescribing;

import java.util.Objects;

/** Handles one (x, y) column of blocks per lane, and the 4 blocks of the columns, along z, side by side. */
public final class SimdBiomeZoomKernels implements BiomeZoomKernels, SelfDescribing {

    public static final SimdBiomeZoomKernels INSTANCE = new SimdBiomeZoomKernels();

    private static final int COLUMNS = SIZE * SIZE;
    /** At most 512 bits: a vector must not hold more lanes than there are columns. */
    private static final VectorSpecies<Double> SPECIES =
            DoubleVector.SPECIES_PREFERRED.length() <= COLUMNS ? DoubleVector.SPECIES_PREFERRED : DoubleVector.SPECIES_512;
    private static final VectorSpecies<Long> LONG_SPECIES = SPECIES.withLanes(long.class);
    /** Coordinates of each column in the cell, in cell widths. */
    private static final double[] COLUMN_X = new double[COLUMNS];
    private static final double[] COLUMN_Y = new double[COLUMNS];

    static {
        for (int x = 0; x < SIZE; x++) {
            for (int y = 0; y < SIZE; y++) {
                COLUMN_X[BiomeZoomKernels.index(x, y, 0)] = x / 4.0;
                COLUMN_Y[BiomeZoomKernels.index(x, y, 0)] = y / 4.0;
            }
        }
    }

    private SimdBiomeZoomKernels() {
    }

    @Override
    public void closestCorners(double[] offsets, long[] output) {
        Objects.checkFromIndexSize(0, OFFSETS_LENGTH, offsets.length);
        Objects.checkFromIndexSize(0, OUTPUT_LENGTH, output.length);

        for (int column = 0; column < COLUMNS; column += SPECIES.length()) {
            DoubleVector x = DoubleVector.fromArray(SPECIES, COLUMN_X, column);
            DoubleVector y = DoubleVector.fromArray(SPECIES, COLUMN_Y, column);
            DoubleVector min0 = DoubleVector.broadcast(SPECIES, Double.POSITIVE_INFINITY);
            DoubleVector min1 = min0;
            DoubleVector min2 = min0;
            DoubleVector min3 = min0;
            LongVector closest0 = LongVector.zero(LONG_SPECIES);
            LongVector closest1 = closest0;
            LongVector closest2 = closest0;
            LongVector closest3 = closest0;
            for (int corner = 0; corner < CORNERS; corner++) {
                // Subtracting 0 or 1 from a multiple of 1/4 is exact, but the additions are not: vanilla's order is kept.
                DoubleVector dx = x.sub(corner >> 2).add(offsets[AXES * corner]);
                DoubleVector dy = y.sub(corner >> 1 & 1).add(offsets[AXES * corner + 1]);
                DoubleVector horizontalSqr = dx.mul(dx).add(dy.mul(dy));
                int farZ = corner & 1;
                double offsetZ = offsets[AXES * corner + 2];

                DoubleVector distanceSqr = horizontalSqr.add(square(0.0 - farZ + offsetZ));
                VectorMask<Long> closer = distanceSqr.compare(VectorOperators.LT, min0).cast(LONG_SPECIES);
                min0 = min0.min(distanceSqr);
                closest0 = closest0.blend(corner, closer);

                distanceSqr = horizontalSqr.add(square(0.25 - farZ + offsetZ));
                closer = distanceSqr.compare(VectorOperators.LT, min1).cast(LONG_SPECIES);
                min1 = min1.min(distanceSqr);
                closest1 = closest1.blend(corner, closer);

                distanceSqr = horizontalSqr.add(square(0.5 - farZ + offsetZ));
                closer = distanceSqr.compare(VectorOperators.LT, min2).cast(LONG_SPECIES);
                min2 = min2.min(distanceSqr);
                closest2 = closest2.blend(corner, closer);

                distanceSqr = horizontalSqr.add(square(0.75 - farZ + offsetZ));
                closer = distanceSqr.compare(VectorOperators.LT, min3).cast(LONG_SPECIES);
                min3 = min3.min(distanceSqr);
                closest3 = closest3.blend(corner, closer);
            }
            closest0.intoArray(output, column);
            closest1.intoArray(output, COLUMNS + column);
            closest2.intoArray(output, 2 * COLUMNS + column);
            closest3.intoArray(output, 3 * COLUMNS + column);
        }
    }

    /**
     * With 2 lanes, the JVM does not compile masks to vector instructions on x86: this backend was then 6 times slower
     * than vanilla in game. Without masks, it is still slower than the scalar one.
     */
    @Override
    public boolean isWorthwhile() {
        return SPECIES.length() >= 4;
    }

    private static double square(double value) {
        return value * value;
    }

    @Override
    public String describe() {
        return "species=" + SPECIES;
    }
}
