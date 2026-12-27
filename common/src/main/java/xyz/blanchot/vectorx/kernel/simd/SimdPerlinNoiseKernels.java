package xyz.blanchot.vectorx.kernel.simd;

import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.IntVector;
import jdk.incubator.vector.VectorMask;
import jdk.incubator.vector.VectorOperators;
import jdk.incubator.vector.VectorSpecies;
import xyz.blanchot.vectorx.kernel.PerlinGrid;
import xyz.blanchot.vectorx.kernel.PerlinNoiseKernels;
import xyz.blanchot.vectorx.kernel.SelfDescribing;
import xyz.blanchot.vectorx.kernel.scalar.ScalarPerlinNoiseKernels;

import java.util.Objects;

/**
 * Vectorizes the noise along y. There are only 16 gradients, so the 8 corners of a cell fit in one int, 4 bits each:
 * <pre>
 * bits   0-3  4-7  8-11 12-15 16-19 20-23 24-27 28-31
 * x y z  000  100  001  101   010   110   011   111
 * </pre>
 * Each lane holds the corners of its own sample and looks their gradients up in vectors, so neighbouring samples do not
 * have to be in the same cell.
 * <p>
 * The vector code is written out in {@code plane8} and {@code plane16} instead of using a helper per corner: C2 does not
 * inline a helper of that size once it has been compiled on its own, and then allocates every vector it exchanges.
 */
public final class SimdPerlinNoiseKernels implements PerlinNoiseKernels, SelfDescribing {

    public static final SimdPerlinNoiseKernels INSTANCE = new SimdPerlinNoiseKernels();

    private static final VectorSpecies<Float> FLOATS = FloatVector.SPECIES_PREFERRED;
    private static final VectorSpecies<Integer> INTS = VectorSpecies.of(int.class, FLOATS.vectorShape());
    // The gradient lookups are only written for these widths.
    private static final boolean SUPPORTED_WIDTH = FLOATS.length() == 8 || FLOATS.length() == 16;

    // Float bits, because the lookup index has to be an IntVector.
    private static final int[] GRADIENT_X = bits(ScalarPerlinNoiseKernels.gradientX());
    private static final int[] GRADIENT_Y = bits(ScalarPerlinNoiseKernels.gradientY());
    private static final int[] GRADIENT_Z = bits(ScalarPerlinNoiseKernels.gradientZ());

    private SimdPerlinNoiseKernels() {
    }

    private static int[] bits(float[] values) {
        int[] bits = new int[values.length];
        for (int i = 0; i < values.length; i++) {
            bits[i] = Float.floatToRawIntBits(values[i]);
        }
        return bits;
    }

    @Override
    public void addNoise(float[] values, byte[] perms, PerlinGrid grid, float amplitude) {
        int sizeY = Objects.requireNonNull(grid, "grid").sizeY();
        if (!SUPPORTED_WIDTH || sizeY < FLOATS.length()) {
            ScalarPerlinNoiseKernels.INSTANCE.addNoise(values, perms, grid, amplitude);
            return;
        }
        Objects.requireNonNull(values, "values");
        Objects.requireNonNull(perms, "perms");
        int size = grid.size();
        Objects.checkFromIndexSize(0, size, values.length);

        // The distinct cells crossed by a column, and the one each sample is in.
        int[] cellY = grid.cellY();
        int[] cells = new int[sizeY];
        int[] cellOfSample = new int[sizeY];
        int cellCount = 0;
        for (int y = 0; y < sizeY; y++) {
            if (y == 0 || cellY[y] != cellY[y - 1]) {
                cells[cellCount++] = cellY[y];
            }
            cellOfSample[y] = cellCount - 1;
        }

        short[] gradientPairs = gradientPairs(perms);
        int[] xyHashes = new int[4 * cellCount];
        int[] cornersPerCell = new int[cellCount];
        boolean oneSamplePerCell = cellCount == sizeY;
        int[] corners = oneSamplePerCell ? cornersPerCell : new int[sizeY];
        float[] near = new float[sizeY];
        float[] far = new float[sizeY];
        float[] noise = new float[size];

        int offset = 0;
        for (int x = 0; x < grid.sizeX(); x++) {
            float relativeX = grid.relativeX()[x];
            hashXy(perms, grid.cellX()[x], cells, cellCount, xyHashes);
            for (int z = 0; z < grid.sizeZ(); z++) {
                float relativeZ = grid.relativeZ()[z];
                // Low frequency octaves often stay in the same cell from one column to the next.
                if (z == 0 || grid.cellZ()[z] != grid.cellZ()[z - 1]) {
                    hashCorners(gradientPairs, xyHashes, grid.cellZ()[z], cornersPerCell);
                    if (!oneSamplePerCell) {
                        for (int y = 0; y < sizeY; y++) {
                            corners[y] = cornersPerCell[cellOfSample[y]];
                        }
                    }
                }
                plane(corners, 0, relativeX, relativeZ, grid, near);
                plane(corners, 8, relativeX, relativeZ - 1.0F, grid, far);
                blend(near, far, PerlinGrid.smoothstep(relativeZ), amplitude, noise, offset);
                offset += sizeY;
            }
        }

        for (int i = 0; i < size; i++) {
            values[i] += noise[i];
        }
    }

