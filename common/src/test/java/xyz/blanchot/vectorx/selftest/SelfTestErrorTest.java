package xyz.blanchot.vectorx.selftest;

import org.junit.jupiter.api.Test;
import xyz.blanchot.vectorx.kernel.scalar.ScalarAquiferKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarBiomeSearchKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarBiomeZoomKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarPerlinNoiseKernels;

import static org.junit.jupiter.api.Assertions.assertFalse;

class SelfTestErrorTest {

    @Test
    void perlinNoise() {
        assertFalse(PerlinNoiseSelfTest.run(ScalarPerlinNoiseKernels.INSTANCE, (values, hashes, column, amplitude, factor) -> {
            throw new NoSuchMethodError("boom");
        }).passed());
    }

    @Test
    void aquifer() {
        assertFalse(AquiferSelfTest.run(ScalarAquiferKernels.INSTANCE, (horizontalSqr, centerY, minBlockY, output) -> {
            throw new NoSuchMethodError("boom");
        }).passed());
    }

    @Test
    void biomeZoom() {
        assertFalse(BiomeZoomSelfTest.run(ScalarBiomeZoomKernels.INSTANCE, (offsets, output) -> {
            throw new NoSuchMethodError("boom");
        }).passed());
    }

    @Test
    void biomeSearch() {
        assertFalse(BiomeSearchSelfTest.run(ScalarBiomeSearchKernels.INSTANCE, (tree, target, candidate) -> {
            throw new NoSuchMethodError("boom");
        }).passed());
    }
}
