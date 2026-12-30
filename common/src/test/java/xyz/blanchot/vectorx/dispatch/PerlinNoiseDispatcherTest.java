package xyz.blanchot.vectorx.dispatch;

import org.junit.jupiter.api.Test;
import xyz.blanchot.vectorx.VectorXConfig;
import xyz.blanchot.vectorx.VectorXConfig.KernelMode;
import xyz.blanchot.vectorx.diag.VectorXLog;
import xyz.blanchot.vectorx.kernel.simd.SimdPerlinNoiseKernels;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class PerlinNoiseDispatcherTest {

    // Scalar is the default with 128-bit vectors.
    @Test
    void resolvesToVectorByDefaultWhenItIsWorthwhile() {
        PerlinNoiseDispatcher dispatcher = new PerlinNoiseDispatcher(VectorXConfig.defaults(), VectorXLog.noop());
        assertEquals(SimdPerlinNoiseKernels.INSTANCE.isWorthwhile(), dispatcher.isVector());
        assertEquals(dispatcher.isVector(), dispatcher.disableReason() == null);
        assertNotNull(dispatcher.backend());
    }

    @Test
    void forceScalarSystemPropertyDisablesVector() {
        System.setProperty(VectorModuleProbe.FORCE_SCALAR_PROPERTY, "true");
        try {
            PerlinNoiseDispatcher dispatcher = new PerlinNoiseDispatcher(VectorXConfig.defaults(), VectorXLog.noop());
            assertFalse(dispatcher.isVector());
            assertNotNull(dispatcher.disableReason());
        } finally {
            System.clearProperty(VectorModuleProbe.FORCE_SCALAR_PROPERTY);
        }
    }

    @Test
    void vectorBackendLoadFailureFallsBackToScalar() {
        ClassLoader poisoned = new ClassLoader(PerlinNoiseDispatcher.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.equals("xyz.blanchot.vectorx.kernel.simd.SimdPerlinNoiseKernels")) {
                    throw new ClassNotFoundException("simulated load failure: " + name);
                }
                return super.loadClass(name, resolve);
            }
        };

        PerlinNoiseDispatcher dispatcher = new PerlinNoiseDispatcher(VectorXConfig.defaults(), VectorXLog.noop(), poisoned);
        assertFalse(dispatcher.isVector());
        assertNotNull(dispatcher.disableReason());
    }

    @Test
    void perKernelScalarConfigDisablesOnlyThisKernel() {
        VectorXConfig config = VectorXConfig.defaults().withKernelMode(PerlinNoiseDispatcher.CONFIG_KEY, KernelMode.SCALAR);
        PerlinNoiseDispatcher dispatcher = new PerlinNoiseDispatcher(config, VectorXLog.noop());

        assertFalse(dispatcher.isVector());
        assertNotNull(dispatcher.disableReason());
    }

    @Test
    void backendForcedScalarConfigDisablesVector() {
        VectorXConfig config = VectorXConfig.defaults().withBackendForcedScalar(true);
        PerlinNoiseDispatcher dispatcher = new PerlinNoiseDispatcher(config, VectorXLog.noop());

        assertFalse(dispatcher.isVector());
    }
}
