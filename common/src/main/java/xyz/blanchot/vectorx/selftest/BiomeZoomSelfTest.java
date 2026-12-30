package xyz.blanchot.vectorx.selftest;

import xyz.blanchot.vectorx.kernel.BiomeZoomKernels;

import java.util.Random;

public final class BiomeZoomSelfTest {

    private static final long SEED = 0x42494F4D455A4FL; // "BIOMEZO"
    private static final int ROUNDS = 256;

    private BiomeZoomSelfTest() {
    }

    public static Result run(BiomeZoomKernels scalar, BiomeZoomKernels vector) {
        try {
            Random random = new Random(SEED);
            for (int round = 0; round < ROUNDS; round++) {
                // few steps give many ties, the game has 1024
                compare(random, 1 << round % 11, scalar, vector);
            }
            return Result.ok();
        } catch (SelfTestFailure e) {
            return Result.fail(e.getMessage());
        } catch (Throwable t) {
            // Vector API mismatches only show up as a LinkageError on the first kernel call
            return Result.fail("unexpected exception: " + t);
        }
    }

    private static void compare(Random random, int steps, BiomeZoomKernels scalar, BiomeZoomKernels vector) {
        double[] offsets = new double[BiomeZoomKernels.OFFSETS_LENGTH];
        for (int i = 0; i < offsets.length; i++) {
            offsets[i] = (random.nextInt(steps) / (double) steps - 0.5) * 0.9;
        }

        long[] scalarOut = new long[BiomeZoomKernels.OUTPUT_LENGTH];
        long[] vectorOut = new long[BiomeZoomKernels.OUTPUT_LENGTH];
        scalar.closestCorners(offsets, scalarOut);
        vector.closestCorners(offsets, vectorOut);

        for (int block = 0; block < BiomeZoomKernels.OUTPUT_LENGTH; block++) {
            if (scalarOut[block] != vectorOut[block]) {
                throw new SelfTestFailure("steps=" + steps + " block=" + block + ": scalar=" + scalarOut[block] + " vector=" + vectorOut[block]);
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
