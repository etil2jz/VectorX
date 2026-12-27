package xyz.blanchot.vectorx.dispatch;

import xyz.blanchot.vectorx.diag.VectorXLog;

import java.util.Objects;

/**
 * What a Mixin consults before replacing vanilla code. Inactive until the mod is initialized, when the kernel is
 * configured {@code off}, and for the rest of the session once the kernel has thrown.
 */
public final class KernelHook<K> {

    private final String configKey;
    private final VectorXLog log;
    private volatile K active;

    public KernelHook(String configKey, VectorXLog log) {
        this.configKey = Objects.requireNonNull(configKey, "configKey");
        this.log = Objects.requireNonNull(log, "log");
    }

    /**
     * @return the kernels to use, or {@code null} if the vanilla code must run
     */
    public K active() {
        return active;
    }

    public void activate(K backend) {
        active = backend;
    }

    /**
     * Reports a kernel failure. Logged once, even when several worldgen threads fail at the same time.
     */
    public void disable(Throwable cause) {
        synchronized (this) {
            if (active == null) {
                return;
            }
            active = null;
        }
        log.error("kernel " + configKey + " failed at runtime, using vanilla code for the rest of the session", cause);
    }
}
