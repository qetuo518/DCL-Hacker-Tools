package dclnb.hacker.tools;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.SocketException;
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
 * Rootless LAN discovery: probes the local /24 (or smaller) subnet with ICMP/TCP
 * reachability, then reads the kernel neighbor table through Shizuku to add MAC
 * addresses. No root permission is required.
 */
public final class LanScanner {
    public static final class Device {
        public final String ip;
        public String mac = "";
        public String state = "";
        public String hostname = "";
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

        LocalNet(String ip, int prefix, int start, int end, String cidr) {
            this.ip = ip;
            this.prefix = prefix;
            this.start = start;
            this.end = end;
            this.cidr = cidr;
        }
    }

    private static final int[] PROBE_PORTS = {80, 443, 22, 53, 445, 8080, 5555, 139};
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
                    // Ignore mobile/private tether ranges that are not a classic LAN.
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
                        best = new LocalNet(ip, scanPrefix, start, end, cidr);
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
        int total = net.end - net.start + 1;
        final int[] totalCounter = {0};
        final ConcurrentHashMap<String, Device> found = new ConcurrentHashMap<>();
        final ConcurrentHashMap<String, Boolean> openPortMap = new ConcurrentHashMap<>();
        final AtomicInteger done = new AtomicInteger(0);
        int threads = Math.max(16, Math.min(40, total));
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            for (int value = net.start; value <= net.end; value++) {
                final String ip = intToIp(value);
                if (ip.equals(net.ip)) {
                    continue;
                }
                totalCounter[0]++;
                pool.execute(() -> {
                    try {
                        boolean alive = false;
                        try {
                            InetAddress address = InetAddress.getByName(ip);
                            alive = address.isReachable(240);
                        } catch (Throwable ignored) {
                        }
                        List<Integer> ports = new ArrayList<>();
                        for (int port : PROBE_PORTS) {
                            if (probePort(ip, port, 150)) {
                                ports.add(port);
                                alive = true;
                            }
                        }
                        if (!ports.isEmpty()) {
                            openPortMap.put(ip, true);
                        }
                        if (alive) {
                            Device device = found.computeIfAbsent(ip, Device::new);
                            synchronized (device.openPorts) {
                                device.openPorts.clear();
                                device.openPorts.addAll(ports);
                            }
                        } else if (!ports.isEmpty()) {
                            Device device = found.computeIfAbsent(ip, Device::new);
                            synchronized (device.openPorts) {
                                device.openPorts.clear();
                                device.openPorts.addAll(ports);
                            }
                        }
                    } finally {
                        int currentDone = done.incrementAndGet();
                        if (listener != null) {
                            listener.onProgress(currentDone, totalCounter[0], ip);
                        }
                    }
                });
            }
            pool.shutdown();
            pool.awaitTermination(45, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            pool.shutdownNow();
        }

        // Add devices from the kernel neighbor table (MAC + reachable state).
        String neighOutput = "";
        if (ToolEngine.isBinderAlive()) {
            neighOutput = ToolEngine.runShellCapture(
                    "(ip -4 neigh show 2>/dev/null || true); echo __ARP__; (cat /proc/net/arp 2>/dev/null || true)", 6);
        }
        parseNeighborTable(neighOutput, net, found);
        // Any IP with an open port is definitely online, even if not in the ARP table.
        for (String ip : openPortMap.keySet()) {
            found.computeIfAbsent(ip, Device::new);
        }

        List<Device> devices = new ArrayList<>(found.values());
        Collections.sort(devices, Comparator.comparingInt(d -> ipToInt(d.ip)));
        listener.onFinished(devices, net.ip, net.cidr, null);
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