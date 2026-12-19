package dclnb.hacker.tools;

import android.content.Context;
import android.content.res.AssetManager;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import rikka.shizuku.Shizuku;

/**
 * Runs the bundled command-line tools in a shell-UID process provided by Shizuku.
 * The runtime is unpacked to /data/local/tmp because the Shizuku (shell) user cannot
 * read the app's private data directory.
 */
public final class ToolEngine {
    public static final String ROOT = "/data/local/tmp/dcl_hacker_tools";
    public static final String PREFIX = ROOT + "/usr";
    public static final String BUNDLE_VERSION = "103";
    private static final String ASSET_NAME = "tools-aarch64.bin";

    private static volatile String lastInitError = "";

    private ToolEngine() {
    }

    public interface InitCallback {
        void onProgress(long bytes);
    }

    public interface OutputCallback {
        void onOutput(String chunk);

        void onFinished(int exitCode, boolean stopped);
    }

    public static String getLastInitError() {
        return lastInitError;
    }

    public static boolean isBinderAlive() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Shizuku 13.1.5 made Shizuku#newProcess private. It is still present in the library and
     * works as long as the caller has been granted Shizuku permission, so invoke it reflectively.
     */
    private static Process newShizukuProcess(String[] command) throws Exception {
        Method method = Shizuku.class.getDeclaredMethod(
                "newProcess", String[].class, String[].class, String.class);
        method.setAccessible(true);
        try {
            return (Process) method.invoke(null, command, null, null);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception) {
                throw (Exception) cause;
            }
            throw new RuntimeException(cause == null ? e : cause);
        }
    }

    private static String sq(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    public static String shellQuote(String value) {
        return sq(value == null ? "" : value);
    }

    private static String envPrefix() {
        return "export DCL_ROOT=\"" + ROOT + "\"; "
                + "export ROOT=\"" + ROOT + "\"; "
                + "export PREFIX=\"$ROOT/usr\"; "
                + "export HOME=\"$ROOT/home\"; "
                + "export TMPDIR=\"$ROOT/tmp\"; "
                + "export PATH=\"$PREFIX/bin:/system/bin:/system/xbin\"; "
                + "export LD_LIBRARY_PATH=\"$PREFIX/lib:/system/lib64:/system/lib\"; "
                + "export PYTHONHOME=\"$PREFIX\"; "
                + "export PYTHONPATH=\"$PREFIX/lib/python3.14:$PREFIX/lib/python3.14/lib-dynload\"; "
                + "export PYTHONNOUSERSITE=1; "
                + "export PYTHONIOENCODING=utf-8; "
                + "export SSL_CERT_FILE=\"$PREFIX/etc/tls/cert.pem\"; "
                + "export CURL_CA_BUNDLE=\"$PREFIX/etc/tls/cert.pem\"; "
                + "export NMAPDIR=\"$PREFIX/share/nmap\"; "
                + "export TERMUX_PREFIX=\"$PREFIX\"; "
                + "export TERMUX_HOME=\"$ROOT/home\"; "
                + "export TERM=xterm-256color; "
                + "export LANG=C.UTF-8; "
                + "mkdir -p \"$ROOT/home\" \"$ROOT/tmp\" 2>/dev/null; ";
    }

    public static String buildScript(String toolId, String args) {
        String binary;
        switch (toolId) {
            case "nmap":
                binary = "nmap";
                break;
            case "hydra":
                binary = "hydra";
                break;
            case "dirb":
                binary = "dcl-dirb";
                break;
            case "sqlmap":
                binary = "dcl-sqlmap";
                break;
            case "curl":
                binary = "curl";
                break;
            case "john":
                binary = "dcl-john";
                break;
            case "python":
                binary = "python3.14";
                break;
            default:
                throw new IllegalArgumentException("Unknown tool: " + toolId);
        }
        String invocation = "\"$PREFIX/bin/" + binary + "\"";
        String extra = args == null ? "" : args.trim();
        if (!extra.isEmpty()) {
            invocation += " " + extra;
        }
        return envPrefix() + "cd \"$ROOT\" && " + invocation;
    }

    private static String runtimeCheckScript() {
        return "if [ -f " + sq(ROOT + "/.ready") + " ] "
                + "&& [ -x " + sq(PREFIX + "/bin/nmap") + " ] "
                + "&& [ -x " + sq(PREFIX + "/bin/hydra") + " ] "
                + "&& [ -x " + sq(PREFIX + "/bin/curl") + " ] "
                + "&& [ -x " + sq(PREFIX + "/bin/dirb") + " ] "
                + "&& [ -x " + sq(PREFIX + "/bin/dcl-dirb") + " ] "
                + "&& [ -x " + sq(PREFIX + "/bin/dcl-sqlmap") + " ] "
                + "&& [ -x " + sq(PREFIX + "/bin/john") + " ] "
                + "&& [ -f " + sq(PREFIX + "/share/john/john.conf") + " ] "
                + "&& [ -x " + sq(PREFIX + "/bin/zip2john") + " ] "
                + "&& [ -x " + sq(PREFIX + "/bin/rar2john") + " ] "
                + "&& [ -f " + sq(PREFIX + "/share/sqlmap/sqlmap.py") + " ] "
                + "&& [ \"$(cat " + sq(ROOT + "/.ready") + " 2>/dev/null)\" = " + sq(BUNDLE_VERSION) + " ]; "
                + "then echo DCL_OK; else echo DCL_MISSING; fi";
    }

    public static String runShellCapture(String script, int timeoutSeconds) {
        return capture("export PATH=/system/bin:/system/xbin; " + script, timeoutSeconds);
    }

    public interface PushCallback {
        void onProgress(long bytes);
    }

    /**
     * Streams a content URI's bytes into a world-readable file inside ROOT/work via Shizuku.
     * Returns null on success, otherwise an error message. Call from a background thread.
     */
    public static String pushFile(InputStream source, String destPath, PushCallback callback) {
        if (!isBinderAlive()) {
            return "Shizuku 服务未连接";
        }
        Process process = null;
        try {
            String script = "umask 022; mkdir -p " + sq(ROOT + "/work")
                    + " && cat > " + sq(destPath);
            process = newShizukuProcess(new String[]{"sh", "-c", script});
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            Thread errThread = streamCollector(process.getErrorStream(), err, 4096, "dcl-push-err");
            errThread.start();
            long total = 0;
            byte[] buf = new byte[65536];
            int n;
            try (OutputStream out = process.getOutputStream()) {
                while ((n = source.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    total += n;
                    if (callback != null) {
                        callback.onProgress(total);
                    }
                }
                out.flush();
            }
            int code = process.waitFor();
            errThread.join(800);
            if (code == 0) {
                return null;
            }
            String msg = err.toString(StandardCharsets.UTF_8.name()).trim();
            return msg.isEmpty() ? "文件导入失败（退出码 " + code + "）" : msg;
        } catch (Throwable t) {
            if (process != null) {
                try {
                    process.destroy();
                } catch (Throwable ignored) {
                }
            }
            return t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }

    public static String workDir() {
        return ROOT + "/work";
    }

    public static String buildArchiveCrackScript(String archivePath, String dictPath, String extension) {
        boolean rar = extension != null && extension.toLowerCase().startsWith(".rar");
        String helper = rar ? "rar2john" : "zip2john";
        return envPrefix()
                + "export JOHN=\"$PREFIX/share/john\"; "
                + "export HOME=\"$ROOT/home\"; "
                + "mkdir -p \"$HOME/.john\" \"$ROOT/work\" 2>/dev/null; "
                + "HASH=\"$ROOT/work/target.hash\"; POT=\"$ROOT/work/target.pot\"; "
                + "rm -f \"$HASH\" \"$POT\" \"$ROOT/work/helper.log\"; "
                + "\"$PREFIX/bin/" + helper + "\" " + sq(archivePath) + " > \"$HASH\" 2> \"$ROOT/work/helper.log\"; "
                + "rc=$?; if [ $rc -ne 0 ] || [ ! -s \"$HASH\" ]; then cat \"$ROOT/work/helper.log\"; echo '[错误] 无法从压缩包提取可破解的哈希（可能不是加密压缩包或格式不受支持）'; exit 30; fi; "
                + "echo '[成功] 已提取压缩包哈希，开始字典审计…'; "
                + "\"$PREFIX/bin/john\" --wordlist=" + sq(dictPath) + " --pot=\"$POT\" \"$HASH\"; "
                + "echo ''; echo '---------- 破解结果 ----------'; "
                + "\"$PREFIX/bin/john\" --show --pot=\"$POT\" \"$HASH\"; "
                + "echo '------------------------------'";
    }

    public static String buildHashCrackScript(String hash, String dictPath, String format) {
        String hashFile = ROOT + "/work/hash_target.txt";
        String pot = ROOT + "/work/hash_target.pot";
        String fmtArg = (format == null || format.isEmpty()) ? "" : " " + sq("--format=" + format);
        return envPrefix()
                + "export JOHN=\"$PREFIX/share/john\"; "
                + "export HOME=\"$ROOT/home\"; "
                + "mkdir -p \"$HOME/.john\" \"$ROOT/work\" 2>/dev/null; "
                + "printf '%s\\n' " + sq(hash) + " > " + sq(hashFile) + " || exit 40; "
                + "rm -f " + sq(pot) + " \"$ROOT/work/hash_john.log\"; "
                + "echo '[*] 哈希已写入，开始字典爆破…'; "
                + "\"$PREFIX/bin/john\"" + fmtArg + " " + sq("--wordlist=" + dictPath)
                + " " + sq("--pot=" + pot) + " > \"$ROOT/work/hash_john.log\" 2>&1; "
                + "tail -n 20 \"$ROOT/work/hash_john.log\"; "
                + "echo ''; echo '---------- 破解结果 ----------'; "
                + "\"$PREFIX/bin/john\" --show" + fmtArg + " " + sq("--pot=" + pot) + " " + sq(hashFile) + "; "
                + "echo '------------------------------'";
    }

    public static boolean isRuntimeReady() {
        if (!isBinderAlive()) {
            return false;
        }
        try {
            String out = capture(runtimeCheckScript(), 8);
            return out.contains("DCL_OK");
        } catch (Throwable t) {
            return false;
        }
    }

    private static String capture(String script, int timeoutSeconds) {
        Process process = null;
        try {
            final Process active = newShizukuProcess(new String[]{"sh", "-c", script + " 2>&1"});
            process = active;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Thread reader = new Thread(() -> {
                try (InputStream in = active.getInputStream()) {
                    byte[] buf = new byte[2048];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        if (out.size() < 16384) {
                            out.write(buf, 0, n);
                        }
                    }
                } catch (IOException ignored) {
                }
            }, "dcl-capture");
            reader.start();
            Thread waiter = new Thread(() -> {
                try {
                    active.waitFor();
                } catch (Throwable ignored) {
                }
            }, "dcl-capture-wait");
            waiter.setDaemon(true);
            waiter.start();
            waiter.join(timeoutSeconds * 1000L);
            if (waiter.isAlive()) {
                try {
                    active.destroy();
                } catch (Throwable ignored) {
                }
                return "";
            }
            reader.join(1200);
            return out.toString(StandardCharsets.UTF_8.name());
        } catch (Throwable t) {
            if (process != null) {
                try {
                    process.destroy();
                } catch (Throwable ignored) {
                }
            }
            return "";
        }
    }

    /**
     * Verifies or unpacks the embedded ARM64 tool runtime into ROOT.
     * Must be called on a background thread.
     */
    public static boolean ensureRuntime(Context context, InitCallback callback) {
        lastInitError = "";
        if (!isBinderAlive()) {
            lastInitError = "Shizuku 服务未连接";
            return false;
        }
        if (isRuntimeReady()) {
            return true;
        }

        String script = "umask 022; "
                + "export PATH=/system/bin:/system/xbin; "
                + "ROOT=" + sq(ROOT) + "; "
                + "mkdir -p \"$ROOT\" \"$ROOT/home\" \"$ROOT/tmp\" || exit 10; "
                + "rm -rf \"$ROOT/.unpack\"; mkdir -p \"$ROOT/.unpack\" || exit 11; "
                + "tar -xzf - -C \"$ROOT/.unpack\" || exit 20; "
                + "rm -rf \"$ROOT/usr\"; "
                + "mv \"$ROOT/.unpack/usr\" \"$ROOT/usr\" || exit 21; "
                + "rm -rf \"$ROOT/.unpack\"; "
                + "for f in nmap hydra curl dirb dcl-dirb dcl-sqlmap john dcl-john python3.14; do chmod 700 \"$ROOT/usr/bin/$f\" || exit 23; done; "
                + "test -x \"$ROOT/usr/bin/nmap\" && test -f \"$ROOT/usr/share/sqlmap/sqlmap.py\" || exit 25; "
                + "echo " + sq(BUNDLE_VERSION) + " > \"$ROOT/.ready\" || exit 24; "
                + "echo DCL_READY";

        Process process = null;
        try {
            process = newShizukuProcess(new String[]{"sh", "-c", script});
            final Process proc = process;
            ByteArrayOutputStream stdout = new ByteArrayOutputStream();
            ByteArrayOutputStream stderr = new ByteArrayOutputStream();

            Thread outThread = streamCollector(proc.getInputStream(), stdout, 8192, "dcl-unpack-out");
            Thread errThread = streamCollector(proc.getErrorStream(), stderr, 8192, "dcl-unpack-err");
            outThread.start();
            errThread.start();

            long total = 0;
            byte[] buf = new byte[65536];
            int n;
            try (InputStream in = context.getAssets().open(ASSET_NAME);
                 OutputStream out = process.getOutputStream()) {
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    total += n;
                    if (callback != null) {
                        callback.onProgress(total);
                    }
                }
                out.flush();
            }

            int code = process.waitFor();
            outThread.join(1000);
            errThread.join(1000);
            String outText = stdout.toString(StandardCharsets.UTF_8.name());
            String errText = stderr.toString(StandardCharsets.UTF_8.name()).trim();
            if (code == 0 && outText.contains("DCL_READY") && isRuntimeReady()) {
                return true;
            }
            if (errText.isEmpty()) {
                errText = "解包进程退出码 " + code + (outText.trim().isEmpty() ? "" : "，" + outText.trim());
            }
            lastInitError = errText.length() > 600 ? errText.substring(errText.length() - 600) : errText;
            return false;
        } catch (Throwable t) {
            lastInitError = t.getClass().getSimpleName() + ": " + String.valueOf(t.getMessage());
            if (process != null) {
                try {
                    process.destroy();
                } catch (Throwable ignored) {
                }
            }
            return false;
        }
    }

    private static Thread streamCollector(InputStream in, ByteArrayOutputStream sink, int limit, String name) {
        return new Thread(() -> {
            try (InputStream stream = in) {
                byte[] buf = new byte[2048];
                int n;
                while ((n = stream.read(buf)) != -1) {
                    synchronized (sink) {
                        int room = limit - sink.size();
                        if (room > 0) {
                            sink.write(buf, 0, Math.min(n, room));
                        }
                    }
                }
            } catch (IOException ignored) {
            }
        }, name);
    }

    /**
     * Starts a tool command through Shizuku. The command runs as the shell user.
     * Must be called on the main thread or any thread after permission is granted.
     */
    public static Session start(String script, OutputCallback callback) {
        if (!isBinderAlive()) {
            callback.onOutput("\n[启动失败] Shizuku 服务未连接\n");
            callback.onFinished(-2, false);
            return null;
        }
        try {
            Process process = newShizukuProcess(new String[]{"sh", "-c", script});
            Session session = new Session(process, callback);
            session.begin();
            return session;
        } catch (Throwable t) {
            callback.onOutput("\n[启动失败] " + t.getClass().getSimpleName() + ": " + t.getMessage() + "\n");
            callback.onFinished(-3, false);
            return null;
        }
    }

    public static final class Session {
        private final Process process;
        private final OutputCallback callback;
        private final AtomicBoolean stopped = new AtomicBoolean(false);
        private final AtomicBoolean finished = new AtomicBoolean(false);
        private Thread waiter;

        private Session(Process process, OutputCallback callback) {
            this.process = process;
            this.callback = callback;
        }

        private void begin() {
            Thread outThread = pump(process.getInputStream(), "dcl-stdout");
            Thread errThread = pump(process.getErrorStream(), "dcl-stderr");
            outThread.start();
            errThread.start();
            waiter = new Thread(() -> {
                int code = -1;
                try {
                    code = process.waitFor();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                try {
                    outThread.join(1500);
                    errThread.join(1500);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                if (finished.compareAndSet(false, true)) {
                    callback.onFinished(code, stopped.get());
                }
            }, "dcl-waiter");
            waiter.start();
        }

        private Thread pump(InputStream stream, String name) {
            return new Thread(() -> {
                try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                    char[] buf = new char[2048];
                    int n;
                    while ((n = reader.read(buf)) != -1) {
                        if (n > 0) {
                            callback.onOutput(new String(buf, 0, n));
                        }
                    }
                } catch (IOException ignored) {
                }
            }, name);
        }

        public void stop() {
            if (finished.get()) {
                return;
            }
            stopped.set(true);
            try {
                process.destroy();
            } catch (Throwable ignored) {
            }
        }

        public boolean isRunning() {
            return !finished.get();
        }
    }
}