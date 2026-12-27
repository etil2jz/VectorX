package xyz.blanchot.vectorx.dispatch;

import xyz.blanchot.vectorx.VectorXConfig;
import xyz.blanchot.vectorx.VectorXConfig.KernelMode;
import xyz.blanchot.vectorx.diag.VectorXLog;
import xyz.blanchot.vectorx.kernel.CarverSkipKernels;
import xyz.blanchot.vectorx.kernel.scalar.ScalarCarverSkipKernels;
import xyz.blanchot.vectorx.selftest.CarverSkipSelfTest;

import java.util.Objects;

public final class CarverSkipDispatcher implements KernelDispatcher {

    public static final String CONFIG_KEY = "canyonCarverSkip";
    private static final String SIMD_CLASS_NAME = "xyz.blanchot.vectorx.kernel.simd.SimdCarverSkipKernels";
    private static final String SIMD_INSTANCE_FIELD = "INSTANCE";

    private final CarverSkipKernels backend;
    private final boolean vector;
    private final String disableReason;

    public CarverSkipDispatcher(VectorXConfig config, VectorXLog log) {
        this(config, log, CarverSkipDispatcher.class.getClassLoader());
    }

    CarverSkipDispatcher(VectorXConfig config, VectorXLog log, ClassLoader loader) {
        Objects.requireNonNull(config, "config");
        Objects.requireNonNull(log, "log");

        if (config.modeFor(CONFIG_KEY) == KernelMode.OFF) {
            this.backend = null;
            this.vector = false;
            this.disableReason = "config " + CONFIG_KEY + "=\"" + KernelMode.OFF.configValue() + "\"";
            log.info(CONFIG_KEY + " hook disabled (" + disableReason + ")");
            return;
        }

        String reason = globalDisableReason(config);
        if (reason == null) {
            CarverSkipKernels candidate = tryLoadVectorBackend(loader, log);
            if (candidate == null) {
                reason = "failed to load " + SIMD_CLASS_NAME;
            } else {
                KernelMode mode = config.modeFor(CONFIG_KEY);
                if (mode == KernelMode.SCALAR) {
                    reason = "config " + CONFIG_KEY + "=\"" + mode.configValue() + "\"";
                } else if (config.selfTestEnabled()) {
                    CarverSkipSelfTest.Result result = CarverSkipSelfTest.run(ScalarCarverSkipKernels.INSTANCE, candidate);
                    if (!result.passed()) {
                        reason = "self-test failed: " + result.failureDescription();
                        log.warn("kernel " + CONFIG_KEY + " falling back to scalar (" + reason + ")");
                    }
                }
            }
            if (reason == null) {
                this.backend = candidate;
                this.vector = true;
                this.disableReason = null;
                log.info(CONFIG_KEY + " using vector backend (" + SIMD_CLASS_NAME + ")");
                return;
            }
        }

        this.backend = ScalarCarverSkipKernels.INSTANCE;
        this.vector = false;
        this.disableReason = reason;
        log.info(CONFIG_KEY + " using scalar backend (" + reason + ")");
    }

    private static String globalDisableReason(VectorXConfig config) {
        if (Boolean.getBoolean(VectorModuleProbe.FORCE_SCALAR_PROPERTY)) {
            return "system property " + VectorModuleProbe.FORCE_SCALAR_PROPERTY + "=true";
        }
        if (config.backendForcedScalar()) {
            return "config backendForcedScalar=true";
        }
        if (!VectorModuleProbe.isModuleInBootLayer()) {
            return "jdk.incubator.vector is not present in the boot module layer";
        }
        return null;
    }

    private static CarverSkipKernels tryLoadVectorBackend(ClassLoader loader, VectorXLog log) {
        try {
            Class<?> simdClass = Class.forName(SIMD_CLASS_NAME, true, loader);
            Object instance = simdClass.getField(SIMD_INSTANCE_FIELD).get(null);
            return (CarverSkipKernels) instance;
        } catch (LinkageError | ReflectiveOperationException | ClassCastException e) {
            log.warn(CONFIG_KEY + ": failed to load " + SIMD_CLASS_NAME + ": " + e);
            return null;
        }
    }

    public CarverSkipKernels backend() {
        return backend;
    }

    @Override
    public String configKey() {
        return CONFIG_KEY;
    }

    @Override
    public boolean isVector() {
        return vector;
    }

    @Override
    public String disableReason() {
        return disableReason;
    }
}
