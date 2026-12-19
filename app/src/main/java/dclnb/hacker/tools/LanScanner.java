package dclnb.hacker.tools;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rootless LAN discovery.
 *
 * Phase 1 (Shizuku shell): ping every address of the local subnet in parallel and then read
 * the kernel ARP / neighbor table. A host answers ARP even when it drops ICMP (phones, TVs,
 * IoT devices), so this finds nearly every online device, not only the ones with open ports.
 *
 * Phase 2 (in-app): TCP connect probes on common ports to enrich each discovered device with
 * its open ports; if the shell sweep found nothing the TCP probes also act as a fallback scan
 * over the whole subnet.
 */
public final class LanScanner {
    public static final class Device {
        public final String ip;
        public String mac = "";
        public String state = "";
        public String hostname = "";
        public boolean isSelf = false;
        public final List<Integer> openPorts = new ArrayList<>();

        Device(String ip) {
            this.ip = ip;
        }

        public String portsText() {
            if (openPorts.isEmpty()) {
                return "未发现常见开放端口";
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < openPorts.size(); i++) {
                if (i > 0) {
                    sb.append(" · ");
                }
                sb.append(openPorts.get(i));
            }
            return sb.toString();
        }
    }

    public interface Listener {
        void onProgress(int done, int total, String currentIp);

        void onFinished(List<Device> devices, String localIp, String cidr, String error);
    }

    public static final class LocalNet {
        public final String ip;
        public final int prefix;
        public final int start;
        public final int end;
        public final String cidr;
        public final String iface;

        LocalNet(String ip, int prefix, int start, int end, String cidr, String iface) {
            this.ip = ip;
            this.prefix = prefix;
            this.start = start;
            this.end = end;
            this.cidr = cidr;
            this.iface = iface == null ? "" : iface;
        }
    }

    private static final int[] PROBE_PORTS = {21, 22, 23, 53, 80, 81, 139, 443, 445, 3306, 3389, 5555, 8000, 8080, 8443};
    private static final Pattern NEIGH_PATTERN = Pattern.compile(
            "^(\\d+\\.\\d+\\.\\d+\\.\\d+)\\s+.*lladdr\\s+([0-9a-fA-F:]{17})\\s+(\\S+)");
    private static final Pattern ARP_PATTERN = Pattern.compile(
            "^(\\d+\\.\\d+\\.\\d+\\.\\d+)\\s+0x[0-9a-fA-F]+\\s+0x[0-9a-fA-F]+\\s+([0-9a-fA-F:]{17})");

    private LanScanner() {
    }

