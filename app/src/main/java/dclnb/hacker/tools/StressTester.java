package dclnb.hacker.tools;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * A bounded, user-initiated HTTP/TCP load test for an authorized LAN device.
 * Fixed concurrency and duration keep the test safe to stop and easy to measure.
 */
public final class StressTester {
    public interface Callback {
        void onProgress(int elapsedMs, long sent, long ok, long errors);

        void onFinished(long sent, long ok, long errors, long elapsedMs,
                        double avgLatencyMs, boolean stopped);
    }

    public static final class Handle {
        private final AtomicBoolean stop = new AtomicBoolean(false);

        public void stop() {
            stop.set(true);
        }

        boolean isStopped() {
            return stop.get();
        }
    }

    private StressTester() {
    }

    public static Handle start(String host, int port, int threads, int durationMs, Callback callback) {
        Handle handle = new Handle();
        Thread controller = new Thread(() -> runTest(host, port, threads, durationMs, handle, callback),
                "dcl-stress");
        controller.setDaemon(true);
        controller.start();
        return handle;
    }

    private static void runTest(String host, int port, int threads, int durationMs,
                                Handle handle, Callback callback) {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        AtomicLong sent = new AtomicLong();
        AtomicLong ok = new AtomicLong();
        AtomicLong errors = new AtomicLong();
        AtomicLong latencyNanos = new AtomicLong();
        long startAt = System.currentTimeMillis();
        long endAt = startAt + durationMs;
        final AtomicBoolean running = new AtomicBoolean(true);

        for (int i = 0; i < threads; i++) {
            pool.execute(() -> {
                byte[] request = ("GET / HTTP/1.1\r\nHost: " + host + "\r\nConnection: close\r\n\r\n")
                        .getBytes(StandardCharsets.US_ASCII);
                while (running.get() && !handle.isStopped() && System.currentTimeMillis() < endAt) {
                    long t0 = System.nanoTime();
                    sent.incrementAndGet();
                    try (Socket socket = new Socket()) {
                        socket.connect(new InetSocketAddress(host, port), 700);
                        socket.setSoTimeout(700);
                        OutputStream out = socket.getOutputStream();
                        out.write(request);
                        out.flush();
                        ok.incrementAndGet();
                        latencyNanos.addAndGet(System.nanoTime() - t0);
                    } catch (Throwable t) {
                        errors.incrementAndGet();
                    }
                    try {
                        Thread.sleep(15);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            });
        }

        try {
            while (System.currentTimeMillis() < endAt && !handle.isStopped()) {
                Thread.sleep(250);
                if (callback != null) {
                    int elapsed = (int) (System.currentTimeMillis() - startAt);
                    callback.onProgress(elapsed, sent.get(), ok.get(), errors.get());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        running.set(false);
        pool.shutdown();
        try {
            if (!pool.awaitTermination(1500, TimeUnit.MILLISECONDS)) {
                pool.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            pool.shutdownNow();
        }

        long elapsed = System.currentTimeMillis() - startAt;
        long okCount = ok.get();
        double avgMs = okCount == 0 ? 0 : (latencyNanos.get() / 1000000.0) / okCount;
        if (callback != null) {
            callback.onFinished(sent.get(), okCount, errors.get(), elapsed, avgMs, handle.isStopped());
        }
    }
}