    /** The gradients at z and z + 1 for each hash, 8 bits apart as in the corners. */
    private static short[] gradientPairs(byte[] perms) {
        short[] pairs = new short[256];
        for (int i = 0; i < 256; i++) {
            pairs[i] = (short) (perms[i] & 0xF | (perms[i + 1 & 0xFF] & 0xF) << 8);
        }
        return pairs;
    }

    private static void hashXy(byte[] perms, int cellX, int[] cells, int cellCount, int[] xyHashes) {
        int x0 = perms[cellX & 0xFF] & 0xFF;
        int x1 = perms[cellX + 1 & 0xFF] & 0xFF;
        for (int i = 0; i < cellCount; i++) {
            int y = cells[i];
            xyHashes[4 * i] = perms[x0 + y & 0xFF] & 0xFF;
            xyHashes[4 * i + 1] = perms[x1 + y & 0xFF] & 0xFF;
            xyHashes[4 * i + 2] = perms[x0 + y + 1 & 0xFF] & 0xFF;
            xyHashes[4 * i + 3] = perms[x1 + y + 1 & 0xFF] & 0xFF;
        }
    }

    private static void hashCorners(short[] gradientPairs, int[] xyHashes, int cellZ, int[] cornersPerCell) {
        for (int i = 0; i < cornersPerCell.length; i++) {
            cornersPerCell[i] = gradientPairs[xyHashes[4 * i] + cellZ & 0xFF]
                    | gradientPairs[xyHashes[4 * i + 1] + cellZ & 0xFF] << 4
                    | gradientPairs[xyHashes[4 * i + 2] + cellZ & 0xFF] << 16
                    | gradientPairs[xyHashes[4 * i + 3] + cellZ & 0xFF] << 20;
        }
    }

    /**
     * Interpolates the 4 corners of one z side along x, then y.
     *
     * @param shift 0 for the corners at z, 8 for those at z + 1
     */
    private static void plane(int[] corners, int shift, float relativeX, float relativeZ, PerlinGrid grid, float[] output) {
        float[] gradientY = grid.gradientY();
        float[] fadeY = grid.fadeY();
        int bound = FLOATS.loopBound(output.length);
        if (FLOATS.length() == 16) {
            plane16(corners, shift, relativeX, relativeZ, gradientY, fadeY, output, bound);
        } else {
            plane8(corners, shift, relativeX, relativeZ, gradientY, fadeY, output, bound);
        }

        float fadeX = PerlinGrid.smoothstep(relativeX);
        for (int i = bound; i < output.length; i++) {
            int packed = corners[i] >>> shift;
            float bottom = gradientY[i];
            float top = bottom - 1.0F;
            float y0 = lerp(fadeX, dot(packed, relativeX, bottom, relativeZ), dot(packed >>> 4, relativeX - 1.0F, bottom, relativeZ));
            float y1 = lerp(fadeX, dot(packed >>> 16, relativeX, top, relativeZ), dot(packed >>> 20, relativeX - 1.0F, top, relativeZ));
            output[i] = lerp(fadeY[i], y0, y1);
        }
    }

