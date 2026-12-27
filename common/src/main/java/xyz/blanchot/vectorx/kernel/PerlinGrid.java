package xyz.blanchot.vectorx.kernel;

import java.util.function.DoubleUnaryOperator;

/**
 * The sample coordinates of one octave, split into lattice cell and position in the cell. Each axis is computed once,
 * whereas vanilla computes the y axis again for every column.
 *
 * @param gradientY position used by the gradients, which {@code SmearedPerlinNoise} rounds down to a step
 * @param fadeY     interpolation factor, always derived from the exact position
 */
public record PerlinGrid(int[] cellX, float[] relativeX, int[] cellY, float[] gradientY, float[] fadeY, int[] cellZ, float[] relativeZ) {

    /**
     * @param smearY {@code SmearedPerlinNoise.fudgeYScale}, or 0 for plain Perlin noise
     * @param wrap   {@code GradientNoise.wrap}, not copied here because mods can change it
     */
    public static PerlinGrid create(Axis x, Axis y, Axis z, double smearY, DoubleUnaryOperator wrap) {
        int[] cellX = new int[x.size];
        float[] relativeX = new float[x.size];
        fillHorizontal(x, wrap, cellX, relativeX);
        int[] cellZ = new int[z.size];
        float[] relativeZ = new float[z.size];
        fillHorizontal(z, wrap, cellZ, relativeZ);

        int[] cellY = new int[y.size];
        float[] gradientY = new float[y.size];
        float[] fadeY = new float[y.size];
        for (int i = 0; i < y.size; i++) {
            double original = y.scaled(i);
            double position = wrap.applyAsDouble(original) + y.offset;
            int cell = floor(position);
            double relative = position - cell;
            cellY[i] = cell;
            gradientY[i] = (float) (smearY == 0.0 ? relative : relative - smear(original, relative, smearY));
            fadeY[i] = smoothstep((float) relative);
        }
        return new PerlinGrid(cellX, relativeX, cellY, gradientY, fadeY, cellZ, relativeZ);
    }

    private static void fillHorizontal(Axis axis, DoubleUnaryOperator wrap, int[] cells, float[] relatives) {
        for (int i = 0; i < axis.size; i++) {
            double position = wrap.applyAsDouble(axis.scaled(i)) + axis.offset;
            int cell = floor(position);
            cells[i] = cell;
            relatives[i] = (float) (position - cell);
        }
    }

    private static double smear(double original, double relative, double smearY) {
        double limit = original >= 0.0 && original < relative ? original : relative;
        return floor(limit / smearY + 1.0E-7F) * smearY;
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }

    public static float smoothstep(float x) {
        return x * x * x * (x * (x * 6.0F - 15.0F) + 10.0F);
    }

    public int sizeX() {
        return cellX.length;
    }

    public int sizeY() {
        return cellY.length;
    }

    public int sizeZ() {
        return cellZ.length;
    }

    public int size() {
        return cellX.length * cellY.length * cellZ.length;
    }

    /**
     * @param min  first block coordinate
     * @param step blocks between two samples
     */
    public record Axis(int size, int min, int step, double scale, double offset) {

        private double scaled(int index) {
            return (min + index * step) * scale;
        }
    }
}
