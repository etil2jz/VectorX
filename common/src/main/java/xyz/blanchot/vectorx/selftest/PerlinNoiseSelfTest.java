package xyz.blanchot.vectorx.selftest;

import xyz.blanchot.vectorx.kernel.PerlinGrid;
import xyz.blanchot.vectorx.kernel.PerlinNoiseKernels;

import java.util.Random;
import java.util.function.DoubleUnaryOperator;

public final class PerlinNoiseSelfTest {

    private static final long SEED = 0x5045524C494EL; // "PERLIN"
    private static final float TAIL_CANARY = 8765.5F;
    private static final int[] HEIGHTS = {1, 5, 7, 8, 9, 15, 16, 17, 31, 33, 49};
    // From a whole column in one cell to several cells between two samples.
    private static final double[] SCALES = {0.0, 0.003, 0.04, 0.125, 0.7, 5.3};
    private static final double[] SMEARS = {0.0, 0.3, 40.0};

    private PerlinNoiseSelfTest() {
    }

    public static Result run(PerlinNoiseKernels scalar, PerlinNoiseKernels vector) {
        try {
            Random random = new Random(SEED);
            for (int height : HEIGHTS) {
                for (double scale : SCALES) {
                    for (double smear : SMEARS) {
                        check(height, scale, smear, random, scalar, vector);
                    }
                }
            }
            return Result.ok();
        } catch (SelfTestFailure e) {
            return Result.fail(e.getMessage());
        } catch (Throwable t) {
            // Errors included: a Vector API mismatch only shows up as a LinkageError on the first kernel call.
            return Result.fail("unexpected exception: " + t);
        }
    }

    private static void check(int height, double scale, double smear, Random random, PerlinNoiseKernels scalar, PerlinNoiseKernels vector) {
        byte[] perms = new byte[256];
        random.nextBytes(perms);
        PerlinGrid grid = PerlinGrid.create(
                new PerlinGrid.Axis(3, random.nextInt(-100_000, 100_000), 4, scale, random.nextDouble() * 256.0),
                new PerlinGrid.Axis(height, -64, 8, scale, random.nextDouble() * 256.0),
                new PerlinGrid.Axis(4, random.nextInt(-100_000, 100_000), 4, scale, random.nextDouble() * 256.0),
                smear * scale,
                DoubleUnaryOperator.identity());

        int size = grid.size();
        float[] scalarOut = new float[size + 5];
        for (int i = 0; i < scalarOut.length; i++) {
            scalarOut[i] = i < size ? random.nextFloat() - 0.5F : TAIL_CANARY;
        }
        float[] vectorOut = scalarOut.clone();
        float amplitude = random.nextFloat() * 2.0F - 1.0F;
        scalar.addNoise(scalarOut, perms, grid, amplitude);
        vector.addNoise(vectorOut, perms, grid, amplitude);

        for (int i = 0; i < scalarOut.length; i++) {
            String label = "height=" + height + " scale=" + scale + " smear=" + smear + " index=" + i;
            if (Float.floatToIntBits(scalarOut[i]) != Float.floatToIntBits(vectorOut[i])) {
                throw new SelfTestFailure(label + ": scalar=" + scalarOut[i] + " vector=" + vectorOut[i]);
            }
            if (i >= size && vectorOut[i] != TAIL_CANARY) {
                throw new SelfTestFailure(label + ": wrote past the end of the grid (" + vectorOut[i] + ")");
            }
        }
    }

    public record Result(boolean passed, String failureDescription) {
        static Result ok() {
            return new Result(true, null);
        }

        static Result fail(String description) {
            return new Result(false, description);
        }
    }

    private static final class SelfTestFailure extends RuntimeException {
        SelfTestFailure(String message) {
            super(message);
        }
    }
}