    /** All 16 gradients fit in one vector. */
    private static void plane16(int[] cornersPerSample, int shift, float relativeX, float relativeZ, float[] gradientY, float[] fadeY, float[] output, int bound) {
        IntVector tableX = IntVector.fromArray(INTS, GRADIENT_X, 0);
        IntVector tableY = IntVector.fromArray(INTS, GRADIENT_Y, 0);
        IntVector tableZ = IntVector.fromArray(INTS, GRADIENT_Z, 0);
        float fadeX = PerlinGrid.smoothstep(relativeX);
        float relativeX1 = relativeX - 1.0F;
        for (int i = 0; i < bound; i += FLOATS.length()) {
            IntVector corners = IntVector.fromArray(INTS, cornersPerSample, i).lanewise(VectorOperators.LSHR, shift);
            FloatVector bottom = FloatVector.fromArray(FLOATS, gradientY, i);
            FloatVector top = bottom.sub(1.0F);
            IntVector c00 = corners.and(15);
            FloatVector c00Dot = c00.selectFrom(tableX).reinterpretAsFloats().mul(relativeX)
                    .add(c00.selectFrom(tableZ).reinterpretAsFloats().mul(relativeZ))
                    .add(c00.selectFrom(tableY).reinterpretAsFloats().mul(bottom));
            IntVector c10 = corners.lanewise(VectorOperators.LSHR, 4).and(15);
            FloatVector c10Dot = c10.selectFrom(tableX).reinterpretAsFloats().mul(relativeX1)
                    .add(c10.selectFrom(tableZ).reinterpretAsFloats().mul(relativeZ))
                    .add(c10.selectFrom(tableY).reinterpretAsFloats().mul(bottom));
            IntVector c01 = corners.lanewise(VectorOperators.LSHR, 16).and(15);
            FloatVector c01Dot = c01.selectFrom(tableX).reinterpretAsFloats().mul(relativeX)
                    .add(c01.selectFrom(tableZ).reinterpretAsFloats().mul(relativeZ))
                    .add(c01.selectFrom(tableY).reinterpretAsFloats().mul(top));
            IntVector c11 = corners.lanewise(VectorOperators.LSHR, 20).and(15);
            FloatVector c11Dot = c11.selectFrom(tableX).reinterpretAsFloats().mul(relativeX1)
                    .add(c11.selectFrom(tableZ).reinterpretAsFloats().mul(relativeZ))
                    .add(c11.selectFrom(tableY).reinterpretAsFloats().mul(top));
            FloatVector y0 = c00Dot.add(c10Dot.sub(c00Dot).mul(fadeX));
            FloatVector y1 = c01Dot.add(c11Dot.sub(c01Dot).mul(fadeX));
            y0.add(FloatVector.fromArray(FLOATS, fadeY, i).mul(y1.sub(y0))).intoArray(output, i);
        }
    }

