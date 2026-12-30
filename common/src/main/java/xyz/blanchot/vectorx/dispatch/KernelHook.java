package xyz.blanchot.vectorx.dispatch;

import xyz.blanchot.vectorx.diag.VectorXLog;

import java.util.Objects;

public final class KernelHook<K> {

    private final String configKey;
    private final VectorXLog log;
    private volatile K active;

    public KernelHook(String configKey, VectorXLog log) {
        this.configKey = Objects.requireNonNull(configKey, "configKey");
        this.log = Objects.requireNonNull(log, "log");
    }

    // null = run the vanilla code
    public K active() {
        return active;
    }

    public void activate(K backend) {
        active = backend;
    }

    // Several worldgen threads can fail at once, only the first one logs.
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
