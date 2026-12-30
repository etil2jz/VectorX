package xyz.blanchot.vectorx.kernel.scalar;

import xyz.blanchot.vectorx.kernel.PerlinColumn;
import xyz.blanchot.vectorx.kernel.PerlinHashes;
import xyz.blanchot.vectorx.kernel.PerlinNoiseKernels;
import xyz.blanchot.vectorx.kernel.SelfDescribing;

import java.util.Objects;

// Same operations as ImprovedNoise.noise, in the same order.
public final class ScalarPerlinNoiseKernels implements PerlinNoiseKernels, SelfDescribing {

    public static final ScalarPerlinNoiseKernels INSTANCE = new ScalarPerlinNoiseKernels();

    // SimplexNoise.GRADIENT, one array per component
    private static final double[] GRADIENT_X = {1, -1, 1, -1, 1, -1, 1, -1, 0, 0, 0, 0, 1, 0, -1, 0};
    private static final double[] GRADIENT_Y = {1, 1, -1, -1, 0, 0, 0, 0, 1, -1, 1, -1, 1, -1, 1, -1};
    private static final double[] GRADIENT_Z = {0, 0, 0, 0, 1, 1, -1, -1, 1, 1, -1, -1, 0, 1, 0, -1};

    private ScalarPerlinNoiseKernels() {
    }

    private static int permute(byte[] perms, int x) {
        return perms[x & 0xFF] & 0xFF;
    }

    private static double dot(byte[] perms, int hash, double x, double y, double z) {
        int gradient = perms[hash & 0xFF] & 0xF;
        return GRADIENT_X[gradient] * x + GRADIENT_Y[gradient] * y + GRADIENT_Z[gradient] * z;
    }

    @Override
    public void addNoise(double[] values, PerlinHashes hashes, PerlinColumn column, double amplitude, double factor) {
        Objects.requireNonNull(values, "values");
        Objects.requireNonNull(column, "column");
        byte[] perms = Objects.requireNonNull(hashes, "hashes").perms();
        Objects.checkFromIndexSize(0, column.paddedSize(), values.length);

        double x = column.relativeX();
        double z = column.relativeZ();
        int cellZ = column.cellZ();
        int x0 = permute(perms, column.cellX());
        int x1 = permute(perms, column.cellX() + 1);
        double fadeX = PerlinColumn.smoothstep(x);
        double fadeZ = PerlinColumn.smoothstep(z);
        double smearY = column.smearY();
        for (int i = 0; i < column.size(); i++) {
            double scaled = column.y()[i] * column.frequency();
            double position = scaled + column.offsetY();
            int cellY = PerlinColumn.floor(position);
            double relative = position - cellY;
            double y = relative;
            if (smearY != 0.0) {
                double limit = scaled >= 0.0 && scaled < relative ? scaled : relative;
                y -= PerlinColumn.floor(limit / smearY + 1.0E-7F) * smearY;
            }

            int xy00 = permute(perms, x0 + cellY) + cellZ;
            int xy01 = permute(perms, x0 + cellY + 1) + cellZ;
            int xy10 = permute(perms, x1 + cellY) + cellZ;
            int xy11 = permute(perms, x1 + cellY + 1) + cellZ;
            double fadeY = PerlinColumn.smoothstep(relative);
            double near = PerlinColumn.lerp(fadeY,
                    PerlinColumn.lerp(fadeX, dot(perms, xy00, x, y, z), dot(perms, xy10, x - 1.0, y, z)),
                    PerlinColumn.lerp(fadeX, dot(perms, xy01, x, y - 1.0, z), dot(perms, xy11, x - 1.0, y - 1.0, z)));
            double far = PerlinColumn.lerp(fadeY,
                    PerlinColumn.lerp(fadeX, dot(perms, xy00 + 1, x, y, z - 1.0), dot(perms, xy10 + 1, x - 1.0, y, z - 1.0)),
                    PerlinColumn.lerp(fadeX, dot(perms, xy01 + 1, x, y - 1.0, z - 1.0), dot(perms, xy11 + 1, x - 1.0, y - 1.0, z - 1.0)));
            values[i] += amplitude * PerlinColumn.lerp(fadeZ, near, far) * factor;
        }
    }

    @Override
    public String describe() {
        return "scalar reference backend for columns of Perlin noise";
    }
}
