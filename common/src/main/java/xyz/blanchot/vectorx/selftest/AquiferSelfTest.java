package xyz.blanchot.vectorx.selftest;

import xyz.blanchot.vectorx.kernel.AquiferKernels;

import java.util.Random;

public final class AquiferSelfTest {

    private static final long SEED = 0x41515549464552L; // "AQUIFER"
    private static final int ROUNDS = 256;

    private AquiferSelfTest() {
    }

    public static Result run(AquiferKernels scalar, AquiferKernels vector) {
        try {
            Random random = new Random(SEED);
            for (int round = 0; round < ROUNDS; round++) {
                // From many equal distances, whose order matters, to the largest distances of a Minecraft world.
                int spread = 2 << round % 12;
                compare(random, spread, scalar, vector);
            }
            return Result.ok();
        } catch (SelfTestFailure e) {
            return Result.fail(e.getMessage());
        } catch (Throwable t) {
            // Errors included: a Vector API mismatch only shows up as a LinkageError on the first kernel call.
            return Result.fail("unexpected exception: " + t);
        }
    }

    private static void compare(Random random, int spread, AquiferKernels scalar, AquiferKernels vector) {
        int minBlockY = random.nextInt(-2048, 2048);
        int[] horizontalSqr = new int[AquiferKernels.CENTERS];
        int[] centerY = new int[AquiferKernels.CENTERS];
        for (int center = 0; center < AquiferKernels.CENTERS; center++) {
            horizontalSqr[center] = random.nextInt(Math.min(spread * spread, 2048));
            centerY[center] = minBlockY + random.nextInt(-spread, spread);
        }

        int[] scalarOut = new int[AquiferKernels.OUTPUT_LENGTH];
        int[] vectorOut = new int[AquiferKernels.OUTPUT_LENGTH];
        scalar.nearestCenters(horizontalSqr, centerY, minBlockY, scalarOut);
        vector.nearestCenters(horizontalSqr, centerY, minBlockY, vectorOut);

        for (int rank = 0; rank < AquiferKernels.NEAREST; rank++) {
            for (int block = 0; block < AquiferKernels.BLOCKS; block++) {
                int index = rank * AquiferKernels.STRIDE + block;
                if (scalarOut[index] != vectorOut[index]) {
                    throw new SelfTestFailure("spread=" + spread + " rank=" + rank + " block=" + block + ": scalar=" + scalarOut[index] + " vector=" + vectorOut[index]);
                }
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
