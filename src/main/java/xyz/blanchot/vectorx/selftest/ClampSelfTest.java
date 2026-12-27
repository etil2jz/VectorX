package xyz.blanchot.vectorx.selftest;

import xyz.blanchot.vectorx.kernel.ClampKernels;

import java.util.Random;

public final class ClampSelfTest {

    private static final long SEED = 0x56454354_4F52_58L;
    private static final float[][] BOUNDS = {{-1.0F, 1.0F}, {-100.0F, 80.0F}, {0.0F, 1.0F}, {-5.5F, 5.5F}};
    private static final float TAIL_CANARY = 1234.5F;

    private ClampSelfTest() {
    }

    public static Result run(ClampKernels scalar, ClampKernels vector) {
        try {
            for (float[] bound : BOUNDS) {
                check(bound[0], bound[1], scalar, vector);
            }
            return Result.ok();
        } catch (SelfTestFailure e) {
            return Result.fail(e.getMessage());
        } catch (Throwable t) {
            // Errors included: a Vector API mismatch only shows up as a LinkageError on the first kernel call.
            return Result.fail("unexpected exception: " + t);
        }
    }

    private static float[] interestingValues(int extraRandomCount, long seed) {
        float[] fixed = {
                0.0F, -0.0F, 1.0F, -1.0F, 0.5F, -0.5F, 2.0F, -2.0F, 0.999999F, -0.999999F, 1.000001F, -1.000001F,
                Float.MIN_VALUE, -Float.MIN_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE,
                Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NaN
        };
        float[] values = new float[fixed.length + extraRandomCount];
        System.arraycopy(fixed, 0, values, 0, fixed.length);
        Random random = new Random(seed);
        for (int i = fixed.length; i < values.length; i++) {
            values[i] = (float) ((random.nextDouble() - 0.5) * Math.pow(10, random.nextInt(12) - 6));
        }
        return values;
    }

    private static void check(float min, float max, ClampKernels scalar, ClampKernels vector) {
        int[] sizes = {0, 1, 3, 8, 16, 17, 64, 257};
        for (int size : sizes) {
            int capacity = size + 5;
            float[] base = interestingValues(Math.max(0, capacity - 19), SEED + Float.floatToIntBits(min));
            float[] source = new float[capacity];
            System.arraycopy(base, 0, source, 0, Math.min(capacity, base.length));
            for (int i = size; i < capacity; i++) {
                source[i] = TAIL_CANARY;
            }

            float[] scalarOut = source.clone();
            float[] vectorOut = source.clone();
            scalar.clampInPlace(scalarOut, size, min, max);
            vector.clampInPlace(vectorOut, size, min, max);

            for (int i = 0; i < capacity; i++) {
                if (!bitwiseEquals(scalarOut[i], vectorOut[i])) {
                    throw new SelfTestFailure("bounds=" + min + ".." + max + " size=" + size + " index=" + i + ": scalar=" + scalarOut[i] + " vector=" + vectorOut[i]);
                }
                if (i >= size && !bitwiseEquals(vectorOut[i], TAIL_CANARY)) {
                    throw new SelfTestFailure("bounds=" + min + ".." + max + " size=" + size + ": wrote past length at index " + i + " (" + vectorOut[i] + ")");
                }
            }
        }
    }

    private static boolean bitwiseEquals(float a, float b) {
        return Float.floatToIntBits(a) == Float.floatToIntBits(b);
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
