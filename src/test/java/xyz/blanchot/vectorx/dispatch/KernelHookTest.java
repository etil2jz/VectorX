package xyz.blanchot.vectorx.dispatch;

import org.junit.jupiter.api.Test;
import xyz.blanchot.vectorx.diag.VectorXLog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KernelHookTest {

    private final List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());
    private final KernelHook<Object> hook = new KernelHook<>("testKernel", new VectorXLog() {
        @Override
        public void info(String message) {
        }

        @Override
        public void warn(String message) {
        }

        @Override
        public void error(String message, Throwable cause) {
            assertTrue(message.contains("testKernel"));
            errors.add(cause);
        }
    });

    @Test
    void isInactiveUntilActivated() {
        assertNull(hook.active());
        Object backend = new Object();
        hook.activate(backend);
        assertSame(backend, hook.active());
    }

    @Test
    void failureDisablesTheHookAndLogsTheCause() {
        hook.activate(new Object());
        Throwable cause = new IllegalStateException("boom");
        hook.disable(cause);
        assertNull(hook.active());
        assertEquals(List.of(cause), errors);
    }

    @Test
    void concurrentFailuresAreLoggedOnce() throws InterruptedException {
        hook.activate(new Object());
        CountDownLatch start = new CountDownLatch(1);
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            threads.add(Thread.ofPlatform().start(() -> {
                try {
                    start.await();
                } catch (InterruptedException e) {
                    return;
                }
                hook.disable(new IllegalStateException("boom"));
            }));
        }
        start.countDown();
        for (Thread thread : threads) {
            thread.join();
        }
        assertNull(hook.active());
        assertEquals(1, errors.size());
    }
}
