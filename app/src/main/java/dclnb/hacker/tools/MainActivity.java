package dclnb.hacker.tools;

import android.app.Activity;
import androidx.appcompat.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    private static final String SHIZUKU_PACKAGE = "moe.shizuku.privileged.api";
    private static final int REQUEST_SHIZUKU = 4217;
    private static final int REQ_PICK_ARCHIVE = 5101;
    private static final int REQ_PICK_DICT = 5102;
    private static final int REQ_PICK_DIRB_DICT = 5103;
    private static final int REQ_PICK_HYDRA_DICT = 5104;
    private static final int IMPORT_ARCHIVE = 0;
    private static final int IMPORT_ARCHIVE_DICT = 1;
    private static final int IMPORT_DIRB_DICT = 2;
    private static final int IMPORT_HYDRA_DICT = 3;

    private static final int MODE_CONNECTING = 0;
    private static final int MODE_DISCONNECTED = 1;
    private static final int MODE_PERMISSION = 2;
    private static final int MODE_EXTRACTING = 3;
    private static final int MODE_ERROR = 4;

    private static final int PAGE_HOME = 0;
    private static final int PAGE_LAN = 1;
    private static final int PAGE_DIRB = 2;
    private static final int PAGE_ARCHIVE = 3;
    private static final int PAGE_SQLMAP = 4;
    private static final int PAGE_HYDRA = 5;

    private static final int C_BG = Color.parseColor("#F5F7FA");
    private static final int C_SURFACE = Color.parseColor("#FFFFFF");
    private static final int C_SURFACE_ALT = Color.parseColor("#F2F4F7");
    private static final int C_PRIMARY = Color.parseColor("#0F9D6E");
    private static final int C_PRIMARY_DARK = Color.parseColor("#0B7A55");
    private static final int C_PRIMARY_CONTAINER = Color.parseColor("#D7F5E7");
    private static final int C_ON_PRIMARY_CONTAINER = Color.parseColor("#054F39");
    private static final int C_BLUE = Color.parseColor("#2563EB");
    private static final int C_BLUE_CONTAINER = Color.parseColor("#E8F0FE");
    private static final int C_WARN = Color.parseColor("#B54708");
    private static final int C_WARN_CONTAINER = Color.parseColor("#FEF0C7");
    private static final int C_RED = Color.parseColor("#D92D20");
    private static final int C_RED_CONTAINER = Color.parseColor("#FEE4E2");
    private static final int C_PURPLE = Color.parseColor("#6D28D9");
    private static final int C_PURPLE_CONTAINER = Color.parseColor("#EDE9FE");
    private static final int C_CYAN = Color.parseColor("#0E7490");
    private static final int C_CYAN_CONTAINER = Color.parseColor("#CFFAFE");
    private static final int C_TEXT = Color.parseColor("#101828");
    private static final int C_MUTED = Color.parseColor("#667085");
    private static final int C_BORDER = Color.parseColor("#E4E7EC");
    private static final int C_OUTPUT_BG = Color.parseColor("#F8FAFC");
    private static final int C_OUTPUT_TEXT = Color.parseColor("#0F172A");
    private static final int C_WHITE = Color.WHITE;

    private static final int MAX_OUTPUT_CHARS = 80000;
    private static final int MAX_OUTPUT_KEEP = 60000;
    private static final Pattern ANSI_PATTERN = Pattern.compile("\u001B\\[[0-9;?]*[ -/]*[@-~]");
    private static final Pattern DIRB_FOUND_PATTERN = Pattern.compile("(?m)^\\+\\s+\\S+");
    private static final Pattern NMAP_PORT_PATTERN = Pattern.compile(
            "(?m)^\\s*(\\d{1,5})/(tcp|udp)\\s+(\\S+)\\s+(\\S+)(?:\\s+(.*))?$");

    private final Handler ui = new Handler(Looper.getMainLooper());

    private FrameLayout root;
    private ScrollView gateView;
    private FrameLayout mainView;
    private ScrollView homeView;
    private ScrollView lanView;
    private ScrollView dirbView;
    private ScrollView archiveView;
    private ScrollView sqlmapView;
    private ScrollView hydraView;
    private int currentPage = PAGE_HOME;

    // Gate
    private TextView gateTitle;
    private TextView gateMessage;
    private TextView gateDetail;
    private TextView gateSteps;
    private LinearProgressIndicator gateProgress;
    private MaterialButton gatePrimary;
    private MaterialButton gateSecondary;
    private int gateMode = MODE_CONNECTING;
    private boolean runtimeReady = false;
    private boolean initializing = false;
    private boolean activityResumed = false;
    private boolean requestedThisResume = false;
    private boolean permissionDenied = false;
    private Shizuku.OnBinderReceivedListener binderReceivedListener;
    private Shizuku.OnBinderDeadListener binderDeadListener;
    private Shizuku.OnRequestPermissionResultListener permissionListener;

    // LAN page
    private TextView netInfoView;
    private TextView scanStatusView;
    private MaterialButton scanButton;
    private LinearProgressIndicator scanProgress;
    private LinearLayout deviceListContainer;
    private boolean scanning = false;

    // DIRB page
    private TextInputLayout dirbUrlLayout;
    private TextInputEditText dirbUrlInput;
    private MaterialButton dirbStartBtn;
    private MaterialButton dirbStopBtn;
    private TextView dirbStatusView;
    private LinearProgressIndicator dirbProgress;
    private TextView dirbSummaryView;
    private MaterialButton dirbDictPickBtn;
    private MaterialButton dirbDictResetBtn;
    private TextView dirbDictNameView;
    private String dirbDictPath = "";
    private ScrollView dirbOutputScroll;
    private TextView dirbOutputView;
    private final StringBuilder dirbOutputBuffer = new StringBuilder();
    private ToolEngine.Session dirbSession;
    private boolean dirbRunning = false;
    private int dirbFoundCount = 0;
    private long dirbStartedAt = 0;
    private String dirbTarget = "";

    // Archive page
    private MaterialButton archivePickBtn;
    private TextView archiveNameView;
    private MaterialButton archiveDictPickBtn;
    private MaterialButton archiveDictResetBtn;
    private TextView archiveDictNameView;
    private MaterialButton archiveStartBtn;
    private MaterialButton archiveStopBtn;
    private TextView archiveStatusView;
    private LinearProgressIndicator archiveProgress;
    private TextView archiveResultView;
    private ScrollView archiveOutputScroll;
    private TextView archiveOutputView;
    private final StringBuilder archiveOutputBuffer = new StringBuilder();
    private ToolEngine.Session archiveSession;
    private boolean archiveRunning = false;
    private boolean importing = false;
    private String archivePath = "";
    private String archiveExt = ".zip";
    private String archiveDisplayName = "";
    private String archiveDictPath = "";

    // SQLMap page
    private TextInputLayout sqlUrlLayout;
    private TextInputEditText sqlUrlInput;
    private TextInputLayout sqlParamLayout;
    private TextInputEditText sqlParamInput;
    private TextInputLayout sqlDbLayout;
    private TextInputEditText sqlDbInput;
    private TextInputLayout sqlTableLayout;
    private TextInputEditText sqlTableInput;
    private MaterialButton sqlDepthFastBtn;
    private MaterialButton sqlDepthStdBtn;
    private MaterialButton sqlDepthDeepBtn;
    private MaterialButton sqlActionDetectBtn;
    private MaterialButton sqlActionDbsBtn;
    private MaterialButton sqlActionTablesBtn;
    private MaterialButton sqlActionDumpBtn;
    private int sqlDepth = 1;
    private int sqlAction = 0;
    private MaterialButton sqlStartBtn;
    private MaterialButton sqlStopBtn;
    private LinearProgressIndicator sqlProgress;
    private TextView sqlStatusView;
    private TextView sqlSummaryView;
    private ScrollView sqlOutputScroll;
    private TextView sqlOutputView;
    private final StringBuilder sqlOutputBuffer = new StringBuilder();
    private final StringBuilder sqlPendingLine = new StringBuilder();
    private final ArrayList<String> sqlHighlights = new ArrayList<>();
    private boolean sqlCapturingDbs = false;
    private boolean sqlNoInject = false;
    private boolean sqlVulnerable = false;
    private ToolEngine.Session sqlSession;
    private boolean sqlRunning = false;
    private long sqlStartedAt = 0;
    private String sqlTarget = "";

    // Hydra page
    private TextInputLayout hydraHostLayout;
    private TextInputEditText hydraHostInput;
    private TextInputLayout hydraPortLayout;
    private TextInputEditText hydraPortInput;
    private TextInputLayout hydraUserLayout;
    private TextInputEditText hydraUserInput;
    private MaterialButton hydraSvcSshBtn;
    private MaterialButton hydraSvcMysqlBtn;
    private MaterialButton hydraSvcFtpBtn;
    private MaterialButton hydraSvcTelnetBtn;
    private MaterialButton hydraSvcHttpBtn;
    private int hydraService = 0;
    private MaterialButton hydraDictPickBtn;
    private MaterialButton hydraDictResetBtn;
    private TextView hydraDictNameView;
    private String hydraDictPath = "";
    private MaterialButton hydraStartBtn;
    private MaterialButton hydraStopBtn;
    private LinearProgressIndicator hydraProgress;
    private TextView hydraStatusView;
    private TextView hydraSummaryView;
    private ScrollView hydraOutputScroll;
    private TextView hydraOutputView;
    private final StringBuilder hydraOutputBuffer = new StringBuilder();
    private final StringBuilder hydraPendingLine = new StringBuilder();
    private boolean hydraFound = false;
    private String hydraFoundHost = "";
    private String hydraFoundLogin = "";
    private String hydraFoundPassword = "";
    private ToolEngine.Session hydraSession;
    private boolean hydraRunning = false;
    private long hydraStartedAt = 0;

    private final Runnable elapsedTicker = new Runnable() {
        @Override
        public void run() {
            long elapsed = 0;
            if (dirbRunning && dirbStartedAt > 0) {
                elapsed = (System.currentTimeMillis() - dirbStartedAt) / 1000;
                dirbStatusView.setText(String.format(Locale.US, "正在爆破… 已用 %02d:%02d · 已发现 %d 个路径",
                        elapsed / 60, elapsed % 60, dirbFoundCount));
            }
            if (archiveRunning && archiveStartedAt > 0) {
                elapsed = (System.currentTimeMillis() - archiveStartedAt) / 1000;
                archiveStatusView.setText(String.format(Locale.US, "正在破解… 已用 %02d:%02d",
                        elapsed / 60, elapsed % 60));
            }
            if (sqlRunning && sqlStartedAt > 0) {
                elapsed = (System.currentTimeMillis() - sqlStartedAt) / 1000;
                sqlStatusView.setText(String.format(Locale.US, "正在检测… 已用 %02d:%02d",
                        elapsed / 60, elapsed % 60));
            }
            if (hydraRunning && hydraStartedAt > 0) {
                elapsed = (System.currentTimeMillis() - hydraStartedAt) / 1000;
                hydraStatusView.setText(String.format(Locale.US, "正在审计弱口令… 已用 %02d:%02d",
                        elapsed / 60, elapsed % 60));
            }
            if (dirbRunning || archiveRunning || sqlRunning || hydraRunning) {
                ui.postDelayed(this, 1000);
            }
        }
    };
    private long archiveStartedAt = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window window = getWindow();
        window.setStatusBarColor(C_BG);
        window.setNavigationBarColor(C_SURFACE);
        int flags = window.getDecorView().getSystemUiVisibility();
        window.getDecorView().setSystemUiVisibility(flags | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        buildUi();
        registerShizukuListeners();
        refreshGate(false);
    }

    // ---------------------------------------------------------------------------------------------
    // Shizuku gate & runtime
    // ---------------------------------------------------------------------------------------------

    private void registerShizukuListeners() {
        binderReceivedListener = () -> ui.post(() -> {
            if (!isFinishing() && !isDestroyed()) {
                refreshGate(activityResumed && !permissionDenied);
            }
        });
        binderDeadListener = () -> ui.post(() -> {
            runtimeReady = false;
            if (!isFinishing() && !isDestroyed()) {
                refreshGate(false);
            }
        });
        permissionListener = (requestCode, grantResult) -> ui.post(() -> {
            if (requestCode != REQUEST_SHIZUKU || isFinishing() || isDestroyed()) {
                return;
            }
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                permissionDenied = false;
                refreshGate(false);
            } else {
                permissionDenied = true;
                showPermissionGate(true, "你已拒绝 Shizuku 授权。未授权时无法进入应用。");
            }
        });
        try {
            Shizuku.addBinderReceivedListener(binderReceivedListener);
            Shizuku.addBinderDeadListener(binderDeadListener);
            Shizuku.addRequestPermissionResultListener(permissionListener);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        activityResumed = true;
        requestedThisResume = false;
        refreshGate(!permissionDenied);
    }

    @Override
    protected void onPause() {
        activityResumed = false;
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacks(elapsedTicker);
        stopRunningSessions();
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener);
            Shizuku.removeBinderDeadListener(binderDeadListener);
            Shizuku.removeRequestPermissionResultListener(permissionListener);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    private void stopRunningSessions() {
        if (dirbSession != null) {
            dirbSession.stop();
        }
        if (archiveSession != null) {
            archiveSession.stop();
        }
        if (sqlSession != null) {
            sqlSession.stop();
        }
        if (hydraSession != null) {
            hydraSession.stop();
        }
    }

    private boolean hasShizukuPermission() {
        try {
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    private void refreshGate(boolean autoRequest) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (!ToolEngine.isBinderAlive()) {
            runtimeReady = false;
            lockForLostAccess("Shizuku 服务未连接");
            showDisconnectedGate();
            return;
        }
        if (!hasShizukuPermission()) {
            runtimeReady = false;
            lockForLostAccess("Shizuku 授权已失效");
            if (autoRequest && activityResumed && !permissionDenied && !requestedThisResume) {
                requestedThisResume = true;
                requestPermissionNow();
            } else if (permissionDenied) {
                showPermissionGate(true, "你已拒绝 Shizuku 授权。未授权时无法进入应用。");
            } else {
                showPermissionGate(false, null);
            }
            return;
        }
        permissionDenied = false;
        if (runtimeReady) {
            showMain();
            return;
        }
        if (initializing) {
            showExtractingGate("正在释放内置工具运行时…");
            return;
        }
        startRuntimeInit();
    }

    private void requestPermissionNow() {
        showPermissionGate(false, "请在 Shizuku 弹窗中允许本应用获取授权。");
        try {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                refreshGate(false);
                return;
            }
            Shizuku.requestPermission(REQUEST_SHIZUKU);
        } catch (Throwable t) {
            permissionDenied = true;
            showPermissionGate(true, "无法发起授权请求：" + safeMessage(t));
        }
    }

    private void startRuntimeInit() {
        if (initializing) {
            return;
        }
        if (runtimeReady) {
            showMain();
            return;
        }
        initializing = true;
        showExtractingGate("首次启动：正在释放内置工具运行时…");
        final Context appContext = getApplicationContext();
        new Thread(() -> {
            boolean ok = ToolEngine.ensureRuntime(appContext, bytes -> ui.post(() -> {
                if (initializing && gateMode == MODE_EXTRACTING) {
                    gateDetail.setVisibility(View.VISIBLE);
                    gateDetail.setText(String.format(Locale.US,
                            "正在释放  %.1f MB  ·  完成后自动进入功能中心", bytes / 1048576.0));
                }
            }));
            ui.post(() -> {
                initializing = false;
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (ok) {
                    runtimeReady = true;
                    showMain();
                } else {
                    runtimeReady = false;
                    showInitError();
                }
            });
        }, "dcl-runtime-init").start();
    }

    private void openShizukuManager() {
        try {
            Intent intent = getPackageManager().getLaunchIntentForPackage(SHIZUKU_PACKAGE);
            if (intent == null) {
                toast("未检测到 Shizuku，请先安装 Shizuku");
                return;
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            toast("未检测到 Shizuku，请先安装 Shizuku");
        } catch (Throwable t) {
            toast("无法打开 Shizuku：" + safeMessage(t));
        }
    }

    private void handleGatePrimary() {
        switch (gateMode) {
            case MODE_PERMISSION:
                permissionDenied = false;
                requestedThisResume = true;
                requestPermissionNow();
                break;
            case MODE_DISCONNECTED:
                openShizukuManager();
                break;
            case MODE_ERROR:
                refreshGate(false);
                break;
            default:
                break;
        }
    }

    private void handleGateSecondary() {
        if (gateMode == MODE_ERROR || gateMode == MODE_PERMISSION) {
            openShizukuManager();
            return;
        }
        if (gateMode == MODE_DISCONNECTED) {
            requestedThisResume = false;
            refreshGate(false);
        }
    }

    private void showDisconnectedGate() {
        gateMode = MODE_DISCONNECTED;
        showGateView();
        gateTitle.setText("未检测到 Shizuku 服务");
        gateMessage.setText("本应用通过 Shizuku 以免 Root 方式运行内置功能。\n请先安装 Shizuku，并通过无线调试或 ADB 启动服务，再返回本应用。");
        gateDetail.setVisibility(View.GONE);
        gateProgress.setVisibility(View.GONE);
        gateSteps.setVisibility(View.VISIBLE);
        gatePrimary.setText("打开 Shizuku");
        gatePrimary.setEnabled(true);
        gatePrimary.setAlpha(1f);
        gateSecondary.setText("重新检测");
        gateSecondary.setVisibility(View.VISIBLE);
    }

    private void showPermissionGate(boolean denied, String customMessage) {
        gateMode = MODE_PERMISSION;
        showGateView();
        gateTitle.setText(denied ? "未获得 Shizuku 授权" : "需要 Shizuku 授权");
        if (customMessage != null && !customMessage.isEmpty()) {
            gateMessage.setText(customMessage);
        } else {
            gateMessage.setText("进入 DCL 黑客工具前，必须先允许本应用使用 Shizuku。\n授权后所有功能将以 shell 身份运行，无需 Root 权限。");
        }
        gateDetail.setVisibility(View.GONE);
        gateProgress.setVisibility(View.GONE);
        gateSteps.setVisibility(View.VISIBLE);
        gatePrimary.setText(denied ? "重新申请授权" : "授权 Shizuku");
        gatePrimary.setEnabled(true);
        gatePrimary.setAlpha(1f);
        gateSecondary.setText("打开 Shizuku 管理");
        gateSecondary.setVisibility(View.VISIBLE);
    }

    private void showExtractingGate(String detail) {
        gateMode = MODE_EXTRACTING;
        showGateView();
        gateTitle.setText("正在准备运行环境");
        gateMessage.setText("首次启动需要释放约 44 MB 的工具运行时（含 Nmap、DIRB、John the Ripper 等）。\n请保持应用在前台，稍候片刻。");
        gateDetail.setVisibility(View.VISIBLE);
        gateDetail.setText(detail);
        gateProgress.setVisibility(View.VISIBLE);
        gateSteps.setVisibility(View.GONE);
        gatePrimary.setText("正在释放，请稍候");
        gatePrimary.setEnabled(false);
        gatePrimary.setAlpha(0.5f);
        gateSecondary.setVisibility(View.GONE);
    }

    private void showInitError() {
        gateMode = MODE_ERROR;
        showGateView();
        gateTitle.setText("工具运行时释放失败");
        String err = ToolEngine.getLastInitError();
        gateMessage.setText("未能将内置工具释放到运行目录。请确认 Shizuku 服务正常、设备剩余空间充足后重试。");
        gateDetail.setVisibility(err.isEmpty() ? View.GONE : View.VISIBLE);
        gateDetail.setText(err);
        gateProgress.setVisibility(View.GONE);
        gateSteps.setVisibility(View.GONE);
        gatePrimary.setText("重试释放");
        gatePrimary.setEnabled(true);
        gatePrimary.setAlpha(1f);
        gateSecondary.setText("打开 Shizuku 管理");
        gateSecondary.setVisibility(View.VISIBLE);
    }

    private void showGateView() {
        if (mainView != null) {
            mainView.setVisibility(View.GONE);
        }
        if (gateView != null) {
            gateView.setVisibility(View.VISIBLE);
        }
    }

    private void showMain() {
        if (gateView.getVisibility() == View.VISIBLE) {
            gateView.setVisibility(View.GONE);
        }
        mainView.setVisibility(View.VISIBLE);
    }

    private void lockForLostAccess(String message) {
        if (dirbRunning) {
            stopDirbByButtonOrLock(message);
        }
        if (archiveRunning) {
            stopArchiveByButtonOrLock(message);
        }
        if (sqlRunning) {
            stopSqlByButtonOrLock(message);
        }
        if (hydraRunning) {
            stopHydraByButtonOrLock(message);
        }
        showPage(PAGE_HOME);
    }

    // ---------------------------------------------------------------------------------------------
    // Page switching
    // ---------------------------------------------------------------------------------------------

    private void showPage(int page) {
        currentPage = page;
        homeView.setVisibility(page == PAGE_HOME ? View.VISIBLE : View.GONE);
        lanView.setVisibility(page == PAGE_LAN ? View.VISIBLE : View.GONE);
        dirbView.setVisibility(page == PAGE_DIRB ? View.VISIBLE : View.GONE);
        archiveView.setVisibility(page == PAGE_ARCHIVE ? View.VISIBLE : View.GONE);
        sqlmapView.setVisibility(page == PAGE_SQLMAP ? View.VISIBLE : View.GONE);
        hydraView.setVisibility(page == PAGE_HYDRA ? View.VISIBLE : View.GONE);
        ScrollView target;
        if (page == PAGE_LAN) {
            target = lanView;
            netInfoView.setText(LanScanner.localNetworkSummary());
        } else if (page == PAGE_DIRB) {
            target = dirbView;
        } else if (page == PAGE_ARCHIVE) {
            target = archiveView;
        } else if (page == PAGE_SQLMAP) {
            target = sqlmapView;
        } else if (page == PAGE_HYDRA) {
            target = hydraView;
        } else {
            target = homeView;
        }
        if (target != null) {
            target.scrollTo(0, 0);
        }
    }

    @Override
    public void onBackPressed() {
        if (currentPage != PAGE_HOME) {
            if ((currentPage == PAGE_DIRB && dirbRunning) || (currentPage == PAGE_ARCHIVE && archiveRunning)
                    || (currentPage == PAGE_SQLMAP && sqlRunning) || (currentPage == PAGE_HYDRA && hydraRunning)) {
                toast("任务正在运行，请先停止后再返回");
                return;
            }
            showPage(PAGE_HOME);
            return;
        }
        super.onBackPressed();
    }

    // ---------------------------------------------------------------------------------------------
    // UI construction
    // ---------------------------------------------------------------------------------------------

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(C_BG);
        setContentView(root);

        gateView = buildGateView();
        root.addView(gateView, matchParams());

        mainView = new FrameLayout(this);
        mainView.setBackgroundColor(C_BG);
        mainView.setVisibility(View.GONE);
        root.addView(mainView, matchParams());

        homeView = buildHomeView();
        mainView.addView(homeView, matchParams());
        lanView = buildLanView();
        lanView.setVisibility(View.GONE);
        mainView.addView(lanView, matchParams());
        dirbView = buildDirbView();
        dirbView.setVisibility(View.GONE);
        mainView.addView(dirbView, matchParams());
        archiveView = buildArchiveView();
        archiveView.setVisibility(View.GONE);
        mainView.addView(archiveView, matchParams());
        sqlmapView = buildSqlmapView();
        sqlmapView.setVisibility(View.GONE);
        mainView.addView(sqlmapView, matchParams());
        hydraView = buildHydraView();
        hydraView.setVisibility(View.GONE);
        mainView.addView(hydraView, matchParams());
    }

    private FrameLayout.LayoutParams matchParams() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private ScrollView buildGateView() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(C_BG);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);

        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        FrameLayout center = new FrameLayout(this);
        center.setMinimumHeight(Math.max(dp(600), screenHeight - dp(24)));
        center.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.setPadding(dp(22), dp(28), dp(22), dp(24));

        TextView logo = makeText(">_", 27, C_WHITE, true, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(roundedFill(C_PRIMARY, 20));
        column.addView(logo, new LinearLayout.LayoutParams(dp(72), dp(72)));

        TextView appTitle = makeText("DCL黑客工具", 28, C_TEXT, true, false);
        appTitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleLp = wrapLp();
        titleLp.topMargin = dp(16);
        column.addView(appTitle, titleLp);

        TextView slogan = makeText("装进口袋里的安全测试工具", 14, C_MUTED, false, false);
        slogan.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sloganLp = wrapLp();
        sloganLp.topMargin = dp(6);
        column.addView(slogan, sloganLp);

        MaterialCardView card = new MaterialCardView(this);
        card.setCardBackgroundColor(C_SURFACE);
        card.setRadius(dp(24));
        card.setCardElevation(0f);
        card.setStrokeColor(C_BORDER);
        card.setStrokeWidth(dp(1));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = dp(26);
        column.addView(card, cardLp);

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(20), dp(20), dp(20), dp(20));
        card.addView(inner, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout tagRow = new LinearLayout(this);
        tagRow.setOrientation(LinearLayout.HORIZONTAL);
        tagRow.setGravity(Gravity.CENTER_VERTICAL);
        View dot = new View(this);
        dot.setBackground(circle(C_PRIMARY));
        tagRow.addView(dot, new LinearLayout.LayoutParams(dp(8), dp(8)));
        TextView tag = makeText("SHIZUKU ACCESS", 11, C_PRIMARY_DARK, true, false);
        tag.setLetterSpacing(0.12f);
        LinearLayout.LayoutParams tagLp = wrapLp();
        tagLp.leftMargin = dp(8);
        tagRow.addView(tag, tagLp);
        inner.addView(tagRow);

        gateTitle = makeText("正在检测 Shizuku 服务…", 21, C_TEXT, true, false);
        LinearLayout.LayoutParams gtLp = matchWrapLp();
        gtLp.topMargin = dp(14);
        inner.addView(gateTitle, gtLp);

        gateMessage = makeText("", 13, C_MUTED, false, false);
        gateMessage.setLineSpacing(dp(4), 1.0f);
        LinearLayout.LayoutParams gmRp = matchWrapLp();
        gmRp.topMargin = dp(10);
        inner.addView(gateMessage, gmRp);

        gateDetail = makeText("", 12, C_RED, false, true);
        gateDetail.setVisibility(View.GONE);
        gateDetail.setLineSpacing(dp(3), 1.0f);
        LinearLayout.LayoutParams gdLp = matchWrapLp();
        gdLp.topMargin = dp(10);
        inner.addView(gateDetail, gdLp);

        gateProgress = new LinearProgressIndicator(this);
        gateProgress.setIndeterminate(true);
        gateProgress.setIndicatorColor(C_PRIMARY);
        gateProgress.setTrackColor(C_PRIMARY_CONTAINER);
        gateProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams gpLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gpLp.topMargin = dp(14);
        inner.addView(gateProgress, gpLp);

        gatePrimary = makeButton("请稍候", 0);
        gatePrimary.setOnClickListener(v -> handleGatePrimary());
        LinearLayout.LayoutParams gpBtnLp = matchWrapLp();
        gpBtnLp.topMargin = dp(18);
        inner.addView(gatePrimary, gpBtnLp);

        gateSecondary = makeButton("重新检测", 1);
        gateSecondary.setOnClickListener(v -> handleGateSecondary());
        LinearLayout.LayoutParams gsBtnLp = matchWrapLp();
        gsBtnLp.topMargin = dp(10);
        inner.addView(gateSecondary, gsBtnLp);

        gateSteps = makeText(
                "① 安装 Shizuku 并启动服务\n② 使用无线调试或 ADB 启动 Shizuku\n③ 返回本应用，允许 Shizuku 授权",
                12, C_MUTED, false, false);
        gateSteps.setLineSpacing(dp(4), 1.0f);
        gateSteps.setPadding(dp(14), dp(12), dp(14), dp(12));
        gateSteps.setBackground(roundedFill(C_SURFACE_ALT, 14));
        LinearLayout.LayoutParams stepsLp = matchWrapLp();
        stepsLp.topMargin = dp(14);
        inner.addView(gateSteps, stepsLp);

        FrameLayout.LayoutParams colLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        colLp.gravity = Gravity.CENTER;
        center.addView(column, colLp);
        scroll.addView(center);

        TextView legal = makeText("仅用于已获授权的安全测试与学习", 11, C_MUTED, false, false);
        legal.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams legalLp = matchWrapLp();
        legalLp.topMargin = dp(14);
        column.addView(legal, legalLp);

        return scroll;
    }

    private ScrollView buildHomeView() {
        ScrollView page = new ScrollView(this);
        page.setBackgroundColor(C_BG);
        page.setVerticalScrollBarEnabled(false);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(26), dp(20), dp(32));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = makeText(">_", 21, C_WHITE, true, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(roundedFill(C_PRIMARY, 16));
        header.addView(logo, new LinearLayout.LayoutParams(dp(56), dp(56)));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleColLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleColLp.leftMargin = dp(14);
        header.addView(titleCol, titleColLp);
        titleCol.addView(makeText("DCL 黑客工具", 24, C_TEXT, true, false));
        TextView tagline = makeText("装进口袋里的安全测试工具", 13, C_MUTED, false, false);
        LinearLayout.LayoutParams taglineLp = wrapLp();
        taglineLp.topMargin = dp(3);
        titleCol.addView(tagline, taglineLp);
        content.addView(header);

        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(12), dp(8), dp(12), dp(8));
        pill.setBackground(roundedFill(C_PRIMARY_CONTAINER, 14));
        View dot = new View(this);
        dot.setBackground(circle(C_PRIMARY_DARK));
        pill.addView(dot, new LinearLayout.LayoutParams(dp(8), dp(8)));
        TextView pillText = makeText("Shizuku 已授权  ·  免 Root 运行  ·  运行时已就绪", 11, C_ON_PRIMARY_CONTAINER, true, false);
        LinearLayout.LayoutParams pillTextLp = wrapLp();
        pillTextLp.leftMargin = dp(8);
        pill.addView(pillText, pillTextLp);
        LinearLayout.LayoutParams pillLp = wrapLp();
        pillLp.topMargin = dp(20);
        content.addView(pill, pillLp);

        TextView section = makeText("功能中心", 20, C_TEXT, true, false);
        LinearLayout.LayoutParams sectionLp = wrapLp();
        sectionLp.topMargin = dp(26);
        content.addView(section, sectionLp);
        TextView sectionSub = makeText("选择要使用的安全测试功能", 13, C_MUTED, false, false);
        LinearLayout.LayoutParams sectionSubLp = wrapLp();
        sectionSubLp.topMargin = dp(4);
        content.addView(sectionSub, sectionSubLp);

        MaterialCardView lanCard = makeFeatureCard(
                "LAN", C_PRIMARY_CONTAINER, C_PRIMARY_DARK,
                "局域网扫描",
                "发现当前网络中的在线设备，查看设备详情，并进行服务探测或压力测试。",
                "设备发现  ·  服务探测  ·  压力测试");
        lanCard.setOnClickListener(v -> showPage(PAGE_LAN));
        LinearLayout.LayoutParams lanLp = matchWrapLp();
        lanLp.topMargin = dp(16);
        content.addView(lanCard, lanLp);

        MaterialCardView dirbCard = makeFeatureCard(
                "WEB", C_BLUE_CONTAINER, C_BLUE,
                "网站目录爆破",
                "输入目标网站地址，自动使用内置常用词典发现隐藏目录与页面路径。",
                "URL 扫描  ·  DIRB  ·  内置词典");
        dirbCard.setOnClickListener(v -> showPage(PAGE_DIRB));
        LinearLayout.LayoutParams dirbLp = matchWrapLp();
        dirbLp.topMargin = dp(12);
        content.addView(dirbCard, dirbLp);

        MaterialCardView sqlCard = makeFeatureCard(
                "SQL", C_PURPLE_CONTAINER, C_PURPLE,
                "SQLMap 注入检测",
                "图形化调用 SQLMap，检测目标 URL 的 SQL 注入漏洞，并可枚举数据库与表、导出数据。",
                "注入检测  ·  枚举数据库  ·  数据导出");
        sqlCard.setOnClickListener(v -> showPage(PAGE_SQLMAP));
        LinearLayout.LayoutParams sqlLp = matchWrapLp();
        sqlLp.topMargin = dp(12);
        content.addView(sqlCard, sqlLp);

        MaterialCardView hydraCard = makeFeatureCard(
                "HYD", C_CYAN_CONTAINER, C_CYAN,
                "九头蛇登录审计",
                "图形化调用 Hydra，对已授权的内网服务进行弱口令检测，支持 SSH、MySQL、FTP、Telnet 与 HTTP 基本认证。",
                "弱口令检测  ·  多协议  ·  密码字典");
        hydraCard.setOnClickListener(v -> showPage(PAGE_HYDRA));
        LinearLayout.LayoutParams hydraLp = matchWrapLp();
        hydraLp.topMargin = dp(12);
        content.addView(hydraCard, hydraLp);

        MaterialCardView archiveCard = makeFeatureCard(
                "ZIP", C_WARN_CONTAINER, C_WARN,
                "压缩包暴力破解",
                "选择 ZIP / RAR 压缩包，使用 John the Ripper 与内置字典恢复压缩包密码。",
                "ZIP / RAR  ·  John  ·  字典审计");
        archiveCard.setOnClickListener(v -> showPage(PAGE_ARCHIVE));
        LinearLayout.LayoutParams archiveLp = matchWrapLp();
        archiveLp.topMargin = dp(12);
        content.addView(archiveCard, archiveLp);

        TextView disclaimer = makeText(
                "仅用于已获授权的安全测试与学习  ·  请遵守当地法律法规",
                11, C_MUTED, false, false);
        disclaimer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams discLp = matchWrapLp();
        discLp.topMargin = dp(24);
        content.addView(disclaimer, discLp);

        page.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return page;
    }

    private MaterialCardView makeFeatureCard(String iconText, int iconBg, int iconFg,
                                             String title, String desc, String tags) {
        MaterialCardView card = baseCard();
        card.setClickable(true);
        card.setFocusable(true);
        card.setRippleColor(ColorStateList.valueOf(Color.argb(28, 15, 157, 110)));

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(18), dp(18), dp(18), dp(16));
        card.addView(inner, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView icon = makeText(iconText, 12, iconFg, true, true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(roundedFill(iconBg, 14));
        top.addView(icon, new LinearLayout.LayoutParams(dp(50), dp(50)));
        TextView titleView = makeText(title, 19, C_TEXT, true, false);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.leftMargin = dp(13);
        top.addView(titleView, titleLp);
        TextView arrow = makeText("进入 ›", 13, C_PRIMARY_DARK, true, false);
        top.addView(arrow);
        inner.addView(top);

        TextView descView = makeText(desc, 13, C_MUTED, false, false);
        descView.setLineSpacing(dp(4), 1.0f);
        LinearLayout.LayoutParams descLp = matchWrapLp();
        descLp.topMargin = dp(13);
        inner.addView(descView, descLp);

        TextView tagView = makeText(tags, 11, iconFg, true, false);
        tagView.setPadding(dp(10), dp(6), dp(10), dp(6));
        tagView.setBackground(roundedFill(C_SURFACE_ALT, 10));
        LinearLayout.LayoutParams tagLp = wrapLp();
        tagLp.topMargin = dp(12);
        inner.addView(tagView, tagLp);
        return card;
    }

    private LinearLayout makeFeatureHeader(String title, String subtitle) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);

        MaterialButton back = makeButton("‹  返回功能中心", 2);
        back.setPadding(dp(4), 0, dp(10), 0);
        back.setOnClickListener(v -> {
            if ((currentPage == PAGE_DIRB && dirbRunning) || (currentPage == PAGE_ARCHIVE && archiveRunning)
                    || (currentPage == PAGE_SQLMAP && sqlRunning) || (currentPage == PAGE_HYDRA && hydraRunning)) {
                toast("任务正在运行，请先停止后再返回");
            } else {
                showPage(PAGE_HOME);
            }
        });
        LinearLayout.LayoutParams backLp = wrapLp();
        backLp.leftMargin = -dp(8);
        header.addView(back, backLp);

        TextView titleView = makeText(title, 25, C_TEXT, true, false);
        LinearLayout.LayoutParams titleLp = wrapLp();
        titleLp.topMargin = dp(6);
        header.addView(titleView, titleLp);

        TextView subView = makeText(subtitle, 13, C_MUTED, false, false);
        subView.setLineSpacing(dp(4), 1.0f);
        LinearLayout.LayoutParams subLp = matchWrapLp();
        subLp.topMargin = dp(6);
        header.addView(subView, subLp);
        return header;
    }

    // ---------------------------------------------------------------------------------------------
    // LAN scanner page
    // ---------------------------------------------------------------------------------------------

    private ScrollView buildLanView() {
        ScrollView page = new ScrollView(this);
        page.setBackgroundColor(C_BG);
        page.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(14), dp(20), dp(32));

        content.addView(makeFeatureHeader("局域网扫描",
                "发现当前网络中的在线设备。点击设备卡片查看详情，可继续执行服务探测或压力测试。"));

        MaterialCardView scanCard = baseCard();
        LinearLayout.LayoutParams cardLp = matchWrapLp();
        cardLp.topMargin = dp(16);
        content.addView(scanCard, cardLp);

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(18), dp(18), dp(18), dp(18));
        scanCard.addView(inner, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout netRow = new LinearLayout(this);
        netRow.setOrientation(LinearLayout.HORIZONTAL);
        netRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView netTitle = makeText("当前网络", 13, C_TEXT, true, false);
        netRow.addView(netTitle, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        inner.addView(netRow);

        netInfoView = makeText(LanScanner.localNetworkSummary(), 12, C_PRIMARY_DARK, false, true);
        netInfoView.setPadding(dp(12), dp(10), dp(12), dp(10));
        netInfoView.setBackground(roundedFill(C_SURFACE_ALT, 12));
        LinearLayout.LayoutParams netLp = matchWrapLp();
        netLp.topMargin = dp(10);
        inner.addView(netInfoView, netLp);

        scanButton = makeButton("扫描当前局域网", 0);
        scanButton.setOnClickListener(v -> startLanScan());
        LinearLayout.LayoutParams scanBtnLp = matchWrapLp();
        scanBtnLp.topMargin = dp(14);
        inner.addView(scanButton, scanBtnLp);

        scanProgress = new LinearProgressIndicator(this);
        scanProgress.setIndeterminate(true);
        scanProgress.setIndicatorColor(C_PRIMARY);
        scanProgress.setTrackColor(C_PRIMARY_CONTAINER);
        scanProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progLp = matchWrapLp();
        progLp.topMargin = dp(14);
        inner.addView(scanProgress, progLp);

        scanStatusView = makeText("点击上方按钮开始发现设备", 12, C_MUTED, false, false);
        scanStatusView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusLp = matchWrapLp();
        statusLp.topMargin = dp(10);
        inner.addView(scanStatusView, statusLp);

        deviceListContainer = new LinearLayout(this);
        deviceListContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams listLp = matchWrapLp();
        listLp.topMargin = dp(6);
        inner.addView(deviceListContainer, listLp);
        addDeviceHint("尚未扫描。发现设备后，点击设备卡片即可查看详情与操作。");

        page.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return page;
    }

    private void addDeviceHint(String message) {
        TextView hint = makeText(message, 12, C_MUTED, false, false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(8), dp(18), dp(8), dp(10));
        deviceListContainer.addView(hint, matchWrapLp());
    }

    private void startLanScan() {
        if (scanning) {
            return;
        }
        scanning = true;
        scanButton.setEnabled(false);
        scanButton.setAlpha(0.5f);
        scanProgress.setVisibility(View.VISIBLE);
        scanStatusView.setTextColor(C_MUTED);
        scanStatusView.setText("正在扫描局域网，请稍候…");
        deviceListContainer.removeAllViews();
        addDeviceHint("正在探测本网段设备…");
        new Thread(() -> LanScanner.scan(new LanScanner.Listener() {
            @Override
            public void onProgress(int done, int total, String currentIp) {
                ui.post(() -> {
                    if (!scanning || isFinishing() || isDestroyed()) {
                        return;
                    }
                    scanStatusView.setText("正在发现设备… " + done + "/" + total + "  ·  " + currentIp);
                });
            }

            @Override
            public void onFinished(List<LanScanner.Device> devices, String localIp,
                                   String cidr, String error) {
                ui.post(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    scanning = false;
                    scanButton.setEnabled(true);
                    scanButton.setAlpha(1f);
                    scanProgress.setVisibility(View.GONE);
                    if (error != null) {
                        scanStatusView.setTextColor(C_RED);
                        scanStatusView.setText(error);
                        deviceListContainer.removeAllViews();
                        addDeviceHint("扫描未完成，请检查 Wi-Fi 连接后重试。");
                        return;
                    }
                    scanStatusView.setTextColor(C_PRIMARY_DARK);
                    scanStatusView.setText("扫描完成 · 发现 " + devices.size() + " 台在线设备 · " + cidr);
                    renderDevices(devices);
                });
            }
        }), "dcl-lan-scan").start();
    }

    private void renderDevices(List<LanScanner.Device> devices) {
        if (deviceListContainer == null) {
            return;
        }
        deviceListContainer.removeAllViews();
        if (devices == null || devices.isEmpty()) {
            addDeviceHint("未发现在线设备。请确认手机与目标设备连接在同一 Wi-Fi 或热点下后重试。");
            return;
        }
        TextView count = makeText("在线设备  " + devices.size() + " 台  ·  点击卡片查看详情", 11, C_MUTED, true, false);
        count.setPadding(0, dp(12), 0, dp(2));
        deviceListContainer.addView(count, matchWrapLp());
        for (LanScanner.Device device : devices) {
            deviceListContainer.addView(makeDeviceCard(device), deviceCardParams());
        }
    }

    private LinearLayout.LayoutParams deviceCardParams() {
        LinearLayout.LayoutParams lp = matchWrapLp();
        lp.topMargin = dp(10);
        return lp;
    }

    private View makeDeviceCard(final LanScanner.Device device) {
        MaterialCardView card = baseCard();
        card.setClickable(true);
        card.setFocusable(true);
        card.setRippleColor(ColorStateList.valueOf(Color.argb(24, 15, 157, 110)));
        card.setOnClickListener(v -> showDeviceDetail(device));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(15), dp(14), dp(13), dp(14));
        card.addView(row, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        row.addView(info, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        info.addView(makeText(device.ip, 16, C_TEXT, true, true));

        String macLine = (device.mac == null || device.mac.isEmpty() ? "MAC 未获取" : "MAC " + device.mac)
                + "  ·  " + (device.state == null || device.state.isEmpty() ? "在线" : "在线 " + device.state);
        TextView macView = makeText(macLine, 11, C_MUTED, false, true);
        LinearLayout.LayoutParams macLp = matchWrapLp();
        macLp.topMargin = dp(5);
        info.addView(macView, macLp);

        TextView portsView = makeText("开放端口  " + device.portsText(), 11, C_PRIMARY_DARK, false, true);
        LinearLayout.LayoutParams portsLp = matchWrapLp();
        portsLp.topMargin = dp(5);
        info.addView(portsView, portsLp);

        TextView arrow = makeText("详情 ›", 13, C_PRIMARY_DARK, true, false);
        LinearLayout.LayoutParams arrowLp = wrapLp();
        arrowLp.leftMargin = dp(8);
        row.addView(arrow, arrowLp);
        return card;
    }

    private void showDeviceDetail(final LanScanner.Device device) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(20), dp(22), dp(8));

        TextView label = makeText("设备详情", 12, C_PRIMARY_DARK, true, false);
        box.addView(label);
        TextView ipView = makeText(device.ip, 24, C_TEXT, true, true);
        LinearLayout.LayoutParams ipLp = matchWrapLp();
        ipLp.topMargin = dp(6);
        box.addView(ipView, ipLp);

        box.addView(infoLine("MAC 地址", device.mac == null || device.mac.isEmpty() ? "未获取（可重试扫描）" : device.mac));
        box.addView(infoLine("在线状态", device.state == null || device.state.isEmpty() ? "在线" : "在线 · " + device.state));
        box.addView(infoLine("开放端口", device.portsText()));

        TextView desc = makeText("选择要执行的操作", 12, C_MUTED, false, false);
        LinearLayout.LayoutParams descLp = matchWrapLp();
        descLp.topMargin = dp(14);
        box.addView(desc, descLp);

        MaterialButton detectBtn = makeButton("服务探测", 0);
        LinearLayout.LayoutParams dLp = matchWrapLp();
        dLp.topMargin = dp(12);
        box.addView(detectBtn, dLp);
        MaterialButton stressBtn = makeButton("压力测试", 1);
        LinearLayout.LayoutParams sLp = matchWrapLp();
        sLp.topMargin = dp(9);
        box.addView(stressBtn, sLp);

        final AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setView(box)
                .setNegativeButton("关闭", null)
                .create();
        detectBtn.setOnClickListener(v -> {
            dialog.dismiss();
            showProbeDialog(device);
        });
        stressBtn.setOnClickListener(v -> {
            dialog.dismiss();
            showStressDialog(device);
        });
        dialog.show();
    }

    private TextView infoLine(String key, String value) {
        TextView tv = makeText(key + "    " + value, 12, C_TEXT, false, true);
        tv.setLineSpacing(dp(3), 1.0f);
        tv.setPadding(dp(12), dp(10), dp(12), dp(10));
        tv.setBackground(roundedFill(C_SURFACE_ALT, 12));
        LinearLayout.LayoutParams lp = matchWrapLp();
        lp.topMargin = dp(8);
        tv.setLayoutParams(lp);
        return tv;
    }

    private void showProbeDialog(final LanScanner.Device device) {
        if (!device.ip.matches("[0-9.]+")) {
            toast("设备地址无效");
            return;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(20), dp(22), dp(8));

        TextView label = makeText("服务探测", 12, C_PRIMARY_DARK, true, false);
        box.addView(label);
        TextView title = makeText("目标 " + device.ip, 21, C_TEXT, true, true);
        LinearLayout.LayoutParams titleLp = matchWrapLp();
        titleLp.topMargin = dp(6);
        box.addView(title, titleLp);

        TextView desc = makeText("使用 Nmap 识别目标设备开放的服务与端口版本。扫描时显示实时日志，完成后自动展示端口开放结果。", 12, C_MUTED, false, false);
        desc.setLineSpacing(dp(3), 1.0f);
        LinearLayout.LayoutParams descLp = matchWrapLp();
        descLp.topMargin = dp(6);
        box.addView(desc, descLp);

        final LinearProgressIndicator progress = new LinearProgressIndicator(this);
        progress.setIndeterminate(true);
        progress.setIndicatorColor(C_PRIMARY);
        progress.setTrackColor(C_PRIMARY_CONTAINER);
        LinearLayout.LayoutParams progLp = matchWrapLp();
        progLp.topMargin = dp(14);
        box.addView(progress, progLp);

        final TextView status = makeText("正在探测…", 12, C_MUTED, true, false);
        LinearLayout.LayoutParams statusLp = matchWrapLp();
        statusLp.topMargin = dp(10);
        box.addView(status, statusLp);

        // 图形化端口结果区域（扫描完成后显示）
        final ScrollView resultScroll = new ScrollView(this);
        resultScroll.setVerticalScrollBarEnabled(false);
        final LinearLayout resultContainer = new LinearLayout(this);
        resultContainer.setOrientation(LinearLayout.VERTICAL);
        resultContainer.setPadding(0, dp(4), 0, dp(4));
        resultScroll.addView(resultContainer);
        resultScroll.setVisibility(View.GONE);
        LinearLayout.LayoutParams resultLp = matchWrapLp();
        resultLp.topMargin = dp(10);
        box.addView(resultScroll, resultLp);
        resultScroll.getLayoutParams().height = dp(300);

        // 实时日志区域（开始时显示，完成后自动收起）
        final TextView logLabel = makeText("扫描日志", 12, C_MUTED, true, false);
        LinearLayout.LayoutParams logLabelLp = matchWrapLp();
        logLabelLp.topMargin = dp(12);
        box.addView(logLabel, logLabelLp);

        final ScrollView outputScroll = new ScrollView(this);
        outputScroll.setBackground(roundedFill(C_OUTPUT_BG, 12));
        outputScroll.setPadding(dp(10), dp(10), dp(10), dp(10));
        final TextView outputView = makeText("", 11, C_OUTPUT_TEXT, false, true);
        outputView.setLineSpacing(dp(3), 1.0f);
        outputView.setTextIsSelectable(true);
        outputScroll.addView(outputView);
        LinearLayout.LayoutParams outLp = matchWrapLp();
        outLp.topMargin = dp(6);
        box.addView(outputScroll, outLp);
        outputScroll.getLayoutParams().height = dp(230);

        final MaterialButton logToggle = makeButton("查看扫描日志", 2);
        logToggle.setVisibility(View.GONE);
        LinearLayout.LayoutParams toggleLp = matchWrapLp();
        toggleLp.topMargin = dp(4);
        box.addView(logToggle, toggleLp);

        final AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setView(box)
                .setNegativeButton("关闭", null)
                .create();
        final ToolEngine.Session[] sessionRef = new ToolEngine.Session[1];
        final AtomicBoolean open = new AtomicBoolean(true);
        final StringBuilder buffer = new StringBuilder();
        final boolean[] logExpanded = new boolean[]{false};
        logToggle.setOnClickListener(v -> {
            logExpanded[0] = !logExpanded[0];
            outputScroll.setVisibility(logExpanded[0] ? View.VISIBLE : View.GONE);
            logLabel.setVisibility(logExpanded[0] ? View.VISIBLE : View.GONE);
            logToggle.setText(logExpanded[0] ? "收起扫描日志" : "查看扫描日志");
            if (logExpanded[0]) {
                outputScroll.post(() -> outputScroll.fullScroll(View.FOCUS_DOWN));
            }
        });
        dialog.setOnDismissListener(d -> {
            open.set(false);
            if (sessionRef[0] != null) {
                sessionRef[0].stop();
            }
        });
        dialog.show();

        sessionRef[0] = ToolEngine.start(
                ToolEngine.buildScript("nmap", "-sV -T4 -Pn " + device.ip),
                new ToolEngine.OutputCallback() {
                    @Override
                    public void onOutput(String chunk) {
                        ui.post(() -> {
                            if (!open.get()) {
                                return;
                            }
                            String clean = sanitize(chunk);
                            buffer.append(clean);
                            if (buffer.length() > MAX_OUTPUT_CHARS) {
                                buffer.delete(0, buffer.length() - MAX_OUTPUT_KEEP);
                            }
                            outputView.setText(buffer);
                            outputScroll.post(() -> outputScroll.fullScroll(View.FOCUS_DOWN));
                        });
                    }

                    @Override
                    public void onFinished(int exitCode, boolean stopped) {
                        ui.post(() -> {
                            if (!open.get()) {
                                return;
                            }
                            progress.setVisibility(View.GONE);
                            if (stopped) {
                                status.setText("已停止");
                                status.setTextColor(C_WARN);
                                return;
                            }
                            if (exitCode != 0) {
                                status.setText("探测结束 · 退出码 " + exitCode);
                                status.setTextColor(C_WARN);
                                return;
                            }
                            ArrayList<PortInfo> ports = parseNmapOpenPorts(buffer.toString());
                            buildPortResultView(resultContainer, device.ip, ports);
                            // 自动收起日志，显示图形化端口开放窗口
                            logExpanded[0] = false;
                            outputScroll.setVisibility(View.GONE);
                            logLabel.setVisibility(View.GONE);
                            logToggle.setText("查看扫描日志");
                            logToggle.setVisibility(View.VISIBLE);
                            resultScroll.setVisibility(View.VISIBLE);
                            resultScroll.scrollTo(0, 0);
                            if (ports.isEmpty()) {
                                status.setText("探测完成 · 未发现开放端口");
                                status.setTextColor(C_MUTED);
                            } else {
                                status.setText("探测完成 · 发现 " + ports.size() + " 个开放端口");
                                status.setTextColor(C_PRIMARY_DARK);
                            }
                        });
                    }
                });
    }

    private static class PortInfo {
        String port;
        String protocol;
        String service;
        String version;
        String state;
    }

    private ArrayList<PortInfo> parseNmapOpenPorts(String output) {
        ArrayList<PortInfo> list = new ArrayList<>();
        if (output == null) {
            return list;
        }
        Matcher matcher = NMAP_PORT_PATTERN.matcher(output);
        while (matcher.find()) {
            String port = matcher.group(1);
            String proto = matcher.group(2);
            String state = matcher.group(3);
            String service = matcher.group(4);
            String version = matcher.group(5) == null ? "" : matcher.group(5).trim();
            if (port == null || proto == null || state == null) {
                continue;
            }
            if (!state.startsWith("open")) {
                continue;
            }
            PortInfo info = new PortInfo();
            info.port = port;
            info.protocol = proto;
            info.state = state;
            info.service = service == null ? "unknown" : service;
            info.version = version;
            list.add(info);
        }
        return list;
    }

    private void buildPortResultView(LinearLayout container, String ip, ArrayList<PortInfo> ports) {
        container.removeAllViews();
        if (ports == null || ports.isEmpty()) {
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16), dp(22), dp(16), dp(22));
            empty.setBackground(roundedFill(C_WARN_CONTAINER, 16));
            TextView emptyTitle = makeText("未发现开放端口", 16, C_WARN, true, false);
            emptyTitle.setGravity(Gravity.CENTER);
            empty.addView(emptyTitle, matchWrapLp());
            TextView emptySub = makeText("目标 " + ip + " 当前没有可识别的开放端口，\n可能开启了防火墙或主机未响应。", 12, C_WARN, false, false);
            emptySub.setGravity(Gravity.CENTER);
            emptySub.setLineSpacing(dp(3), 1.0f);
            LinearLayout.LayoutParams subLp = matchWrapLp();
            subLp.topMargin = dp(6);
            empty.addView(emptySub, subLp);
            container.addView(empty, matchWrapLp());
            return;
        }

        LinearLayout summaryRow = new LinearLayout(this);
        summaryRow.setOrientation(LinearLayout.HORIZONTAL);
        summaryRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView summaryTitle = makeText("开放端口总览", 14, C_TEXT, true, false);
        summaryRow.addView(summaryTitle, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView countBadge = makeText("共 " + ports.size() + " 个", 11, C_ON_PRIMARY_CONTAINER, true, false);
        countBadge.setPadding(dp(10), dp(5), dp(10), dp(5));
        countBadge.setBackground(roundedFill(C_PRIMARY_CONTAINER, 10));
        summaryRow.addView(countBadge, wrapLp());
        LinearLayout.LayoutParams summaryLp = matchWrapLp();
        summaryLp.topMargin = dp(2);
        summaryLp.bottomMargin = dp(6);
        container.addView(summaryRow, summaryLp);

        for (PortInfo info : ports) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(12), dp(14), dp(12));
            row.setBackground(roundedFill(C_SURFACE_ALT, 14));

            LinearLayout portCol = new LinearLayout(this);
            portCol.setOrientation(LinearLayout.VERTICAL);
            portCol.setGravity(Gravity.CENTER);
            TextView portView = makeText(info.port, 22, C_PRIMARY_DARK, true, true);
            portView.setGravity(Gravity.CENTER);
            portCol.addView(portView, wrapLp());
            TextView protoView = makeText(info.protocol.toUpperCase(Locale.US) + " · OPEN", 9, C_PRIMARY_DARK, true, false);
            protoView.setGravity(Gravity.CENTER);
            portCol.addView(protoView, wrapLp());
            row.addView(portCol, new LinearLayout.LayoutParams(dp(84),
                    ViewGroup.LayoutParams.WRAP_CONTENT));

            View divider = new View(this);
            divider.setBackgroundColor(C_BORDER);
            LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(dp(1), dp(34));
            divLp.leftMargin = dp(8);
            divLp.rightMargin = dp(12);
            row.addView(divider, divLp);

            LinearLayout infoCol = new LinearLayout(this);
            infoCol.setOrientation(LinearLayout.VERTICAL);
            infoCol.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView serviceView = makeText(info.service, 15, C_TEXT, true, false);
            infoCol.addView(serviceView, wrapLp());
            if (info.version != null && !info.version.isEmpty()) {
                TextView versionView = makeText(info.version, 12, C_MUTED, false, false);
                versionView.setLineSpacing(dp(2), 1.0f);
                LinearLayout.LayoutParams versionLp = matchWrapLp();
                versionLp.topMargin = dp(4);
                infoCol.addView(versionView, versionLp);
            } else {
                TextView unknownView = makeText("服务版本未知", 12, C_MUTED, false, false);
                LinearLayout.LayoutParams unknownLp = matchWrapLp();
                unknownLp.topMargin = dp(4);
                infoCol.addView(unknownView, unknownLp);
            }
            row.addView(infoCol);
            LinearLayout.LayoutParams rowLp = matchWrapLp();
            rowLp.topMargin = dp(8);
            container.addView(row, rowLp);
        }
    }

    private void showStressDialog(final LanScanner.Device device) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(20), dp(22), dp(8));

        TextView label = makeText("压力测试", 12, C_WARN, true, false);
        box.addView(label);
        TextView title = makeText("目标 " + device.ip, 21, C_TEXT, true, true);
        LinearLayout.LayoutParams titleLp = matchWrapLp();
        titleLp.topMargin = dp(6);
        box.addView(title, titleLp);

        TextView desc = makeText("模拟高负载场景，评估设备性能极限。固定 16 并发、持续 8 秒，发起 HTTP/TCP 请求并统计成功率、平均延迟与请求速率。请确保目标设备已获授权测试。", 12, C_MUTED, false, false);
        desc.setLineSpacing(dp(4), 1.0f);
        LinearLayout.LayoutParams descLp = matchWrapLp();
        descLp.topMargin = dp(8);
        box.addView(desc, descLp);

        TextInputLayout portLayout = new TextInputLayout(this);
        portLayout.setHint("目标端口");
        portLayout.setBoxCornerRadii(dp(12), dp(12), dp(12), dp(12));
        portLayout.setBoxBackgroundColor(C_SURFACE_ALT);
        portLayout.setBoxStrokeColor(C_PRIMARY);
        final TextInputEditText portInput = new TextInputEditText(this);
        portInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        portInput.setSingleLine(true);
        portInput.setTypeface(Typeface.create("monospace", Typeface.BOLD));
        String defaultPort = device.openPorts.isEmpty() ? "80" : String.valueOf(device.openPorts.get(0));
        portInput.setText(defaultPort);
        portLayout.addView(portInput);
        LinearLayout.LayoutParams portLp = matchWrapLp();
        portLp.topMargin = dp(14);
        box.addView(portLayout, portLp);

        final TextView resultView = makeText("等待开始…", 12, C_OUTPUT_TEXT, false, true);
        resultView.setLineSpacing(dp(4), 1.0f);
        resultView.setPadding(dp(12), dp(11), dp(12), dp(11));
        resultView.setBackground(roundedFill(C_OUTPUT_BG, 12));
        LinearLayout.LayoutParams resultLp = matchWrapLp();
        resultLp.topMargin = dp(12);
        box.addView(resultView, resultLp);

        MaterialButton startBtn = makeButton("开始压力测试", 0);
        LinearLayout.LayoutParams startLp = matchWrapLp();
        startLp.topMargin = dp(14);
        box.addView(startBtn, startLp);
        MaterialButton stopBtn = makeButton("停止", 1);
        stopBtn.setEnabled(false);
        stopBtn.setAlpha(0.5f);
        LinearLayout.LayoutParams stopLp = matchWrapLp();
        stopLp.topMargin = dp(9);
        box.addView(stopBtn, stopLp);

        final AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setView(box)
                .setNegativeButton("关闭", null)
                .create();
        final StressTester.Handle[] handleRef = new StressTester.Handle[1];
        final AtomicBoolean dialogOpen = new AtomicBoolean(true);

        startBtn.setOnClickListener(v -> {
            if (handleRef[0] != null) {
                return;
            }
            final int port;
            try {
                port = Integer.parseInt(portInput.getText().toString().trim());
            } catch (Throwable t) {
                toast("请输入有效的端口号（1–65535）");
                return;
            }
            if (port < 1 || port > 65535) {
                toast("请输入有效的端口号（1–65535）");
                return;
            }
            hideKeyboard();
            startBtn.setEnabled(false);
            startBtn.setAlpha(0.5f);
            stopBtn.setEnabled(true);
            stopBtn.setAlpha(1f);
            portInput.setEnabled(false);
            resultView.setText("测试进行中…");
            handleRef[0] = StressTester.start(device.ip, port, 16, 8000, new StressTester.Callback() {
                @Override
                public void onProgress(int elapsedMs, long sent, long ok, long errors) {
                    ui.post(() -> {
                        if (dialogOpen.get() && handleRef[0] != null) {
                            resultView.setText(String.format(Locale.US,
                                    "运行中 %.1f 秒\n请求 %d  ·  成功 %d  ·  失败 %d",
                                    elapsedMs / 1000.0, sent, ok, errors));
                        }
                    });
                }

                @Override
                public void onFinished(long sent, long ok, long errors, long elapsedMs,
                                       double avgLatencyMs, boolean stopped) {
                    ui.post(() -> {
                        handleRef[0] = null;
                        if (!dialogOpen.get()) {
                            return;
                        }
                        startBtn.setEnabled(true);
                        startBtn.setAlpha(1f);
                        stopBtn.setEnabled(false);
                        stopBtn.setAlpha(0.5f);
                        portInput.setEnabled(true);
                        double rate = elapsedMs > 0 ? sent * 1000.0 / elapsedMs : 0;
                        resultView.setText(String.format(Locale.US,
                                "%s · 用时 %.1f 秒\n请求总数 %d\n成功 %d  ·  失败 %d\n平均延迟 %.1f ms  ·  速率 %.0f req/s",
                                stopped ? "已停止" : "测试完成", elapsedMs / 1000.0, sent, ok, errors,
                                avgLatencyMs, rate));
                    });
                }
            });
        });
        stopBtn.setOnClickListener(v -> {
            if (handleRef[0] != null) {
                resultView.setText("正在停止…");
                handleRef[0].stop();
            }
        });
        dialog.setOnDismissListener(d -> {
            dialogOpen.set(false);
            if (handleRef[0] != null) {
                handleRef[0].stop();
            }
        });
        dialog.show();
    }

    // ---------------------------------------------------------------------------------------------
    // Website directory brute-force page
    // ---------------------------------------------------------------------------------------------

    private ScrollView buildDirbView() {
        ScrollView page = new ScrollView(this);
        page.setBackgroundColor(C_BG);
        page.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(14), dp(20), dp(32));

        content.addView(makeFeatureHeader("网站目录爆破",
                "输入目标网站地址，使用内置大字典（common.txt，约 13 MB）自动发现隐藏目录与页面路径。"));

        MaterialCardView card = baseCard();
        LinearLayout.LayoutParams cardLp = matchWrapLp();
        cardLp.topMargin = dp(16);
        content.addView(card, cardLp);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.addView(inner, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dirbUrlLayout = new TextInputLayout(this);
        dirbUrlLayout.setHint("目标网址");
        dirbUrlLayout.setHelperText("示例：http://192.168.1.10  或  https://example.com");
        dirbUrlLayout.setBoxCornerRadii(dp(12), dp(12), dp(12), dp(12));
        dirbUrlLayout.setBoxBackgroundColor(C_SURFACE_ALT);
        dirbUrlLayout.setBoxStrokeColor(C_PRIMARY);
        dirbUrlInput = new TextInputEditText(this);
        dirbUrlInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        dirbUrlInput.setSingleLine(true);
        dirbUrlInput.setTextColor(C_TEXT);
        dirbUrlInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        dirbUrlLayout.addView(dirbUrlInput);
        inner.addView(dirbUrlLayout, matchWrapLp());

        TextView dictLabel = makeText("扫描字典（可选）", 14, C_TEXT, true, false);
        LinearLayout.LayoutParams dictLabelLp = matchWrapLp();
        dictLabelLp.topMargin = dp(14);
        inner.addView(dictLabel, dictLabelLp);

        dirbDictPickBtn = makeButton("选择自定义字典", 1);
        dirbDictPickBtn.setOnClickListener(v -> pickFile(REQ_PICK_DIRB_DICT));
        LinearLayout.LayoutParams dirbDictPickLp = matchWrapLp();
        dirbDictPickLp.topMargin = dp(10);
        inner.addView(dirbDictPickBtn, dirbDictPickLp);

        dirbDictNameView = makeText("当前字典：内置大字典（common.txt）", 12, C_MUTED, false, true);
        dirbDictNameView.setPadding(dp(12), dp(10), dp(12), dp(10));
        dirbDictNameView.setBackground(roundedFill(C_SURFACE_ALT, 12));
        LinearLayout.LayoutParams dirbDictNameLp = matchWrapLp();
        dirbDictNameLp.topMargin = dp(10);
        inner.addView(dirbDictNameView, dirbDictNameLp);

        dirbDictResetBtn = makeButton("恢复使用内置字典", 2);
        dirbDictResetBtn.setVisibility(View.GONE);
        dirbDictResetBtn.setOnClickListener(v -> {
            if (dirbRunning) {
                return;
            }
            dirbDictPath = "";
            dirbDictNameView.setText("当前字典：内置大字典（common.txt）");
            dirbDictNameView.setTextColor(C_MUTED);
            dirbDictResetBtn.setVisibility(View.GONE);
        });
        inner.addView(dirbDictResetBtn, wrapLp());

        dirbStartBtn = makeButton("开始目录扫描", 0);
        dirbStartBtn.setOnClickListener(v -> startDirb());
        LinearLayout.LayoutParams startLp = matchWrapLp();
        startLp.topMargin = dp(14);
        inner.addView(dirbStartBtn, startLp);

        dirbStopBtn = makeButton("停止", 1);
        dirbStopBtn.setEnabled(false);
        dirbStopBtn.setAlpha(0.5f);
        dirbStopBtn.setOnClickListener(v -> stopDirb());
        LinearLayout.LayoutParams stopLp = matchWrapLp();
        stopLp.topMargin = dp(9);
        inner.addView(dirbStopBtn, stopLp);

        dirbProgress = new LinearProgressIndicator(this);
        dirbProgress.setIndeterminate(true);
        dirbProgress.setIndicatorColor(C_PRIMARY);
        dirbProgress.setTrackColor(C_PRIMARY_CONTAINER);
        dirbProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progLp = matchWrapLp();
        progLp.topMargin = dp(14);
        inner.addView(dirbProgress, progLp);

        dirbStatusView = makeText("等待开始", 12, C_MUTED, true, false);
        dirbStatusView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusLp = matchWrapLp();
        statusLp.topMargin = dp(10);
        inner.addView(dirbStatusView, statusLp);

        dirbSummaryView = makeText("", 12, C_ON_PRIMARY_CONTAINER, true, false);
        dirbSummaryView.setPadding(dp(12), dp(10), dp(12), dp(10));
        dirbSummaryView.setBackground(roundedFill(C_PRIMARY_CONTAINER, 12));
        dirbSummaryView.setVisibility(View.GONE);
        LinearLayout.LayoutParams sumLp = matchWrapLp();
        sumLp.topMargin = dp(10);
        inner.addView(dirbSummaryView, sumLp);

        TextView outLabel = makeText("扫描输出", 13, C_TEXT, true, false);
        LinearLayout.LayoutParams outLabelLp = matchWrapLp();
        outLabelLp.topMargin = dp(16);
        inner.addView(outLabel, outLabelLp);

        dirbOutputScroll = new ScrollView(this);
        dirbOutputScroll.setBackground(roundedFill(C_OUTPUT_BG, 12));
        dirbOutputScroll.setPadding(dp(12), dp(10), dp(12), dp(10));
        dirbOutputView = makeText("准备就绪。\n填写目标网址后点击「开始目录扫描」。", 11, C_OUTPUT_TEXT, false, true);
        dirbOutputView.setLineSpacing(dp(3), 1.0f);
        dirbOutputView.setTextIsSelectable(true);
        dirbOutputScroll.addView(dirbOutputView);
        LinearLayout.LayoutParams outLp = matchWrapLp();
        outLp.topMargin = dp(8);
        inner.addView(dirbOutputScroll, outLp);
        dirbOutputScroll.getLayoutParams().height = dp(290);

        page.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return page;
    }

    private void startDirb() {
        if (dirbRunning || importing) {
            return;
        }
        String raw = dirbUrlInput.getText() == null ? "" : dirbUrlInput.getText().toString().trim();
        if (raw.isEmpty()) {
            dirbUrlLayout.setError("请输入目标网址");
            return;
        }
        if (!raw.startsWith("http://") && !raw.startsWith("https://")) {
            raw = "http://" + raw;
        }
        if (raw.contains(" ") || raw.contains("\n")) {
            dirbUrlLayout.setError("网址格式不正确");
            return;
        }
        dirbUrlLayout.setError(null);
        if (!ensureRuntimeAndPermission()) {
            return;
        }
        hideKeyboard();
        dirbTarget = raw;
        dirbRunning = true;
        dirbFoundCount = 0;
        dirbStartedAt = System.currentTimeMillis();
        dirbOutputBuffer.setLength(0);
        dirbOutputBuffer.append("$ 目标：").append(raw).append("\n");
        dirbOutputBuffer.append("$ 字典：").append(TextUtils.isEmpty(dirbDictPath) ? "内置大字典（common.txt）" : dirbDictNameView.getText()).append("\n\n");
        dirbOutputView.setText(dirbOutputBuffer);
        dirbSummaryView.setVisibility(View.GONE);
        dirbStatusView.setTextColor(C_WARN);
        dirbStatusView.setText("正在爆破…");
        dirbProgress.setVisibility(View.VISIBLE);
        dirbStartBtn.setEnabled(false);
        dirbStartBtn.setAlpha(0.5f);
        dirbStopBtn.setEnabled(true);
        dirbStopBtn.setAlpha(1f);
        dirbUrlInput.setEnabled(false);
        dirbDictPickBtn.setEnabled(false);
        dirbDictPickBtn.setAlpha(0.5f);
        dirbDictResetBtn.setEnabled(false);
        dirbDictResetBtn.setAlpha(0.5f);
        ui.removeCallbacks(elapsedTicker);
        ui.postDelayed(elapsedTicker, 1000);

        String dirbArgs = ToolEngine.shellQuote(raw);
        if (!TextUtils.isEmpty(dirbDictPath)) {
            dirbArgs += " " + ToolEngine.shellQuote(dirbDictPath) + " -S";
        }
        String script = ToolEngine.buildScript("dirb", dirbArgs);
        dirbSession = ToolEngine.start(script, new ToolEngine.OutputCallback() {
            @Override
            public void onOutput(String chunk) {
                ui.post(() -> {
                    if (!dirbRunning) {
                        return;
                    }
                    String clean = sanitize(chunk);
                    Matcher matcher = DIRB_FOUND_PATTERN.matcher(clean);
                    while (matcher.find()) {
                        dirbFoundCount++;
                    }
                    appendToOutput(dirbOutputBuffer, dirbOutputView, dirbOutputScroll, clean);
                });
            }

            @Override
            public void onFinished(int exitCode, boolean stopped) {
                ui.post(() -> finishDirb(exitCode, stopped));
            }
        });
    }

    private void stopDirb() {
        if (dirbSession != null) {
            dirbStopBtn.setEnabled(false);
            dirbStopBtn.setAlpha(0.5f);
            dirbStatusView.setText("正在停止…");
            dirbSession.stop();
        }
    }

    private void stopDirbByButtonOrLock(String message) {
        if (dirbSession != null) {
            dirbSession.stop();
        }
        dirbRunning = false;
        dirbSession = null;
        dirbStartBtn.setEnabled(true);
        dirbStartBtn.setAlpha(1f);
        dirbStopBtn.setEnabled(false);
        dirbStopBtn.setAlpha(0.5f);
        dirbUrlInput.setEnabled(true);
        dirbDictPickBtn.setEnabled(!importing);
        dirbDictPickBtn.setAlpha(importing ? 0.5f : 1f);
        dirbDictResetBtn.setEnabled(true);
        dirbDictResetBtn.setAlpha(1f);
        dirbProgress.setVisibility(View.GONE);
        dirbStatusView.setTextColor(C_WARN);
        dirbStatusView.setText(message);
    }

    private void finishDirb(int exitCode, boolean stopped) {
        if (!dirbRunning) {
            return;
        }
        dirbRunning = false;
        dirbSession = null;
        long elapsedMs = System.currentTimeMillis() - dirbStartedAt;
        dirbProgress.setVisibility(View.GONE);
        dirbStartBtn.setEnabled(true);
        dirbStartBtn.setAlpha(1f);
        dirbStopBtn.setEnabled(false);
        dirbStopBtn.setAlpha(0.5f);
        dirbUrlInput.setEnabled(true);
        dirbDictPickBtn.setEnabled(!importing);
        dirbDictPickBtn.setAlpha(importing ? 0.5f : 1f);
        dirbDictResetBtn.setEnabled(true);
        dirbDictResetBtn.setAlpha(1f);
        ui.removeCallbacks(elapsedTicker);

        if (stopped) {
            dirbStatusView.setTextColor(C_WARN);
            dirbStatusView.setText("已停止 · 已发现 " + dirbFoundCount + " 个路径");
            appendToOutput(dirbOutputBuffer, dirbOutputView, dirbOutputScroll, "\n[任务已停止]\n");
        } else if (exitCode == -2) {
            dirbStatusView.setTextColor(C_RED);
            dirbStatusView.setText("Shizuku 服务未连接");
        } else {
            dirbStatusView.setTextColor(dirbFoundCount > 0 ? C_PRIMARY_DARK : C_MUTED);
            dirbStatusView.setText(dirbFoundCount > 0
                    ? "扫描完成 · 发现 " + dirbFoundCount + " 个路径"
                    : "扫描完成 · 未发现可用路径（退出码 " + exitCode + "）");
            appendToOutput(dirbOutputBuffer, dirbOutputView, dirbOutputScroll,
                    "\n[扫描结束，退出码 " + exitCode + "]\n");
        }
        dirbSummaryView.setVisibility(View.VISIBLE);
        dirbSummaryView.setText(String.format(Locale.US,
                "目标：%s\n发现路径：%d 个\n用时：%.1f 秒",
                dirbTarget, dirbFoundCount, elapsedMs / 1000.0));
    }

    // ---------------------------------------------------------------------------------------------
    // Archive brute-force page
    // ---------------------------------------------------------------------------------------------

    private ScrollView buildArchiveView() {
        ScrollView page = new ScrollView(this);
        page.setBackgroundColor(C_BG);
        page.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(14), dp(20), dp(32));

        content.addView(makeFeatureHeader("压缩包暴力破解",
                "选择加密的 ZIP / RAR 压缩包，使用 John the Ripper 和内置常用密码字典恢复密码。"));

        MaterialCardView fileCard = baseCard();
        LinearLayout.LayoutParams fileLp = matchWrapLp();
        fileLp.topMargin = dp(16);
        content.addView(fileCard, fileLp);
        LinearLayout fileInner = new LinearLayout(this);
        fileInner.setOrientation(LinearLayout.VERTICAL);
        fileInner.setPadding(dp(18), dp(18), dp(18), dp(18));
        fileCard.addView(fileInner, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        fileInner.addView(makeText("1  选择压缩包", 14, C_TEXT, true, false));
        archivePickBtn = makeButton("选择 ZIP / RAR 文件", 1);
        archivePickBtn.setOnClickListener(v -> pickFile(REQ_PICK_ARCHIVE));
        LinearLayout.LayoutParams pickLp = matchWrapLp();
        pickLp.topMargin = dp(10);
        fileInner.addView(archivePickBtn, pickLp);

        archiveNameView = makeText("尚未选择压缩包", 12, C_MUTED, false, true);
        archiveNameView.setPadding(dp(12), dp(10), dp(12), dp(10));
        archiveNameView.setBackground(roundedFill(C_SURFACE_ALT, 12));
        LinearLayout.LayoutParams nameLp = matchWrapLp();
        nameLp.topMargin = dp(10);
        fileInner.addView(archiveNameView, nameLp);

        fileInner.addView(makeText("2  选择字典（可选）", 14, C_TEXT, true, false));
        archiveDictPickBtn = makeButton("选择自定义字典", 1);
        archiveDictPickBtn.setOnClickListener(v -> pickFile(REQ_PICK_DICT));
        LinearLayout.LayoutParams dictLp = matchWrapLp();
        dictLp.topMargin = dp(10);
        fileInner.addView(archiveDictPickBtn, dictLp);

        archiveDictNameView = makeText("当前字典：内置大字典（password.lst）", 12, C_MUTED, false, true);
        archiveDictNameView.setPadding(dp(12), dp(10), dp(12), dp(10));
        archiveDictNameView.setBackground(roundedFill(C_SURFACE_ALT, 12));
        LinearLayout.LayoutParams dictNameLp = matchWrapLp();
        dictNameLp.topMargin = dp(10);
        fileInner.addView(archiveDictNameView, dictNameLp);

        archiveDictResetBtn = makeButton("恢复使用内置字典", 2);
        archiveDictResetBtn.setVisibility(View.GONE);
        archiveDictResetBtn.setOnClickListener(v -> {
            archiveDictPath = "";
            archiveDictNameView.setText("当前字典：内置大字典（password.lst）");
            archiveDictResetBtn.setVisibility(View.GONE);
        });
        fileInner.addView(archiveDictResetBtn, wrapLp());

        archiveStartBtn = makeButton("开始破解压缩包", 0);
        archiveStartBtn.setOnClickListener(v -> startArchiveCrack());
        LinearLayout.LayoutParams startLp = matchWrapLp();
        startLp.topMargin = dp(12);
        fileInner.addView(archiveStartBtn, startLp);

        archiveStopBtn = makeButton("停止", 1);
        archiveStopBtn.setEnabled(false);
        archiveStopBtn.setAlpha(0.5f);
        archiveStopBtn.setOnClickListener(v -> stopArchiveCrack());
        LinearLayout.LayoutParams stopLp = matchWrapLp();
        stopLp.topMargin = dp(9);
        fileInner.addView(archiveStopBtn, stopLp);

        archiveProgress = new LinearProgressIndicator(this);
        archiveProgress.setIndeterminate(true);
        archiveProgress.setIndicatorColor(C_PRIMARY);
        archiveProgress.setTrackColor(C_PRIMARY_CONTAINER);
        archiveProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progLp = matchWrapLp();
        progLp.topMargin = dp(14);
        fileInner.addView(archiveProgress, progLp);

        archiveStatusView = makeText("等待开始", 12, C_MUTED, true, false);
        archiveStatusView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusLp = matchWrapLp();
        statusLp.topMargin = dp(10);
        fileInner.addView(archiveStatusView, statusLp);

        archiveResultView = makeText("", 13, C_ON_PRIMARY_CONTAINER, true, false);
        archiveResultView.setLineSpacing(dp(4), 1.0f);
        archiveResultView.setPadding(dp(13), dp(12), dp(13), dp(12));
        archiveResultView.setBackground(roundedFill(C_PRIMARY_CONTAINER, 14));
        archiveResultView.setTextIsSelectable(true);
        archiveResultView.setVisibility(View.GONE);
        LinearLayout.LayoutParams resLp = matchWrapLp();
        resLp.topMargin = dp(12);
        fileInner.addView(archiveResultView, resLp);

        TextView outLabel = makeText("破解输出", 13, C_TEXT, true, false);
        LinearLayout.LayoutParams outLabelLp = matchWrapLp();
        outLabelLp.topMargin = dp(16);
        fileInner.addView(outLabel, outLabelLp);

        archiveOutputScroll = new ScrollView(this);
        archiveOutputScroll.setBackground(roundedFill(C_OUTPUT_BG, 12));
        archiveOutputScroll.setPadding(dp(12), dp(10), dp(12), dp(10));
        archiveOutputView = makeText("准备就绪。\n选择压缩包后点击「开始破解压缩包」。", 11, C_OUTPUT_TEXT, false, true);
        archiveOutputView.setLineSpacing(dp(3), 1.0f);
        archiveOutputView.setTextIsSelectable(true);
        archiveOutputScroll.addView(archiveOutputView);
        LinearLayout.LayoutParams outLp = matchWrapLp();
        outLp.topMargin = dp(8);
        fileInner.addView(archiveOutputScroll, outLp);
        archiveOutputScroll.getLayoutParams().height = dp(260);

        page.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return page;
    }

    private void pickFile(int requestCode) {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            startActivityForResult(intent, requestCode);
        } catch (Throwable t) {
            toast("无法打开文件选择器：" + safeMessage(t));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        String displayName = queryDisplayName(uri);
        if (requestCode == REQ_PICK_ARCHIVE) {
            String lower = displayName.toLowerCase(Locale.US);
            if (!lower.endsWith(".zip") && !lower.endsWith(".rar")) {
                toast("目前支持 .zip / .rar 压缩包");
                return;
            }
            String ext = lower.endsWith(".rar") ? ".rar" : ".zip";
            importSelectedFile(uri, displayName, ext, IMPORT_ARCHIVE);
        } else if (requestCode == REQ_PICK_DICT) {
            importSelectedFile(uri, displayName, ".txt", IMPORT_ARCHIVE_DICT);
        } else if (requestCode == REQ_PICK_DIRB_DICT) {
            importSelectedFile(uri, displayName, ".txt", IMPORT_DIRB_DICT);
        } else if (requestCode == REQ_PICK_HYDRA_DICT) {
            importSelectedFile(uri, displayName, ".txt", IMPORT_HYDRA_DICT);
        }
    }

    private String queryDisplayName(Uri uri) {
        String name = "selected_file";
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String value = cursor.getString(idx);
                    if (!TextUtils.isEmpty(value)) {
                        name = value;
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Throwable ignored) {
                }
            }
        }
        return name;
    }

    private void importSelectedFile(final Uri uri, final String displayName, final String ext,
                                    final int kind) {
        if (importing) {
            toast("文件正在导入，请稍候");
            return;
        }
        if (!ensureRuntimeAndPermission()) {
            return;
        }
        importing = true;
        if (kind == IMPORT_ARCHIVE) {
            archivePickBtn.setEnabled(false);
            archiveNameView.setText("正在导入 " + displayName + " …");
            if (!archiveRunning) {
                archiveStartBtn.setEnabled(false);
                archiveStartBtn.setAlpha(0.5f);
            }
        } else if (kind == IMPORT_ARCHIVE_DICT) {
            archiveDictPickBtn.setEnabled(false);
            archiveDictNameView.setText("正在导入字典 " + displayName + " …");
            if (!archiveRunning) {
                archiveStartBtn.setEnabled(false);
                archiveStartBtn.setAlpha(0.5f);
            }
        } else if (kind == IMPORT_DIRB_DICT) {
            dirbDictPickBtn.setEnabled(false);
            dirbDictPickBtn.setAlpha(0.5f);
            dirbDictResetBtn.setEnabled(false);
            dirbDictResetBtn.setAlpha(0.5f);
            dirbDictNameView.setText("正在导入字典 " + displayName + " …");
            if (!dirbRunning) {
                dirbStartBtn.setEnabled(false);
                dirbStartBtn.setAlpha(0.5f);
            }
        } else {
            hydraDictPickBtn.setEnabled(false);
            hydraDictPickBtn.setAlpha(0.5f);
            hydraDictResetBtn.setEnabled(false);
            hydraDictResetBtn.setAlpha(0.5f);
            hydraDictNameView.setText("正在导入字典 " + displayName + " …");
            if (!hydraRunning) {
                hydraStartBtn.setEnabled(false);
                hydraStartBtn.setAlpha(0.5f);
            }
        }
        String prefix = kind == IMPORT_ARCHIVE ? "archive_"
                : kind == IMPORT_ARCHIVE_DICT ? "dict_"
                : kind == IMPORT_DIRB_DICT ? "dirb_dict_" : "hydra_dict_";
        final String dest = ToolEngine.workDir() + "/" + prefix + System.currentTimeMillis() + ext;
        new Thread(() -> {
            String err;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) {
                    err = "无法读取所选文件";
                } else {
                    err = ToolEngine.pushFile(in, dest, bytes -> ui.post(() -> {
                        String progress = String.format(Locale.US, "正在导入 %s  %.1f MB", displayName, bytes / 1048576.0);
                        if (kind == IMPORT_ARCHIVE) {
                            archiveNameView.setText(progress);
                        } else if (kind == IMPORT_ARCHIVE_DICT) {
                            archiveDictNameView.setText(progress);
                        } else if (kind == IMPORT_DIRB_DICT) {
                            dirbDictNameView.setText(progress);
                        } else {
                            hydraDictNameView.setText(progress);
                        }
                    }));
                }
            } catch (Throwable t) {
                err = safeMessage(t);
            }
            final String finalErr = err;
            ui.post(() -> {
                importing = false;
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (kind == IMPORT_ARCHIVE) {
                    archivePickBtn.setEnabled(true);
                    if (!archiveRunning) {
                        archiveStartBtn.setEnabled(true);
                        archiveStartBtn.setAlpha(1f);
                    }
                } else if (kind == IMPORT_ARCHIVE_DICT) {
                    archiveDictPickBtn.setEnabled(true);
                    if (!archiveRunning) {
                        archiveStartBtn.setEnabled(true);
                        archiveStartBtn.setAlpha(1f);
                    }
                } else if (kind == IMPORT_DIRB_DICT) {
                    dirbDictPickBtn.setEnabled(true);
                    dirbDictPickBtn.setAlpha(1f);
                    dirbDictResetBtn.setEnabled(true);
                    dirbDictResetBtn.setAlpha(1f);
                    if (!dirbRunning) {
                        dirbStartBtn.setEnabled(true);
                        dirbStartBtn.setAlpha(1f);
                    }
                } else {
                    hydraDictPickBtn.setEnabled(true);
                    hydraDictPickBtn.setAlpha(1f);
                    hydraDictResetBtn.setEnabled(true);
                    hydraDictResetBtn.setAlpha(1f);
                    if (!hydraRunning) {
                        hydraStartBtn.setEnabled(true);
                        hydraStartBtn.setAlpha(1f);
                    }
                }
                if (finalErr == null) {
                    if (kind == IMPORT_ARCHIVE) {
                        archivePath = dest;
                        archiveExt = ext;
                        archiveDisplayName = displayName;
                        archiveNameView.setText("已选择：" + displayName);
                        archiveNameView.setTextColor(C_PRIMARY_DARK);
                        archiveResultView.setVisibility(View.GONE);
                    } else if (kind == IMPORT_ARCHIVE_DICT) {
                        archiveDictPath = dest;
                        archiveDictNameView.setText("当前字典：" + displayName);
                        archiveDictNameView.setTextColor(C_PRIMARY_DARK);
                        archiveDictResetBtn.setVisibility(View.VISIBLE);
                    } else if (kind == IMPORT_DIRB_DICT) {
                        dirbDictPath = dest;
                        dirbDictNameView.setText("当前字典：" + displayName);
                        dirbDictNameView.setTextColor(C_PRIMARY_DARK);
                        dirbDictResetBtn.setVisibility(View.VISIBLE);
                    } else {
                        hydraDictPath = dest;
                        hydraDictNameView.setText("当前字典：" + displayName);
                        hydraDictNameView.setTextColor(C_PRIMARY_DARK);
                        hydraDictResetBtn.setVisibility(View.VISIBLE);
                    }
                } else {
                    toast("文件导入失败：" + finalErr);
                    if (kind == IMPORT_ARCHIVE) {
                        archiveNameView.setText("导入失败，请重新选择");
                    } else if (kind == IMPORT_ARCHIVE_DICT) {
                        archiveDictNameView.setText("字典导入失败，请重新选择");
                    } else if (kind == IMPORT_DIRB_DICT) {
                        dirbDictNameView.setText("字典导入失败，请重新选择");
                    } else {
                        hydraDictNameView.setText("字典导入失败，请重新选择");
                    }
                }
            });
        }, "dcl-file-import").start();
    }

    private void startArchiveCrack() {
        if (archiveRunning || importing) {
            return;
        }
        if (TextUtils.isEmpty(archivePath)) {
            toast("请先选择要破解的 ZIP / RAR 压缩包");
            return;
        }
        if (!ensureRuntimeAndPermission()) {
            return;
        }
        String dict = TextUtils.isEmpty(archiveDictPath)
                ? ToolEngine.PREFIX + "/share/john/password.lst" : archiveDictPath;
        archiveRunning = true;
        archiveStartedAt = System.currentTimeMillis();
        archiveOutputBuffer.setLength(0);
        archiveOutputBuffer.append("$ 压缩包：").append(archiveDisplayName).append("\n");
        archiveOutputBuffer.append("$ 字典：").append(TextUtils.isEmpty(archiveDictPath) ? "内置大字典（password.lst）" : archiveDictNameView.getText()).append("\n\n");
        archiveOutputView.setText(archiveOutputBuffer);
        archiveResultView.setVisibility(View.GONE);
        archiveStatusView.setTextColor(C_WARN);
        archiveStatusView.setText("正在提取哈希并破解…");
        archiveProgress.setVisibility(View.VISIBLE);
        archiveStartBtn.setEnabled(false);
        archiveStartBtn.setAlpha(0.5f);
        archiveStopBtn.setEnabled(true);
        archiveStopBtn.setAlpha(1f);
        archivePickBtn.setEnabled(false);
        archiveDictPickBtn.setEnabled(false);
        archiveDictResetBtn.setEnabled(false);
        ui.removeCallbacks(elapsedTicker);
        ui.postDelayed(elapsedTicker, 1000);

        String script = ToolEngine.buildArchiveCrackScript(archivePath, dict, archiveExt);
        archiveSession = ToolEngine.start(script, new ToolEngine.OutputCallback() {
            @Override
            public void onOutput(String chunk) {
                ui.post(() -> {
                    if (!archiveRunning) {
                        return;
                    }
                    appendToOutput(archiveOutputBuffer, archiveOutputView, archiveOutputScroll, sanitize(chunk));
                });
            }

            @Override
            public void onFinished(int exitCode, boolean stopped) {
                ui.post(() -> finishArchiveCrack(exitCode, stopped));
            }
        });
    }

    private void stopArchiveCrack() {
        if (archiveSession != null) {
            archiveStopBtn.setEnabled(false);
            archiveStopBtn.setAlpha(0.5f);
            archiveStatusView.setText("正在停止…");
            archiveSession.stop();
        }
    }

    private void stopArchiveByButtonOrLock(String message) {
        if (archiveSession != null) {
            archiveSession.stop();
        }
        archiveRunning = false;
        archiveSession = null;
        archiveStartBtn.setEnabled(!importing);
        archiveStartBtn.setAlpha(importing ? 0.5f : 1f);
        archiveStopBtn.setEnabled(false);
        archiveStopBtn.setAlpha(0.5f);
        archivePickBtn.setEnabled(!importing);
        archiveDictPickBtn.setEnabled(!importing);
        archiveDictResetBtn.setEnabled(true);
        archiveProgress.setVisibility(View.GONE);
        archiveStatusView.setTextColor(C_WARN);
        archiveStatusView.setText(message);
    }

    private void finishArchiveCrack(int exitCode, boolean stopped) {
        if (!archiveRunning) {
            return;
        }
        archiveRunning = false;
        archiveSession = null;
        long elapsedMs = System.currentTimeMillis() - archiveStartedAt;
        archiveProgress.setVisibility(View.GONE);
        archiveStartBtn.setEnabled(!importing);
        archiveStartBtn.setAlpha(importing ? 0.5f : 1f);
        archiveStopBtn.setEnabled(false);
        archiveStopBtn.setAlpha(0.5f);
        archivePickBtn.setEnabled(!importing);
        archiveDictPickBtn.setEnabled(!importing);
        archiveDictResetBtn.setEnabled(true);
        ui.removeCallbacks(elapsedTicker);

        archiveResultView.setVisibility(View.VISIBLE);
        if (stopped) {
            archiveStatusView.setTextColor(C_WARN);
            archiveStatusView.setText("已停止 · 用时 " + String.format(Locale.US, "%.1f", elapsedMs / 1000.0) + " 秒");
            archiveResultView.setBackground(roundedFill(C_WARN_CONTAINER, 14));
            archiveResultView.setTextColor(C_WARN);
            archiveResultView.setText("任务已停止。可能尚未遍历完整字典。");
            appendToOutput(archiveOutputBuffer, archiveOutputView, archiveOutputScroll, "\n[任务已停止]\n");
            return;
        }
        if (exitCode == -2) {
            archiveStatusView.setTextColor(C_RED);
            archiveStatusView.setText("Shizuku 服务未连接");
            return;
        }
        String output = archiveOutputBuffer.toString();
        String result = extractCrackResult(output);
        if (exitCode == 30 || output.contains("[错误]")) {
            archiveStatusView.setTextColor(C_RED);
            archiveStatusView.setText("无法从压缩包提取可破解的哈希");
            archiveResultView.setBackground(roundedFill(C_RED_CONTAINER, 14));
            archiveResultView.setTextColor(C_RED);
            archiveResultView.setText("该文件可能不是加密压缩包，或格式不受当前版本支持。请确认是带密码的 ZIP / RAR 文件。");
        } else if (!TextUtils.isEmpty(result)) {
            archiveStatusView.setTextColor(C_PRIMARY_DARK);
            archiveStatusView.setText("破解完成 · 已找到密码 · 用时 " + String.format(Locale.US, "%.1f", elapsedMs / 1000.0) + " 秒");
            archiveResultView.setBackground(roundedFill(C_PRIMARY_CONTAINER, 14));
            archiveResultView.setTextColor(C_ON_PRIMARY_CONTAINER);
            archiveResultView.setText("已找到匹配密码：\n" + result);
        } else {
            archiveStatusView.setTextColor(C_MUTED);
            archiveStatusView.setText("字典已遍历完成 · 未找到匹配密码");
            archiveResultView.setBackground(roundedFill(C_WARN_CONTAINER, 14));
            archiveResultView.setTextColor(C_WARN);
            archiveResultView.setText("未在内置字典中找到密码。可以尝试选择更大的自定义字典后重试。");
        }
    }

    private String extractCrackResult(String output) {
        if (output == null) {
            return "";
        }
        String begin = "---------- 破解结果 ----------";
        String end = "------------------------------";
        int idx = output.lastIndexOf(begin);
        if (idx < 0) {
            return "";
        }
        String part = output.substring(idx + begin.length());
        int e = part.indexOf(end);
        if (e >= 0) {
            part = part.substring(0, e);
        }
        StringBuilder sb = new StringBuilder();
        for (String raw : part.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.contains("password hash") || line.contains("No password") || line.startsWith("The password") || line.startsWith("0 ")) {
                continue;
            }
            if (line.contains(":")) {
                int sep = line.lastIndexOf(':');
                String pass = sep >= 0 ? line.substring(sep + 1).trim() : "";
                if (!pass.isEmpty() && !pass.equals("(?)")) {
                    if (sb.length() > 0) {
                        sb.append("\n");
                    }
                    sb.append(pass);
                }
            }
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------------------------------------
    // SQLMap graphical page
    // ---------------------------------------------------------------------------------------------

    private ScrollView buildSqlmapView() {
        ScrollView page = new ScrollView(this);
        page.setBackgroundColor(C_BG);
        page.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(14), dp(20), dp(32));

        content.addView(makeFeatureHeader("SQLMap 注入检测",
                "图形化调用内置 SQLMap，对目标地址进行 SQL 注入检测、数据库枚举与数据导出。请仅测试已获授权的站点。"));

        MaterialCardView card = baseCard();
        LinearLayout.LayoutParams cardLp = matchWrapLp();
        cardLp.topMargin = dp(16);
        content.addView(card, cardLp);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.addView(inner, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        sqlUrlLayout = addSqlInput(inner, "目标网址",
                "示例：http://192.168.1.10/product.php?id=1",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, 0);
        sqlUrlInput = (TextInputEditText) sqlUrlLayout.getEditText();

        TextView paramLabel = makeText("指定参数（可选）", 13, C_TEXT, true, false);
        LinearLayout.LayoutParams paramLabelLp = matchWrapLp();
        paramLabelLp.topMargin = dp(14);
        inner.addView(paramLabel, paramLabelLp);
        sqlParamLayout = addSqlInput(inner, "只检测指定参数，如：id",
                "留空则自动检测 URL 中的全部参数", InputType.TYPE_CLASS_TEXT, 8);
        sqlParamInput = (TextInputEditText) sqlParamLayout.getEditText();

        TextView depthLabel = makeText("检测深度", 13, C_TEXT, true, false);
        LinearLayout.LayoutParams depthLabelLp = matchWrapLp();
        depthLabelLp.topMargin = dp(16);
        inner.addView(depthLabel, depthLabelLp);

        LinearLayout depthRow = new LinearLayout(this);
        depthRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams depthRowLp = matchWrapLp();
        depthRowLp.topMargin = dp(8);
        inner.addView(depthRow, depthRowLp);
        sqlDepthFastBtn = makeSqlOptionButton("快速检测");
        sqlDepthStdBtn = makeSqlOptionButton("标准检测");
        sqlDepthDeepBtn = makeSqlOptionButton("深度检测");
        addSqlOption(depthRow, sqlDepthFastBtn, 0);
        addSqlOption(depthRow, sqlDepthStdBtn, 8);
        addSqlOption(depthRow, sqlDepthDeepBtn, 8);
        sqlDepthFastBtn.setOnClickListener(v -> {
            if (!sqlRunning) { sqlDepth = 0; refreshSqlOptions(); }
        });
        sqlDepthStdBtn.setOnClickListener(v -> {
            if (!sqlRunning) { sqlDepth = 1; refreshSqlOptions(); }
        });
        sqlDepthDeepBtn.setOnClickListener(v -> {
            if (!sqlRunning) { sqlDepth = 2; refreshSqlOptions(); }
        });
        TextView depthHint = makeText("快速 = level 1 / risk 1 · 标准 = level 2 / risk 1 · 深度 = level 5 / risk 3",
                11, C_MUTED, false, false);
        depthHint.setLineSpacing(dp(3), 1.0f);
        LinearLayout.LayoutParams depthHintLp = matchWrapLp();
        depthHintLp.topMargin = dp(7);
        inner.addView(depthHint, depthHintLp);

        TextView actionLabel = makeText("检测动作", 13, C_TEXT, true, false);
        LinearLayout.LayoutParams actionLabelLp = matchWrapLp();
        actionLabelLp.topMargin = dp(16);
        inner.addView(actionLabel, actionLabelLp);

        LinearLayout actionRow1 = new LinearLayout(this);
        actionRow1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionRow1Lp = matchWrapLp();
        actionRow1Lp.topMargin = dp(8);
        inner.addView(actionRow1, actionRow1Lp);
        sqlActionDetectBtn = makeSqlOptionButton("检测注入漏洞");
        sqlActionDbsBtn = makeSqlOptionButton("枚举数据库");
        addSqlOption(actionRow1, sqlActionDetectBtn, 0);
        addSqlOption(actionRow1, sqlActionDbsBtn, 8);

        LinearLayout actionRow2 = new LinearLayout(this);
        actionRow2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionRow2Lp = matchWrapLp();
        actionRow2Lp.topMargin = dp(8);
        inner.addView(actionRow2, actionRow2Lp);
        sqlActionTablesBtn = makeSqlOptionButton("枚举数据表");
        sqlActionDumpBtn = makeSqlOptionButton("导出数据");
        addSqlOption(actionRow2, sqlActionTablesBtn, 0);
        addSqlOption(actionRow2, sqlActionDumpBtn, 8);

        sqlActionDetectBtn.setOnClickListener(v -> {
            if (!sqlRunning) { sqlAction = 0; refreshSqlOptions(); }
        });
        sqlActionDbsBtn.setOnClickListener(v -> {
            if (!sqlRunning) { sqlAction = 1; refreshSqlOptions(); }
        });
        sqlActionTablesBtn.setOnClickListener(v -> {
            if (!sqlRunning) { sqlAction = 2; refreshSqlOptions(); }
        });
        sqlActionDumpBtn.setOnClickListener(v -> {
            if (!sqlRunning) { sqlAction = 3; refreshSqlOptions(); }
        });
        TextView actionHint = makeText("枚举数据库输出全部库名；枚举数据表需填写数据库名；导出数据可再指定表名。",
                11, C_MUTED, false, false);
        actionHint.setLineSpacing(dp(3), 1.0f);
        LinearLayout.LayoutParams actionHintLp = matchWrapLp();
        actionHintLp.topMargin = dp(7);
        inner.addView(actionHint, actionHintLp);

        sqlDbLayout = addSqlInput(inner, "数据库名（枚举数据表 / 导出数据必填）",
                "示例：testdb", InputType.TYPE_CLASS_TEXT, 12);
        sqlDbInput = (TextInputEditText) sqlDbLayout.getEditText();
        sqlTableLayout = addSqlInput(inner, "数据表名（导出数据可选）",
                "留空则导出该数据库全部表", InputType.TYPE_CLASS_TEXT, 10);
        sqlTableInput = (TextInputEditText) sqlTableLayout.getEditText();

        sqlStartBtn = makeButton("开始 SQLMap 检测", 0);
        sqlStartBtn.setOnClickListener(v -> startSqlmap());
        LinearLayout.LayoutParams startLp = matchWrapLp();
        startLp.topMargin = dp(14);
        inner.addView(sqlStartBtn, startLp);

        sqlStopBtn = makeButton("停止", 1);
        sqlStopBtn.setEnabled(false);
        sqlStopBtn.setAlpha(0.5f);
        sqlStopBtn.setOnClickListener(v -> stopSqlmap());
        LinearLayout.LayoutParams stopLp = matchWrapLp();
        stopLp.topMargin = dp(9);
        inner.addView(sqlStopBtn, stopLp);

        sqlProgress = new LinearProgressIndicator(this);
        sqlProgress.setIndeterminate(true);
        sqlProgress.setIndicatorColor(C_PRIMARY);
        sqlProgress.setTrackColor(C_PRIMARY_CONTAINER);
        sqlProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progLp = matchWrapLp();
        progLp.topMargin = dp(14);
        inner.addView(sqlProgress, progLp);

        sqlStatusView = makeText("等待开始", 12, C_MUTED, true, false);
        sqlStatusView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusLp = matchWrapLp();
        statusLp.topMargin = dp(10);
        inner.addView(sqlStatusView, statusLp);

        sqlSummaryView = makeText("", 13, C_ON_PRIMARY_CONTAINER, true, false);
        sqlSummaryView.setLineSpacing(dp(4), 1.0f);
        sqlSummaryView.setPadding(dp(13), dp(12), dp(13), dp(12));
        sqlSummaryView.setBackground(roundedFill(C_PRIMARY_CONTAINER, 14));
        sqlSummaryView.setTextIsSelectable(true);
        sqlSummaryView.setVisibility(View.GONE);
        LinearLayout.LayoutParams sumLp = matchWrapLp();
        sumLp.topMargin = dp(12);
        inner.addView(sqlSummaryView, sumLp);

        TextView outLabel = makeText("执行日志", 13, C_TEXT, true, false);
        LinearLayout.LayoutParams outLabelLp = matchWrapLp();
        outLabelLp.topMargin = dp(16);
        inner.addView(outLabel, outLabelLp);

        sqlOutputScroll = new ScrollView(this);
        sqlOutputScroll.setBackground(roundedFill(C_OUTPUT_BG, 12));
        sqlOutputScroll.setPadding(dp(12), dp(10), dp(12), dp(10));
        sqlOutputView = makeText("准备就绪。\n填写目标网址并选择检测动作后，点击「开始 SQLMap 检测」。", 11, C_OUTPUT_TEXT, false, true);
        sqlOutputView.setLineSpacing(dp(3), 1.0f);
        sqlOutputView.setTextIsSelectable(true);
        sqlOutputScroll.addView(sqlOutputView);
        LinearLayout.LayoutParams outLp = matchWrapLp();
        outLp.topMargin = dp(8);
        inner.addView(sqlOutputScroll, outLp);
        sqlOutputScroll.getLayoutParams().height = dp(280);

        refreshSqlOptions();
        page.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return page;
    }

    private TextInputLayout addSqlInput(LinearLayout parent, String hint, String helper,
                                       int inputType, int topMargin) {
        TextInputLayout layout = new TextInputLayout(this);
        layout.setHint(hint);
        layout.setHelperText(helper);
        layout.setBoxCornerRadii(dp(12), dp(12), dp(12), dp(12));
        layout.setBoxBackgroundColor(C_SURFACE_ALT);
        layout.setBoxStrokeColor(C_PRIMARY);
        TextInputEditText edit = new TextInputEditText(this);
        edit.setInputType(inputType);
        edit.setSingleLine(true);
        edit.setTextColor(C_TEXT);
        edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        layout.addView(edit);
        LinearLayout.LayoutParams lp = matchWrapLp();
        lp.topMargin = dp(topMargin);
        parent.addView(layout, lp);
        return layout;
    }

    private MaterialButton makeSqlOptionButton(String label) {
        MaterialButton b = makeButton(label, 1);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setPadding(dp(4), dp(8), dp(4), dp(8));
        return b;
    }

    private void addSqlOption(LinearLayout row, MaterialButton button, int leftMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(leftMargin);
        row.addView(button, lp);
    }

    private void applySqlOptionStyle(MaterialButton button, boolean selected) {
        if (button == null) {
            return;
        }
        if (selected) {
            button.setBackgroundTintList(ColorStateList.valueOf(C_PRIMARY));
            button.setTextColor(C_WHITE);
            button.setStrokeColor(ColorStateList.valueOf(C_PRIMARY));
        } else {
            button.setBackgroundTintList(ColorStateList.valueOf(C_SURFACE_ALT));
            button.setTextColor(C_TEXT);
            button.setStrokeColor(ColorStateList.valueOf(C_BORDER));
        }
        button.setStrokeWidth(dp(1));
    }

    private void refreshSqlOptions() {
        applySqlOptionStyle(sqlDepthFastBtn, sqlDepth == 0);
        applySqlOptionStyle(sqlDepthStdBtn, sqlDepth == 1);
        applySqlOptionStyle(sqlDepthDeepBtn, sqlDepth == 2);
        applySqlOptionStyle(sqlActionDetectBtn, sqlAction == 0);
        applySqlOptionStyle(sqlActionDbsBtn, sqlAction == 1);
        applySqlOptionStyle(sqlActionTablesBtn, sqlAction == 2);
        applySqlOptionStyle(sqlActionDumpBtn, sqlAction == 3);
        sqlDbLayout.setVisibility(sqlAction >= 2 ? View.VISIBLE : View.GONE);
        sqlTableLayout.setVisibility(sqlAction == 3 ? View.VISIBLE : View.GONE);
    }

    private void setSqlRunningUi(boolean running) {
        sqlRunning = running;
        sqlUrlInput.setEnabled(!running);
        sqlParamInput.setEnabled(!running);
        sqlDbInput.setEnabled(!running);
        sqlTableInput.setEnabled(!running);
        sqlDepthFastBtn.setEnabled(!running);
        sqlDepthStdBtn.setEnabled(!running);
        sqlDepthDeepBtn.setEnabled(!running);
        sqlActionDetectBtn.setEnabled(!running);
        sqlActionDbsBtn.setEnabled(!running);
        sqlActionTablesBtn.setEnabled(!running);
        sqlActionDumpBtn.setEnabled(!running);
        float optionAlpha = running ? 0.45f : 1f;
        sqlDepthFastBtn.setAlpha(optionAlpha);
        sqlDepthStdBtn.setAlpha(optionAlpha);
        sqlDepthDeepBtn.setAlpha(optionAlpha);
        sqlActionDetectBtn.setAlpha(optionAlpha);
        sqlActionDbsBtn.setAlpha(optionAlpha);
        sqlActionTablesBtn.setAlpha(optionAlpha);
        sqlActionDumpBtn.setAlpha(optionAlpha);
        sqlStartBtn.setEnabled(!running);
        sqlStartBtn.setAlpha(running ? 0.5f : 1f);
        sqlStopBtn.setEnabled(running);
        sqlStopBtn.setAlpha(running ? 1f : 0.5f);
    }

    private void startSqlmap() {
        if (sqlRunning || importing) {
            return;
        }
        String raw = sqlUrlInput.getText() == null ? "" : sqlUrlInput.getText().toString().trim();
        if (raw.isEmpty()) {
            sqlUrlLayout.setError("请输入目标网址");
            return;
        }
        sqlUrlLayout.setError(null);
        if (raw.contains(" ") || raw.contains("\n") || raw.contains("\t")) {
            sqlUrlLayout.setError("网址格式不正确");
            return;
        }
        if (!raw.startsWith("http://") && !raw.startsWith("https://")) {
            raw = "http://" + raw;
        }
        String param = sqlParamInput.getText() == null ? "" : sqlParamInput.getText().toString().trim();
        if (!param.isEmpty() && !param.matches("^[A-Za-z0-9_,.\\[\\]-]+$")) {
            sqlParamLayout.setError("参数名只能包含字母、数字、逗号、点、下划线、中划线和方括号");
            return;
        }
        sqlParamLayout.setError(null);

        String db = sqlDbInput.getText() == null ? "" : sqlDbInput.getText().toString().trim();
        String table = sqlTableInput.getText() == null ? "" : sqlTableInput.getText().toString().trim();
        if (sqlAction >= 2) {
            if (db.isEmpty()) {
                sqlDbLayout.setError("枚举数据表或导出数据需要填写数据库名");
                return;
            }
            if (!db.matches("^[A-Za-z0-9_$.-]+$")) {
                sqlDbLayout.setError("数据库名格式不正确");
                return;
            }
        }
        sqlDbLayout.setError(null);
        if (sqlAction == 3 && !table.isEmpty() && !table.matches("^[A-Za-z0-9_$.-]+$")) {
            sqlTableLayout.setError("数据表名格式不正确");
            return;
        }
        sqlTableLayout.setError(null);
        if (!ensureRuntimeAndPermission()) {
            return;
        }
        hideKeyboard();

        StringBuilder args = new StringBuilder();
        args.append(ToolEngine.shellQuote(raw));
        if (!param.isEmpty()) {
            args.append(" -p ").append(ToolEngine.shellQuote(param));
        }
        if (sqlDepth == 0) {
            args.append(" --level 1 --risk 1");
        } else if (sqlDepth == 1) {
            args.append(" --level 2 --risk 1");
        } else {
            args.append(" --level 5 --risk 3");
        }
        args.append(" --random-agent --timeout 10 --retries 1");
        if (sqlAction == 1) {
            args.append(" --dbs");
        } else if (sqlAction == 2) {
            args.append(" --tables -D ").append(ToolEngine.shellQuote(db));
        } else if (sqlAction == 3) {
            args.append(" --dump -D ").append(ToolEngine.shellQuote(db));
            if (!table.isEmpty()) {
                args.append(" -T ").append(ToolEngine.shellQuote(table));
            }
        }

        String depthText = sqlDepth == 0 ? "快速检测" : sqlDepth == 1 ? "标准检测" : "深度检测";
        String actionText = sqlAction == 0 ? "检测注入漏洞" : sqlAction == 1 ? "枚举数据库"
                : sqlAction == 2 ? "枚举数据表" : "导出数据";
        sqlTarget = raw;
        sqlHighlights.clear();
        sqlCapturingDbs = false;
        sqlNoInject = false;
        sqlVulnerable = false;
        sqlPendingLine.setLength(0);
        sqlOutputBuffer.setLength(0);
        sqlOutputBuffer.append("$ 目标：").append(raw).append("\n");
        sqlOutputBuffer.append("$ 深度：").append(depthText).append("  ·  动作：").append(actionText).append("\n");
        if (!param.isEmpty()) {
            sqlOutputBuffer.append("$ 参数：").append(param).append("\n");
        }
        if (sqlAction >= 2) {
            sqlOutputBuffer.append("$ 数据库：").append(db).append("\n");
        }
        sqlOutputBuffer.append("\n");
        sqlOutputView.setText(sqlOutputBuffer);
        sqlSummaryView.setVisibility(View.GONE);
        sqlSummaryView.setText("");
        sqlStatusView.setTextColor(C_WARN);
        sqlStatusView.setText("正在启动 SQLMap…");
        sqlProgress.setVisibility(View.VISIBLE);
        setSqlRunningUi(true);
        sqlStartedAt = System.currentTimeMillis();
        ui.removeCallbacks(elapsedTicker);
        ui.postDelayed(elapsedTicker, 1000);

        String script = ToolEngine.buildScript("sqlmap", args.toString());
        sqlSession = ToolEngine.start(script, new ToolEngine.OutputCallback() {
            @Override
            public void onOutput(String chunk) {
                ui.post(() -> {
                    if (!sqlRunning) {
                        return;
                    }
                    String clean = sanitize(chunk);
                    processSqlOutput(clean);
                    appendToOutput(sqlOutputBuffer, sqlOutputView, sqlOutputScroll, clean);
                });
            }

            @Override
            public void onFinished(int exitCode, boolean stopped) {
                ui.post(() -> finishSqlmap(exitCode, stopped));
            }
        });
    }

    private void stopSqlmap() {
        if (sqlSession != null) {
            sqlStopBtn.setEnabled(false);
            sqlStopBtn.setAlpha(0.5f);
            sqlStatusView.setText("正在停止…");
            sqlSession.stop();
        }
    }

    private void stopSqlByButtonOrLock(String message) {
        if (sqlSession != null) {
            sqlSession.stop();
        }
        sqlRunning = false;
        sqlSession = null;
        sqlStartedAt = 0;
        sqlProgress.setVisibility(View.GONE);
        setSqlRunningUi(false);
        refreshSqlOptions();
        sqlStatusView.setTextColor(C_WARN);
        sqlStatusView.setText(message);
    }

    private void processSqlOutput(String clean) {
        sqlPendingLine.append(clean);
        int idx;
        while ((idx = sqlPendingLine.indexOf("\n")) >= 0) {
            String line = sqlPendingLine.substring(0, idx).trim();
            sqlPendingLine.delete(0, idx + 1);
            handleSqlLine(line);
        }
    }

    private void handleSqlLine(String line) {
        if (line == null || line.isEmpty()) {
            return;
        }
        String lower = line.toLowerCase(Locale.US);
        if (lower.contains("all tested parameters do not appear to be injective")) {
            sqlNoInject = true;
            sqlCapturingDbs = false;
            return;
        }
        if (lower.contains("sqlmap identified the following injection point") || lower.contains("is vulnerable")) {
            sqlVulnerable = true;
            addSqlHighlight(trimSqlLine(line));
            sqlCapturingDbs = false;
            return;
        }
        if (line.startsWith("Parameter:")) {
            sqlVulnerable = true;
            addSqlHighlight(trimSqlLine(line));
            sqlCapturingDbs = false;
            return;
        }
        if (line.startsWith("Type:") || line.startsWith("Title:")) {
            addSqlHighlight(trimSqlLine(line));
            return;
        }
        if (line.contains("back-end DBMS:")) {
            addSqlHighlight(trimSqlLine(line));
            return;
        }
        if (line.contains("available databases")) {
            addSqlHighlight(trimSqlLine(line));
            sqlCapturingDbs = true;
            return;
        }
        if (line.contains("Database:")) {
            addSqlHighlight(trimSqlLine(line));
            return;
        }
        if (sqlCapturingDbs) {
            if (line.startsWith("[*]")) {
                addSqlHighlight(trimSqlLine(line));
            } else {
                sqlCapturingDbs = false;
            }
        }
    }

    private String trimSqlLine(String line) {
        if (line == null) {
            return "";
        }
        String t = line.trim();
        return t.length() > 130 ? t.substring(0, 130) + "…" : t;
    }

    private void addSqlHighlight(String line) {
        if (line == null || line.isEmpty() || sqlHighlights.size() >= 16) {
            return;
        }
        if (!sqlHighlights.contains(line)) {
            sqlHighlights.add(line);
        }
    }

    private String joinSqlHighlights() {
        StringBuilder sb = new StringBuilder();
        for (String line : sqlHighlights) {
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(line);
        }
        return sb.toString();
    }

    private void finishSqlmap(int exitCode, boolean stopped) {
        if (!sqlRunning) {
            return;
        }
        if (sqlPendingLine.length() > 0) {
            handleSqlLine(sqlPendingLine.toString().trim());
            sqlPendingLine.setLength(0);
        }
        sqlRunning = false;
        sqlSession = null;
        long elapsedMs = sqlStartedAt > 0 ? System.currentTimeMillis() - sqlStartedAt : 0;
        sqlStartedAt = 0;
        ui.removeCallbacks(elapsedTicker);
        sqlProgress.setVisibility(View.GONE);
        setSqlRunningUi(false);
        refreshSqlOptions();
        sqlSummaryView.setVisibility(View.VISIBLE);

        if (stopped) {
            sqlStatusView.setTextColor(C_WARN);
            sqlStatusView.setText("已停止");
            sqlSummaryView.setBackground(roundedFill(C_WARN_CONTAINER, 14));
            sqlSummaryView.setTextColor(C_WARN);
            sqlSummaryView.setText("任务已停止\n当前 SQLMap 检测已被手动终止，结果可能不完整。");
            appendToOutput(sqlOutputBuffer, sqlOutputView, sqlOutputScroll, "\n[任务已停止]\n");
            return;
        }
        if (exitCode == -2) {
            sqlStatusView.setTextColor(C_RED);
            sqlStatusView.setText("Shizuku 服务未连接");
            sqlSummaryView.setBackground(roundedFill(C_RED_CONTAINER, 14));
            sqlSummaryView.setTextColor(C_RED);
            sqlSummaryView.setText("Shizuku 服务未连接\n请返回功能中心重新连接 Shizuku 后再试。");
            return;
        }
        String detail = joinSqlHighlights();
        boolean found = sqlVulnerable;
        sqlStatusView.setTextColor(C_PRIMARY_DARK);
        sqlStatusView.setText("检测完成 · 用时 " + String.format(Locale.US, "%.1f", elapsedMs / 1000.0) + " 秒");
        if (found) {
            sqlSummaryView.setBackground(roundedFill(C_RED_CONTAINER, 14));
            sqlSummaryView.setTextColor(C_RED);
            sqlSummaryView.setText("发现 SQL 注入漏洞\n"
                    + (detail.isEmpty() ? "SQLMap 已识别到注入点，请在下方日志查看详细 Payload。" : detail));
        } else if (sqlNoInject) {
            sqlSummaryView.setBackground(roundedFill(C_PRIMARY_CONTAINER, 14));
            sqlSummaryView.setTextColor(C_ON_PRIMARY_CONTAINER);
            sqlSummaryView.setText("未发现 SQL 注入点\n"
                    + (detail.isEmpty() ? "已测试的目标参数未发现可用的 SQL 注入方式。" : detail));
        } else {
            sqlSummaryView.setBackground(roundedFill(C_BLUE_CONTAINER, 14));
            sqlSummaryView.setTextColor(C_BLUE);
            sqlSummaryView.setText("检测完成\n"
                    + (detail.isEmpty() ? "SQLMap 已执行完毕，请查看下方执行日志了解详细结果。" : detail));
        }
        appendToOutput(sqlOutputBuffer, sqlOutputView, sqlOutputScroll,
                "\n[SQLMap 执行结束，退出码 " + exitCode + "]\n");
    }

    // ---------------------------------------------------------------------------------------------
    // Hydra graphical page
    // ---------------------------------------------------------------------------------------------

    private int hydraDefaultPort(int service) {
        switch (service) {
            case 1: return 3306;
            case 2: return 21;
            case 3: return 23;
            case 4: return 80;
            default: return 22;
        }
    }

    private String hydraServiceName(int service) {
        switch (service) {
            case 1: return "mysql";
            case 2: return "ftp";
            case 3: return "telnet";
            case 4: return "http-get";
            default: return "ssh";
        }
    }

    private String hydraServiceDisplay(int service) {
        switch (service) {
            case 1: return "MySQL";
            case 2: return "FTP";
            case 3: return "Telnet";
            case 4: return "HTTP 基本认证";
            default: return "SSH";
        }
    }

    private ScrollView buildHydraView() {
        ScrollView page = new ScrollView(this);
        page.setBackgroundColor(C_BG);
        page.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(14), dp(20), dp(32));

        content.addView(makeFeatureHeader("九头蛇登录审计",
                "图形化调用内置 Hydra，对已获授权的内网服务进行弱口令检测。支持 SSH、MySQL、FTP、Telnet 与 HTTP 基本认证。"));

        MaterialCardView card = baseCard();
        LinearLayout.LayoutParams cardLp = matchWrapLp();
        cardLp.topMargin = dp(16);
        content.addView(card, cardLp);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.addView(inner, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        hydraHostLayout = addSqlInput(inner, "目标主机",
                "IP 或域名，例如：192.168.1.10",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, 0);
        hydraHostInput = (TextInputEditText) hydraHostLayout.getEditText();

        LinearLayout portUserRow = new LinearLayout(this);
        portUserRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = matchWrapLp();
        rowLp.topMargin = dp(12);
        inner.addView(portUserRow, rowLp);
        hydraPortLayout = addSqlInput(portUserRow, "端口",
                "默认端口可修改", InputType.TYPE_CLASS_NUMBER, 0);
        hydraPortInput = (TextInputEditText) hydraPortLayout.getEditText();
        hydraPortInput.setText(String.valueOf(hydraDefaultPort(0)));
        LinearLayout.LayoutParams portLp = (LinearLayout.LayoutParams) hydraPortLayout.getLayoutParams();
        portLp.width = 0;
        portLp.weight = 0.42f;
        portLp.topMargin = 0;
        hydraPortLayout.setLayoutParams(portLp);
        hydraUserLayout = addSqlInput(portUserRow, "用户名",
                "例如：root、admin", InputType.TYPE_CLASS_TEXT, 0);
        hydraUserInput = (TextInputEditText) hydraUserLayout.getEditText();
        LinearLayout.LayoutParams userLp = (LinearLayout.LayoutParams) hydraUserLayout.getLayoutParams();
        userLp.width = 0;
        userLp.weight = 0.58f;
        userLp.topMargin = 0;
        userLp.leftMargin = dp(10);
        hydraUserLayout.setLayoutParams(userLp);

        TextView serviceLabel = makeText("服务类型", 13, C_TEXT, true, false);
        LinearLayout.LayoutParams serviceLabelLp = matchWrapLp();
        serviceLabelLp.topMargin = dp(16);
        inner.addView(serviceLabel, serviceLabelLp);

        LinearLayout serviceRow1 = new LinearLayout(this);
        serviceRow1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams serviceRow1Lp = matchWrapLp();
        serviceRow1Lp.topMargin = dp(8);
        inner.addView(serviceRow1, serviceRow1Lp);
        hydraSvcSshBtn = makeSqlOptionButton("SSH");
        hydraSvcMysqlBtn = makeSqlOptionButton("MySQL");
        hydraSvcFtpBtn = makeSqlOptionButton("FTP");
        addSqlOption(serviceRow1, hydraSvcSshBtn, 0);
        addSqlOption(serviceRow1, hydraSvcMysqlBtn, 8);
        addSqlOption(serviceRow1, hydraSvcFtpBtn, 8);

        LinearLayout serviceRow2 = new LinearLayout(this);
        serviceRow2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams serviceRow2Lp = matchWrapLp();
        serviceRow2Lp.topMargin = dp(8);
        inner.addView(serviceRow2, serviceRow2Lp);
        hydraSvcTelnetBtn = makeSqlOptionButton("Telnet");
        hydraSvcHttpBtn = makeSqlOptionButton("HTTP 基本认证");
        addSqlOption(serviceRow2, hydraSvcTelnetBtn, 0);
        addSqlOption(serviceRow2, hydraSvcHttpBtn, 8);

        hydraSvcSshBtn.setOnClickListener(v -> selectHydraService(0));
        hydraSvcMysqlBtn.setOnClickListener(v -> selectHydraService(1));
        hydraSvcFtpBtn.setOnClickListener(v -> selectHydraService(2));
        hydraSvcTelnetBtn.setOnClickListener(v -> selectHydraService(3));
        hydraSvcHttpBtn.setOnClickListener(v -> selectHydraService(4));

        TextView serviceHint = makeText("选择服务后会自动填入默认端口；HTTP 基本认证默认检测根路径。",
                11, C_MUTED, false, false);
        serviceHint.setLineSpacing(dp(3), 1.0f);
        LinearLayout.LayoutParams serviceHintLp = matchWrapLp();
        serviceHintLp.topMargin = dp(7);
        inner.addView(serviceHint, serviceHintLp);

        TextView dictLabel = makeText("密码字典（可选）", 13, C_TEXT, true, false);
        LinearLayout.LayoutParams dictLabelLp = matchWrapLp();
        dictLabelLp.topMargin = dp(16);
        inner.addView(dictLabel, dictLabelLp);

        hydraDictPickBtn = makeButton("选择自定义密码字典", 1);
        hydraDictPickBtn.setOnClickListener(v -> pickFile(REQ_PICK_HYDRA_DICT));
        LinearLayout.LayoutParams dictPickLp = matchWrapLp();
        dictPickLp.topMargin = dp(8);
        inner.addView(hydraDictPickBtn, dictPickLp);

        hydraDictNameView = makeText("当前字典：内置大字典（password.lst）", 12, C_MUTED, false, true);
        hydraDictNameView.setPadding(dp(12), dp(10), dp(12), dp(10));
        hydraDictNameView.setBackground(roundedFill(C_SURFACE_ALT, 12));
        LinearLayout.LayoutParams dictNameLp = matchWrapLp();
        dictNameLp.topMargin = dp(10);
        inner.addView(hydraDictNameView, dictNameLp);

        hydraDictResetBtn = makeButton("恢复使用内置字典", 2);
        hydraDictResetBtn.setVisibility(View.GONE);
        hydraDictResetBtn.setOnClickListener(v -> {
            if (hydraRunning) {
                return;
            }
            hydraDictPath = "";
            hydraDictNameView.setText("当前字典：内置大字典（password.lst）");
            hydraDictNameView.setTextColor(C_MUTED);
            hydraDictResetBtn.setVisibility(View.GONE);
        });
        inner.addView(hydraDictResetBtn, wrapLp());

        hydraStartBtn = makeButton("开始九头蛇检测", 0);
        hydraStartBtn.setOnClickListener(v -> startHydra());
        LinearLayout.LayoutParams startLp = matchWrapLp();
        startLp.topMargin = dp(12);
        inner.addView(hydraStartBtn, startLp);

        hydraStopBtn = makeButton("停止", 1);
        hydraStopBtn.setEnabled(false);
        hydraStopBtn.setAlpha(0.5f);
        hydraStopBtn.setOnClickListener(v -> stopHydra());
        LinearLayout.LayoutParams stopLp = matchWrapLp();
        stopLp.topMargin = dp(9);
        inner.addView(hydraStopBtn, stopLp);

        hydraProgress = new LinearProgressIndicator(this);
        hydraProgress.setIndeterminate(true);
        hydraProgress.setIndicatorColor(C_PRIMARY);
        hydraProgress.setTrackColor(C_PRIMARY_CONTAINER);
        hydraProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progLp = matchWrapLp();
        progLp.topMargin = dp(14);
        inner.addView(hydraProgress, progLp);

        hydraStatusView = makeText("等待开始", 12, C_MUTED, true, false);
        hydraStatusView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusLp = matchWrapLp();
        statusLp.topMargin = dp(10);
        inner.addView(hydraStatusView, statusLp);

        hydraSummaryView = makeText("", 13, C_ON_PRIMARY_CONTAINER, true, false);
        hydraSummaryView.setLineSpacing(dp(4), 1.0f);
        hydraSummaryView.setPadding(dp(13), dp(12), dp(13), dp(12));
        hydraSummaryView.setBackground(roundedFill(C_PRIMARY_CONTAINER, 14));
        hydraSummaryView.setTextIsSelectable(true);
        hydraSummaryView.setVisibility(View.GONE);
        LinearLayout.LayoutParams sumLp = matchWrapLp();
        sumLp.topMargin = dp(12);
        inner.addView(hydraSummaryView, sumLp);

        TextView outLabel = makeText("执行日志", 13, C_TEXT, true, false);
        LinearLayout.LayoutParams outLabelLp = matchWrapLp();
        outLabelLp.topMargin = dp(16);
        inner.addView(outLabel, outLabelLp);

        hydraOutputScroll = new ScrollView(this);
        hydraOutputScroll.setBackground(roundedFill(C_OUTPUT_BG, 12));
        hydraOutputScroll.setPadding(dp(12), dp(10), dp(12), dp(10));
        hydraOutputView = makeText("准备就绪。\n填写目标主机、端口和用户名，选择服务类型后点击「开始九头蛇检测」。",
                11, C_OUTPUT_TEXT, false, true);
        hydraOutputView.setLineSpacing(dp(3), 1.0f);
        hydraOutputView.setTextIsSelectable(true);
        hydraOutputScroll.addView(hydraOutputView);
        LinearLayout.LayoutParams outLp = matchWrapLp();
        outLp.topMargin = dp(8);
        inner.addView(hydraOutputScroll, outLp);
        hydraOutputScroll.getLayoutParams().height = dp(270);

        refreshHydraServices();
        page.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return page;
    }

    private void selectHydraService(int service) {
        if (hydraRunning) {
            return;
        }
        hydraService = service;
        hydraPortInput.setText(String.valueOf(hydraDefaultPort(service)));
        hydraPortLayout.setError(null);
        refreshHydraServices();
    }

    private void refreshHydraServices() {
        applySqlOptionStyle(hydraSvcSshBtn, hydraService == 0);
        applySqlOptionStyle(hydraSvcMysqlBtn, hydraService == 1);
        applySqlOptionStyle(hydraSvcFtpBtn, hydraService == 2);
        applySqlOptionStyle(hydraSvcTelnetBtn, hydraService == 3);
        applySqlOptionStyle(hydraSvcHttpBtn, hydraService == 4);
    }

    private void setHydraRunningUi(boolean running) {
        hydraRunning = running;
        hydraHostInput.setEnabled(!running);
        hydraPortInput.setEnabled(!running);
        hydraUserInput.setEnabled(!running);
        hydraSvcSshBtn.setEnabled(!running);
        hydraSvcMysqlBtn.setEnabled(!running);
        hydraSvcFtpBtn.setEnabled(!running);
        hydraSvcTelnetBtn.setEnabled(!running);
        hydraSvcHttpBtn.setEnabled(!running);
        float optionAlpha = running ? 0.45f : 1f;
        hydraSvcSshBtn.setAlpha(optionAlpha);
        hydraSvcMysqlBtn.setAlpha(optionAlpha);
        hydraSvcFtpBtn.setAlpha(optionAlpha);
        hydraSvcTelnetBtn.setAlpha(optionAlpha);
        hydraSvcHttpBtn.setAlpha(optionAlpha);
        hydraDictPickBtn.setEnabled(!running);
        hydraDictPickBtn.setAlpha(running ? 0.5f : 1f);
        hydraDictResetBtn.setEnabled(!running);
        hydraDictResetBtn.setAlpha(running ? 0.5f : 1f);
        hydraStartBtn.setEnabled(!running);
        hydraStartBtn.setAlpha(running ? 0.5f : 1f);
        hydraStopBtn.setEnabled(running);
        hydraStopBtn.setAlpha(running ? 1f : 0.5f);
    }

    private void startHydra() {
        if (hydraRunning || importing) {
            return;
        }
        String host = hydraHostInput.getText() == null ? "" : hydraHostInput.getText().toString().trim();
        if (host.isEmpty()) {
            hydraHostLayout.setError("请输入目标主机");
            return;
        }
        if (!host.matches("^[A-Za-z0-9._:\\[\\]-]+$")) {
            hydraHostLayout.setError("主机格式不正确，只支持 IP 或域名");
            return;
        }
        hydraHostLayout.setError(null);

        String portStr = hydraPortInput.getText() == null ? "" : hydraPortInput.getText().toString().trim();
        int port;
        if (portStr.isEmpty()) {
            port = hydraDefaultPort(hydraService);
        } else {
            try {
                port = Integer.parseInt(portStr);
            } catch (Throwable t) {
                hydraPortLayout.setError("端口必须是 1–65535 的数字");
                return;
            }
            if (port < 1 || port > 65535) {
                hydraPortLayout.setError("端口必须是 1–65535 的数字");
                return;
            }
        }
        hydraPortLayout.setError(null);
        hydraPortInput.setText(String.valueOf(port));

        String user = hydraUserInput.getText() == null ? "" : hydraUserInput.getText().toString().trim();
        if (user.isEmpty()) {
            hydraUserLayout.setError("请输入用户名");
            return;
        }
        if (user.matches(".*\\s.*") || user.contains(":")) {
            hydraUserLayout.setError("用户名不能包含空白字符或冒号");
            return;
        }
        hydraUserLayout.setError(null);
        if (!ensureRuntimeAndPermission()) {
            return;
        }
        hideKeyboard();

        String dict = TextUtils.isEmpty(hydraDictPath)
                ? ToolEngine.PREFIX + "/share/john/password.lst" : hydraDictPath;
        String serviceName = hydraServiceName(hydraService);
        StringBuilder args = new StringBuilder();
        args.append(" -l ").append(ToolEngine.shellQuote(user));
        args.append(" -P ").append(ToolEngine.shellQuote(dict));
        args.append(" -s ").append(port);
        args.append(" -t 4 -f -I -V ");
        args.append(ToolEngine.shellQuote(host));
        args.append(" ").append(serviceName);
        if ("http-get".equals(serviceName)) {
            args.append(" /");
        }

        hydraFound = false;
        hydraFoundHost = "";
        hydraFoundLogin = "";
        hydraFoundPassword = "";
        hydraPendingLine.setLength(0);
        hydraOutputBuffer.setLength(0);
        hydraOutputBuffer.append("$ 目标：").append(host).append(":").append(port)
                .append("  ·  服务：").append(hydraServiceDisplay(hydraService)).append("\n");
        hydraOutputBuffer.append("$ 用户名：").append(user).append("\n");
        hydraOutputBuffer.append("$ 字典：").append(TextUtils.isEmpty(hydraDictPath) ? "内置大字典（password.lst）" : hydraDictNameView.getText()).append("\n\n");
        hydraOutputView.setText(hydraOutputBuffer);
        hydraSummaryView.setVisibility(View.GONE);
        hydraSummaryView.setText("");
        hydraStatusView.setTextColor(C_WARN);
        hydraStatusView.setText("正在启动 Hydra…");
        hydraProgress.setVisibility(View.VISIBLE);
        setHydraRunningUi(true);
        refreshHydraServices();
        hydraStartedAt = System.currentTimeMillis();
        ui.removeCallbacks(elapsedTicker);
        ui.postDelayed(elapsedTicker, 1000);

        String script = ToolEngine.buildScript("hydra", args.toString());
        hydraSession = ToolEngine.start(script, new ToolEngine.OutputCallback() {
            @Override
            public void onOutput(String chunk) {
                ui.post(() -> {
                    if (!hydraRunning) {
                        return;
                    }
                    String clean = sanitize(chunk);
                    processHydraOutput(clean);
                    appendToOutput(hydraOutputBuffer, hydraOutputView, hydraOutputScroll, clean);
                });
            }

            @Override
            public void onFinished(int exitCode, boolean stopped) {
                ui.post(() -> finishHydra(exitCode, stopped));
            }
        });
    }

    private void stopHydra() {
        if (hydraSession != null) {
            hydraStopBtn.setEnabled(false);
            hydraStopBtn.setAlpha(0.5f);
            hydraStatusView.setText("正在停止…");
            hydraSession.stop();
        }
    }

    private void stopHydraByButtonOrLock(String message) {
        if (hydraSession != null) {
            hydraSession.stop();
        }
        hydraRunning = false;
        hydraSession = null;
        hydraStartedAt = 0;
        hydraProgress.setVisibility(View.GONE);
        setHydraRunningUi(false);
        refreshHydraServices();
        hydraStatusView.setTextColor(C_WARN);
        hydraStatusView.setText(message);
    }

    private void processHydraOutput(String clean) {
        hydraPendingLine.append(clean);
        int idx;
        while ((idx = hydraPendingLine.indexOf("\n")) >= 0) {
            String line = hydraPendingLine.substring(0, idx).trim();
            hydraPendingLine.delete(0, idx + 1);
            handleHydraLine(line);
        }
    }

    private void handleHydraLine(String line) {
        if (line == null || line.isEmpty()) {
            return;
        }
        if (line.contains("password:") && line.contains("login:") && line.contains("host:")) {
            int hi = line.indexOf("host:");
            int li = line.indexOf("login:");
            int pi = line.indexOf("password:");
            if (hi >= 0 && li > hi && pi > li) {
                String host = line.substring(hi + 5, li).trim();
                String login = line.substring(li + 6, pi).trim();
                String password = line.substring(pi + 9).trim();
                if (!password.isEmpty()) {
                    hydraFound = true;
                    hydraFoundHost = host;
                    hydraFoundLogin = login;
                    hydraFoundPassword = password;
                }
            }
        }
    }

    private void finishHydra(int exitCode, boolean stopped) {
        if (!hydraRunning) {
            return;
        }
        if (hydraPendingLine.length() > 0) {
            handleHydraLine(hydraPendingLine.toString().trim());
            hydraPendingLine.setLength(0);
        }
        hydraRunning = false;
        hydraSession = null;
        long elapsedMs = hydraStartedAt > 0 ? System.currentTimeMillis() - hydraStartedAt : 0;
        hydraStartedAt = 0;
        ui.removeCallbacks(elapsedTicker);
        hydraProgress.setVisibility(View.GONE);
        setHydraRunningUi(false);
        refreshHydraServices();
        hydraSummaryView.setVisibility(View.VISIBLE);

        if (exitCode == -2 && !hydraFound) {
            hydraStatusView.setTextColor(C_RED);
            hydraStatusView.setText("Shizuku 服务未连接");
            hydraSummaryView.setBackground(roundedFill(C_RED_CONTAINER, 14));
            hydraSummaryView.setTextColor(C_RED);
            hydraSummaryView.setText("Shizuku 服务未连接\n请返回功能中心重新连接 Shizuku 后再试。");
            return;
        }
        if (hydraFound) {
            hydraStatusView.setTextColor(C_PRIMARY_DARK);
            hydraStatusView.setText("检测完成 · 已找到有效凭据 · 用时 "
                    + String.format(Locale.US, "%.1f", elapsedMs / 1000.0) + " 秒");
            hydraSummaryView.setBackground(roundedFill(C_RED_CONTAINER, 14));
            hydraSummaryView.setTextColor(C_RED);
            hydraSummaryView.setText("已找到有效登录凭据\n主机：" + hydraFoundHost
                    + "\n用户名：" + hydraFoundLogin
                    + "\n密码：" + hydraFoundPassword);
            appendToOutput(hydraOutputBuffer, hydraOutputView, hydraOutputScroll,
                    "\n[检测结束 · 已找到有效凭据，退出码 " + exitCode + "]\n");
            return;
        }
        if (stopped) {
            hydraStatusView.setTextColor(C_WARN);
            hydraStatusView.setText("已停止");
            hydraSummaryView.setBackground(roundedFill(C_WARN_CONTAINER, 14));
            hydraSummaryView.setTextColor(C_WARN);
            hydraSummaryView.setText("任务已停止\n当前弱口令审计已被手动终止，结果可能不完整。");
            appendToOutput(hydraOutputBuffer, hydraOutputView, hydraOutputScroll, "\n[任务已停止]\n");
            return;
        }
        hydraStatusView.setTextColor(C_MUTED);
        hydraStatusView.setText("检测完成 · 用时 " + String.format(Locale.US, "%.1f", elapsedMs / 1000.0) + " 秒");
        hydraSummaryView.setBackground(roundedFill(C_BLUE_CONTAINER, 14));
        hydraSummaryView.setTextColor(C_BLUE);
        hydraSummaryView.setText("未找到有效凭据\n当前字典中未匹配到可用的用户名密码组合。\n可尝试选择更大的自定义密码字典后重试。");
        appendToOutput(hydraOutputBuffer, hydraOutputView, hydraOutputScroll,
                "\n[Hydra 执行结束，退出码 " + exitCode + "]\n");
    }

    // ---------------------------------------------------------------------------------------------
    // Shared helpers
    // ---------------------------------------------------------------------------------------------

    private boolean ensureRuntimeAndPermission() {
        if (!ToolEngine.isBinderAlive() || !hasShizukuPermission()) {
            refreshGate(false);
            return false;
        }
        if (!runtimeReady) {
            refreshGate(false);
            return false;
        }
        return true;
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
            }
            focus.clearFocus();
        }
    }

    private String sanitize(String chunk) {
        if (chunk == null) {
            return "";
        }
        String text = ANSI_PATTERN.matcher(chunk).replaceAll("");
        text = text.replace("\r\n", "\n").replace('\r', '\n');
        return text;
    }

    private void appendToOutput(StringBuilder buffer, TextView view, ScrollView scroll, String chunk) {
        if (chunk == null || chunk.isEmpty()) {
            return;
        }
        buffer.append(chunk);
        if (buffer.length() > MAX_OUTPUT_CHARS) {
            buffer.delete(0, buffer.length() - MAX_OUTPUT_KEEP);
        }
        view.setText(buffer);
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams wrapLp() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams matchWrapLp() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private TextView makeText(String text, float sp, int color, boolean bold, boolean mono) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        if (mono) {
            tv.setTypeface(Typeface.create("monospace", bold ? Typeface.BOLD : Typeface.NORMAL));
        } else {
            tv.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        }
        return tv;
    }

    private MaterialButton makeButton(String label, int type) {
        MaterialButton button = new MaterialButton(this);
        button.setAllCaps(false);
        button.setText(label);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setCornerRadius(dp(14));
        button.setPadding(dp(14), dp(10), dp(14), dp(10));
        if (type == 0) {
            button.setBackgroundTintList(ColorStateList.valueOf(C_PRIMARY));
            button.setTextColor(C_WHITE);
        } else if (type == 1) {
            button.setBackgroundTintList(ColorStateList.valueOf(C_SURFACE_ALT));
            button.setTextColor(C_TEXT);
            button.setStrokeColor(ColorStateList.valueOf(C_BORDER));
            button.setStrokeWidth(dp(1));
        } else {
            button.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
            button.setTextColor(C_PRIMARY_DARK);
            button.setElevation(0f);
        }
        return button;
    }

    private MaterialCardView baseCard() {
        MaterialCardView card = new MaterialCardView(this);
        card.setCardBackgroundColor(C_SURFACE);
        card.setRadius(dp(20));
        card.setCardElevation(0f);
        card.setStrokeColor(C_BORDER);
        card.setStrokeWidth(dp(1));
        card.setUseCompatPadding(false);
        return card;
    }

    private GradientDrawable roundedFill(int color, float radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    private GradientDrawable circle(int color) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(color);
        return gd;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private static String safeMessage(Throwable t) {
        String message = t.getMessage();
        return TextUtils.isEmpty(message) ? t.getClass().getSimpleName() : message;
    }
}