    /** The gradients take two vectors, the high bit of the index selects which. */
    private static void plane8(int[] cornersPerSample, int shift, float relativeX, float relativeZ, float[] gradientY, float[] fadeY, float[] output, int bound) {
        IntVector lowX = IntVector.fromArray(INTS, GRADIENT_X, 0);
        IntVector highX = IntVector.fromArray(INTS, GRADIENT_X, 8);
        IntVector lowY = IntVector.fromArray(INTS, GRADIENT_Y, 0);
        IntVector highY = IntVector.fromArray(INTS, GRADIENT_Y, 8);
        IntVector lowZ = IntVector.fromArray(INTS, GRADIENT_Z, 0);
        IntVector highZ = IntVector.fromArray(INTS, GRADIENT_Z, 8);
        float fadeX = PerlinGrid.smoothstep(relativeX);
        float relativeX1 = relativeX - 1.0F;
        for (int i = 0; i < bound; i += FLOATS.length()) {
            IntVector corners = IntVector.fromArray(INTS, cornersPerSample, i).lanewise(VectorOperators.LSHR, shift);
            FloatVector bottom = FloatVector.fromArray(FLOATS, gradientY, i);
            FloatVector top = bottom.sub(1.0F);
            IntVector c00 = corners.and(7);
            VectorMask<Integer> c00High = corners.and(0x8).compare(VectorOperators.NE, 0);
            FloatVector c00Dot = c00.selectFrom(lowX).blend(c00.selectFrom(highX), c00High).reinterpretAsFloats().mul(relativeX)
                    .add(c00.selectFrom(lowZ).blend(c00.selectFrom(highZ), c00High).reinterpretAsFloats().mul(relativeZ))
                    .add(c00.selectFrom(lowY).blend(c00.selectFrom(highY), c00High).reinterpretAsFloats().mul(bottom));
            IntVector c10 = corners.lanewise(VectorOperators.LSHR, 4).and(7);
            VectorMask<Integer> c10High = corners.and(0x80).compare(VectorOperators.NE, 0);
            FloatVector c10Dot = c10.selectFrom(lowX).blend(c10.selectFrom(highX), c10High).reinterpretAsFloats().mul(relativeX1)
                    .add(c10.selectFrom(lowZ).blend(c10.selectFrom(highZ), c10High).reinterpretAsFloats().mul(relativeZ))
                    .add(c10.selectFrom(lowY).blend(c10.selectFrom(highY), c10High).reinterpretAsFloats().mul(bottom));
            IntVector c01 = corners.lanewise(VectorOperators.LSHR, 16).and(7);
            VectorMask<Integer> c01High = corners.and(0x80000).compare(VectorOperators.NE, 0);
            FloatVector c01Dot = c01.selectFrom(lowX).blend(c01.selectFrom(highX), c01High).reinterpretAsFloats().mul(relativeX)
                    .add(c01.selectFrom(lowZ).blend(c01.selectFrom(highZ), c01High).reinterpretAsFloats().mul(relativeZ))
                    .add(c01.selectFrom(lowY).blend(c01.selectFrom(highY), c01High).reinterpretAsFloats().mul(top));
            IntVector c11 = corners.lanewise(VectorOperators.LSHR, 20).and(7);
            VectorMask<Integer> c11High = corners.and(0x800000).compare(VectorOperators.NE, 0);
            FloatVector c11Dot = c11.selectFrom(lowX).blend(c11.selectFrom(highX), c11High).reinterpretAsFloats().mul(relativeX1)
                    .add(c11.selectFrom(lowZ).blend(c11.selectFrom(highZ), c11High).reinterpretAsFloats().mul(relativeZ))
                    .add(c11.selectFrom(lowY).blend(c11.selectFrom(highY), c11High).reinterpretAsFloats().mul(top));
            FloatVector y0 = c00Dot.add(c10Dot.sub(c00Dot).mul(fadeX));
            FloatVector y1 = c01Dot.add(c11Dot.sub(c01Dot).mul(fadeX));
            y0.add(FloatVector.fromArray(FLOATS, fadeY, i).mul(y1.sub(y0))).intoArray(output, i);
        }
    }

    /** Simple enough for C2 to vectorize by itself, remainder included. */
    private static void blend(float[] near, float[] far, float fadeZ, float amplitude, float[] noise, int offset) {
        for (int i = 0; i < near.length; i++) {
            noise[offset + i] = amplitude * (near[i] + fadeZ * (far[i] - near[i]));
        }
    }

    private static float dot(int gradient, float x, float y, float z) {
        int index = gradient & 15;
        return Float.intBitsToFloat(GRADIENT_X[index]) * x + Float.intBitsToFloat(GRADIENT_Z[index]) * z + Float.intBitsToFloat(GRADIENT_Y[index]) * y;
    }

    private static float lerp(float alpha, float a, float b) {
        return a + alpha * (b - a);
    }

    @Override
    public String describe() {
        return "species=" + FLOATS + (SUPPORTED_WIDTH ? "; vectorizes columns of at least " + FLOATS.length() + " samples" : "; unsupported width, runs the scalar loop");
    }
}
