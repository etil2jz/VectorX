package xyz.blanchot.vectorx.dispatch;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import xyz.blanchot.vectorx.VectorXConfig;
import xyz.blanchot.vectorx.VectorXConfig.KernelMode;
import xyz.blanchot.vectorx.diag.VectorXLog;

import java.util.function.BiFunction;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KernelModeTest {

    static Stream<Arguments> dispatchers() {
        return Stream.of(
                dispatcher(DensityMapDispatcher.CONFIG_KEY, DensityMapDispatcher::new),
                dispatcher(ClampDispatcher.CONFIG_KEY, ClampDispatcher::new),
                dispatcher(MinMaxDispatcher.CONFIG_KEY, MinMaxDispatcher::new),
                dispatcher(SelectDispatcher.CONFIG_KEY, SelectDispatcher::new),
                dispatcher(PackedBitsDispatcher.CONFIG_KEY, PackedBitsDispatcher::new),
                dispatcher(CarverSkipDispatcher.CONFIG_KEY, CarverSkipDispatcher::new));
    }

    private static Arguments dispatcher(String configKey, BiFunction<VectorXConfig, VectorXLog, KernelDispatcher> factory) {
        return Arguments.of(configKey, factory);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dispatchers")
    void autoResolvesToVector(String configKey, BiFunction<VectorXConfig, VectorXLog, KernelDispatcher> factory) {
        KernelDispatcher dispatcher = factory.apply(VectorXConfig.defaults(), VectorXLog.noop());
        assertTrue(dispatcher.isVector());
        assertNotNull(dispatcher.backend());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dispatchers")
    void scalarKeepsTheHookOnTheScalarBackend(String configKey, BiFunction<VectorXConfig, VectorXLog, KernelDispatcher> factory) {
        KernelDispatcher dispatcher = factory.apply(VectorXConfig.defaults().withKernelMode(configKey, KernelMode.SCALAR), VectorXLog.noop());
        assertFalse(dispatcher.isVector());
        assertNotNull(dispatcher.backend());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dispatchers")
    void offLeavesNoBackendEvenWhenScalarIsForced(String configKey, BiFunction<VectorXConfig, VectorXLog, KernelDispatcher> factory) {
        VectorXConfig off = VectorXConfig.defaults().withKernelMode(configKey, KernelMode.OFF);
        for (VectorXConfig config : new VectorXConfig[]{off, off.withBackendForcedScalar(true)}) {
            KernelDispatcher dispatcher = factory.apply(config, VectorXLog.noop());
            assertFalse(dispatcher.isVector());
            assertNull(dispatcher.backend());
            assertTrue(dispatcher.disableReason().contains("off"));
        }
    }
}
