package xyz.blanchot.vectorx.dispatch;

public interface KernelDispatcher {

    String configKey();

    boolean isVector();

    String disableReason();

    /**
     * The resolved backend, or {@code null} when the kernel is configured {@code off} and its hook must not run at all.
     */
    Object backend();
}
