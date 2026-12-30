package xyz.blanchot.vectorx.selftest;

import xyz.blanchot.vectorx.kernel.PerlinColumn;
import xyz.blanchot.vectorx.kernel.PerlinHashes;
import xyz.blanchot.vectorx.kernel.PerlinNoiseKernels;

import java.util.Random;

public final class PerlinNoiseSelfTest {

    private static final long SEED = 0x5045524C494EL; // "PERLIN"
    private static final int[] SIZES = {1, 3, 4, 5, 8, 9, 17, 33, 49};
    private static final double[] SCALES = {0.0, 0.003, 0.04, 0.125, 0.7, 5.3, 684.412};
    private static final double[] SMEARS = {0.0, 0.3, 8.0};

    private PerlinNoiseSelfTest() {
    }

    public static Result run(PerlinNoiseKernels scalar, PerlinNoiseKernels vector) {
        try {
            Random random = new Random(SEED);
            for (int size : SIZES) {
                for (double scale : SCALES) {
                    for (double smear : SMEARS) {
                        compare(random, size, scale, smear, scalar, vector);
                    }
                }
            }
            return Result.ok();
        } catch (SelfTestFailure e) {
            return Result.fail(e.getMessage());
        } catch (Throwable t) {
            // Vector API mismatches only show up as a LinkageError on the first kernel call
            return Result.fail("unexpected exception: " + t);
        }
    }

    private static void compare(Random random, int size, double scale, double smear, PerlinNoiseKernels scalar, PerlinNoiseKernels vector) {
        byte[] perms = new byte[256];
        random.nextBytes(perms);
        PerlinHashes hashes = new PerlinHashes(perms);
        PerlinColumn column = new PerlinColumn(size);
        for (int i = 0; i < size; i++) {
            column.setY(i, -64 + 8 * i);
        }
        column.setOctave(random.nextDouble() * 512.0 - 256.0, random.nextDouble() * 512.0 - 256.0, scale, random.nextDouble() * 256.0, smear * scale);

        double[] scalarOut = new double[column.paddedSize()];
        for (int i = 0; i < size; i++) {
            scalarOut[i] = random.nextDouble() - 0.5;
        }
        double[] vectorOut = scalarOut.clone();
        double amplitude = random.nextDouble() * 2.0 - 1.0;
        double factor = random.nextDouble();
        scalar.addNoise(scalarOut, hashes, column, amplitude, factor);
        vector.addNoise(vectorOut, hashes, column, amplitude, factor);
        for (int i = 0; i < size; i++) {
            if (Double.doubleToLongBits(scalarOut[i]) != Double.doubleToLongBits(vectorOut[i])) {
                throw new SelfTestFailure("size=" + size + " scale=" + scale + " smear=" + smear + " index=" + i + ": scalar=" + scalarOut[i] + " vector=" + vectorOut[i]);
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
