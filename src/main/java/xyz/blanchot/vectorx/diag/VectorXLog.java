package xyz.blanchot.vectorx.diag;

public interface VectorXLog {

    static VectorXLog noop() {
        return new VectorXLog() {
            @Override
            public void info(String message) {
            }

            @Override
            public void warn(String message) {
            }

            @Override
            public void error(String message, Throwable cause) {
            }
        };
    }

    static VectorXLog console() {
        return new VectorXLog() {
            @Override
            public void info(String message) {
                System.out.println("[VectorX] " + message);
            }

            @Override
            public void warn(String message) {
                System.out.println("[VectorX] [WARN] " + message);
            }

            @Override
            public void error(String message, Throwable cause) {
                System.out.println("[VectorX] [ERROR] " + message);
                cause.printStackTrace(System.out);
            }
        };
    }

    void info(String message);

    void warn(String message);

    void error(String message, Throwable cause);
}
