package dclnb.hacker.tools;

import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.DhcpInfo;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.RouteInfo;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import java.net.InetAddress;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.lsposed.hiddenapibypass.HiddenApiBypass;
import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.SystemServiceHelper;

/**
 * Reads Wi-Fi state and nearby access points.
 *
 * Primary path: the app's own WifiManager, with the runtime permissions granted quietly
 * through Shizuku (`pm grant`), so the user never sees permission dialogs.
 * Fallback path: `cmd wifi` / `dumpsys wifi` executed through Shizuku, for devices where
 * the framework refuses to return scan results to third-party apps.
 */
public final class WifiScanner {

    public static final class AccessPoint {
        public String ssid = "";
        public String bssid = "";
        public int frequency = 0;
        public int level = 0;
        public String security = "";

        public boolean isHidden() {
            return ssid == null || ssid.trim().isEmpty();
        }

        public String displaySsid() {
            return isHidden() ? "隐藏网络" : ssid;
        }

        public int channel() {
            if (frequency >= 2412 && frequency <= 2484) {
                return (frequency - 2407) / 5;
            }
            if (frequency >= 5000 && frequency <= 5900) {
                return (frequency - 5000) / 5;
            }
            if (frequency >= 5955 && frequency <= 7115) {
                return (frequency - 5950) / 5;
            }
            return 0;
        }

        public String band() {
            if (frequency >= 5925) {
                return "6 GHz";
            }
            if (frequency >= 4900) {
                return "5 GHz";
            }
            if (frequency > 0) {
                return "2.4 GHz";
            }
            return "未知频段";
        }

        public String quality() {
            if (level >= -50) {
                return "极佳";
            }
            if (level >= -60) {
                return "良好";
            }
            if (level >= -70) {
                return "一般";
            }
            return "较弱";
        }
    }

    public static final class WifiStatus {
        public boolean enabled = false;
        public boolean connected = false;
        public String ssid = "";
        public String bssid = "";
        public int rssi = 0;
        public int linkSpeed = 0;
        public int txSpeed = 0;
        public int rxSpeed = 0;
        public int frequency = 0;
        public String ip = "";
        public String gateway = "";
        public String dns = "";
        public String security = "";
        public String standard = "";
        public String state = "";
        public String raw = "";

        public int channel() {
            AccessPoint temp = new AccessPoint();
            temp.frequency = frequency;
            return temp.channel();
        }

        public String band() {
            AccessPoint temp = new AccessPoint();
            temp.frequency = frequency;
            return temp.band();
        }

        public String quality() {
            AccessPoint temp = new AccessPoint();
            temp.level = rssi;
            return temp.quality();
        }
    }

    public interface Listener {
        void onFinished(WifiStatus status, List<AccessPoint> accessPoints, String error, String diagnostics);
    }

    private static final Pattern SSID_PATTERN = Pattern.compile("SSID:\\s*\"?([^\",]*)");
    private static final Pattern BSSID_PATTERN = Pattern.compile("[Bb]ssid:\\s*\"?([0-9a-fA-F:]{17})");
    private static final Pattern FREQ_PATTERN = Pattern.compile("(?:[Ff]req(?:uency)?):\\s*(\\d+)");
    private static final Pattern LEVEL_PATTERN = Pattern.compile("(?:level|RSSI):\\s*(-?\\d+)");
    private static final Pattern LINK_SPEED_PATTERN = Pattern.compile("^Link speed:\\s*(\\d+)", Pattern.MULTILINE);
    private static final Pattern TX_SPEED_PATTERN = Pattern.compile("Tx Link speed:\\s*(\\d+)");
    private static final Pattern RX_SPEED_PATTERN = Pattern.compile("Rx Link speed:\\s*(\\d+)");
    private static final Pattern IP_PATTERN = Pattern.compile("IP:\\s*/?([0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3})");
    private static final Pattern SECURITY_PATTERN = Pattern.compile("Security type:\\s*([0-9]+)");
    private static final Pattern STANDARD_PATTERN = Pattern.compile("Wi-Fi standard:\\s*([0-9A-Za-z]+)");
    private static final Pattern STATE_PATTERN = Pattern.compile("Supplicant state:\\s*([A-Z_]+)");
    private static final Pattern DEFAULT_ROUTE_PATTERN = Pattern.compile("default via ([0-9.]+)");

    private WifiScanner() {
    }

