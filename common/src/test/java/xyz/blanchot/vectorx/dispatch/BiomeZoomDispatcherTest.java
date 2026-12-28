package xyz.blanchot.vectorx.dispatch;

import org.junit.jupiter.api.Test;
import xyz.blanchot.vectorx.VectorXConfig;
import xyz.blanchot.vectorx.VectorXConfig.KernelMode;
import xyz.blanchot.vectorx.diag.VectorXLog;
import xyz.blanchot.vectorx.kernel.simd.SimdBiomeZoomKernels;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class BiomeZoomDispatcherTest {

    /** With 128-bit vectors, the scalar backend is the fastest one. */
    @Test
    void resolvesToVectorByDefaultWhenItIsWorthwhile() {
        BiomeZoomDispatcher dispatcher = new BiomeZoomDispatcher(VectorXConfig.defaults(), VectorXLog.noop());
        assertEquals(SimdBiomeZoomKernels.INSTANCE.isWorthwhile(), dispatcher.isVector());
        assertEquals(dispatcher.isVector(), dispatcher.disableReason() == null);
        assertNotNull(dispatcher.backend());
    }

    @Test
    void forceScalarSystemPropertyDisablesVector() {
        System.setProperty(VectorModuleProbe.FORCE_SCALAR_PROPERTY, "true");
        try {
            BiomeZoomDispatcher dispatcher = new BiomeZoomDispatcher(VectorXConfig.defaults(), VectorXLog.noop());
            assertFalse(dispatcher.isVector());
            assertNotNull(dispatcher.disableReason());
        } finally {
            System.clearProperty(VectorModuleProbe.FORCE_SCALAR_PROPERTY);
        }
    }

    @Test
    void vectorBackendLoadFailureFallsBackToScalar() {
        ClassLoader poisoned = new ClassLoader(BiomeZoomDispatcher.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.equals("xyz.blanchot.vectorx.kernel.simd.SimdBiomeZoomKernels")) {
                    throw new ClassNotFoundException("simulated load failure: " + name);
                }
                return super.loadClass(name, resolve);
            }
        };

        BiomeZoomDispatcher dispatcher = new BiomeZoomDispatcher(VectorXConfig.defaults(), VectorXLog.noop(), poisoned);
        assertFalse(dispatcher.isVector());
        assertNotNull(dispatcher.disableReason());
    }

    @Test
    void perKernelScalarConfigDisablesOnlyThisKernel() {
        VectorXConfig config = VectorXConfig.defaults().withKernelMode(BiomeZoomDispatcher.CONFIG_KEY, KernelMode.SCALAR);
        BiomeZoomDispatcher dispatcher = new BiomeZoomDispatcher(config, VectorXLog.noop());

        assertFalse(dispatcher.isVector());
        assertNotNull(dispatcher.disableReason());
    }

    @Test
    void backendForcedScalarConfigDisablesVector() {
        VectorXConfig config = VectorXConfig.defaults().withBackendForcedScalar(true);
        BiomeZoomDispatcher dispatcher = new BiomeZoomDispatcher(config, VectorXLog.noop());

        assertFalse(dispatcher.isVector());
    }
}
