package xyz.blanchot.vectorx.dispatch;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import xyz.blanchot.vectorx.VectorXConfig;
import xyz.blanchot.vectorx.VectorXConfig.KernelMode;
import xyz.blanchot.vectorx.diag.VectorXLog;
import xyz.blanchot.vectorx.kernel.simd.SimdBiomeSearchKernels;
import xyz.blanchot.vectorx.kernel.simd.SimdBiomeZoomKernels;
import xyz.blanchot.vectorx.kernel.simd.SimdPerlinNoiseKernels;

import java.util.function.BiFunction;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KernelModeTest {

    static Stream<Arguments> dispatchers() {
        return Stream.of(
                dispatcher(PerlinNoiseDispatcher.CONFIG_KEY, SimdPerlinNoiseKernels.INSTANCE.isWorthwhile(), PerlinNoiseDispatcher::new),
                dispatcher(AquiferDispatcher.CONFIG_KEY, true, AquiferDispatcher::new),
                dispatcher(BiomeZoomDispatcher.CONFIG_KEY, SimdBiomeZoomKernels.INSTANCE.isWorthwhile(), BiomeZoomDispatcher::new),
                dispatcher(BiomeSearchDispatcher.CONFIG_KEY, SimdBiomeSearchKernels.INSTANCE.isWorthwhile(), BiomeSearchDispatcher::new));
    }

    private static Arguments dispatcher(String configKey, boolean vectorWorthwhile, BiFunction<VectorXConfig, VectorXLog, KernelDispatcher> factory) {
        return Arguments.of(configKey, vectorWorthwhile, factory);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dispatchers")
    void autoResolvesToVectorIfWorthwhile(String configKey, boolean vectorWorthwhile, BiFunction<VectorXConfig, VectorXLog, KernelDispatcher> factory) {
        KernelDispatcher dispatcher = factory.apply(VectorXConfig.defaults(), VectorXLog.noop());
        assertEquals(vectorWorthwhile, dispatcher.isVector());
        assertNotNull(dispatcher.backend());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dispatchers")
    void scalarKeepsTheHookOnTheScalarBackend(String configKey, boolean vectorWorthwhile, BiFunction<VectorXConfig, VectorXLog, KernelDispatcher> factory) {
        KernelDispatcher dispatcher = factory.apply(VectorXConfig.defaults().withKernelMode(configKey, KernelMode.SCALAR), VectorXLog.noop());
        assertFalse(dispatcher.isVector());
        assertNotNull(dispatcher.backend());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dispatchers")
    void offLeavesNoBackendEvenWhenScalarIsForced(String configKey, boolean vectorWorthwhile, BiFunction<VectorXConfig, VectorXLog, KernelDispatcher> factory) {
        VectorXConfig off = VectorXConfig.defaults().withKernelMode(configKey, KernelMode.OFF);
        for (VectorXConfig config : new VectorXConfig[]{off, off.withBackendForcedScalar(true)}) {
            KernelDispatcher dispatcher = factory.apply(config, VectorXLog.noop());
            assertFalse(dispatcher.isVector());
            assertNull(dispatcher.backend());
            assertTrue(dispatcher.disableReason().contains("off"));
        }
    }
}