    public static LocalNet detectLocalNet() {
        LocalNet best = null;
        int bestScore = -1;
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface nif = interfaces.nextElement();
                if (!nif.isUp() || nif.isLoopback()) {
                    continue;
                }
                String name = nif.getName() == null ? "" : nif.getName().toLowerCase();
                // Never scan cellular / VPN interfaces such as rmnet, ccmni, tun or ppp.
                if (name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("wwan")
                        || name.startsWith("tun") || name.startsWith("ppp") || name.startsWith("pdp")) {
                    continue;
                }
                int score = 0;
                if (name.startsWith("wlan") || name.startsWith("eth") || name.startsWith("ap")
                        || name.startsWith("swlan") || name.contains("wifi")) {
                    score = 3;
                } else {
                    score = 1;
                }
                for (java.net.InterfaceAddress ia : nif.getInterfaceAddresses()) {
                    if (!(ia.getAddress() instanceof Inet4Address)) {
                        continue;
                    }
                    Inet4Address addr = (Inet4Address) ia.getAddress();
                    if (addr.isLoopbackAddress() || addr.isLinkLocalAddress()) {
                        continue;
                    }
                    String ip = addr.getHostAddress();
                    int prefix = ia.getNetworkPrefixLength();
                    if (prefix <= 0 || prefix > 30) {
                        continue;
                    }
                    int ipInt = ipToInt(ip);
                    if (ipInt == 0) {
                        continue;
                    }
                    int scanPrefix = prefix;
                    int net;
                    int bcast;
                    if (prefix < 24) {
                        // Keep scans bounded to a single /24 around this device.
                        scanPrefix = 24;
                        net = ipInt & 0xffffff00;
                        bcast = net | 0xff;
                    } else {
                        int mask = 0xffffffff << (32 - prefix);
                        net = ipInt & mask;
                        bcast = net | ~mask;
                    }
                    int start = net + 1;
                    int end = bcast - 1;
                    if (end - start > 254) {
                        end = Math.min(ipToInt(ip) + 127, start + 254);
                    }
                    String cidr = intToIp(net) + "/" + scanPrefix;
                    if (score > bestScore) {
                        bestScore = score;
                        best = new LocalNet(ip, scanPrefix, start, end, cidr, name);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return best;
    }

    public static String localNetworkSummary() {
        LocalNet net = detectLocalNet();
        if (net == null) {
            return "未检测到局域网连接";
        }
        return "本机 " + net.ip + "  ·  网段 " + net.cidr;
    }

    public static void scan(Listener listener) {
        LocalNet net = detectLocalNet();
        if (net == null) {
            listener.onFinished(new ArrayList<Device>(), "", "", "未找到可用的局域网连接，请先连接 Wi-Fi 或开启热点后重试。");
            return;
        }
        final ConcurrentHashMap<String, Device> found = new ConcurrentHashMap<>();

        // ---------------------------------------------------------------------------------------
        // Phase 1: ARP sweep through the Shizuku shell.
        // ---------------------------------------------------------------------------------------
        boolean shellSweepOk = false;
        String selfMac = "";
        if (ToolEngine.isBinderAlive()) {
            try {
                if (listener != null) {
                    listener.onProgress(0, 1, "正在探测 " + net.cidr + "（Shizuku 并行 ping）…");
                }
                String output = ToolEngine.runShellCapture(buildSweepScript(net), 50);
                parseNeighborTable(output, net, found);
                selfMac = parseSelfMac(output);
                shellSweepOk = found.size() > 0;
            } catch (Throwable ignored) {
            }
        }

        final boolean anyFromSweep = !found.isEmpty();
        // Always include this phone itself.
        Device self = found.computeIfAbsent(net.ip, Device::new);
        self.isSelf = true;
        self.state = "SELF";
        if (self.mac.isEmpty() && !selfMac.isEmpty()) {
            self.mac = selfMac;
        }
        // A phone never shows up in its own ARP table, so it is added explicitly above.

        // ---------------------------------------------------------------------------------------
        // Phase 2: TCP port probes.
        // ---------------------------------------------------------------------------------------
        final List<String> targets = new ArrayList<>();
        if (anyFromSweep) {
            // Enrich only the devices that the ARP sweep already discovered (plus self).
            targets.addAll(found.keySet());
            Collections.sort(targets, Comparator.comparingInt(LanScanner::ipToInt));
        } else {
            // Fallback: probe the whole subnet directly with TCP connects.
            for (int value = net.start; value <= net.end; value++) {
                targets.add(intToIp(value));
            }
        }

        final int totalTargets = targets.size();
        final AtomicInteger done = new AtomicInteger(0);
        int threads = Math.max(8, Math.min(48, totalTargets));
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            for (final String ip : targets) {
                pool.execute(() -> {
                    try {
                        List<Integer> ports = new ArrayList<>();
                        for (int port : PROBE_PORTS) {
                            if (probePort(ip, port, 180)) {
                                ports.add(port);
                            }
                        }
                        if (!ports.isEmpty() || found.containsKey(ip)) {
                            Device device = found.computeIfAbsent(ip, Device::new);
                            synchronized (device.openPorts) {
                                device.openPorts.clear();
                                device.openPorts.addAll(ports);
                            }
                            if (device.state.isEmpty()) {
                                device.state = "ONLINE";
                            }
                        }
                    } finally {
                        int currentDone = done.incrementAndGet();
                        if (listener != null) {
                            listener.onProgress(currentDone, Math.max(1, totalTargets), ip);
                        }
                    }
                });
            }
            pool.shutdown();
            pool.awaitTermination(40, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            pool.shutdownNow();
        }

        if (found.isEmpty() && !shellSweepOk) {
            // One more try: read whatever the kernel neighbor table holds now after the probes.
            if (ToolEngine.isBinderAlive()) {
                try {
                    String neighOutput = ToolEngine.runShellCapture(
                            "(ip -4 neigh show 2>/dev/null || true); echo __ARP__; (cat /proc/net/arp 2>/dev/null || true)", 6);
                    parseNeighborTable(neighOutput, net, found);
                } catch (Throwable ignored) {
                }
            }
        }

        List<Device> devices = new ArrayList<>(found.values());
        Collections.sort(devices, Comparator.comparingInt(d -> ipToInt(d.ip)));
        listener.onFinished(devices, net.ip, net.cidr, null);
    }

    /**
     * Shell script: ping every host of the subnet concurrently (bounded parallelism) so the
     * kernel resolves ARP for each of them, then print the neighbor table and /proc/net/arp.
     */
    private static String buildSweepScript(LocalNet net) {
        StringBuilder ips = new StringBuilder();
        int count = 0;
        for (int value = net.start; value <= net.end; value++) {
            String ip = intToIp(value);
            if (ip.equals(net.ip)) {
                continue;
            }
            ips.append(ip).append(' ');
            count++;
        }
        return "IPS='" + ips.toString().trim() + "'; "
                + "PING=$(command -v ping 2>/dev/null || echo /system/bin/ping); "
                + "n=0; "
                + "for ip in $IPS; do "
                + "  ( $PING -c 1 -W 1 -q \"$ip\" >/dev/null 2>&1 ) & "
                + "  n=$((n+1)); "
                + "  if [ $((n % 48)) -eq 0 ]; then wait; fi; "
                + "done; "
                + "wait; "
                + "echo __NEIGH__; "
                + "ip -4 neigh show 2>/dev/null; "
                + "echo __ARP__; "
                + "cat /proc/net/arp 2>/dev/null; "
                + "echo __SELFMAC__; "
                + "cat /sys/class/net/" + net.iface + "/address 2>/dev/null; "
                + "echo __END__";
    }

    private static boolean probePort(String ip, int port, int timeoutMs) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(ip, port), timeoutMs);
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    private static void parseNeighborTable(String output, LocalNet net, ConcurrentHashMap<String, Device> found) {
        if (output == null || output.isEmpty()) {
            return;
        }
        boolean arpSection = false;
        for (String rawLine : output.split("\\r?\\n")) {
            String line = rawLine.trim();
            if (line.equals("__ARP__")) {
                arpSection = true;
                continue;
            }
            if (line.equals("__NEIGH__") || line.equals("__END__")) {
                continue;
            }
            if (line.isEmpty()) {
                continue;
            }
            if (!arpSection) {
                Matcher m = NEIGH_PATTERN.matcher(line);
                if (m.find()) {
                    String ip = m.group(1);
                    String mac = m.group(2).toLowerCase();
                    String state = m.group(3);
                    if (!inRange(ip, net) || state.equalsIgnoreCase("FAILED")
                            || state.equalsIgnoreCase("INCOMPLETE") || isZeroMac(mac)) {
                        continue;
                    }
                    Device device = found.computeIfAbsent(ip, Device::new);
                    device.mac = mac;
                    device.state = state.toUpperCase();
                }
            } else {
                Matcher m = ARP_PATTERN.matcher(line);
                if (m.find()) {
                    String ip = m.group(1);
                    String mac = m.group(2).toLowerCase();
                    if (!inRange(ip, net) || isZeroMac(mac)) {
                        continue;
                    }
                    Device device = found.computeIfAbsent(ip, Device::new);
                    if (device.mac.isEmpty()) {
                        device.mac = mac;
                    }
                    if (device.state.isEmpty()) {
                        device.state = "ARP";
                    }
                }
            }
        }
    }

    private static String parseSelfMac(String output) {
        if (output == null) {
            return "";
        }
        int idx = output.indexOf("__SELFMAC__");
        if (idx < 0) {
            return "";
        }
        String rest = output.substring(idx + "__SELFMAC__".length());
        int end = rest.indexOf("__END__");
        if (end >= 0) {
            rest = rest.substring(0, end);
        }
        Matcher m = Pattern.compile("([0-9a-fA-F]{2}(?::[0-9a-fA-F]{2}){5})").matcher(rest);
        if (m.find()) {
            String mac = m.group(1).toLowerCase();
            return isZeroMac(mac) ? "" : mac;
        }
        return "";
    }

    private static boolean isZeroMac(String mac) {
        return mac == null || mac.isEmpty() || mac.equals("00:00:00:00:00:00");
    }

    private static boolean inRange(String ip, LocalNet net) {
        int value = ipToInt(ip);
        return value >= net.start && value <= net.end;
    }

    private static int ipToInt(String ip) {
        try {
            String[] parts = ip.split("\\.");
            if (parts.length != 4) {
                return 0;
            }
            int result = 0;
            for (String part : parts) {
                int v = Integer.parseInt(part);
                if (v < 0 || v > 255) {
                    return 0;
                }
                result = (result << 8) | v;
            }
            return result;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static String intToIp(int value) {
        return ((value >>> 24) & 0xff) + "." + ((value >>> 16) & 0xff) + "."
                + ((value >>> 8) & 0xff) + "." + (value & 0xff);
    }
}
