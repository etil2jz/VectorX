package xyz.blanchot.vectorx.kernel.scalar;

import xyz.blanchot.vectorx.kernel.PerlinGrid;
import xyz.blanchot.vectorx.kernel.PerlinNoiseKernels;
import xyz.blanchot.vectorx.kernel.SelfDescribing;

import java.util.Objects;

/**
 * Same operations as {@code PerlinNoise.addToVolume}, in the same order. Faster than vanilla even without vectors: the y
 * axis comes precomputed from the grid, and consecutive samples of a cell share their gradients.
 */
public final class ScalarPerlinNoiseKernels implements PerlinNoiseKernels, SelfDescribing {

    public static final ScalarPerlinNoiseKernels INSTANCE = new ScalarPerlinNoiseKernels();

    // GradientNoise.GRADIENT, one array per component.
    private static final float[] GRADIENT_X = {1, -1, 1, -1, 1, -1, 1, -1, 0, 0, 0, 0, 1, 0, -1, 0};
    private static final float[] GRADIENT_Y = {1, 1, -1, -1, 0, 0, 0, 0, 1, -1, 1, -1, 1, -1, 1, -1};
    private static final float[] GRADIENT_Z = {0, 0, 0, 0, 1, 1, -1, -1, 1, 1, -1, -1, 0, 1, 0, -1};

    private ScalarPerlinNoiseKernels() {
    }

    public static float[] gradientX() {
        return GRADIENT_X.clone();
    }

    public static float[] gradientY() {
        return GRADIENT_Y.clone();
    }

    public static float[] gradientZ() {
        return GRADIENT_Z.clone();
    }

    private static int permute(byte[] perms, int x) {
        return perms[x & 0xFF] & 0xFF;
    }

    private static int gradient(byte[] perms, int x) {
        return perms[x & 0xFF] & 0xF;
    }

    private static float dotXz(int gradient, float x, float z) {
        return GRADIENT_X[gradient] * x + GRADIENT_Z[gradient] * z;
    }

    private static float lerp(float alpha, float a, float b) {
        return a + alpha * (b - a);
    }

    @Override
    public void addNoise(float[] values, byte[] perms, PerlinGrid grid, float amplitude) {
        Objects.requireNonNull(values, "values");
        Objects.requireNonNull(perms, "perms");
        Objects.requireNonNull(grid, "grid");
        int size = grid.size();
        Objects.checkFromIndexSize(0, size, values.length);

        float[] noise = new float[size];
        int offset = 0;
        for (int x = 0; x < grid.sizeX(); x++) {
            int x0 = permute(perms, grid.cellX()[x]);
            int x1 = permute(perms, grid.cellX()[x] + 1);
            for (int z = 0; z < grid.sizeZ(); z++) {
                fillColumn(noise, offset, perms, x0, x1, grid.cellZ()[z], grid.relativeX()[x], grid.relativeZ()[z], grid, amplitude);
                offset += grid.sizeY();
            }
        }

        for (int i = 0; i < size; i++) {
            values[i] += noise[i];
        }
    }

    private static void fillColumn(float[] noise, int offset, byte[] perms, int x0, int x1, int cellZ, float relativeX, float relativeZ, PerlinGrid grid, float amplitude) {
        int[] cellsY = grid.cellY();
        float[] gradientY = grid.gradientY();
        float[] fadeY = grid.fadeY();
        float fadeX = PerlinGrid.smoothstep(relativeX);
        float fadeZ = PerlinGrid.smoothstep(relativeZ);

        int y = 0;
        while (y < cellsY.length) {
            int cellY = cellsY[y];
            int end = y + 1;
            while (end < cellsY.length && cellsY[end] == cellY) {
                end++;
            }

            int xy00 = permute(perms, x0 + cellY) + cellZ;
            int xy01 = permute(perms, x0 + cellY + 1) + cellZ;
            int xy10 = permute(perms, x1 + cellY) + cellZ;
            int xy11 = permute(perms, x1 + cellY + 1) + cellZ;
            int g000 = gradient(perms, xy00);
            int g100 = gradient(perms, xy10);
            int g010 = gradient(perms, xy01);
            int g110 = gradient(perms, xy11);
            int g001 = gradient(perms, xy00 + 1);
            int g101 = gradient(perms, xy10 + 1);
            int g011 = gradient(perms, xy01 + 1);
            int g111 = gradient(perms, xy11 + 1);

            float d000 = dotXz(g000, relativeX, relativeZ);
            float d100 = dotXz(g100, relativeX - 1.0F, relativeZ);
            float d010 = dotXz(g010, relativeX, relativeZ);
            float d110 = dotXz(g110, relativeX - 1.0F, relativeZ);
            float d001 = dotXz(g001, relativeX, relativeZ - 1.0F);
            float d101 = dotXz(g101, relativeX - 1.0F, relativeZ - 1.0F);
            float d011 = dotXz(g011, relativeX, relativeZ - 1.0F);
            float d111 = dotXz(g111, relativeX - 1.0F, relativeZ - 1.0F);

            float y000 = GRADIENT_Y[g000];
            float y100 = GRADIENT_Y[g100];
            float y010 = GRADIENT_Y[g010];
            float y110 = GRADIENT_Y[g110];
            float y001 = GRADIENT_Y[g001];
            float y101 = GRADIENT_Y[g101];
            float y011 = GRADIENT_Y[g011];
            float y111 = GRADIENT_Y[g111];

            for (; y < end; y++) {
                float bottom = gradientY[y];
                float top = bottom - 1.0F;
                float near = lerp(fadeY[y], lerp(fadeX, d000 + y000 * bottom, d100 + y100 * bottom), lerp(fadeX, d010 + y010 * top, d110 + y110 * top));
                float far = lerp(fadeY[y], lerp(fadeX, d001 + y001 * bottom, d101 + y101 * bottom), lerp(fadeX, d011 + y011 * top, d111 + y111 * top));
                noise[offset + y] = amplitude * lerp(fadeZ, near, far);
            }
        }
    }

    @Override
    public String describe() {
        return "scalar reference backend for Perlin noise volumes";
    }
}
