package xyz.blanchot.vectorx.kernel;

import java.util.Objects;

// Samples that only differ by their y coordinate, for one octave at a time.
public final class PerlinColumn {

    // a 512-bit vector of doubles
    public static final int STRIDE = 8;
    // PerlinNoise.wrap returns anything below this unchanged
    private static final double MAX_WRAPPED_Y = 1 << 23;

    private final int size;
    private final double[] y;
    private final Scratch scratch;
    private double maxAbsY;

    private int cellX;
    private double relativeX;
    private int cellZ;
    private double relativeZ;
    private double frequency;
    private double offsetY;
    private double smearY;

    public PerlinColumn(int size) {
        this.size = size;
        int paddedSize = paddedSize(size);
        this.y = new double[paddedSize];
        this.scratch = new Scratch(
                new long[paddedSize], new double[paddedSize], new double[paddedSize],
                new double[paddedSize], new double[paddedSize], new double[paddedSize], new double[paddedSize]);
    }

    public static int paddedSize(int size) {
        return (size + STRIDE - 1) / STRIDE * STRIDE;
    }

    public void setY(int index, double y) {
        Objects.checkIndex(index, size);
        this.y[index] = y;
        // a NaN stays
        this.maxAbsY = Math.max(index == 0 ? 0.0 : this.maxAbsY, Math.abs(y));
    }

    // x, z: coordinates of the column in this octave, with the offsets of the noise
    // smearY: yScale of ImprovedNoise.noise, whose yMax must be y * frequency
    // false if y is too far for the kernels
    public boolean setOctave(double x, double z, double frequency, double offsetY, double smearY) {
        this.cellX = floor(x);
        this.relativeX = x - this.cellX;
        this.cellZ = floor(z);
        this.relativeZ = z - this.cellZ;
        this.frequency = frequency;
        this.offsetY = offsetY;
        this.smearY = smearY;
        return this.maxAbsY * frequency < MAX_WRAPPED_Y;
    }

    // Mth.floor, which is not the same as Math.floor out of the int range
    public static int floor(double value) {
        int truncated = (int) value;
        return value < truncated ? truncated - 1 : truncated;
    }

    public static double smoothstep(double x) {
        return x * x * x * (x * (x * 6.0 - 15.0) + 10.0);
    }

    public static double lerp(double alpha, double a, double b) {
        return a + alpha * (b - a);
    }

    public int size() {
        return size;
    }

    public int paddedSize() {
        return y.length;
    }

    // paddedSize() values
    public double[] y() {
        return y;
    }

    public int cellX() {
        return cellX;
    }

    public double relativeX() {
        return relativeX;
    }

    public int cellZ() {
        return cellZ;
    }

    public double relativeZ() {
        return relativeZ;
    }

    public double frequency() {
        return frequency;
    }

    public double offsetY() {
        return offsetY;
    }

    public double smearY() {
        return smearY;
    }

    public Scratch scratch() {
        return scratch;
    }

    // For the kernels to use as they like, so that they don't allocate for each octave.
    // Each array has paddedSize() elements. The digits of an edge are its y and z.
    public record Scratch(long[] corners, double[] gradientY, double[] fadeY, double[] edge00, double[] edge10, double[] edge01, double[] edge11) {
    }
}
