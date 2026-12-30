package xyz.blanchot.vectorx.kernel.simd;

import jdk.incubator.vector.DoubleVector;
import jdk.incubator.vector.LongVector;
import jdk.incubator.vector.VectorOperators;
import jdk.incubator.vector.VectorSpecies;
import xyz.blanchot.vectorx.kernel.PerlinColumn;
import xyz.blanchot.vectorx.kernel.PerlinHashes;
import xyz.blanchot.vectorx.kernel.PerlinNoiseKernels;
import xyz.blanchot.vectorx.kernel.SelfDescribing;

import java.util.Objects;

// The gradients of the 8 corners of a cell are packed in one long:
//
// bits   0-3  4-7  8-11 12-15 16-19 20-23 24-27 28-31
// x y z  000  100  010  110   001   101   011   111
//
// Many small methods, because C2 allocates the vectors of a method when it stops inlining into it.
public final class SimdPerlinNoiseKernels implements PerlinNoiseKernels, SelfDescribing {

    public static final SimdPerlinNoiseKernels INSTANCE = new SimdPerlinNoiseKernels();

    // at most 512 bits, columns are only padded to 8 samples
    private static final VectorSpecies<Double> DOUBLES =
            DoubleVector.SPECIES_PREFERRED.length() <= PerlinColumn.STRIDE ? DoubleVector.SPECIES_PREFERRED : DoubleVector.SPECIES_512;
    private static final VectorSpecies<Long> LONGS = VectorSpecies.of(long.class, DOUBLES.vectorShape());
    // Adding this to a double below 2^51 rounds it, and leaves the integer in the low bits.
    private static final double ROUNDER = 0x1.8p52;

    private static final LongVector ZERO = LongVector.zero(LONGS);
    private static final LongVector TWO = LongVector.broadcast(LONGS, 2);
    private static final LongVector EIGHT = LongVector.broadcast(LONGS, 8);
    private static final LongVector TWELVE = LongVector.broadcast(LONGS, 12);
    private static final LongVector THIRTEEN = LongVector.broadcast(LONGS, 13);

    private SimdPerlinNoiseKernels() {
    }

    @Override
    public void addNoise(double[] values, PerlinHashes hashes, PerlinColumn column, double amplitude, double factor) {
        Objects.requireNonNull(values, "values");
        Objects.requireNonNull(hashes, "hashes");
        int size = Objects.requireNonNull(column, "column").paddedSize();
        Objects.checkFromIndexSize(0, size, values.length);

        PerlinColumn.Scratch scratch = column.scratch();
        long[] corners = scratch.corners();
        double[] gradientY = scratch.gradientY();
        splitY(column, size, corners, gradientY, scratch.fadeY());
        if (column.smearY() != 0.0) {
            smearY(column, size, gradientY);
        }
        hashCorners(hashes.pairs(), hashes.gradientPairs(), column, corners);

        double x = column.relativeX();
        double z = column.relativeZ();
        double fadeX = PerlinColumn.smoothstep(x);
        edge(corners, 0, x, gradientY, 0.0, z, fadeX, size, scratch.edge00());
        edge(corners, 8, x, gradientY, 1.0, z, fadeX, size, scratch.edge10());
        edge(corners, 16, x, gradientY, 0.0, z - 1.0, fadeX, size, scratch.edge01());
        edge(corners, 24, x, gradientY, 1.0, z - 1.0, fadeX, size, scratch.edge11());
        blend(scratch, size, PerlinColumn.smoothstep(z), amplitude, factor, values);
    }

    private static void splitY(PerlinColumn column, int size, long[] cells, double[] relativeY, double[] fadeY) {
        for (int i = 0; i < size; i += DOUBLES.length()) {
            DoubleVector position = DoubleVector.fromArray(DOUBLES, column.y(), i).mul(column.frequency()).add(column.offsetY());
            DoubleVector cell = floor(position);
            DoubleVector relative = position.sub(cell);
            cell.add(ROUNDER).reinterpretAsLongs().intoArray(cells, i);
            relative.intoArray(relativeY, i);
            // PerlinColumn.smoothstep
            relative.mul(relative).mul(relative).mul(relative.mul(relative.mul(6.0).sub(15.0)).add(10.0)).intoArray(fadeY, i);
        }
    }

    private static void smearY(PerlinColumn column, int size, double[] relativeY) {
        double smearY = column.smearY();
        for (int i = 0; i < size; i += DOUBLES.length()) {
            DoubleVector scaled = DoubleVector.fromArray(DOUBLES, column.y(), i).mul(column.frequency());
            DoubleVector relative = DoubleVector.fromArray(DOUBLES, relativeY, i);
            DoubleVector limit = relative.min(scaled).blend(relative, scaled.compare(VectorOperators.LT, 0.0));
            relative.sub(floor(limit.div(smearY).add(1.0E-7F)).mul(smearY)).intoArray(relativeY, i);
        }
    }

