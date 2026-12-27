package xyz.blanchot.vectorx.selftest;

import xyz.blanchot.vectorx.kernel.CarverSkipKernels;

import java.util.Random;

public final class CarverSkipSelfTest {

    private static final long SEED = 0x43414E594F4EL; // "CANYON"
    private static final int[] Y_LENGTHS = {0, 1, 2, 3, 7, 8, 9, 15, 16, 17, 25, 31, 32, 40};

    private CarverSkipSelfTest() {
    }

    public static Result run(CarverSkipKernels scalar, CarverSkipKernels vector) {
        try {
            Random random = new Random(SEED);
            for (int n : Y_LENGTHS) {
                checkRandom(n, random, scalar, vector);
            }
            checkBoundary(scalar, vector);
            return Result.ok();
        } catch (SelfTestFailure e) {
            return Result.fail(e.getMessage());
        } catch (Throwable t) {
            // Errors included: a Vector API mismatch only shows up as a LinkageError on the first kernel call.
            return Result.fail("unexpected exception: " + t);
        }
    }

    private static void checkRandom(int n, Random random, CarverSkipKernels scalar, CarverSkipKernels vector) {
        int minGenY = -64;
        int minY = 60;
        int maxY = minY + n;
        double horizSum = random.nextDouble() * 1.5;
        double y = 64.0 + random.nextDouble() * 10.0 - 5.0;
        double verticalRadius = 0.5 + random.nextDouble() * 20.0;

        int depth = maxY - minGenY + 4;
        float[] widthFactorPerHeight = new float[depth];
        for (int i = 0; i < depth; i++) {
            widthFactorPerHeight[i] = random.nextFloat() * 3.0f;
        }

        compare(n, minGenY, minY, maxY, horizSum, y, verticalRadius, widthFactorPerHeight, scalar, vector, "random n=" + n);
    }

    private static void checkBoundary(CarverSkipKernels scalar, CarverSkipKernels vector) {
        int minGenY = 0;
        int minY = 0;
        int n = 40;
        double horizSum = 0.5;
        double verticalRadius = 10.0;
        double y = 64.37;

        float[] widthFactorPerHeight = new float[n - minGenY + 1];
        for (int worldY = minY + 1; worldY <= n; worldY++) {
            double yd = (worldY - 0.5 - y) / verticalRadius;
            double target = 1.0 - yd * yd / 6.0;
            double nudge = (worldY % 2 == 0 ? 1 : -1) * 4.0 * Math.ulp(1.0);
            widthFactorPerHeight[worldY - minGenY - 1] = (float) ((target + nudge) / horizSum);
        }

        compare(n, minGenY, minY, n, horizSum, y, verticalRadius, widthFactorPerHeight, scalar, vector, "boundary");
    }

    private static void compare(int n, int minGenY, int minY, int maxY, double horizSum, double y, double verticalRadius, float[] widthFactorPerHeight, CarverSkipKernels scalar, CarverSkipKernels vector, String label) {
        boolean[] scalarOut = new boolean[Math.max(n, 1)];
        boolean[] vectorOut = new boolean[Math.max(n, 1)];
        scalar.canyonSkipMask(horizSum, y, verticalRadius, widthFactorPerHeight, minGenY, minY, maxY, scalarOut);
        vector.canyonSkipMask(horizSum, y, verticalRadius, widthFactorPerHeight, minGenY, minY, maxY, vectorOut);

        for (int i = 0; i < n; i++) {
            if (scalarOut[i] != vectorOut[i]) {
                throw new SelfTestFailure("(" + label + ") index=" + i + ": scalar=" + scalarOut[i] + " vector=" + vectorOut[i]);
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
