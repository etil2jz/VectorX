package xyz.blanchot.vectorx.dispatch;

public interface KernelDispatcher {

    String configKey();

    boolean isVector();

    String disableReason();

    // null when the kernel is off
    Object backend();
}