    // A masked subtraction would allocate vectors.
    private static DoubleVector floor(DoubleVector value) {
        DoubleVector rounded = value.add(ROUNDER).sub(ROUNDER);
        return rounded.blend(rounded.sub(1.0), rounded.compare(VectorOperators.GT, value));
    }

    // Replaces each cell with its packed gradients.
    private static void hashCorners(short[] pairs, int[] gradientPairs, PerlinColumn column, long[] cells) {
        int x0 = pairs[column.cellX() & 0xFF];
        int x1 = x0 >> 8;
        int z = column.cellZ();
        int size = column.size();
        int previousCell = -1;
        long corners = 0;
        for (int i = 0; i < size; i++) {
            int y = (int) cells[i] & 0xFF;
            // low frequency octaves often stay in the same cell
            if (y != previousCell) {
                previousCell = y;
                int near = pairs[x0 + y & 0xFF];
                int far = pairs[x1 + y & 0xFF];
                corners = gradientPairs[near + z & 0xFF]
                        | gradientPairs[far + z & 0xFF] << 4
                        | gradientPairs[(near >> 8) + z & 0xFF] << 8
                        | (long) gradientPairs[(far >> 8) + z & 0xFF] << 12;
            }
            cells[i] = corners;
        }
    }

    // Interpolates two corners along x.
    // shift: position of the first one in the packed gradients
    private static void edge(long[] packedCorners, int shift, double x, double[] gradientY, double cornerY, double z, double fadeX, int size, double[] output) {
        for (int i = 0; i < size; i += DOUBLES.length()) {
            LongVector corners = LongVector.fromArray(LONGS, packedCorners, i).lanewise(VectorOperators.LSHR, shift);
            DoubleVector y = DoubleVector.fromArray(DOUBLES, gradientY, i).sub(cornerY);
            DoubleVector first = dot(corners, x, y, z);
            DoubleVector second = dot(corners.lanewise(VectorOperators.LSHR, 4), x - 1.0, y, z);
            first.add(second.sub(first).mul(fadeX)).intoArray(output, i);
        }
    }

    // Each gradient is the sum of two coordinates, with their signs in its low bits:
    // x and y below 4, x and z below 8, y and z from there, except 12 and 14 which are y and x.
    // Vanilla also adds the third coordinate times 0, which changes nothing.
    private static DoubleVector dot(LongVector gradient, double x, DoubleVector y, double z) {
        LongVector bitsX = DoubleVector.broadcast(DOUBLES, x).reinterpretAsLongs();
        LongVector bitsY = y.reinterpretAsLongs();
        LongVector bitsZ = DoubleVector.broadcast(DOUBLES, z).reinterpretAsLongs();
        LongVector first = bitsY.blend(bitsX, gradient.and(EIGHT).eq(ZERO));
        LongVector second = bitsZ.blend(bitsY, gradient.and(TWELVE).eq(ZERO)).blend(bitsX, gradient.and(THIRTEEN).eq(TWELVE));
        LongVector firstSign = gradient.lanewise(VectorOperators.LSHL, 63);
        LongVector secondSign = gradient.and(TWO).lanewise(VectorOperators.LSHL, 62);
        return first.lanewise(VectorOperators.XOR, firstSign).reinterpretAsDoubles()
                .add(second.lanewise(VectorOperators.XOR, secondSign).reinterpretAsDoubles());
    }

    // C2 vectorizes this loop.
    private static void blend(PerlinColumn.Scratch scratch, int size, double fadeZ, double amplitude, double factor, double[] values) {
        double[] fadeY = scratch.fadeY();
        double[] edge00 = scratch.edge00();
        double[] edge10 = scratch.edge10();
        double[] edge01 = scratch.edge01();
        double[] edge11 = scratch.edge11();
        for (int i = 0; i < size; i++) {
            double near = edge00[i] + fadeY[i] * (edge10[i] - edge00[i]);
            double far = edge01[i] + fadeY[i] * (edge11[i] - edge01[i]);
            values[i] += amplitude * (near + fadeZ * (far - near)) * factor;
        }
    }

    @Override
    public int batchSize() {
        return PerlinColumn.STRIDE;
    }

    // With 2 lanes: slower than scalar, and the JVM doesn't compile masks to vector instructions on x86.
    @Override
    public boolean isWorthwhile() {
        return DOUBLES.length() >= 4;
    }

    @Override
    public String describe() {
        return "species=" + DOUBLES;
    }
}
