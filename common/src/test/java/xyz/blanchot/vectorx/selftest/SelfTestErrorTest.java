package xyz.blanchot.vectorx.selftest;

import org.junit.jupiter.api.Test;
import xyz.blanchot.vectorx.kernel.DensityBinaryKernels;
import xyz.blanchot.vectorx.kernel.DensitySelectKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarAquiferKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarBiomeSearchKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarBiomeZoomKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarDensityBinaryKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarDensitySelectKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarPerlinNoiseKernels;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertFalse;

/** An Error thrown by a vector kernel must fail its self-test, not crash the game at startup. */
class SelfTestErrorTest {

    @Test
    void densityBinary() {
        assertFalse(DensityBinarySelfTest.run(ScalarDensityBinaryKernels.INSTANCE, alwaysThrowing(DensityBinaryKernels.class)).passed());
    }

    @Test
    void densitySelect() {
        assertFalse(DensitySelectSelfTest.run(ScalarDensitySelectKernels.INSTANCE, alwaysThrowing(DensitySelectKernels.class)).passed());
    }

    @Test
    void perlinNoise() {
        assertFalse(PerlinNoiseSelfTest.run(ScalarPerlinNoiseKernels.INSTANCE, (values, perms, grid, amplitude) -> {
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

    private static <K> K alwaysThrowing(Class<K> kernels) {
        return kernels.cast(Proxy.newProxyInstance(kernels.getClassLoader(), new Class<?>[]{kernels}, (proxy, method, args) -> {
            throw new NoSuchMethodError("boom");
        }));
    }
}