    /**
     * Blocking call: run it on a background thread.
     */
    public static void scan(Context context, Listener listener) {
        if (!ToolEngine.isBinderAlive()) {
            listener.onFinished(null, new ArrayList<>(), "Shizuku 服务未连接，无法读取 WiFi 信息", "");
            return;
        }
        StringBuilder diag = new StringBuilder();
        Context app = context.getApplicationContext();
        WifiManager wifiManager = (WifiManager) app.getSystemService(Context.WIFI_SERVICE);
        if (wifiManager == null) {
            listener.onFinished(null, new ArrayList<>(), "本机不支持 WiFi", diag.toString());
            return;
        }

        try {
            prepareAccess(app, diag);

            WifiStatus status = readStatusThroughShellService(diag);
            if (status == null) {
                status = readStatusFromFramework(app, wifiManager, diag);
            }
            List<AccessPoint> aps = new ArrayList<>();

            // 1) Preferred: call the system Wi-Fi service through Shizuku (shell identity),
            //    the same way the open-source Wi-Fi toolbox does. This needs no app permission,
            //    no location switch and is not subject to third-party scan throttling.
            aps = scanThroughShizukuService(diag);

            // 2) Fallback: the app's own WifiManager with runtime permissions granted by Shizuku.
            if (aps.isEmpty()) {
                ensureLocationSwitch(app, diag);
                aps = readScanResultsFromFramework(app, wifiManager, diag);
            }

            // 3) Last resort: `cmd wifi` / `dumpsys wifi` in a shell process.
            if (aps.isEmpty()) {
                List<AccessPoint> shellAps = new ArrayList<>();
                scanThroughShell(null, shellAps, diag);
                aps = shellAps;
            }

            if (status == null) {
                status = new WifiStatus();
                status.enabled = isWifiEnabled(app);
            }
            fillFromFrameworkNetwork(app, wifiManager, status, diag);
            if (status.ip.isEmpty()) {
                status.ip = readIpFromShell();
            }
            if (status.gateway.isEmpty()) {
                status.gateway = readGatewayFromShell();
            }
            if (status.dns.isEmpty()) {
                status.dns = readDnsFromShell();
            }
            if (status.gateway.isEmpty() && !status.ip.isEmpty()) {
                status.gateway = deriveGatewayFromIp(status.ip);
                if (!status.gateway.isEmpty()) {
                    diag.append("网关由本机 IP 同网段推测: ").append(status.gateway).append('\n');
                }
            }
            if (!status.connected && !status.ssid.isEmpty() && !status.ip.isEmpty()) {
                status.connected = true;
                diag.append("netId 缺失但已有 SSID 与 IP，按已连接处理\n");
            }
            markConnected(aps, status);
            diag.append("最终状态: 已连接=").append(status.connected)
                    .append(" ssid=").append(status.ssid.isEmpty() ? "(空)" : status.ssid)
                    .append(" ip=").append(status.ip.isEmpty() ? "(空)" : status.ip)
                    .append(" gw=").append(status.gateway.isEmpty() ? "(空)" : status.gateway)
                    .append('\n');

            if (!status.enabled && aps.isEmpty()) {
                listener.onFinished(status, aps, "WiFi 未开启，请先打开 WiFi 后重试", diag.toString());
                return;
            }
            listener.onFinished(status, aps, null, diag.toString());
        } catch (Throwable t) {
            listener.onFinished(null, new ArrayList<>(), "读取 WiFi 失败：" + safe(t), diag.toString());
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Framework route
    // ---------------------------------------------------------------------------------------------

    /**
     * Grants the runtime permissions the framework requires for scan results, using Shizuku's
     * shell identity, and makes sure the system location switch is on (needed on many ROMs).
     */
    private static void prepareAccess(Context app, StringBuilder diag) {
        String pkg = app.getPackageName();
        String[] perms = new String[]{
                "android.permission.ACCESS_FINE_LOCATION",
                "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.NEARBY_WIFI_DEVICES"
        };
        StringBuilder cmd = new StringBuilder();
        for (String perm : perms) {
            cmd.append("pm grant ").append(pkg).append(' ').append(perm).append(" 2>/dev/null; ");
        }
        cmd.append("appops set ").append(pkg)
                .append(" android:fine_location allow 2>/dev/null; ")
                .append("appops set ").append(pkg)
                .append(" android:coarse_location allow 2>/dev/null");
        ToolEngine.runShellCapture(cmd.toString(), 20);

        diag.append("权限: fine=").append(granted(app, "android.permission.ACCESS_FINE_LOCATION"))
                .append(" nearby=").append(granted(app, "android.permission.NEARBY_WIFI_DEVICES"))
                .append('\n');

        diag.append("系统定位开关: ").append(locationMode(app) == 0 ? "关闭" : "开启").append('\n');
    }

    private static int locationMode(Context app) {
        try {
            return Settings.Secure.getInt(app.getContentResolver(), Settings.Secure.LOCATION_MODE, 0);
        } catch (Throwable t) {
            return 0;
        }
    }

    /**
     * Some ROMs refuse to return scan results to third-party apps while the system location
     * switch is off. Only used when the Shizuku service route is unavailable.
     */
    private static void ensureLocationSwitch(Context app, StringBuilder diag) {
        if (locationMode(app) != 0) {
            return;
        }
        ToolEngine.runShellCapture("settings put secure location_mode 3 2>/dev/null", 12);
        diag.append("已通过 Shizuku 打开系统定位开关（应用侧扫描需要）\n");
    }

    private static String granted(Context app, String permission) {
        try {
            return app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED ? "已授予" : "未授予";
        } catch (Throwable t) {
            return "未知";
        }
    }

    private static boolean isWifiEnabled(Context app) {
        try {
            WifiManager wm = (WifiManager) app.getSystemService(Context.WIFI_SERVICE);
            return wm != null && wm.isWifiEnabled();
        } catch (Throwable t) {
            return false;
        }
    }

    private static WifiStatus readStatusFromFramework(Context app, WifiManager wm, StringBuilder diag) {
        try {
            WifiStatus status = new WifiStatus();
            status.enabled = wm.isWifiEnabled();
            WifiInfo info = wm.getConnectionInfo();
            if (info != null) {
                status.ssid = cleanSsid(info.getSSID());
                status.bssid = info.getBSSID() == null ? "" : info.getBSSID().toLowerCase(Locale.US);
                status.rssi = info.getRssi();
                status.linkSpeed = info.getLinkSpeed();
                status.frequency = info.getFrequency();
                try {
                    status.txSpeed = info.getTxLinkSpeedMbps();
                    status.rxSpeed = info.getRxLinkSpeedMbps();
                } catch (Throwable ignored) {
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    try {
                        status.standard = wifiStandardName(info.getWifiStandard());
                    } catch (Throwable ignored) {
                    }
                }
                status.connected = info.getNetworkId() != -1 && !status.ssid.isEmpty();
            }
            DhcpInfo dhcp = null;
            try {
                dhcp = wm.getDhcpInfo();
            } catch (Throwable ignored) {
            }
            if (dhcp != null) {
                status.ip = intToIp(dhcp.ipAddress);
                status.gateway = intToIp(dhcp.gateway);
                String dns1 = intToIp(dhcp.dns1);
                String dns2 = intToIp(dhcp.dns2);
                StringBuilder dns = new StringBuilder();
                if (!dns1.isEmpty()) {
                    dns.append(dns1);
                }
                if (!dns2.isEmpty() && !dns2.equals(dns1)) {
                    if (dns.length() > 0) {
                        dns.append("  ·  ");
                    }
                    dns.append(dns2);
                }
                status.dns = dns.toString();
            }
            diag.append("框架连接信息: ssid=").append(status.ssid.isEmpty() ? "(空)" : status.ssid)
                    .append(" connected=").append(status.connected).append('\n');
            return status;
        } catch (Throwable t) {
            diag.append("框架连接信息读取失败: ").append(safe(t)).append('\n');
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private static List<AccessPoint> readScanResultsFromFramework(Context app, WifiManager wm, StringBuilder diag) {
        List<AccessPoint> result = new ArrayList<>();
        try {
            boolean started = wm.startScan();
            diag.append("startScan: ").append(started ? "已触发" : "被系统拒绝（可能触发频率限制）").append('\n');
            List<ScanResult> results = null;
            for (int attempt = 1; attempt <= 4; attempt++) {
                try {
                    Thread.sleep(attempt == 1 ? 1800 : 1300);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                    break;
                }
                try {
                    results = wm.getScanResults();
                } catch (Throwable t) {
                    diag.append("getScanResults 第").append(attempt).append("次失败: ")
                            .append(safe(t)).append('\n');
                    results = null;
                }
                if (results != null && !results.isEmpty()) {
                    diag.append("getScanResults: ").append(results.size())
                            .append(" 条（第").append(attempt).append("次尝试）\n");
                    break;
                }
                if (attempt < 4 && !started) {
                    started = wm.startScan();
                }
            }
            if (results == null || results.isEmpty()) {
                diag.append("getScanResults: 0 条（已重试 4 次）\n");
            }
            if (results == null) {
                return result;
            }
            Map<String, AccessPoint> byBssid = new LinkedHashMap<>();
            for (ScanResult sr : results) {
                AccessPoint ap = new AccessPoint();
                ap.ssid = sr.SSID == null ? "" : sr.SSID;
                ap.bssid = sr.BSSID == null ? "" : sr.BSSID.toLowerCase(Locale.US);
                ap.frequency = sr.frequency;
                ap.level = sr.level;
                ap.security = securityFromCapabilities(sr.capabilities);
                if (ap.bssid.isEmpty()) {
                    continue;
                }
                byBssid.put(ap.bssid, ap);
            }
            result.addAll(byBssid.values());
            result.sort((a, b) -> Integer.compare(b.level, a.level));
        } catch (Throwable t) {
            diag.append("框架扫描结果读取失败: ").append(safe(t)).append('\n');
        }
        return result;
    }

    private static String wifiStandardName(int standard) {
        switch (standard) {
            case 1:
                return "802.11a";
            case 2:
                return "802.11b";
            case 3:
                return "802.11g";
            case 4:
                return "Wi-Fi 4 (802.11n)";
            case 5:
                return "Wi-Fi 5 (802.11ac)";
            case 6:
                return "Wi-Fi 6 (802.11ax)";
            case 7:
                return "Wi-Fi 7 (802.11be)";
            case 8:
                return "Wi-Fi 6E (802.11ax)";
            default:
                return "";
        }
    }

    private static String securityFromCapabilities(String capabilities) {
        if (capabilities == null || capabilities.isEmpty()) {
            return "开放网络";
        }
        String upper = capabilities.toUpperCase(Locale.US);
        if (upper.contains("WPA3")) {
            return upper.contains("SAE") ? "WPA3-SAE" : "WPA3";
        }
        if (upper.contains("OWE")) {
            return "OWE（增强开放）";
        }
        if (upper.contains("RSN")) {
            return upper.contains("PSK") ? "WPA2-PSK" : "WPA2";
        }
        if (upper.contains("WPA")) {
            return "WPA";
        }
        if (upper.contains("WEP")) {
            return "WEP";
        }
        if (upper.contains("ESS")) {
            return "开放网络";
        }
        return "未知";
    }

    private static String intToIp(int value) {
        if (value == 0) {
            return "";
        }
        return (value & 0xFF) + "." + ((value >> 8) & 0xFF) + "."
                + ((value >> 16) & 0xFF) + "." + ((value >> 24) & 0xFF);
    }

    private static String cleanSsid(String raw) {
        if (raw == null) {
            return "";
        }
        String ssid = raw.trim();
        if (ssid.startsWith("\"") && ssid.endsWith("\"") && ssid.length() > 1) {
            ssid = ssid.substring(1, ssid.length() - 1);
        }
        if (ssid.equals("<unknown ssid>") || ssid.equals("0x") || ssid.equals("<unknown>")) {
            return "";
        }
        return ssid;
    }

    // ---------------------------------------------------------------------------------------------
    // Shizuku system-service route (IWifiManager through ShizukuBinderWrapper)
    // ---------------------------------------------------------------------------------------------

    /** The system attributes the call to this package, which must match the calling (shell) uid. */
    private static final String SHELL_PACKAGE = "com.android.shell";

    private static Object shellWifiService;
    private static boolean hiddenApiPrepared;

    private static void prepareHiddenApi() {
        if (hiddenApiPrepared) {
            return;
        }
        hiddenApiPrepared = true;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                HiddenApiBypass.addHiddenApiExemptions("");
            }
        } catch (Throwable ignored) {
            // Ignore: without the bypass the reflection below may still succeed.
        }
    }

    private static Object shellWifiService() throws Throwable {
        if (shellWifiService != null) {
            return shellWifiService;
        }
        prepareHiddenApi();
        IBinder binder = SystemServiceHelper.getSystemService(Context.WIFI_SERVICE);
        if (binder == null) {
            throw new IllegalStateException("无法获取 wifi 系统服务");
        }
        Class<?> stub = Class.forName("android.net.wifi.IWifiManager$Stub");
        Method asInterface = stub.getMethod("asInterface", IBinder.class);
        Object service = asInterface.invoke(null, new ShizukuBinderWrapper(binder));
        if (service == null) {
            throw new IllegalStateException("IWifiManager 绑定失败");
        }
        shellWifiService = service;
        return service;
    }

    private static Method findMethod(Object target, String name) throws NoSuchMethodException {
        for (Method method : target.getClass().getMethods()) {
            if (method.getName().equals(name)) {
                return method;
            }
        }
        throw new NoSuchMethodException(name);
    }

    private static List<AccessPoint> scanThroughShizukuService(StringBuilder diag) {
        List<AccessPoint> result = new ArrayList<>();
        try {
            Object service = shellWifiService();
            Method startScan = findMethod(service, "startScan");
            Object started;
            switch (startScan.getParameterTypes().length) {
                case 2:
                    started = startScan.invoke(service, SHELL_PACKAGE, null);
                    break;
                case 3:
                    started = startScan.invoke(service, null, null, SHELL_PACKAGE);
                    break;
                case 1:
                    started = startScan.invoke(service, SHELL_PACKAGE);
                    break;
                default:
                    started = startScan.invoke(service, null, null);
                    break;
            }
            diag.append("Shizuku startScan: ")
                    .append(Boolean.TRUE.equals(started) ? "已触发" : String.valueOf(started))
                    .append('\n');

            Method getResults = findMethod(service, "getScanResults");
            for (int attempt = 1; attempt <= 4; attempt++) {
                try {
                    Thread.sleep(attempt == 1 ? 2200 : 1300);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                    break;
                }
                Object raw = getResults.getParameterTypes().length >= 2
                        ? getResults.invoke(service, SHELL_PACKAGE, null)
                        : getResults.invoke(service, SHELL_PACKAGE);
                List<ScanResult> list = asScanResultList(raw);
                diag.append("Shizuku getScanResults: ").append(list == null ? "null" : list.size() + " 条")
                        .append("（第").append(attempt).append("次）\n");
                if (list != null && !list.isEmpty()) {
                    result = convert(list);
                    break;
                }
            }
        } catch (Throwable t) {
            diag.append("Shizuku 服务扫描失败: ").append(safe(t)).append('\n');
            shellWifiService = null;
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static List<ScanResult> asScanResultList(Object raw) throws Throwable {
        if (raw == null) {
            return null;
        }
        Object list = raw;
        if (!(raw instanceof List)) {
            // Android 15+ returns ParceledListSlice<ScanResult>.
            Method getList = raw.getClass().getMethod("getList");
            list = getList.invoke(raw);
        }
        if (!(list instanceof List)) {
            return null;
        }
        List<ScanResult> typed = new ArrayList<>();
        for (Object item : (List<Object>) list) {
            if (item instanceof ScanResult) {
                typed.add((ScanResult) item);
            }
        }
        return typed;
    }

    private static List<AccessPoint> convert(List<ScanResult> results) {
        Map<String, AccessPoint> byBssid = new LinkedHashMap<>();
        for (ScanResult sr : results) {
            try {
                AccessPoint ap = new AccessPoint();
                ap.ssid = sr.SSID == null ? "" : sr.SSID;
                ap.bssid = sr.BSSID == null ? "" : sr.BSSID.toLowerCase(Locale.US);
                ap.frequency = sr.frequency;
                ap.level = sr.level;
                ap.security = securityFromCapabilities(sr.capabilities);
                if (!ap.bssid.isEmpty()) {
                    byBssid.put(ap.bssid, ap);
                }
            } catch (Throwable ignored) {
            }
        }
        List<AccessPoint> list = new ArrayList<>(byBssid.values());
        list.sort((a, b) -> Integer.compare(b.level, a.level));
        return list;
    }

    // ---------------------------------------------------------------------------------------------
    // WifiManager / shell fallback
    // ---------------------------------------------------------------------------------------------

    private static void scanThroughShell(WifiStatus statusOut, List<AccessPoint> apsOut, StringBuilder diag) {
        try {
            ToolEngine.runShellCapture("cmd wifi start-scan 2>/dev/null", 12);
            try {
                Thread.sleep(2200);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }

            String listRaw = ToolEngine.runShellCapture("cmd wifi list-scan-results 2>/dev/null", 20);
            diag.append("cmd wifi list-scan-results: ")
                    .append(listRaw == null || listRaw.trim().isEmpty() ? "(空输出)" : countLines(listRaw) + " 行")
                    .append('\n');
            List<AccessPoint> aps = parseAccessPoints(listRaw);
            if (aps.isEmpty()) {
                String dumpsys = ToolEngine.runShellCapture(
                        "dumpsys wifi | grep -E \"SSID: |BSSID: |freq: |level: \" | head -160", 25);
                diag.append("dumpsys wifi 抓取: ")
                        .append(dumpsys == null || dumpsys.trim().isEmpty() ? "(空输出)" : countLines(dumpsys) + " 行")
                        .append('\n');
                aps = parseAccessPoints(dumpsys);
            }
            apsOut.addAll(aps);
        } catch (Throwable t) {
            diag.append("shell 扫描失败: ").append(safe(t)).append('\n');
        }
    }

    private static int countLines(String text) {
        return text.split("\r?\n").length;
    }

    /**
     * Fills IP / gateway / DNS from the framework (DhcpInfo and the active network's
     * LinkProperties). Neither needs location permission, so this works even when the
     * status itself came from the Shizuku service route.
     */
    private static void fillFromFrameworkNetwork(Context app, WifiManager wm, WifiStatus status,
                                                 StringBuilder diag) {
        // 1) Active network LinkProperties: has the default route and DNS servers.
        try {
            ConnectivityManager cm = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                android.net.Network active = cm.getActiveNetwork();
                LinkProperties lp = active == null ? null : cm.getLinkProperties(active);
                if (lp != null) {
                    boolean isWifi = false;
                    try {
                        android.net.NetworkCapabilities nc = cm.getNetworkCapabilities(active);
                        isWifi = nc != null && nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI);
                    } catch (Throwable ignored) {
                    }
                    String linkGateway = "";
                    for (RouteInfo route : lp.getRoutes()) {
                        if (route.isDefaultRoute() && route.getGateway() != null) {
                            String gw = route.getGateway().getHostAddress();
                            if (gw != null && !gw.isEmpty()) {
                                linkGateway = gw;
                                break;
                            }
                        }
                    }
                    if (isWifi && status.ip.isEmpty()) {
                        for (LinkAddress linkAddr : lp.getLinkAddresses()) {
                            InetAddress addr = linkAddr.getAddress();
                            if (addr != null && addr.getAddress() != null && addr.getAddress().length == 4) {
                                status.ip = addr.getHostAddress();
                                break;
                            }
                        }
                    }
                    if (isWifi && !linkGateway.isEmpty()) {
                        status.gateway = linkGateway;
                    }
                    if (isWifi && status.dns.isEmpty() && !lp.getDnsServers().isEmpty()) {
                        StringBuilder sb = new StringBuilder();
                        for (InetAddress dns : lp.getDnsServers()) {
                            if (dns == null) {
                                continue;
                            }
                            String host = dns.getHostAddress();
                            if (host == null || host.isEmpty() || sb.indexOf(host) >= 0) {
                                continue;
                            }
                            if (sb.length() > 0) {
                                sb.append("  ·  ");
                            }
                            sb.append(host);
                        }
                        status.dns = sb.toString();
                    }
                    diag.append("LinkProperties: wifi=").append(isWifi)
                            .append(" gw=").append(linkGateway.isEmpty() ? "(空)" : linkGateway).append('\n');
                }
            }
        } catch (Throwable t) {
            diag.append("LinkProperties 读取失败: ").append(safe(t)).append('\n');
        }

        // 2) DhcpInfo: classic Wi-Fi lease info.
        try {
            if (wm != null) {
                DhcpInfo dhcp = wm.getDhcpInfo();
                if (dhcp != null) {
                    String dIp = intToIp(dhcp.ipAddress);
                    String dGw = intToIp(dhcp.gateway);
                    String dDns1 = intToIp(dhcp.dns1);
                    String dDns2 = intToIp(dhcp.dns2);
                    if (status.ip.isEmpty() && !dIp.isEmpty()) {
                        status.ip = dIp;
                    }
                    if (status.gateway.isEmpty() && !dGw.isEmpty()) {
                        status.gateway = dGw;
                    }
                    if (status.dns.isEmpty()) {
                        StringBuilder sb = new StringBuilder();
                        if (!dDns1.isEmpty()) {
                            sb.append(dDns1);
                        }
                        if (!dDns2.isEmpty() && !dDns2.equals(dDns1)) {
                            if (sb.length() > 0) {
                                sb.append("  ·  ");
                            }
                            sb.append(dDns2);
                        }
                        status.dns = sb.toString();
                    }
                    diag.append("DhcpInfo: ip=").append(dIp.isEmpty() ? "(空)" : dIp)
                            .append(" gw=").append(dGw.isEmpty() ? "(空)" : dGw).append('\n');
                }
            }
        } catch (Throwable t) {
            diag.append("DhcpInfo 读取失败: ").append(safe(t)).append('\n');
        }
    }

    private static String readGatewayFromShell() {
        String[] commands = new String[]{
                "ip route show default 2>/dev/null",
                "ip route 2>/dev/null",
                "ip route show table all 2>/dev/null | grep -E \"default via|wlan|eth\""
        };
        for (String cmd : commands) {
            try {
                String route = ToolEngine.runShellCapture(cmd, 8);
                if (route == null || route.trim().isEmpty()) {
                    continue;
                }
                // Prefer a default route that goes through a Wi-Fi / Ethernet interface.
                for (String line : route.split("\r?\n")) {
                    String lower = line.toLowerCase(Locale.US);
                    if (lower.contains("default") && lower.contains(" via ")
                            && (lower.contains("wlan") || lower.contains("eth") || lower.contains("wifi"))) {
                        Matcher m = DEFAULT_ROUTE_PATTERN.matcher(line);
                        if (m.find()) {
                            return m.group(1);
                        }
                        Matcher m2 = Pattern.compile(" via ([0-9.]+)").matcher(line);
                        if (m2.find()) {
                            return m2.group(1);
                        }
                    }
                }
                // Any default via (e.g. interface named differently).
                Matcher rm = DEFAULT_ROUTE_PATTERN.matcher(route);
                if (rm.find()) {
                    return rm.group(1);
                }
                // No default line: look for "via X dev wlan0" on a subnet route.
                for (String line : route.split("\r?\n")) {
                    String lower = line.toLowerCase(Locale.US);
                    if ((lower.contains("wlan") || lower.contains("eth")) && lower.contains(" via ")) {
                        Matcher m3 = Pattern.compile(" via ([0-9.]+)").matcher(line);
                        if (m3.find()) {
                            return m3.group(1);
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return "";
    }

    private static String deriveGatewayFromIp(String ip) {
        String[] parts = ip.split("\\.");
        if (parts.length != 4) {
            return "";
        }
        try {
            int a = Integer.parseInt(parts[0]);
            int b = Integer.parseInt(parts[1]);
            int c = Integer.parseInt(parts[2]);
            int d = Integer.parseInt(parts[3]);
            if (a == 10 || (a == 172 && b >= 16 && b <= 31) || (a == 192 && b == 168)) {
                return a + "." + b + "." + c + ".1";
            }
            if (d >= 1 && d <= 254) {
                return a + "." + b + "." + c + ".1";
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String safe(Throwable t) {
        String msg = t.getMessage();
        return msg == null || msg.isEmpty() ? t.getClass().getSimpleName() : msg;
    }

    public static List<AccessPoint> parseAccessPoints(String raw) {
        List<AccessPoint> result = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) {
            return result;
        }
        Map<String, AccessPoint> byBssid = new LinkedHashMap<>();
        String[] lines = raw.split("\r?\n");
        AccessPoint current = null;
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                current = null;
                continue;
            }
            boolean lineHasBssid = BSSID_PATTERN.matcher(trimmed).find();
            boolean startsNew = lineHasBssid && (trimmed.startsWith("SSID") || trimmed.startsWith("BSSID")
                    || trimmed.contains("SSID:"));
            if (startsNew) {
                current = new AccessPoint();
                applyLine(current, trimmed);
                if (!current.bssid.isEmpty()) {
                    byBssid.put(current.bssid, current);
                }
                continue;
            }
            if (current != null && current.bssid.isEmpty()) {
                applyLine(current, trimmed);
                if (!current.bssid.isEmpty()) {
                    byBssid.put(current.bssid, current);
                }
            }
        }
        result.addAll(byBssid.values());
        result.sort((a, b) -> Integer.compare(b.level, a.level));
        return result;
    }

    private static void applyLine(AccessPoint ap, String line) {
        Matcher sm = SSID_PATTERN.matcher(line);
        if (sm.find() && ap.ssid.isEmpty()) {
            ap.ssid = sm.group(1).trim();
        }
        Matcher bm = BSSID_PATTERN.matcher(line);
        if (bm.find()) {
            ap.bssid = bm.group(1).toLowerCase(Locale.US);
        }
        Matcher fm = FREQ_PATTERN.matcher(line);
        if (fm.find() && ap.frequency == 0) {
            ap.frequency = parseInt(fm.group(1));
            if (ap.frequency < 1000) {
                ap.frequency = ap.frequency * 1000;
            }
        }
        Matcher lm = LEVEL_PATTERN.matcher(line);
        if (lm.find() && ap.level == 0) {
            ap.level = parseInt(lm.group(1));
        }
        if (ap.security.isEmpty() && (line.contains("capabilities:") || line.contains("Security"))) {
            ap.security = securityFromCapabilities(line);
        }
    }

    private static int parseInt(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Throwable t) {
            return 0;
        }
    }

    private static WifiStatus readStatusThroughShellService(StringBuilder diag) {
        try {
            Object service = shellWifiService();
            Method method = findMethod(service, "getConnectionInfo");
            Object raw;
            int paramCount = method.getParameterTypes().length;
            if (paramCount >= 2) {
                raw = method.invoke(service, SHELL_PACKAGE, null);
            } else if (paramCount == 1) {
                raw = method.invoke(service, SHELL_PACKAGE);
            } else {
                raw = method.invoke(service);
            }
            if (!(raw instanceof WifiInfo)) {
                diag.append("Shizuku getConnectionInfo: 返回类型异常\n");
                return null;
            }
            WifiInfo info = (WifiInfo) raw;
            WifiStatus status = new WifiStatus();
            status.enabled = true;
            status.ssid = cleanSsid(info.getSSID());
            status.bssid = normalizeBssid(info.getBSSID());
            status.rssi = info.getRssi();
            status.linkSpeed = info.getLinkSpeed();
            status.frequency = info.getFrequency();
            try {
                status.txSpeed = info.getTxLinkSpeedMbps();
                status.rxSpeed = info.getRxLinkSpeedMbps();
            } catch (Throwable ignored) {
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    status.standard = wifiStandardName(info.getWifiStandard());
                } catch (Throwable ignored) {
                }
            }
            status.connected = info.getNetworkId() != -1 && !status.ssid.isEmpty();
            status.state = status.connected ? "已连接" : "未连接";
            diag.append("Shizuku getConnectionInfo: ssid=")
                    .append(status.ssid.isEmpty() ? "(空)" : status.ssid)
                    .append(" bssid=").append(status.bssid.isEmpty() ? "(空)" : status.bssid)
                    .append(" netId=").append(info.getNetworkId())
                    .append(" 已连接=").append(status.connected).append('\n');
            return status;
        } catch (Throwable t) {
            diag.append("Shizuku getConnectionInfo 失败: ").append(safe(t)).append('\n');
            return null;
        }
    }

    private static String normalizeBssid(String bssid) {
        if (bssid == null) {
            return "";
        }
        String value = bssid.trim().toLowerCase(Locale.US);
        if (value.isEmpty() || value.equals("02:00:00:00:00:00") || value.equals("00:00:00:00:00:00")) {
            return "";
        }
        return value;
    }

    private static String readIpFromShell() {
        try {
            String out = ToolEngine.runShellCapture(
                    "ip -f inet addr show 2>/dev/null | grep -E \"inet \" | grep -v 127.0.0.1 | head -3", 10);
            if (out == null) {
                return "";
            }
            Matcher m = Pattern.compile("inet ([0-9.]+)/").matcher(out);
            if (m.find()) {
                return m.group(1);
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String readDnsFromShell() {
        try {
            String out = ToolEngine.runShellCapture("getprop | grep -E \"net\\.dns\" | head -4", 8);
            return extractDns(out);
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String extractDns(String text) {
        if (text == null || text.trim().isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        Matcher m = Pattern.compile("([0-9]{1,3}(?:\\.[0-9]{1,3}){3})").matcher(text);
        while (m.find()) {
            String ip = m.group(1);
            if (ip.startsWith("127.") || sb.indexOf(ip) >= 0) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("  ·  ");
            }
            sb.append(ip);
            if (sb.length() > 60) {
                break;
            }
        }
        return sb.toString();
    }

    public static String securityName(int type) {
        switch (type) {
            case 0:
                return "开放网络";
            case 1:
                return "WEP";
            case 2:
                return "WPA/WPA2 PSK";
            case 3:
                return "WPA/WPA2 EAP";
            case 4:
                return "WPA3 SAE";
            case 5:
                return "WPA3 EAP";
            case 6:
                return "WPA3 1.3";
            case 7:
                return "WPA3 1.3 EAP";
            case 8:
                return "WAPI PSK";
            case 9:
                return "WAPI CERT";
            case 10:
                return "OWE";
            default:
                return type > 0 ? "加密网络" : "开放网络";
        }
    }

    private static void markConnected(List<AccessPoint> aps, WifiStatus status) {
        if (!status.connected) {
            return;
        }
        status.bssid = normalizeBssid(status.bssid);
        boolean found = false;
        for (AccessPoint ap : aps) {
            ap.bssid = normalizeBssid(ap.bssid);
            if (!status.bssid.isEmpty() && status.bssid.equalsIgnoreCase(ap.bssid)) {
                found = true;
            } else if (!status.ssid.isEmpty() && status.ssid.equals(ap.ssid)) {
                found = true;
            }
            if (found) {
                if (ap.ssid.isEmpty()) {
                    ap.ssid = status.ssid;
                }
                if (ap.frequency == 0) {
                    ap.frequency = status.frequency;
                }
                break;
            }
        }
        if (!found && !status.ssid.isEmpty()) {
            AccessPoint self = new AccessPoint();
            self.ssid = status.ssid;
            self.bssid = status.bssid;
            self.frequency = status.frequency;
            self.level = status.rssi;
            self.security = status.security;
            aps.add(0, self);
        }
    }
}
