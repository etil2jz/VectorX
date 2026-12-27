package xyz.blanchot.vectorx.selftest;

import org.junit.jupiter.api.Test;
import xyz.blanchot.vectorx.kernel.PackedBitsKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarCarverSkipKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarClampKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarDensityMapKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarPackedBitsKernels;

import static org.junit.jupiter.api.Assertions.assertFalse;

/** An Error thrown by a vector kernel must fail its self-test, not crash the game at startup. */
class SelfTestErrorTest {

    @Test
    void clamp() {
        assertFalse(ClampSelfTest.run(ScalarClampKernels.INSTANCE, (values, min, max) -> {
            throw new NoSuchMethodError("boom");
        }).passed());
    }

    @Test
    void densityMap() {
        assertFalse(DensityMapSelfTest.run(ScalarDensityMapKernels.INSTANCE, (values, op) -> {
            throw new NoSuchMethodError("boom");
        }).passed());
    }

    @Test
    void carverSkip() {
        assertFalse(CarverSkipSelfTest.run(ScalarCarverSkipKernels.INSTANCE, (horizSum, y, verticalRadius, widthFactorPerHeight, minGenY, minY, maxY, output) -> {
            throw new NoSuchMethodError("boom");
        }).passed());
    }

    @Test
    void packedBits() {
        PackedBitsKernels broken = new PackedBitsKernels() {
            @Override
            public void unpack(long[] data, int bits, int size, int[] output) {
                throw new NoSuchMethodError("boom");
            }

            @Override
            public void pack(int[] values, int bits, int size, long[] output) {
                throw new NoSuchMethodError("boom");
            }
        };
        assertFalse(PackedBitsSelfTest.run(ScalarPackedBitsKernels.INSTANCE, broken).passed());
    }
}
