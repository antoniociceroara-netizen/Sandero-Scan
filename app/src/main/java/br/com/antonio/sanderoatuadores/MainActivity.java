package br.com.antonio.sanderoatuadores;

import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.text.InputType;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.inputmethod.EditorInfo;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Conexão, modelo 3D, testes de atuadores e sensores. */
public final class MainActivity extends Activity {
    private static final int REQ_BT_CONNECT = 41;
    private static final int REQ_NOTIFICATIONS = 42;
    private static final String LOCAL_MODEL_URL =
            "https://sandero.local/model3d/index.html";

    private static final int BG = ActuatorVisualView.BG;
    private static final int CARD = Color.rgb(21, 29, 41);
    private static final int CARD_BORDER = Color.rgb(45, 60, 82);
    private static final int TEXT = ActuatorVisualView.TEXT;
    private static final int MUTED = ActuatorVisualView.MUTED;
    private static final int ACCENT = ActuatorVisualView.ACCENT;
    private static final int AMBER = ActuatorVisualView.AMBER;
    private static final int GREEN = ActuatorVisualView.GREEN;
    private static final int RED = ActuatorVisualView.RED;

    private final Handler ui = new Handler(Looper.getMainLooper());
    // Fila, log e socket sobrevivem a tela: sair do aplicativo
    // nao desconecta o adaptador.
    private final ExecutorService io = BackgroundConnectionService.io();
    private final AsyncLogBuffer logBuffer =
            BackgroundConnectionService.logBuffer();
    private boolean logRefreshScheduled;
    private final Runnable logRefreshRunnable = () -> {
        logRefreshScheduled = false;
        refreshTerminalLog();
    };
    private boolean csvBusy;
    private final Map<Integer, Double> lastValues = new HashMap<>();
    private final Map<String, String> lastV42Values = new HashMap<>();
    private final List<DataSnapshot> sensorSamples = new ArrayList<>();
    private final List<Map<String, String>> sensorV42Samples =
            new ArrayList<>();
    private final Map<String, TextView> sensorValues = new HashMap<>();
    private final Map<String, LinearLayout> sensorCards = new HashMap<>();
    private final Map<String, TextView> sensorSelectionLabels =
            new HashMap<>();
    private final Map<String, ChartView> sensorChartViews =
            new HashMap<>();
    private final Map<String, TextView> sensorChartStats =
            new HashMap<>();
    // Contexto RPM/tensao/temperatura nos cartoes existentes de
    // ajuste de combustivel (0106/0107); sem reorganizar a tela.
    private final java.util.List<TextView> fuelTrimContextViews =
            new ArrayList<>();
    private String selectedSensorKey = "OBD2:12";
    private DdtDefinition definition =
            DdtDefinition.builtInSandero2009V42();
    private EmbeddedDefinitions embeddedDefinitions;
    private String embeddedDefinitionsError = "";

    private Elm327Client elm;
    private AppUpdater updater;
    private boolean updateBusy;
    private BluetoothDevice selectedDevice;
    private boolean manualDeviceSelection;
    private boolean reopenChooserAfterPermission;
    private boolean reopenChooserOnResume;
    private String lastBondedError = "";
    private volatile boolean liveRunning;
    private volatile boolean liveWanted;
    private int liveCycle;
    private volatile boolean busy;
    private String connectorVoltage = "";
    private DdtDefinition.RealTest selectedTest =
            DdtDefinition.RealTest.THROTTLE;

    private TextView statusView;
    private TextView deviceView;
    private TextView testStatusView;
    private TextView sensorStatusView;
    private Button liveButton;
    private Button connectButton;
    private Button chooseButton;
    private Button disconnectButton;
    private Button diagnosticButton;
    private Button faultsButton;
    private Button clearFaultsButton;
    private TextView faultsView;
    private TextView flowView;
    private Button actuatorsTab;
    private Button sensorsTab;
    private ChartView chartView;
    private TextView chartStatsView;
    private Button chartSensorButton;
    private boolean chartV42;
    private int chartPid = 0x0C;
    private String chartDid = "";
    private Button motorTab;
    private Button uchTab;
    private Button panelTab;
    private Button mileageTab;
    private Button terminalTab;
    private LinearLayout motorSection;
    private LinearLayout terminalSection;
    private EditText terminalInput;
    private TextView terminalLogView;
    private TextView terminalStatusView;
    private TextView terminalConnectionStatusView;
    private int currentModule;
    private int currentSection;
    private ScrollView terminalScroll;
    // Leitura do log: ao tocar, a exibicao congela (novas linhas
    // ficam pendentes) e so retoma quando o senhor volta ao fim.
    private boolean terminalLogPaused;
    private boolean terminalLogTouching;
    private StringBuilder terminalLogPendingReset;
    private final StringBuilder terminalLogPendingAppend =
            new StringBuilder();
    private Button terminalSendButton;
    private LinearLayout uchSection;
    private LinearLayout panelSection;
    private LinearLayout mileageSection;
    private LinearLayout mileageHistory;
    private TextView mileageSummaryView;
    private double mileageInitialKm;
    private final List<MileageLog.Record> mileageRecords =
            new ArrayList<>();
    private TextView uchStatusView;
    private TextView uchStandardStatusView;
    private LinearLayout uchStandardList;
    private Elm327Client.UchSnapshot lastUchSnapshot;
    private final Map<String, Boolean> uchStandardSelection =
            new HashMap<>();
    private TextView uchActuatorStatusView;
    private UchCatalog.Actuator selectedUchActuator =
            UchCatalog.Actuator.LOCK;
    private final Map<DdtDefinition.RealTest, List<LinearLayout>>
            actuatorCards = new HashMap<>();
    private final Map<DdtDefinition.RealTest, List<TextView>>
            actuatorSelectionLabels = new HashMap<>();
    private final Map<DdtDefinition.RealTest, List<Button>>
            actuatorQuickButtons = new HashMap<>();
    private final Map<Integer, List<Button>> cylinderQuickButtons =
            new HashMap<>();
    private final List<GroupActionButton> groupActionButtons =
            new ArrayList<>();

    private static final class GroupActionButton {
        final DdtDefinition.RealTest[] tests;
        final boolean cylinders;
        final Button button;

        GroupActionButton(DdtDefinition.RealTest[] tests,
                          boolean cylinders, Button button) {
            this.tests = tests;
            this.cylinders = cylinders;
            this.button = button;
        }
    }
    private final Map<Integer, LinearLayout> cylinderCards =
            new HashMap<>();
    private final Map<Integer, TextView> cylinderSelectionLabels =
            new HashMap<>();
    private DdtDefinition.RealTest testingTest;
    private int testingCylinder;
    private DdtDefinition.RealTest resultTest;
    private boolean resultConfirmed;
    private boolean pulseOn;
    private final Runnable pulseRunnable = new Runnable() {
        @Override public void run() {
            if (testingTest == null) return;
            pulseOn = !pulseOn;
            if (modelMarkerView != null) {
                modelMarkerView.setPulse(pulseOn);
            }
            refreshActuatorSelection();
            ui.postDelayed(this, 350);
        }
    };
    private final Map<UchCatalog.Actuator, LinearLayout>
            uchActuatorCards = new HashMap<>();
    private final Map<UchCatalog.Actuator, TextView>
            uchActuatorSelectionLabels = new HashMap<>();
    private final Map<String, TextView> uchConfigValues = new HashMap<>();
    private final Map<String, Boolean> uchConfigState = new HashMap<>();
    private final Map<String, TextView> uchParameterValues = new HashMap<>();
    private final Map<String, Integer> uchParameterState = new HashMap<>();
    private final Map<String, TextView> uchStateValues = new HashMap<>();
    private final Map<String, TextView> uchFaultValues = new HashMap<>();
    private boolean uchRead;
    private volatile boolean motorIdentified;
    private volatile boolean skipV42;
    private volatile java.util.Set<Integer> supportedPids;
    private final Map<DdtDefinition.RealTest, List<Button>>
            actuatorTestButtons = new HashMap<>();
    private final Map<Integer, List<Button>> cylinderTestButtons =
            new HashMap<>();
    private final Map<UchCatalog.Actuator, Button> uchTestButtons =
            new HashMap<>();
    private LinearLayout actuatorsSection;
    private LinearLayout sensorsSection;
    private final List<View> compactHiddenViews = new ArrayList<>();
    private FrameLayout modelFrame;
    private Car3DView car3d;
    private ImageView modelPosterView;
    private TextView modelLoadingView;
    private boolean modelMarkerVisible;
    private int localModelRetries;
    private WebView localModelView;
    private TextView modelOverlayView;
    private ModelMarkerView modelMarkerView;
    private Button modelRecenterButton;
    private boolean localModelLoaded;
    private boolean localModelFailed;
    private int modelReadyAttempts;
    private String modelMarkerKey = "THROTTLE";
    private String modelOverlayLabel = "Borboleta";
    private Car3DView.VisualState modelVisualState =
            Car3DView.VisualState.SELECTED;
    private final Runnable modelReadyCheck = this::checkModelReady;

    private void checkModelReady() {
        if (localModelView == null || localModelLoaded) return;
        localModelView.evaluateJavascript(
                "window.modelReady && window.modelReady()",
                value -> {
                    if ("true".equals(value)) {
                        showLocalModel();
                    } else if (++modelReadyAttempts < 80) {
                        ui.postDelayed(modelReadyCheck, 500);
                    } else {
                        showFallbackModel();
                    }
                });
    }

    private final class LocalModelBridge {
        @JavascriptInterface
        public void markerPosition(double x, double y, boolean visible) {
            ui.post(() -> {
                if (modelMarkerView != null) {
                    modelMarkerView.setProjectedPosition((float) x, (float) y, visible);
                }
            });
        }

        @JavascriptInterface
        public void localReady() {
            ui.post(MainActivity.this::showLocalModel);
        }

        @JavascriptInterface
        public void localError(String message) {
            ui.post(() -> {
                if (localModelLoaded) return;
                appendLog("Modelo 3D local falhou: " + message);
                showFallbackModel();
            });
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        elm = BackgroundConnectionService.elm(this::appendLog);
        liveWanted = BackgroundConnectionService.liveWanted();
        updater = new AppUpdater(this);
        try {
            embeddedDefinitions = EmbeddedDefinitions.load(
                    path -> getAssets().open(path));
            definition = embeddedDefinitions.motorDefinition;
        } catch (Exception e) {
            embeddedDefinitionsError = String.valueOf(e.getMessage());
        }
        setContentView(buildHome());
        if (elm.isConnected()) {
            setStatus("Conectado");
            if (flowView != null) {
                flowView.setText("Conexão mantida em segundo plano");
            }
        }
        updateActuatorAvailability();
        refreshSelectedDevice();
        appendLog("Aplicativo iniciado.");
        if (embeddedDefinitions != null) {
            for (String line : embeddedDefinitions.logLines()) {
                appendLog(line);
            }
        } else {
            appendLog("Definicoes DDT incorporadas invalidas: "
                    + embeddedDefinitionsError);
        }
        appendLog("Atuadores nao comprovados no carro ate "
                + "identificacao 6180 compativel do modulo.");
        if (elm.isConnected()) {
            appendLog("Conexão mantida em segundo plano.");
        }
        if (updater.autoCheckDue()) checkForUpdate(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (elm != null) {
            elm.setLogger(this::appendLog);
            String shown = statusView == null ? ""
                    : String.valueOf(statusView.getText());
            if (elm.isConnected() && "Desconectado".equals(shown)) {
                setStatus("Conectado");
            } else if (!elm.isConnected() && !busy
                    && "Conectado".equals(shown)) {
                liveWanted = false;
                BackgroundConnectionService.setLiveWanted(false);
                setStatus("Desconectado");
            }
        }
        if (localModelView != null) localModelView.onResume();
        if (reopenChooserOnResume) {
            reopenChooserOnResume = false;
            ui.post(this::chooseDevice);
        }
        // Chama atualização também ao voltar ao aplicativo
        // (limite curto de 5 min, não mais 12 h).
        if (updater != null && updater.autoCheckDue()) {
            checkForUpdate(false);
        }
        if (liveWanted && elm != null && elm.isConnected()) {
            startLive();
        }
    }

    @Override
    protected void onStop() {
        if (localModelView != null) localModelView.onPause();
        BackgroundConnectionService.setLiveWanted(liveWanted);
        if (liveRunning) {
            liveRunning = false;
            io.execute(() -> elm.restoreSafeTiming());
            updateLiveButton();
        }
        if (elm != null && elm.isConnected()) {
            appendLog("Conexão mantida em segundo plano.");
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        // Fechar a tela nao fecha o socket nem a fila compartilhada.
        BackgroundConnectionService.setLiveWanted(liveWanted);
        liveRunning = false;
        testingTest = null;
        ui.removeCallbacks(pulseRunnable);
        ui.removeCallbacks(modelReadyCheck);
        ui.removeCallbacks(logRefreshRunnable);
        if (localModelView != null) {
            localModelView.stopLoading();
            localModelView.destroy();
            localModelView = null;
        }
        super.onDestroy();
    }

    private View buildHome() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        LinearLayout root = column();
        root.setPadding(dp(16), dp(16), dp(16), dp(28));
        scroll.addView(root);

        loadMileage();
        LinearLayout headerRow = row();
        headerRow.setGravity(Gravity.TOP);
        View title = text("Sandero Scan", 30, TEXT, true);
        headerRow.addView(title, weight());
        root.addView(headerRow);
        View subtitle = text("Perfil Renault • Sandero 2009/10 D4D V42 • "
                + updater.currentVersionName(), 15, MUTED, false);
        View warning = text("Atuadores: não comprovado no carro até identificar o módulo (6180)", 13, AMBER, true);
        View headerSpacer = spacer(14);
        View connectionCard = buildConnectionCard();
        View connectionSpacer = spacer(14);
        root.addView(subtitle);
        root.addView(warning);
        root.addView(headerSpacer);
        root.addView(connectionCard);
        root.addView(connectionSpacer);
        compactHiddenViews.add(headerRow);
        compactHiddenViews.add(subtitle);
        compactHiddenViews.add(warning);
        compactHiddenViews.add(headerSpacer);
        compactHiddenViews.add(connectionCard);
        compactHiddenViews.add(connectionSpacer);

        LinearLayout modules = row();
        motorTab = primaryButton("Motor", v -> showModule(0));
        uchTab = ghostButton("UCH", v -> showModule(1));
        panelTab = ghostButton("Painel", v -> showModule(2));
        mileageTab = ghostButton("Km", v -> showModule(3));
        terminalTab = ghostButton("Terminal", v -> showModule(4));
        for (Button tab : new Button[]{motorTab, uchTab, panelTab,
                mileageTab, terminalTab}) {
            tab.setTextSize(13);
            tab.setPadding(dp(4), dp(8), dp(4), dp(8));
        }
        modules.addView(motorTab, weight());
        modules.addView(spacerW(6));
        modules.addView(uchTab, weight());
        modules.addView(spacerW(6));
        modules.addView(panelTab, weight());
        modules.addView(spacerW(6));
        modules.addView(mileageTab, weight());
        modules.addView(spacerW(6));
        modules.addView(terminalTab, weight());
        root.addView(modules);

        motorSection = column();
        LinearLayout tabs = row();
        sensorsTab = primaryButton("Dados ao vivo", v -> showSection(0));
        actuatorsTab = ghostButton("Atuadores", v -> showSection(1));
        for (Button tab : new Button[]{sensorsTab, actuatorsTab}) {
            tab.setTextSize(13);
            tab.setPadding(dp(4), dp(8), dp(4), dp(8));
        }
        tabs.addView(sensorsTab, weight());
        tabs.addView(spacerW(8));
        tabs.addView(actuatorsTab, weight());
        motorSection.addView(tabs);
        motorSection.addView(spacer(8));

        LinearLayout modelColumn = column();
        modelFrame = new FrameLayout(this);
        modelFrame.setBackground(rounded(Color.rgb(15, 23, 36),
                dp(16), CARD_BORDER));
        modelFrame.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(300)));
        car3d = new Car3DView(this);
        car3d.setContentDescription("Modelo 3D");
        car3d.setSelectedTest(selectedTest);
        // Canvas azul antigo nunca aparece: so guarda estado interno.
        car3d.setVisibility(View.GONE);
        modelFrame.addView(car3d, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        modelPosterView = new ImageView(this);
        modelPosterView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        modelPosterView.setClickable(false);
        modelPosterView.setFocusable(false);
        modelPosterView.setContentDescription("Modelo 3D");
        try (InputStream poster = getAssets().open(
                "model3d/poster.png")) {
            modelPosterView.setImageBitmap(
                    BitmapFactory.decodeStream(poster));
        } catch (IOException ignored) {
        }
        modelFrame.addView(modelPosterView,
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
        modelLoadingView = text("Carregando modelo 3D…", 13,
                Color.WHITE, true);
        modelLoadingView.setClickable(false);
        modelLoadingView.setFocusable(false);
        modelLoadingView.setPadding(dp(10), dp(6), dp(10), dp(6));
        modelLoadingView.setBackground(rounded(
                Color.argb(200, 8, 47, 73), dp(12), ACCENT, 1));
        FrameLayout.LayoutParams loadingParams =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        loadingParams.setMargins(dp(10), dp(10), dp(10), dp(10));
        modelFrame.addView(modelLoadingView, loadingParams);
        localModelView = buildModelView();
        modelFrame.addView(localModelView,
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
        modelOverlayView = text("● Borboleta", 13, Color.WHITE, true);
        modelOverlayView.setClickable(false);
        modelOverlayView.setFocusable(false);
        modelOverlayView.setPadding(dp(10), dp(6), dp(10), dp(6));
        modelOverlayView.setBackground(rounded(
                Color.argb(210, 8, 47, 73), dp(12), ACCENT, 2));
        FrameLayout.LayoutParams overlayParams =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP | Gravity.START);
        overlayParams.setMargins(dp(10), dp(10), dp(10), dp(10));
        modelFrame.addView(modelOverlayView, overlayParams);
        modelOverlayView.setVisibility(View.GONE);
        modelMarkerView = new ModelMarkerView(this);
        modelMarkerView.setVisibility(View.GONE);
        modelMarkerView.setClickable(false);
        modelMarkerView.setFocusable(false);
        modelFrame.addView(modelMarkerView,
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
        modelColumn.addView(modelFrame);
        modelRecenterButton = ghostButton("Recentrar",
                v -> recenterModel());
        modelRecenterButton.setMinHeight(dp(44));
        modelRecenterButton.setTextSize(13);
        FrameLayout.LayoutParams recenterParams =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP | Gravity.END);
        recenterParams.setMargins(dp(10), dp(10), dp(10), dp(10));
        modelFrame.addView(modelRecenterButton, recenterParams);
        bringModelLayersToFront();
        loadModel();
        motorSection.addView(modelColumn);
        motorSection.addView(spacer(8));

        actuatorsSection = buildActuatorsSection();
        sensorsSection = buildSensorsSection();
        motorSection.addView(actuatorsSection);
        motorSection.addView(sensorsSection);
        root.addView(motorSection);

        uchSection = buildUchSection();
        panelSection = buildPanelSection();
        mileageSection = buildMileageSection();
        terminalSection = buildTerminalSection();
        root.addView(uchSection);
        root.addView(panelSection);
        root.addView(mileageSection);
        root.addView(terminalSection);
        showSection(0);
        showModule(0);
        return scroll;
    }


    private WebView buildModelView() {
        WebView view = new WebView(this);
        view.setVisibility(View.VISIBLE);
        view.setBackgroundColor(Color.TRANSPARENT);
        view.setContentDescription(
                "Modelo 3D • arrastar gira • pinça amplia");
        view.setOnTouchListener((v, event) -> {
            if (v.getParent() != null) {
                int action = event.getActionMasked();
                v.getParent().requestDisallowInterceptTouchEvent(
                        action != MotionEvent.ACTION_UP
                                && action != MotionEvent.ACTION_CANCEL);
            }
            return false;
        });
        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(false);
        // Sem overview/wide viewport: layout na largura real do
        // aparelho, canvas em resolucao cheia e toque sem escala.
        settings.setLoadWithOverviewMode(false);
        settings.setUseWideViewPort(false);
        view.setInitialScale(100);
        settings.setBuiltInZoomControls(false);
        settings.setTextZoom(100);
        view.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        settings.setDisplayZoomControls(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(
                WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settings.setSafeBrowsingEnabled(true);
        }
        view.addJavascriptInterface(
                new LocalModelBridge(), "AndroidLocalModel");
        view.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage message) {
                if (message.messageLevel()
                        == ConsoleMessage.MessageLevel.ERROR) {
                    appendLog("Modelo 3D: " + message.message());
                }
                return true;
            }
        });
        view.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(
                    WebView webView, WebResourceRequest request) {
                String host = request.getUrl().getHost();
                String path = request.getUrl().getPath();
                if ("sandero.local".equals(host)
                        && path != null
                        && path.startsWith("/model3d/")) {
                    String asset = path.substring(1);
                    String mime = asset.endsWith(".glb")
                            ? "model/gltf-binary" : "text/html";
                    try {
                        InputStream input = getAssets().open(asset);
                        Map<String, String> headers = new HashMap<>();
                        headers.put("Cache-Control", "no-store");
                        headers.put("Access-Control-Allow-Origin", "*");
                        return new WebResourceResponse(mime,
                                asset.endsWith(".glb") ? null : "UTF-8",
                                200, "OK", headers, input);
                    } catch (IOException e) {
                        return new WebResourceResponse("text/plain",
                                "UTF-8", new ByteArrayInputStream(
                                        new byte[0]));
                    }
                }
                return new WebResourceResponse("text/plain", "UTF-8",
                        new ByteArrayInputStream(new byte[0]));
            }

            @Override
            public boolean shouldOverrideUrlLoading(
                    WebView webView, WebResourceRequest request) {
                String host = request.getUrl().getHost();
                return !"sandero.local".equals(host);
            }

            @Override
            public void onPageFinished(WebView webView, String url) {
                modelReadyAttempts = 0;
                ui.removeCallbacks(modelReadyCheck);
        ui.removeCallbacks(logRefreshRunnable);
                ui.postDelayed(modelReadyCheck, 300);
            }

            @Override
            public void onReceivedError(WebView webView,
                    WebResourceRequest request, WebResourceError error) {
                if (!request.isForMainFrame()) return;
                if (!localModelLoaded) showFallbackModel();
            }

            @Override
            public void onReceivedHttpError(WebView webView,
                    WebResourceRequest request,
                    WebResourceResponse response) {
                if (!request.isForMainFrame()
                        || response.getStatusCode() < 400) return;
                if (!localModelLoaded) showFallbackModel();
            }
        });
        return view;
    }




    /** Somente GLB local: sem embed, sem rede, sem segunda WebView. */
    private void loadModel() {
        loadLocalModel();
    }


    private void loadLocalModel() {
        localModelLoaded = false;
        localModelFailed = false;
        if (localModelView == null) {
            showFallbackModel();
            return;
        }
        if (car3d != null) car3d.setVisibility(View.GONE);
        if (modelPosterView != null) {
            modelPosterView.setVisibility(View.VISIBLE);
        }
        if (modelLoadingView != null) {
            modelLoadingView.setVisibility(View.VISIBLE);
            modelLoadingView.setText("Carregando modelo 3D…");
        }
        // Visivel desde o inicio: WebView invisivel pode pausar
        // JavaScript/WebGL no aparelho e nunca sinalizar pronto.
        localModelView.animate().cancel();
        localModelView.setAlpha(0f); // poster/Carregando na frente, sem erro falso
        localModelView.setVisibility(View.VISIBLE);
        localModelView.setClickable(true);
        bringModelLayersToFront();
        updateModelStatusLabel();
        localModelView.loadUrl(LOCAL_MODEL_URL);
    }



    private void bringModelLayersToFront() {
        // Camada unica local recebe arrastar/pinca.
        if (localModelView != null) {
            boolean localFront = !localModelFailed;
            localModelView.setClickable(localFront);
            if (localFront) localModelView.bringToFront();
        }
        if (modelMarkerView != null) modelMarkerView.bringToFront();
        if (modelRecenterButton != null) modelRecenterButton.bringToFront();
    }

    private void updateModelStatusLabel() {
        if (modelLoadingView == null) return;
        if (localModelLoaded) {
            modelLoadingView.setVisibility(View.GONE);
            if (modelPosterView != null) {
                modelPosterView.setVisibility(View.GONE);
            }
            return;
        }
        if (localModelFailed) {
            modelLoadingView.setText(
                    "Modelo 3D indisponível • toque em Recentrar");
        } else {
            modelLoadingView.setText("Carregando modelo 3D…");
        }
        modelLoadingView.setVisibility(View.VISIBLE);
        modelLoadingView.bringToFront();
        if (modelMarkerView != null) modelMarkerView.bringToFront();
        if (modelRecenterButton != null) {
            modelRecenterButton.bringToFront();
        }
    }

    private void showLocalModel() {
        if (localModelLoaded) return;
        localModelLoaded = true;
        localModelFailed = false;
        localModelRetries = 0;
        ui.removeCallbacks(modelReadyCheck);
        ui.removeCallbacks(logRefreshRunnable);
        if (localModelView != null) {
            localModelView.animate().cancel();
            localModelView.setAlpha(1f);
            localModelView.setVisibility(View.VISIBLE);
        }
        if (car3d != null) car3d.setVisibility(View.GONE);
        bringModelLayersToFront();
        updateModelStatusLabel();
        appendLog("Modelo 3D local pronto (GLB prata).");
        updateModelMarker();
        refreshModelOverlay();
    }



    private void showFallbackModel() {
        if (localModelLoaded) return;
        localModelLoaded = false;
        ui.removeCallbacks(modelReadyCheck);
        ui.removeCallbacks(logRefreshRunnable);
        if (car3d != null) car3d.setVisibility(View.GONE);
        if (modelPosterView != null) {
            modelPosterView.setVisibility(View.VISIBLE);
        }
        if (localModelRetries < 2 && localModelView != null) {
            localModelRetries++;
            appendLog("Tentando modelo 3D local de novo ("
                    + localModelRetries + ").");
            localModelView.setAlpha(0f);
            updateModelStatusLabel();
            ui.postDelayed(this::loadLocalModel, 700);
        } else {
            localModelFailed = true;
            if (localModelView != null) {
                // Camada local morta sai da frente.
                localModelView.setAlpha(0f);
                localModelView.setClickable(false);
            }
            bringModelLayersToFront();
            updateModelStatusLabel();
        }
        refreshModelOverlay();
    }

    private void recenterModel() {
        if (!localModelLoaded) {
            localModelRetries = 0;
            localModelFailed = false;
            loadLocalModel();
            return;
        }
        if (localModelLoaded && localModelView != null) {
            localModelView.evaluateJavascript(
                    "window.resetCamera && window.resetCamera()", null);
        }
        if (car3d != null) car3d.resetCamera();
    }

    private void updateModelMarker() {
        String label = modelOverlayLabel.replace("\\", "\\\\")
                .replace("'", "\'");
        if (localModelView != null) {
            localModelView.evaluateJavascript(
                    "window.setMarker && window.setMarker('"
                    + modelMarkerKey + "','" + label + "','"
                    + modelVisualState.name() + "')", null);
        }
    }

    private void setCarVisualState(Car3DView.VisualState state) {
        modelVisualState = state == null
                ? Car3DView.VisualState.SELECTED : state;
        if (car3d != null) car3d.setVisualState(modelVisualState);
        refreshModelOverlay();
    }

    private void refreshModelOverlay() {
        if (modelOverlayView == null) return;
        String prefix;
        int color;
        int border;
        switch (modelVisualState) {
            case RUNNING:
                prefix = "● TESTANDO • ";
                color = Color.argb(225, 120, 53, 15);
                border = AMBER;
                break;
            case CONFIRMED:
                prefix = "✓ CONCLUÍDO • ";
                color = Color.argb(225, 5, 46, 22);
                border = GREEN;
                break;
            case FAILED:
                prefix = "✕ FALHA • ";
                color = Color.argb(225, 69, 10, 10);
                border = RED;
                break;
            default:
                prefix = "● ";
                color = Color.argb(210, 8, 47, 73);
                border = ACCENT;
                break;
        }
        modelOverlayView.setText(prefix + modelOverlayLabel);
        modelOverlayView.setBackground(rounded(color, dp(12), border, 2));
        if (modelMarkerView != null) {
            modelMarkerView.setMarker(modelMarkerKey,
                    modelOverlayLabel, modelVisualState);
            modelMarkerView.setPulse(pulseOn);
            modelMarkerView.setVisibility(modelMarkerVisible
                    ? View.VISIBLE : View.GONE);
            if (modelMarkerVisible) modelMarkerView.bringToFront();
        }
        updateModelMarker();
    }


    private void checkForUpdate(boolean manual) {
        if (updateBusy) {
            if (manual) toast("Verificação de atualização já em andamento.");
            return;
        }
        // Manual sempre consulta agora; o limite de 5 min vale só
        // para a verificação automática ao abrir o aplicativo.
        if (manual) toast("Verificando atualização…");
        updateBusy = true;
        io.execute(() -> {
            try {
                UpdateManifest manifest = updater.fetchManifest();
                ui.post(() -> {
                    updateBusy = false;
                    if (manifest.isNewerThan(
                            updater.currentVersionName())) {
                        promptUpdate(manifest);
                    } else if (manual) {
                        toast("Sandero Scan já está atualizado (instalada "
                                + updater.currentVersionName()
                                + "; última " + manifest.versionName + ").");
                    }
                });
            } catch (Exception e) {
                ui.post(() -> {
                    updateBusy = false;
                    appendLog("Atualização: " + e.getMessage());
                    if (manual) {
                        toast("Erro ao verificar atualização: "
                                + e.getMessage());
                    }
                });
            }
        });
    }

    private void promptUpdate(UpdateManifest manifest) {
        String message = "Nova versão " + manifest.versionName
                + " disponível."
                + (manifest.notes.isEmpty() ? ""
                        : "\n\n" + manifest.notes)
                + "\n\nBaixar e instalar? O Android pede a "
                + "confirmação final.";
        new AlertDialog.Builder(this)
                .setTitle("Atualização do Sandero Scan")
                .setMessage(message)
                .setPositiveButton("Baixar e instalar",
                        (d, w) -> downloadAndInstall(manifest))
                .setNegativeButton("Depois", null)
                .show();
    }

    private void downloadAndInstall(UpdateManifest manifest) {
        if (!updater.canInstall()) {
            new AlertDialog.Builder(this)
                    .setTitle("Permitir instalação")
                    .setMessage("O Android precisa da permissão "
                            + "“instalar aplicativos desconhecidos” "
                            + "para o Sandero Scan se atualizar.")
                    .setPositiveButton("Abrir configurações", (d, w) -> {
                        Intent intent = new Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + getPackageName()));
                        startActivity(intent);
                    })
                    .setNegativeButton("Cancelar", null)
                    .show();
            return;
        }
        if (updateBusy) return;
        updateBusy = true;
        toast("Baixando atualização…");
        io.execute(() -> {
            try {
                java.io.File apk = updater.downloadApk(manifest);
                appendLog("Atualização " + manifest.versionName
                        + " baixada e conferida (pacote/versão/assinatura).");
                updater.install(apk);
                ui.post(() -> updateBusy = false);
            } catch (Exception e) {
                ui.post(() -> {
                    updateBusy = false;
                    appendLog("Atualização falhou: " + e.getMessage());
                    toast("Atualização falhou: " + e.getMessage());
                });
            }
        });
    }

    private View buildConnectionCard() {
        LinearLayout card = card();
        statusView = text("Desconectado", 18, TEXT, true);
        card.addView(statusView);
        flowView = body("1 Adaptador → 2 Protocolo → "
                + "3 Dados ao vivo/Falhas → 4 Módulos");
        card.addView(flowView);
        deviceView = body("Adaptador: —");
        card.addView(deviceView);
        connectButton = primaryButton("Conectar", v -> connect());
        card.addView(connectButton);
        LinearLayout buttons = row();
        chooseButton = ghostButton("Escolher", v -> chooseDevice());
        disconnectButton = ghostButton("Desconectar", v -> disconnect());
        buttons.addView(chooseButton, weight());
        buttons.addView(spacerW(10));
        buttons.addView(disconnectButton, weight());
        card.addView(buttons);
        LinearLayout bottom = row();
        diagnosticButton = ghostButton("Terminal / log",
                v -> showModule(4));
        Button updateButton = ghostButton("Atualização",
                v -> checkForUpdate(true));
        updateButton.setOnLongClickListener(v -> {
            checkForUpdate(true);
            return true;
        });
        bottom.addView(diagnosticButton, weight());
        bottom.addView(spacerW(10));
        bottom.addView(updateButton, weight());
        card.addView(bottom);
        return card;
    }

    private DdtDefinition.RealTest[] actuatorTests() {
        return new DdtDefinition.RealTest[]{
                DdtDefinition.RealTest.THROTTLE,
                DdtDefinition.RealTest.FUEL_PUMP,
                DdtDefinition.RealTest.FAN_LOW,
                DdtDefinition.RealTest.FAN_HIGH,
                DdtDefinition.RealTest.CANISTER,
                DdtDefinition.RealTest.INJECTOR_1,
                DdtDefinition.RealTest.INJECTOR_2,
                DdtDefinition.RealTest.INJECTOR_3,
                DdtDefinition.RealTest.INJECTOR_4,
                DdtDefinition.RealTest.AC_RELAY,
                DdtDefinition.RealTest.PTC_1,
                DdtDefinition.RealTest.PTC_2,
                DdtDefinition.RealTest.PTC_3};
    }

    private DdtDefinition.RealTest cylinderTest(int cylinder) {
        switch (cylinder) {
            case 1: return DdtDefinition.RealTest.INJECTOR_1;
            case 2: return DdtDefinition.RealTest.INJECTOR_2;
            case 3: return DdtDefinition.RealTest.INJECTOR_3;
            default: return DdtDefinition.RealTest.INJECTOR_4;
        }
    }

    private String quickLabel(DdtDefinition.RealTest test) {
        switch (test) {
            case FAN_LOW: return "Vent. baixa";
            case FAN_HIGH: return "Vent. alta";
            case AC_RELAY: return "Relé A/C";
            case PTC_1: return "PTC 1";
            case PTC_2: return "PTC 2";
            case PTC_3: return "PTC 3";
            default: return test.title;
        }
    }

    private Button quickButton(String label, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(13);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setAllCaps(false);
        button.setMinHeight(dp(52));
        button.setSingleLine(true);
        button.setEllipsize(android.text.TextUtils.TruncateAt.END);
        button.setIncludeFontPadding(false);
        button.setPadding(dp(6), dp(6), dp(6), dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(3), 0, dp(3));
        button.setLayoutParams(lp);
        button.setOnClickListener(listener);
        return button;
    }

    private String compactLabel(DdtDefinition.RealTest test) {
        switch (test) {
            case INJECTOR_1: return "1";
            case INJECTOR_2: return "2";
            case INJECTOR_3: return "3";
            case INJECTOR_4: return "4";
            case FAN_LOW: return "Baixa";
            case FAN_HIGH: return "Alta";
            case PTC_1: return "1";
            case PTC_2: return "2";
            case PTC_3: return "3";
            case AC_RELAY: return "Relé A/C";
            default: return test.title;
        }
    }

    private <K, V> void addToListMap(Map<K, List<V>> map, K key, V value) {
        List<V> values = map.get(key);
        if (values == null) {
            values = new ArrayList<>();
            map.put(key, values);
        }
        values.add(value);
    }

    private Button compactActuatorButton(
            DdtDefinition.RealTest test, int cylinder) {
        Button button = quickButton(compactLabel(test), v -> {
            selectTest(test);
            if (cylinder > 0) {
                int number = cylinder;
                confirmTest(cylinderTest(number), number);
            } else {
                confirmTest(test);
            }
        });
        button.setContentDescription("Testar " + test.title);
        button.setTextSize(13);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, dp(52), 1f);
        lp.setMargins(dp(3), dp(3), dp(3), dp(3));
        button.setLayoutParams(lp);
        addToListMap(actuatorQuickButtons, test, button);
        if (cylinder > 0) {
            addToListMap(cylinderQuickButtons, cylinder, button);
        }
        return button;
    }

    private void registerActuatorCard(
            DdtDefinition.RealTest[] tests, LinearLayout card,
            TextView statusLabel) {
        for (DdtDefinition.RealTest test : tests) {
            addToListMap(actuatorCards, test, card);
            if (statusLabel != null) {
                addToListMap(actuatorSelectionLabels, test, statusLabel);
            }
        }
    }

    private LinearLayout actuatorSelectorCard(String label,
            DdtDefinition.RealTest[] tests, boolean cylinders,
            boolean detailed) {
        LinearLayout card = column();
        card.setBackground(rounded(Color.rgb(15, 23, 36),
                dp(16), CARD_BORDER));
        card.setPadding(dp(detailed ? 12 : 8), dp(detailed ? 10 : 6),
                dp(detailed ? 12 : 8), dp(detailed ? 10 : 6));
        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.setMargins(0, dp(detailed ? 2 : 2),
                0, dp(detailed ? 2 : 2));
        card.setLayoutParams(cardParams);
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription("Selecionar " + label);
        card.setOnClickListener(v -> {
            for (DdtDefinition.RealTest test : tests) {
                if (test == selectedTest) return;
            }
            selectTest(tests[0]);
        });

        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout labels = column();
        TextView title = text(label, detailed ? 17 : 14, TEXT, true);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        labels.addView(title);
        TextView status = null;
        if (detailed) {
            String detail;
            if (cylinders) {
                detail = "AC005–AC008 • cilindro";
            } else if (tests[0] == DdtDefinition.RealTest.FAN_LOW) {
                detail = "AC038 / AC039";
            } else {
                detail = "Opcional • 1, 2 ou 3";
            }
            status = text(detail, 12, MUTED, false);
            status.setSingleLine(true);
            status.setEllipsize(android.text.TextUtils.TruncateAt.END);
            status.setTag(detail);
            labels.addView(status);
        }
        header.addView(labels, weight());
        if (detailed) {
            Button action = primaryButton("Bloqueado", v -> {
                DdtDefinition.RealTest chosen = tests[0];
                int cylinder = cylinders ? 1 : 0;
                for (int i = 0; i < tests.length; i++) {
                    if (tests[i] == selectedTest) {
                        chosen = tests[i];
                        cylinder = cylinders ? i + 1 : 0;
                        break;
                    }
                }
                selectTest(chosen);
                confirmTest(chosen, cylinder);
            });
            action.setTextSize(13);
            action.setSingleLine(true);
            action.setEllipsize(android.text.TextUtils.TruncateAt.END);
            action.setIncludeFontPadding(false);
            action.setPadding(dp(6), dp(6), dp(6), dp(6));
            action.setContentDescription("Testar " + label);
            LinearLayout.LayoutParams actionParams =
                    new LinearLayout.LayoutParams(dp(112), dp(52));
            actionParams.setMargins(dp(10), 0, 0, 0);
            action.setLayoutParams(actionParams);
            header.addView(action);
            groupActionButtons.add(new GroupActionButton(
                    tests, cylinders, action));
        }
        card.addView(header);

        LinearLayout selectors = row();
        selectors.setPadding(0, dp(detailed ? 8 : 4), 0, 0);
        for (int i = 0; i < tests.length; i++) {
            Button selector = compactActuatorButton(
                    tests[i], cylinders ? i + 1 : 0);
            LinearLayout.LayoutParams selectorParams =
                    new LinearLayout.LayoutParams(0, dp(52), 1f);
            selectorParams.setMargins(dp(2), dp(2), dp(2), dp(2));
            selector.setLayoutParams(selectorParams);
            selector.setMinHeight(dp(52));
            selectors.addView(selector);
        }
        card.addView(selectors);
        registerActuatorCard(tests, card, status);
        return card;
    }

    private LinearLayout actuatorDetailCard(
            DdtDefinition.RealTest test) {
        LinearLayout card = column();
        card.setBackground(rounded(Color.rgb(15, 23, 36),
                dp(16), CARD_BORDER));
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.setMargins(0, dp(2), 0, dp(2));
        card.setLayoutParams(cardParams);
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription("Selecionar " + test.title);
        card.setOnClickListener(v -> selectTest(test));

        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        String title = test == DdtDefinition.RealTest.AC_RELAY
                ? "Relé A/C" : test.title;
        TextView name = text(title, 15, TEXT, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        header.addView(name, weight());
        TextView status = text(test.workshopCode, 12, MUTED, false);
        status.setTag(test.workshopCode);
        status.setGravity(Gravity.END);
        header.addView(status);
        card.addView(header);
        Button action = primaryButton("Bloqueado", v -> {
            selectTest(test);
            confirmTest(test);
        });
        action.setTextSize(13);
        action.setSingleLine(true);
        action.setEllipsize(android.text.TextUtils.TruncateAt.END);
        action.setIncludeFontPadding(false);
        action.setPadding(dp(6), dp(6), dp(6), dp(6));
        action.setContentDescription("Testar " + test.title);
        LinearLayout.LayoutParams actionParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        actionParams.setMargins(0, dp(8), 0, 0);
        action.setLayoutParams(actionParams);
        card.addView(action);
        addToListMap(actuatorTestButtons, test, action);
        registerActuatorCard(
                new DdtDefinition.RealTest[]{test}, card, status);
        return card;
    }

    private LinearLayout buildActuatorsSection() {
        LinearLayout section = column();
        testStatusView = text("Selecionado: " + selectedTest.title,
                12, ACCENT, true);
        testStatusView.setVisibility(View.GONE);
        section.addView(testStatusView);
        // Sem coluna lateral: cartoes agrupados abaixo do modelo,
        // como na previa aprovada, com PTC visivel.
        section.addView(actuatorSelectorCard("Ventoinha",
                new DdtDefinition.RealTest[]{
                        DdtDefinition.RealTest.FAN_LOW,
                        DdtDefinition.RealTest.FAN_HIGH}, false, true));
        section.addView(actuatorSelectorCard("Bicos injetores",
                new DdtDefinition.RealTest[]{
                        DdtDefinition.RealTest.INJECTOR_1,
                        DdtDefinition.RealTest.INJECTOR_2,
                        DdtDefinition.RealTest.INJECTOR_3,
                        DdtDefinition.RealTest.INJECTOR_4}, true, true));
        LinearLayout firstRow = row();
        LinearLayout throttleCard = actuatorDetailCard(
                DdtDefinition.RealTest.THROTTLE);
        firstRow.addView(throttleCard, weight());
        firstRow.addView(spacerW(8));
        LinearLayout pumpCard = actuatorDetailCard(
                DdtDefinition.RealTest.FUEL_PUMP);
        firstRow.addView(pumpCard, weight());
        section.addView(firstRow);
        LinearLayout secondRow = row();
        LinearLayout canisterCard = actuatorDetailCard(
                DdtDefinition.RealTest.CANISTER);
        secondRow.addView(canisterCard, weight());
        secondRow.addView(spacerW(8));
        LinearLayout acCard = actuatorDetailCard(
                DdtDefinition.RealTest.AC_RELAY);
        secondRow.addView(acCard, weight());
        section.addView(secondRow);
        section.addView(actuatorSelectorCard("Aquecedor PTC",
                new DdtDefinition.RealTest[]{
                        DdtDefinition.RealTest.PTC_1,
                        DdtDefinition.RealTest.PTC_2,
                        DdtDefinition.RealTest.PTC_3}, false, true));
        Button identify = primaryButton("Identificar motor (6180)",
                v -> identifyMotor());
        identify.setTextSize(14);
        identify.setSingleLine(true);
        identify.setEllipsize(android.text.TextUtils.TruncateAt.END);
        identify.setIncludeFontPadding(false);
        identify.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        section.addView(identify);
        TextView credit = text("Modelo: tonielpro520 • CC BY 4.0",
                10, MUTED, false);
        credit.setGravity(Gravity.END);
        credit.setPadding(0, dp(3), 0, 0);
        section.addView(credit);
        refreshActuatorSelection();
        updateActuatorAvailability();
        return section;
    }
    private LinearLayout buildSensorsSection() {
        LinearLayout section = column();
        sensorStatusView = text("Dados ao vivo • leitura contínua automática", 17, ACCENT, true);
        sensorStatusView.setPadding(0, dp(6), 0, dp(6));
        section.addView(sensorStatusView);
        liveButton = primaryButton("Parar leitura", v -> toggleLive());
        section.addView(liveButton);
        LinearLayout chartCard = card();
        chartCard.addView(text("Gráfico", 17, TEXT, true));
        chartSensorButton = primaryButton(chartSensorLabel(),
                v -> chooseChartSensor());
        chartSensorButton.setContentDescription(
                "Escolher sensor do gráfico");
        chartCard.addView(chartSensorButton);
        chartView = new ChartView(this);
        chartView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(300)));
        chartCard.addView(chartView);
        chartStatsView = body("Sem amostras • conecte para ler automaticamente");
        chartCard.addView(chartStatsView);
        chartCard.addView(body(
                "Gráfico principal do selecionado • cada cartão "
                        + "numérico abaixo tem o seu gráfico • "
                        + "amostras reais, até 5.000"));
        section.addView(chartCard);
        LinearLayout recordButtons = row();
        recordButtons.addView(ghostButton("CSV sensores",
                v -> shareSensorCsv()), weight());
        recordButtons.addView(spacerW(10));
        recordButtons.addView(ghostButton("Limpar registro",
                v -> clearSensorSamples()), weight());
        section.addView(recordButtons);
        LinearLayout faultsCard = card();
        faultsCard.addView(text("Falhas OBD2", 17, TEXT, true));
        faultsView = body("Não lidas");
        faultsCard.addView(faultsView);
        faultsButton = ghostButton("Ler falhas", v -> readFaults());
        faultsCard.addView(faultsButton);
        clearFaultsButton = ghostButton("Apagar falhas OBD2",
                v -> confirmClearFaults());
        faultsCard.addView(clearFaultsButton);
        section.addView(faultsCard);
        LinearLayout throttleCard = card();
        throttleCard.addView(text("Borboleta • leitura", 17, TEXT, true));
        throttleCard.addView(body(
                "Atual nos cartões • sem ajuste de adaptação"));
        throttleCard.addView(ghostButton("Teste do atuador",
                v -> confirmTest(DdtDefinition.RealTest.THROTTLE)));
        section.addView(throttleCard);

        TextView obdHeading = text("OBD2", 20, TEXT, true);
        obdHeading.setPadding(0, dp(14), 0, dp(4));
        section.addView(obdHeading);
        for (SensorCatalog.Sensor sensor : SensorCatalog.ALL) {
            String key = "OBD2:" + sensor.pid;
            LinearLayout item = column();
            item.setPadding(dp(16), dp(12), dp(16), dp(12));
            item.setMinimumHeight(dp(68));
            item.setClickable(true);
            item.setFocusable(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(5), 0, dp(5));
            item.setLayoutParams(lp);
            item.setOnClickListener(v -> selectSensor(
                    key, sensor.name, sensorPoint(sensor)));
            LinearLayout top = row();
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(text(sensor.name, 16, TEXT, true), weight());
            TextView value = text("Sem dados", 16, AMBER, true);
            sensorValues.put(sensor.name, value);
            top.addView(value);
            item.addView(top);
            item.addView(text("Referência: " + sensor.observe,
                    13, MUTED, false));
            if (sensor.pid == 0x06 || sensor.pid == 0x07) {
                TextView context = text(
                        DataSnapshot.fuelTrimContext(null, null,
                                null, null),
                        13, AMBER, true);
                item.addView(context);
                fuelTrimContextViews.add(context);
            }
            addSensorMiniChart(item, key, sensor.name);
            TextView selection = text("", 12, MUTED, true);
            item.addView(selection);
            sensorCards.put(key, item);
            sensorSelectionLabels.put(key, selection);
            section.addView(item);
        }

        TextView v42Heading = text("V42", 20, TEXT, true);
        v42Heading.setPadding(0, dp(16), 0, dp(4));
        section.addView(v42Heading);
        for (V42SensorCatalog.Sensor sensor : V42SensorCatalog.ALL) {
            String key = "V42:" + sensor.name + ":" + sensor.did;
            LinearLayout item = column();
            item.setPadding(dp(16), dp(12), dp(16), dp(12));
            item.setMinimumHeight(dp(68));
            item.setClickable(true);
            item.setFocusable(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(5), 0, dp(5));
            item.setLayoutParams(lp);
            item.setOnClickListener(v -> selectSensor(
                    key, sensor.name, sensorPoint(sensor.point)));
            LinearLayout top = row();
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(text(sensor.name, 16, TEXT, true), weight());
            TextView value = text("Sem dados", 16, AMBER, true);
            sensorValues.put(key, value);
            top.addView(value);
            item.addView(top);
            item.addView(text("Sem padrão definido",
                    13, MUTED, false));
            if (sensor.kind == V42SensorCatalog.Kind.LINEAR
                    || sensor.kind
                            == V42SensorCatalog.Kind.INJECTION_17BIT) {
                addSensorMiniChart(item, key, sensor.name);
            } else {
                item.addView(text(
                        "Estado em texto • sem gráfico numérico",
                        12, AMBER, true));
            }
            TextView selection = text("", 12, MUTED, true);
            item.addView(selection);
            sensorCards.put(key, item);
            sensorSelectionLabels.put(key, selection);
            section.addView(item);
        }
        refreshSensorSelection();
        refreshChart();
        return section;
    }

    /** Mini-gráfico funcional dentro do cartão do sensor. */
    private void addSensorMiniChart(LinearLayout item, String key,
                                    String name) {
        ChartView mini = new ChartView(this);
        mini.setCompact(true);
        mini.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(112)));
        mini.setContentDescription("Gráfico de " + name
                + ": sem amostras");
        item.addView(mini);
        TextView stats = text("Sem amostras", 12, AMBER, true);
        item.addView(stats);
        sensorChartViews.put(key, mini);
        sensorChartStats.put(key, stats);
    }

    private String chartSensorLabel() {
        if (chartV42) {
            V42SensorCatalog.Sensor sensor =
                    V42SensorCatalog.byDid(chartDid);
            return "Sensor: " + (sensor == null ? chartDid : sensor.name)
                    + " (V42) ▾";
        }
        return "Sensor: " + DataSnapshot.label(chartPid) + " (OBD2) ▾";
    }

    private void chooseChartSensor() {
        final java.util.List<String> labels = new ArrayList<>();
        final java.util.List<Boolean> v42Flags = new ArrayList<>();
        final java.util.List<Integer> pids = new ArrayList<>();
        final java.util.List<String> dids = new ArrayList<>();
        for (int pid : DataSnapshot.PIDS) {
            labels.add(DataSnapshot.label(pid) + " • OBD2");
            v42Flags.add(false);
            pids.add(pid);
            dids.add("");
        }
        for (V42SensorCatalog.Sensor sensor : V42SensorCatalog.ALL) {
            // Só leituras numéricas entram no gráfico; estados em
            // texto (malha fechada, solto/pressionado) ficam fora.
            if (sensor.kind != V42SensorCatalog.Kind.LINEAR
                    && sensor.kind
                            != V42SensorCatalog.Kind.INJECTION_17BIT) {
                continue;
            }
            labels.add(sensor.name + " • V42 " + sensor.did);
            v42Flags.add(true);
            pids.add(0);
            dids.add(sensor.did);
        }
        new AlertDialog.Builder(this)
                .setTitle("Sensor do gráfico")
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    chartV42 = v42Flags.get(which);
                    chartPid = pids.get(which);
                    chartDid = dids.get(which);
                    if (chartSensorButton != null) {
                        chartSensorButton.setText(chartSensorLabel());
                    }
                    syncChartSelectionToCard();
                    refreshChart();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    /** Seleção pelo botão destaca o mesmo cartão em Dados ao vivo. */
    private void syncChartSelectionToCard() {
        if (chartV42) {
            V42SensorCatalog.Sensor sensor =
                    V42SensorCatalog.byDid(chartDid);
            if (sensor == null) return;
            selectedSensorKey = "V42:" + sensor.name + ":" + sensor.did;
            car3d.setSelectedSensor(sensorPoint(sensor.point));
            if (sensorStatusView != null) {
                sensorStatusView.setText("Selecionado: " + sensor.name);
            }
        } else {
            selectedSensorKey = "OBD2:" + chartPid;
            for (SensorCatalog.Sensor sensor : SensorCatalog.ALL) {
                if (sensor.pid == chartPid) {
                    car3d.setSelectedSensor(sensorPoint(sensor));
                    break;
                }
            }
            if (sensorStatusView != null) {
                sensorStatusView.setText(
                        "Selecionado: " + DataSnapshot.label(chartPid));
            }
        }
        refreshSensorSelection();
    }

    /** Cartão tocado em Dados ao vivo vira o sensor do gráfico. */
    private void selectChartSensorFromKey(String key) {
        try {
            if (key.startsWith("OBD2:")) {
                chartV42 = false;
                chartPid = Integer.parseInt(key.substring(5));
                chartDid = "";
            } else if (key.startsWith("V42:")) {
                String did = key.substring(key.lastIndexOf(':') + 1);
                V42SensorCatalog.Sensor sensor =
                        V42SensorCatalog.byDid(did);
                if (sensor == null) return;
                chartV42 = true;
                chartDid = did;
            } else {
                return;
            }
        } catch (NumberFormatException e) {
            return;
        }
        if (chartSensorButton != null) {
            chartSensorButton.setText(chartSensorLabel());
        }
        refreshChart();
    }

    /** Redesenha com as amostras reais já registradas. */
    private void refreshChart() {
        if (chartView == null || chartStatsView == null) return;
        String name;
        String unit;
        int decimals;
        ChartSeries.Series series;
        synchronized (sensorSamples) {
            if (chartV42) {
                V42SensorCatalog.Sensor sensor =
                        V42SensorCatalog.byDid(chartDid);
                name = sensor == null ? chartDid : sensor.name;
                unit = sensor == null ? "" : sensor.unit;
                decimals = sensor == null ? 0 : sensor.decimals;
                series = ChartSeries.fromV42(
                        sensorSamples, sensorV42Samples, chartDid);
            } else {
                name = DataSnapshot.label(chartPid);
                unit = DataSnapshot.unit(chartPid);
                decimals = DataSnapshot.decimals(chartPid);
                series = ChartSeries.fromObd(sensorSamples, chartPid);
            }
        }
        chartView.setEmptyMessage(
                liveRunning ? "Lendo continuamente…"
                        : elm.isConnected() ? "Leitura pausada"
                        : "Sem amostras",
                liveRunning ? "aguardando amostra de " + name
                        : elm.isConnected() ? "toque em Retomar leitura"
                        : "conecte para ler automaticamente");
        chartView.setSeries(series, unit, decimals);
        chartView.setContentDescription(chartView.describe(name));
        V42SensorCatalog.Sensor selectedV42 = chartV42
                ? V42SensorCatalog.byDid(chartDid) : null;
        if (selectedV42 != null
                && selectedV42.kind != V42SensorCatalog.Kind.LINEAR
                && selectedV42.kind
                        != V42SensorCatalog.Kind.INJECTION_17BIT) {
            chartStatsView.setText(name
                    + " • estado em texto, sem gráfico numérico");
            chartStatsView.setTextColor(AMBER);
        } else if (series.isEmpty()) {
            chartStatsView.setText(liveRunning
                    ? "Lendo continuamente • aguardando amostra de " + name
                    : elm.isConnected()
                            ? "Leitura pausada • sem amostras de " + name
                            : "Sem amostras de " + name
                                    + " • conecte para ler automaticamente");
            chartStatsView.setTextColor(AMBER);
        } else {
            chartStatsView.setText("Atual "
                    + ChartSeries.format(series.current, decimals, unit)
                    + " • Mín "
                    + ChartSeries.format(series.min, decimals, unit)
                    + " • Média "
                    + ChartSeries.format(series.average, decimals, unit)
                    + " • Máx "
                    + ChartSeries.format(series.max, decimals, unit)
                    + "\n" + series.count() + " amostras • "
                    + ChartSeries.formatDuration(series.spanMs()));
            chartStatsView.setTextColor(TEXT);
        }
        refreshSensorMiniCharts();
    }

    /** Atualiza o gráfico de cada cartão numérico OBD2/V42. */
    private void refreshSensorMiniCharts() {
        synchronized (sensorSamples) {
            for (SensorCatalog.Sensor sensor : SensorCatalog.ALL) {
                String key = "OBD2:" + sensor.pid;
                ChartView mini = sensorChartViews.get(key);
                TextView stats = sensorChartStats.get(key);
                if (mini == null || stats == null) continue;
                ChartSeries.Series series = ChartSeries.fromObd(
                        sensorSamples, sensor.pid);
                String unit = DataSnapshot.unit(sensor.pid);
                int decimals = DataSnapshot.decimals(sensor.pid);
                mini.setSeries(series, unit, decimals);
                mini.setContentDescription(mini.describe(sensor.name));
                setMiniChartStats(stats, series, decimals, unit);
            }
            for (V42SensorCatalog.Sensor sensor
                    : V42SensorCatalog.ALL) {
                if (sensor.kind != V42SensorCatalog.Kind.LINEAR
                        && sensor.kind
                                != V42SensorCatalog.Kind.INJECTION_17BIT) {
                    continue;
                }
                String key = "V42:" + sensor.name + ":" + sensor.did;
                ChartView mini = sensorChartViews.get(key);
                TextView stats = sensorChartStats.get(key);
                if (mini == null || stats == null) continue;
                ChartSeries.Series series = ChartSeries.fromV42(
                        sensorSamples, sensorV42Samples, sensor.did);
                mini.setSeries(series, sensor.unit, sensor.decimals);
                mini.setContentDescription(mini.describe(sensor.name));
                setMiniChartStats(stats, series,
                        sensor.decimals, sensor.unit);
            }
        }
    }

    private void setMiniChartStats(TextView stats,
                                   ChartSeries.Series series,
                                   int decimals, String unit) {
        if (series.isEmpty()) {
            stats.setText(liveRunning ? "Lendo continuamente…" : elm.isConnected() ? "Leitura pausada" : "Sem amostras");
            stats.setTextColor(AMBER);
        } else {
            stats.setText("Atual "
                    + ChartSeries.format(series.current, decimals, unit)
                    + " • Mín "
                    + ChartSeries.format(series.min, decimals, unit)
                    + " • Média "
                    + ChartSeries.format(series.average, decimals, unit)
                    + " • Máx "
                    + ChartSeries.format(series.max, decimals, unit)
                    + " • " + series.count() + " amostras");
            stats.setTextColor(TEXT);
        }
    }

    private LinearLayout buildUchSection() {
        LinearLayout section = column();
        LinearLayout card = card();
        card.addView(text("UCH", 22, TEXT, true));
        uchStatusView = body("Não lida • atuadores bloqueados "
                + "até Ler UCH identificar 6180 no endereço 26");
        card.addView(uchStatusView);
        card.addView(primaryButton("Ler UCH", v -> readUch()));
        card.addView(ghostButton("Restaurar backup", v -> restoreUchBackup()));
        section.addView(card);
        section.addView(spacer(10));
        section.addView(text("Padrão da definição", 20, TEXT, true));
        uchStandardStatusView = body("Ler UCH • "
                + UchStandardReview.comparableCount() + " comparáveis • "
                + UchStandardReview.adjustableCount() + " ajustáveis");
        section.addView(uchStandardStatusView);
        LinearLayout standardButtons = row();
        standardButtons.addView(ghostButton("Selecionar todos",
                v -> selectAllUchStandard(true)), weight());
        standardButtons.addView(spacerW(8));
        standardButtons.addView(ghostButton("Limpar seleção",
                v -> selectAllUchStandard(false)), weight());
        section.addView(standardButtons);
        uchStandardList = column();
        section.addView(uchStandardList);
        section.addView(primaryButton("Aplicar selecionados",
                v -> confirmApplyUchStandard()));
        section.addView(ghostButton("Restaurar pré-ajuste",
                v -> restoreUchStandardBackup()));
        refreshUchStandardReview();
        section.addView(spacer(10));
        section.addView(text("Atuadores", 20, TEXT, true));
        uchActuatorStatusView = text(
                "Selecionado: " + selectedUchActuator.title,
                17, ACCENT, true);
        uchActuatorStatusView.setPadding(0, dp(6), 0, dp(6));
        section.addView(uchActuatorStatusView);
        for (UchCatalog.Actuator actuator : UchCatalog.Actuator.values()) {
            section.addView(uchActuatorRow(actuator));
        }
        refreshUchActuatorSelection();
        section.addView(spacer(10));
        section.addView(text("Configurações", 20, TEXT, true));
        for (UchCatalog.Config config : UchCatalog.Config.values()) {
            TextView value = text("Sem dados", 15, AMBER, true);
            uchConfigValues.put(config.name(), value);
            section.addView(uchRow(config.title, value,
                    "Alterar", v -> confirmUchConfig(config)));
        }
        section.addView(spacer(10));
        section.addView(text("Parâmetros", 20, TEXT, true));
        for (UchCatalog.Parameter parameter
                : UchCatalog.Parameter.values()) {
            TextView value = text("Sem dados", 15, AMBER, true);
            uchParameterValues.put(parameter.name(), value);
            section.addView(uchRow(parameter.title, value,
                    parameter.writable ? "Alterar" : "Leitura",
                    v -> confirmUchParameter(parameter)));
        }
        section.addView(spacer(10));
        section.addView(text("Estados", 20, TEXT, true));
        addUchStateRow(section, "SPEED", "Velocidade UCH");
        addUchStateRow(section, "BATTERY_VOLTAGE", "Tensão da bateria");
        addUchStateRow(section, "INDICATOR_CURRENT", "Corrente das setas");
        for (UchCatalog.State state : UchCatalog.State.values()) {
            addUchStateRow(section, state.name(), state.title);
        }
        section.addView(spacer(10));
        section.addView(text("Falhas", 20, TEXT, true));
        for (UchCatalog.Fault fault : UchCatalog.Fault.values()) {
            TextView value = text("Sem dados", 15, AMBER, true);
            uchFaultValues.put(fault.name(), value);
            section.addView(uchReadOnlyRow(fault.title, value));
        }
        return section;
    }


    private void addUchStateRow(LinearLayout section, String key,
                                String title) {
        TextView value = text("Sem dados", 15, AMBER, true);
        uchStateValues.put(key, value);
        section.addView(uchReadOnlyRow(title, value));
    }

    private LinearLayout uchReadOnlyRow(String title, TextView value) {
        LinearLayout item = column();
        item.setBackground(rounded(Color.rgb(15, 23, 36), dp(16),
                CARD_BORDER));
        item.setPadding(dp(16), dp(10), dp(16), dp(10));
        item.setMinimumHeight(dp(56));
        item.setClickable(true);
        item.setFocusable(true);
        item.setContentDescription(title + " • somente leitura");
        item.setOnClickListener(v -> toast(title + " • somente leitura"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(5), 0, dp(5));
        item.setLayoutParams(lp);
        item.addView(text(title, 17, TEXT, true));
        item.addView(value);
        return item;
    }


    private LinearLayout buildMileageSection() {
        loadMileage();
        LinearLayout section = column();
        LinearLayout card = card();
        card.addView(text("Quilometragem", 22, TEXT, true));
        card.addView(body("Registro manual • não altera painel"));
        mileageSummaryView = body("");
        card.addView(mileageSummaryView);
        card.addView(primaryButton("Adicionar distância",
                v -> editMileageRecord(null)));
        card.addView(ghostButton("Ler km do carro",
                v -> readCarOdometer()));
        LinearLayout buttons = row();
        buttons.addView(ghostButton("Hodômetro inicial",
                v -> editMileageInitial()), weight());
        buttons.addView(spacerW(8));
        buttons.addView(ghostButton("Importar texto",
                v -> importMileage()), weight());
        card.addView(buttons);
        LinearLayout share = row();
        share.addView(ghostButton("Compartilhar",
                v -> shareMileage(false)), weight());
        share.addView(spacerW(8));
        share.addView(ghostButton("CSV",
                v -> shareMileage(true)), weight());
        card.addView(share);
        section.addView(card);
        section.addView(spacer(10));
        section.addView(text("Histórico", 20, TEXT, true));
        mileageHistory = column();
        section.addView(mileageHistory);
        refreshMileage();
        return section;
    }

    private void loadMileage() {
        android.content.SharedPreferences prefs =
                getSharedPreferences("mileage", MODE_PRIVATE);
        mileageInitialKm = Double.longBitsToDouble(
                prefs.getLong("initial_bits", 0L));
        mileageRecords.clear();
        mileageRecords.addAll(MileageLog.decode(
                prefs.getString("records", "")));
    }

    private void saveMileage() {
        getSharedPreferences("mileage", MODE_PRIVATE).edit()
                .putLong("initial_bits",
                        Double.doubleToLongBits(mileageInitialKm))
                .putString("records", MileageLog.encode(mileageRecords))
                .apply();
    }

    private void refreshMileage() {
        if (mileageSummaryView != null) {
            mileageSummaryView.setText(
                    "Inicial: " + MileageLog.formatKm(mileageInitialKm)
                    + " km\nAcumulado: "
                    + MileageLog.formatKm(
                            MileageLog.accumulated(mileageRecords))
                    + " km\nTotal estimado: "
                    + MileageLog.formatKm(MileageLog.total(
                            mileageInitialKm, mileageRecords)) + " km");
        }
        if (mileageHistory == null) return;
        mileageHistory.removeAllViews();
        if (mileageRecords.isEmpty()) {
            mileageHistory.addView(body("Sem registros"));
            return;
        }
        for (int i = mileageRecords.size() - 1; i >= 0; i--) {
            MileageLog.Record record = mileageRecords.get(i);
            LinearLayout item = column();
            item.setBackground(rounded(Color.rgb(15, 23, 36), dp(16),
                    CARD_BORDER));
            item.setPadding(dp(16), dp(10), dp(16), dp(10));
            item.setClickable(true);
            item.setFocusable(true);
            item.setContentDescription("Editar registro " + record.date);
            item.setOnClickListener(v -> editMileageRecord(record));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(5), 0, dp(5));
            item.setLayoutParams(lp);
            item.addView(text(record.date + " • "
                    + MileageLog.formatKm(record.distanceKm) + " km",
                    17, TEXT, true));
            if (!record.note.isEmpty()) item.addView(body(record.note));
            LinearLayout buttons = row();
            buttons.addView(ghostButton("Editar",
                    v -> editMileageRecord(record)), weight());
            buttons.addView(spacerW(8));
            buttons.addView(ghostButton("Excluir",
                    v -> deleteMileageRecord(record)), weight());
            item.addView(buttons);
            mileageHistory.addView(item);
        }
    }

    private EditText mileageInput(String hint, String value,
                                  boolean decimal) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setText(value);
        input.setSelectAllOnFocus(true);
        if (decimal) {
            input.setInputType(InputType.TYPE_CLASS_NUMBER
                    | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        }
        return input;
    }

    private void readCarOdometer() {
        if (liveRunning) { toast("Parar leitura contínua"); return; }
        if (busy) { toast("Aguardando operação"); return; }
        if (!requireConnected()) return;
        busy = true;
        updateBusyUi();
        toast("Lendo km da central...");
        io.execute(() -> {
            try {
                Long km = elm.readOdometer(definition);
                ui.post(() -> {
                    if (km == null) {
                        showMessage("Km do carro",
                                "A central não informou a quilometragem.");
                        return;
                    }
                    new AlertDialog.Builder(this)
                            .setTitle("Km na central: " + km)
                            .setMessage("Confira com o painel. Usar este "
                                    + "valor como total do registro? O "
                                    + "histórico é mantido e o carro não "
                                    + "é alterado.")
                            .setPositiveButton("Usar", (d, w) -> {
                                double initial = km - MileageLog
                                        .accumulated(mileageRecords);
                                if (initial < 0) {
                                    toast("Histórico maior que o km lido");
                                    return;
                                }
                                mileageInitialKm = initial;
                                saveMileage();
                                refreshMileage();
                            })
                            .setNegativeButton("Cancelar", null).show();
                });
            } catch (Exception e) {
                ui.post(() -> showMessage("Km do carro",
                        "Não foi possível ler: " + e.getMessage()));
            } finally {
                busy = false;
                ui.post(this::updateBusyUi);
            }
        });
    }

    private void editMileageInitial() {
        EditText input = mileageInput("km",
                MileageLog.formatKm(mileageInitialKm), true);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Hodômetro inicial")
                .setMessage("Registro manual • não altera painel")
                .setView(input)
                .setPositiveButton("Salvar", null)
                .setNegativeButton("Cancelar", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(
                AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                double value = MileageLog.parseKm(
                        input.getText().toString());
                if (value < 0) throw new NumberFormatException();
                mileageInitialKm = value;
                saveMileage();
                refreshMileage();
                dialog.dismiss();
            } catch (NumberFormatException e) {
                toast("Valor inválido");
            }
        }));
        dialog.show();
    }

    private void editMileageRecord(MileageLog.Record existing) {
        LinearLayout box = column();
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        String today = new java.text.SimpleDateFormat(
                "yyyy-MM-dd", Locale.US).format(new java.util.Date());
        EditText date = mileageInput("Data AAAA-MM-DD",
                existing == null ? today : existing.date, false);
        EditText distance = mileageInput("Distância km",
                existing == null ? ""
                        : MileageLog.formatKm(existing.distanceKm), true);
        EditText note = mileageInput("Observação",
                existing == null ? "" : existing.note, false);
        box.addView(date);
        box.addView(distance);
        box.addView(note);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(existing == null
                        ? "Adicionar distância" : "Editar registro")
                .setView(box)
                .setPositiveButton("Salvar", null)
                .setNegativeButton("Cancelar", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(
                AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                    try {
                        double value = MileageLog.parseKm(
                                distance.getText().toString());
                        String dateText = date.getText().toString().trim();
                        if (value <= 0 || !dateText.matches(
                                "\\d{4}-\\d{2}-\\d{2}")) {
                            throw new NumberFormatException();
                        }
                        MileageLog.Record record = new MileageLog.Record(
                                existing == null
                                        ? System.currentTimeMillis()
                                        : existing.id,
                                dateText, value,
                                note.getText().toString());
                        if (existing == null) {
                            mileageRecords.add(record);
                        } else {
                            for (int i = 0; i < mileageRecords.size(); i++) {
                                if (mileageRecords.get(i).id == existing.id) {
                                    mileageRecords.set(i, record);
                                    break;
                                }
                            }
                        }
                        saveMileage();
                        refreshMileage();
                        dialog.dismiss();
                    } catch (NumberFormatException e) {
                        toast("Data ou distância inválida");
                    }
                }));
        dialog.show();
    }

    private void deleteMileageRecord(MileageLog.Record record) {
        new AlertDialog.Builder(this)
                .setTitle("Excluir registro")
                .setMessage(record.date + " • "
                        + MileageLog.formatKm(record.distanceKm) + " km")
                .setPositiveButton("Excluir", (d, w) -> {
                    mileageRecords.remove(record);
                    saveMileage();
                    refreshMileage();
                })
                .setNegativeButton("Cancelar", null).show();
    }

    private void importMileage() {
        EditText input = new EditText(this);
        input.setHint("2026-12-24;12.5;observação");
        input.setMinLines(5);
        input.setGravity(Gravity.TOP);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Importar texto")
                .setMessage("Uma linha por registro: data;km;observação")
                .setView(input)
                .setPositiveButton("Importar", null)
                .setNegativeButton("Cancelar", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(
                AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                    String today = new java.text.SimpleDateFormat(
                            "yyyy-MM-dd", Locale.US)
                            .format(new java.util.Date());
                    List<MileageLog.Record> imported =
                            MileageLog.parseImport(
                                    input.getText().toString(), today,
                                    System.currentTimeMillis());
                    if (imported.isEmpty()) {
                        toast("Nenhum registro válido");
                        return;
                    }
                    mileageRecords.addAll(imported);
                    saveMileage();
                    refreshMileage();
                    toast(imported.size() + " registro(s) importado(s)");
                    dialog.dismiss();
                }));
        dialog.show();
    }

    private void shareMileage(boolean csv) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType(csv ? "text/csv" : "text/plain");
        intent.putExtra(Intent.EXTRA_SUBJECT, "Quilometragem Sandero");
        intent.putExtra(Intent.EXTRA_TEXT, csv
                ? MileageLog.csv(mileageInitialKm, mileageRecords)
                : MileageLog.text(mileageInitialKm, mileageRecords));
        try {
            startActivity(Intent.createChooser(intent,
                    csv ? "Compartilhar CSV"
                            : "Compartilhar quilometragem"));
        } catch (RuntimeException e) {
            toast("Sem aplicativo para compartilhar");
        }
    }

    private LinearLayout buildPanelSection() {
        LinearLayout section = column();
        LinearLayout card = card();
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription("Painel • sem diagnóstico eletrônico");
        card.setOnClickListener(
                v -> toast("Painel • sem diagnóstico eletrônico"));
        card.addView(text("Painel", 22, TEXT, true));
        card.addView(body("Sem diagnóstico eletrônico"));
        card.addView(body("Ponteiros • Luzes • Display"));
        section.addView(card);
        return section;
    }

    private LinearLayout uchActuatorRow(UchCatalog.Actuator actuator) {
        LinearLayout item = row();
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(16), dp(12), dp(10), dp(12));
        item.setMinimumHeight(dp(82));
        item.setClickable(true);
        item.setFocusable(true);
        item.setOnClickListener(v -> selectUchActuator(actuator));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(5), 0, dp(5));
        item.setLayoutParams(lp);

        LinearLayout labels = column();
        labels.setClickable(true);
        labels.setFocusable(true);
        labels.setOnClickListener(v -> selectUchActuator(actuator));
        labels.addView(text(actuator.title, 17, TEXT, true));
        TextView selection = text("", 13, MUTED, true);
        labels.addView(selection);
        uchActuatorCards.put(actuator, item);
        uchActuatorSelectionLabels.put(actuator, selection);
        item.addView(labels, weight());

        Button button = primaryButton("Testar", v -> {
            selectUchActuator(actuator);
            confirmUchActuator(actuator);
        });
        uchTestButtons.put(actuator, button);
        button.setLayoutParams(new LinearLayout.LayoutParams(
                dp(112), ViewGroup.LayoutParams.WRAP_CONTENT));
        item.addView(button);
        return item;
    }

    private LinearLayout uchRow(String title, TextView value,
                                String buttonText,
                                View.OnClickListener listener) {
        LinearLayout item = row();
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setBackground(rounded(Color.rgb(15, 23, 36), dp(16),
                CARD_BORDER));
        item.setPadding(dp(16), dp(10), dp(10), dp(10));
        item.setMinimumHeight(dp(68));
        item.setClickable(true);
        item.setFocusable(true);
        item.setContentDescription(title);
        item.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(5), 0, dp(5));
        item.setLayoutParams(lp);
        LinearLayout labels = column();
        labels.setClickable(true);
        labels.setFocusable(true);
        labels.setOnClickListener(listener);
        labels.addView(text(title, 17, TEXT, true));
        if (value != null) labels.addView(value);
        item.addView(labels, weight());
        Button button = primaryButton(buttonText, listener);
        button.setLayoutParams(new LinearLayout.LayoutParams(
                dp(112), ViewGroup.LayoutParams.WRAP_CONTENT));
        item.addView(button);
        return item;
    }

    private void readUch() {
        if (liveRunning) { toast("Parar leitura contínua"); return; }
        if (busy) { toast("Aguardando operação"); return; }
        if (!requireConnected()) return;
        busy = true; updateBusyUi();
        uchStatusView.setText("Identificando UCH");
        io.execute(() -> {
            try {
                Elm327Client.UchSnapshot snapshot = elm.readUch();
                saveUchBackup(snapshot, true);
                ui.post(() -> applyUchSnapshot(snapshot, "Backup salvo"));
            } catch (Exception e) {
                ui.post(() -> {
                    uchStatusView.setText("Falha: " + e.getMessage());
                    toast("Falha: " + e.getMessage());
                });
            } finally {
                busy = false; ui.post(this::updateBusyUi);
            }
        });
    }

    private void applyUchSnapshot(Elm327Client.UchSnapshot snapshot,
                                  String suffix) {
        lastUchSnapshot = snapshot;
        uchRead = true;
        uchConfigState.clear();
        uchConfigState.putAll(snapshot.values);
        uchStatusView.setText(snapshot.identification + " • " + suffix);
        for (UchCatalog.Config config : UchCatalog.Config.values()) {
            Boolean value = snapshot.values.get(config.name());
            TextView view = uchConfigValues.get(config.name());
            if (view != null) {
                view.setText(value == null ? "Sem dados"
                        : config.label(value));
                view.setTextColor(value != null && value ? GREEN : MUTED);
            }
        }
        uchParameterState.clear();
        uchParameterState.putAll(snapshot.parameters);
        for (UchCatalog.Parameter parameter
                : UchCatalog.Parameter.values()) {
            Integer raw = snapshot.parameters.get(parameter.name());
            TextView view = uchParameterValues.get(parameter.name());
            if (view != null) {
                view.setText(raw == null ? "Sem dados"
                        : parameter.formatRaw(raw)
                                + (parameter.writable ? "" : " • leitura"));
                view.setTextColor(raw == null ? AMBER : ACCENT);
            }
        }
        for (Map.Entry<String, TextView> entry
                : uchStateValues.entrySet()) {
            String value = snapshot.states.get(entry.getKey());
            entry.getValue().setText(value == null ? "Sem dados" : value);
            entry.getValue().setTextColor(value == null ? AMBER : ACCENT);
        }
        for (UchCatalog.Fault fault : UchCatalog.Fault.values()) {
            Boolean value = snapshot.faults.get(fault.name());
            TextView view = uchFaultValues.get(fault.name());
            if (view != null) {
                view.setText(value == null ? "Sem dados"
                        : value ? "Falha" : "OK");
                view.setTextColor(value == null ? AMBER
                        : value ? RED : GREEN);
            }
        }
        refreshUchStandardReview();
        updateActuatorAvailability();
    }

    private void saveUchBackup(Elm327Client.UchSnapshot snapshot,
                               boolean onlyFirst) {
        saveUchBackup(snapshot, onlyFirst, "uch_backup");
    }

    private void saveUchBackup(Elm327Client.UchSnapshot snapshot,
                               boolean onlyFirst, String prefsName) {
        android.content.SharedPreferences prefs =
                getSharedPreferences(prefsName, MODE_PRIVATE);
        if (onlyFirst && prefs.contains("config")
                && prefs.contains("parameters_saved")) return;
        android.content.SharedPreferences.Editor editor = prefs.edit();
        if (!onlyFirst || !prefs.contains("config")) {
            editor.putString("identification", snapshot.identification);
            editor.putString("config", snapshot.configHex);
            editor.putString("factory", snapshot.factoryConfigHex);
            for (UchCatalog.Config config : UchCatalog.Config.values()) {
                Boolean value = snapshot.values.get(config.name());
                editor.putBoolean(config.name(), value != null && value);
            }
        }
        for (UchCatalog.Parameter parameter
                : UchCatalog.Parameter.values()) {
            Integer raw = snapshot.parameters.get(parameter.name());
            if (raw != null) {
                editor.putInt("param_" + parameter.name(), raw);
            }
        }
        editor.putBoolean("parameters_saved", true);
        editor.apply();
    }

    private List<UchStandardReview.Item> uchStandardDifferences() {
        return UchStandardReview.differences(
                uchConfigState, uchParameterState);
    }

    private void refreshUchStandardReview() {
        if (uchStandardList == null || uchStandardStatusView == null) {
            return;
        }
        uchStandardList.removeAllViews();
        if (!uchRead) {
            uchStandardStatusView.setText("Ler UCH • "
                    + UchStandardReview.comparableCount()
                    + " comparáveis • "
                    + UchStandardReview.adjustableCount()
                    + " ajustáveis");
            return;
        }
        List<UchStandardReview.Item> differences =
                uchStandardDifferences();
        int adjustable = 0;
        int selected = 0;
        for (UchStandardReview.Item item : differences) {
            if (item.adjustable) {
                adjustable++;
                if (Boolean.TRUE.equals(
                        uchStandardSelection.get(item.key))) {
                    selected++;
                }
            }
        }
        uchStandardStatusView.setText(differences.isEmpty()
                ? "Tudo no padrão • "
                        + UchStandardReview.comparableCount()
                        + " comparáveis"
                : "Diferente do padrão: " + differences.size()
                        + " • Ajustáveis: " + adjustable
                        + " • Selecionados: " + selected);
        uchStandardStatusView.setTextColor(
                differences.isEmpty() ? GREEN : AMBER);
        for (UchStandardReview.Item item : differences) {
            LinearLayout row = column();
            row.setBackground(rounded(Color.rgb(15, 23, 36), dp(16),
                    item.adjustable ? CARD_BORDER : RED));
            row.setPadding(dp(14), dp(8), dp(14), dp(8));
            row.setMinimumHeight(dp(64));
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(4), 0, dp(4));
            row.setLayoutParams(lp);
            if (item.adjustable) {
                CheckBox box = check(row, item.describe());
                box.setTextSize(15);
                box.setChecked(Boolean.TRUE.equals(
                        uchStandardSelection.get(item.key)));
                box.setOnCheckedChangeListener((button, checked) -> {
                    uchStandardSelection.put(item.key, checked);
                    refreshUchStandardReview();
                });
            } else {
                row.setClickable(true);
                row.setFocusable(true);
                row.setContentDescription(
                        item.title + " • não ajustável");
                row.setOnClickListener(v -> toast(
                        item.title + " • não ajustável"));
                row.addView(text(item.describe(), 15, TEXT, true));
                row.addView(text("Não ajustável", 13, RED, true));
            }
            uchStandardList.addView(row);
        }
    }

    private void selectAllUchStandard(boolean selected) {
        if (!uchRead) { toast("Ler UCH primeiro"); return; }
        for (UchStandardReview.Item item : uchStandardDifferences()) {
            if (item.adjustable) {
                uchStandardSelection.put(item.key, selected);
            }
        }
        refreshUchStandardReview();
    }

    private List<UchStandardReview.Item> selectedUchStandardItems() {
        List<UchStandardReview.Item> selected = new ArrayList<>();
        for (UchStandardReview.Item item : uchStandardDifferences()) {
            if (item.adjustable && Boolean.TRUE.equals(
                    uchStandardSelection.get(item.key))) {
                selected.add(item);
            }
        }
        return selected;
    }

    private void confirmApplyUchStandard() {
        if (!uchRead || lastUchSnapshot == null) {
            toast("Ler UCH primeiro"); return;
        }
        if (liveRunning) { toast("Parar leitura contínua"); return; }
        if (busy) { toast("Aguardando operação"); return; }
        if (!requireConnected()) return;
        List<UchStandardReview.Item> selected =
                selectedUchStandardItems();
        if (selected.isEmpty()) {
            toast("Selecionar item diferente do padrão");
            return;
        }
        saveUchBackup(lastUchSnapshot, false,
                "uch_standard_backup");
        LinearLayout box = column();
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        for (UchStandardReview.Item item : selected) {
            box.addView(body(item.describe()));
        }
        CheckBox parked = check(box, "Carro parado • freio • neutro");
        CheckBox ignition = check(box,
                "Motor desligado • ignição ligada");
        CheckBox backup = check(box, "Backup pré-ajuste salvo");
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Deseja fazer o ajuste? • "
                        + selected.size())
                .setView(scroll)
                .setPositiveButton("Aplicar", null)
                .setNegativeButton("Cancelar", null).create();
        dialog.setOnShowListener(d -> {
            Button ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            ok.setEnabled(false);
            Runnable refresh = () -> ok.setEnabled(
                    parked.isChecked() && ignition.isChecked()
                            && backup.isChecked());
            parked.setOnCheckedChangeListener(
                    (b, checked) -> refresh.run());
            ignition.setOnCheckedChangeListener(
                    (b, checked) -> refresh.run());
            backup.setOnCheckedChangeListener(
                    (b, checked) -> refresh.run());
            ok.setOnClickListener(v -> {
                dialog.dismiss();
                applyUchStandard(selected);
            });
        });
        dialog.show();
    }

    private void applyUchStandard(
            List<UchStandardReview.Item> selected) {
        busy = true; updateBusyUi();
        uchStatusView.setText("Aplicando padrão • 0/"
                + selected.size());
        io.execute(() -> {
            Elm327Client.UchSnapshot snapshot = lastUchSnapshot;
            int applied = 0;
            try {
                for (UchStandardReview.Item item : selected) {
                    if (item.config != null) {
                        snapshot = elm.writeUchConfig(item.config,
                                item.standardEnabled,
                                item.currentEnabled);
                    } else {
                        snapshot = elm.writeUchParameter(item.parameter,
                                item.standardRaw, item.currentRaw);
                    }
                    applied++;
                    int done = applied;
                    Elm327Client.UchSnapshot current = snapshot;
                    ui.post(() -> {
                        lastUchSnapshot = current;
                        uchConfigState.clear();
                        uchConfigState.putAll(current.values);
                        uchParameterState.clear();
                        uchParameterState.putAll(current.parameters);
                        uchStatusView.setText("Aplicando padrão • "
                                + done + "/" + selected.size());
                    });
                }
                for (UchStandardReview.Item item : selected) {
                    uchStandardSelection.remove(item.key);
                }
                Elm327Client.UchSnapshot result = snapshot;
                int total = applied;
                ui.post(() -> applyUchSnapshot(result,
                        "Padrão aplicado • " + total));
            } catch (Exception e) {
                Elm327Client.UchSnapshot refreshed = snapshot;
                try {
                    refreshed = elm.readUch();
                } catch (Exception ignored) {
                    // Mantém a última leitura verificada.
                }
                Elm327Client.UchSnapshot result = refreshed;
                int total = applied;
                ui.post(() -> {
                    if (result != null) {
                        applyUchSnapshot(result,
                                "Ajuste interrompido • " + total);
                    }
                    uchStatusView.setText("Falha após " + total
                            + ": " + e.getMessage());
                    toast("Falha após " + total + ": "
                            + e.getMessage());
                });
            } finally {
                busy = false; ui.post(this::updateBusyUi);
            }
        });
    }

    private void restoreUchStandardBackup() {
        android.content.SharedPreferences prefs = getSharedPreferences(
                "uch_standard_backup", MODE_PRIVATE);
        if (!prefs.contains("config")) {
            toast("Sem backup pré-ajuste"); return;
        }
        if (!uchRead) { toast("Ler UCH primeiro"); return; }
        if (liveRunning) { toast("Parar leitura contínua"); return; }
        if (busy) { toast("Aguardando operação"); return; }
        if (!requireConnected()) return;
        LinearLayout box = column();
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        box.addView(body("Somente itens ajustáveis"));
        CheckBox parked = check(box, "Carro parado • freio • neutro");
        CheckBox ignition = check(box,
                "Motor desligado • ignição ligada");
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Restaurar pré-ajuste").setView(box)
                .setPositiveButton("Restaurar", null)
                .setNegativeButton("Cancelar", null).create();
        dialog.setOnShowListener(d -> {
            Button ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            ok.setEnabled(false);
            Runnable refresh = () -> ok.setEnabled(
                    parked.isChecked() && ignition.isChecked());
            parked.setOnCheckedChangeListener(
                    (b, checked) -> refresh.run());
            ignition.setOnCheckedChangeListener(
                    (b, checked) -> refresh.run());
            ok.setOnClickListener(v -> {
                dialog.dismiss();
                runRestoreUchStandardBackup(prefs);
            });
        });
        dialog.show();
    }

    private void runRestoreUchStandardBackup(
            android.content.SharedPreferences prefs) {
        busy = true; updateBusyUi();
        uchStatusView.setText("Restaurando pré-ajuste");
        io.execute(() -> {
            try {
                Elm327Client.UchSnapshot snapshot = null;
                int restored = 0;
                for (UchCatalog.Config config
                        : UchCatalog.Config.values()) {
                    if (!UchStandardReview.adjustable(config)) continue;
                    boolean target = prefs.getBoolean(
                            config.name(), false);
                    Boolean current = uchConfigState.get(config.name());
                    if (current != null && current != target) {
                        snapshot = elm.writeUchConfig(
                                config, target, current);
                        uchConfigState.put(config.name(), target);
                        restored++;
                    }
                }
                for (UchCatalog.Parameter parameter
                        : UchCatalog.Parameter.values()) {
                    if (!parameter.writable || !prefs.contains(
                            "param_" + parameter.name())) {
                        continue;
                    }
                    int target = prefs.getInt(
                            "param_" + parameter.name(), -1);
                    Integer current =
                            uchParameterState.get(parameter.name());
                    if (current != null && current != target
                            && target >= parameter.minRaw
                            && target <= parameter.maxRaw) {
                        snapshot = elm.writeUchParameter(
                                parameter, target, current);
                        uchParameterState.put(parameter.name(), target);
                        restored++;
                    }
                }
                if (snapshot == null) snapshot = elm.readUch();
                Elm327Client.UchSnapshot result = snapshot;
                int total = restored;
                ui.post(() -> applyUchSnapshot(result,
                        "Pré-ajuste restaurado • " + total));
            } catch (Exception e) {
                ui.post(() -> {
                    uchStatusView.setText(
                            "Falha: " + e.getMessage());
                    toast("Falha: " + e.getMessage());
                });
            } finally {
                busy = false; ui.post(this::updateBusyUi);
            }
        });
    }

    private void confirmUchActuator(UchCatalog.Actuator actuator) {
        if (!uchRead) { toast("Ler UCH primeiro"); return; }
        if (liveRunning) { toast("Parar leitura contínua"); return; }
        if (busy) { toast("Aguardando operação"); return; }
        if (!requireConnected()) return;
        LinearLayout box = column();
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        CheckBox parked = check(box, "Carro parado • freio • neutro");
        CheckBox ignition = check(box, "Motor desligado • ignição ligada");
        CheckBox area = check(box, "Área livre");
        CheckBox understood = check(box, "Aciona a peça");
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(actuator.title).setView(box)
                .setPositiveButton("Testar", null)
                .setNegativeButton("Cancelar", null).create();
        dialog.setOnShowListener(d -> {
            Button ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            ok.setEnabled(false);
            Runnable refresh = () -> ok.setEnabled(
                    parked.isChecked() && ignition.isChecked()
                            && area.isChecked() && understood.isChecked());
            parked.setOnCheckedChangeListener((b, checked) -> refresh.run());
            ignition.setOnCheckedChangeListener((b, checked) -> refresh.run());
            area.setOnCheckedChangeListener((b, checked) -> refresh.run());
            understood.setOnCheckedChangeListener((b, checked) -> refresh.run());
            ok.setOnClickListener(v -> {
                dialog.dismiss();
                runUchActuator(actuator);
            });
        });
        dialog.show();
    }

    private void runUchActuator(UchCatalog.Actuator actuator) {
        busy = true; updateBusyUi();
        uchStatusView.setText("Testando: " + actuator.title);
        io.execute(() -> {
            try {
                String result = elm.executeUchActuator(actuator);
                ui.post(() -> uchStatusView.setText(result));
            } catch (Exception e) {
                ui.post(() -> uchStatusView.setText("Falha: " + e.getMessage()));
            } finally {
                busy = false; ui.post(this::updateBusyUi);
            }
        });
    }

    private void confirmUchConfig(UchCatalog.Config config) {
        if (!uchRead || !uchConfigState.containsKey(config.name())) {
            toast("Ler UCH primeiro"); return;
        }
        if (liveRunning) { toast("Parar leitura contínua"); return; }
        if (busy) { toast("Aguardando operação"); return; }
        if (!requireConnected()) return;
        boolean current = uchConfigState.get(config.name());
        boolean target = !current;
        LinearLayout box = column();
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        box.addView(body(config.label(current)
                + " → " + config.label(target)));
        CheckBox parked = check(box, "Carro parado • freio • neutro");
        CheckBox ignition = check(box, "Motor desligado • ignição ligada");
        CheckBox backup = check(box, "Backup atual será salvo antes");
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(config.title).setView(box)
                .setPositiveButton("Salvar", null)
                .setNegativeButton("Cancelar", null).create();
        dialog.setOnShowListener(d -> {
            Button ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            ok.setEnabled(false);
            Runnable refresh = () -> ok.setEnabled(
                    parked.isChecked() && ignition.isChecked()
                            && backup.isChecked());
            parked.setOnCheckedChangeListener((b, checked) -> refresh.run());
            ignition.setOnCheckedChangeListener((b, checked) -> refresh.run());
            backup.setOnCheckedChangeListener((b, checked) -> refresh.run());
            ok.setOnClickListener(v -> {
                dialog.dismiss();
                writeUchConfig(config, target, current);
            });
        });
        dialog.show();
    }

    private void writeUchConfig(UchCatalog.Config config,
                                boolean target, boolean current) {
        if (lastUchSnapshot != null) {
            saveUchBackup(lastUchSnapshot, false);
        }
        busy = true; updateBusyUi();
        uchStatusView.setText("Salvando: " + config.title);
        io.execute(() -> {
            try {
                Elm327Client.UchSnapshot snapshot =
                        elm.writeUchConfig(config, target, current);
                ui.post(() -> applyUchSnapshot(snapshot, "Configuração salva"));
            } catch (Exception e) {
                ui.post(() -> uchStatusView.setText("Falha: " + e.getMessage()));
            } finally {
                busy = false; ui.post(this::updateBusyUi);
            }
        });
    }


    private void confirmUchParameter(UchCatalog.Parameter parameter) {
        if (!parameter.writable) {
            toast("Somente leitura: escala não confirmada");
            return;
        }
        if (!uchRead || !uchParameterState.containsKey(parameter.name())) {
            toast("Ler UCH primeiro"); return;
        }
        if (liveRunning) { toast("Parar leitura contínua"); return; }
        if (busy) { toast("Aguardando operação"); return; }
        if (!requireConnected()) return;
        int currentRaw = uchParameterState.get(parameter.name());
        LinearLayout box = column();
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        box.addView(body("Atual: " + parameter.formatRaw(currentRaw)));
        box.addView(body("Limite: " + parameter.rangeText()));
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setText(String.format(Locale.US, "%.2f",
                parameter.value(currentRaw))
                .replaceAll("0+$", "").replaceAll("\\.$", ""));
        input.setSelectAllOnFocus(true);
        box.addView(input);
        CheckBox parked = check(box, "Carro parado • freio • neutro");
        CheckBox ignition = check(box, "Motor desligado • ignição ligada");
        CheckBox backup = check(box, "Backup atual será salvo antes");
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(parameter.title).setView(box)
                .setPositiveButton("Salvar", null)
                .setNegativeButton("Cancelar", null).create();
        dialog.setOnShowListener(d -> {
            Button ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            ok.setEnabled(false);
            Runnable refresh = () -> ok.setEnabled(
                    parked.isChecked() && ignition.isChecked()
                            && backup.isChecked());
            parked.setOnCheckedChangeListener((b, checked) -> refresh.run());
            ignition.setOnCheckedChangeListener((b, checked) -> refresh.run());
            backup.setOnCheckedChangeListener((b, checked) -> refresh.run());
            ok.setOnClickListener(v -> {
                try {
                    double value = Double.parseDouble(input.getText()
                            .toString().trim().replace(',', '.'));
                    int raw = parameter.raw(value);
                    if (Math.abs(parameter.value(raw) - value) > 0.001) {
                        toast("Valor não exato na escala: "
                                + parameter.formatRaw(raw));
                        return;
                    }
                    if (raw < parameter.minRaw
                            || raw > parameter.maxRaw) {
                        toast("Fora do limite: " + parameter.rangeText());
                        return;
                    }
                    dialog.dismiss();
                    writeUchParameter(parameter, raw, currentRaw);
                } catch (NumberFormatException e) {
                    toast("Valor inválido");
                }
            });
        });
        dialog.show();
    }

    private void writeUchParameter(UchCatalog.Parameter parameter,
                                   int raw, int currentRaw) {
        if (lastUchSnapshot != null) {
            saveUchBackup(lastUchSnapshot, false);
        }
        busy = true; updateBusyUi();
        uchStatusView.setText("Salvando: " + parameter.title);
        io.execute(() -> {
            try {
                Elm327Client.UchSnapshot snapshot =
                        elm.writeUchParameter(parameter, raw, currentRaw);
                ui.post(() -> applyUchSnapshot(snapshot,
                        "Parâmetro salvo"));
            } catch (Exception e) {
                ui.post(() -> uchStatusView.setText(
                        "Falha: " + e.getMessage()));
            } finally {
                busy = false; ui.post(this::updateBusyUi);
            }
        });
    }

    private void restoreUchBackup() {
        android.content.SharedPreferences prefs =
                getSharedPreferences("uch_backup", MODE_PRIVATE);
        if (!prefs.contains("config")) { toast("Sem backup"); return; }
        if (!uchRead) { toast("Ler UCH primeiro"); return; }
        String backupId = prefs.getString("identification", "");
        if (lastUchSnapshot == null
                || !backupId.equals(lastUchSnapshot.identification)) {
            toast("Backup de outra UCH/identificação; não restaurar");
            return;
        }
        if (liveRunning) { toast("Parar leitura contínua"); return; }
        if (busy) { toast("Aguardando operação"); return; }
        if (!requireConnected()) return;
        new AlertDialog.Builder(this)
                .setTitle("Restaurar backup")
                .setMessage("Configurações UCH")
                .setPositiveButton("Restaurar", (d, w) -> {
                    busy = true; updateBusyUi();
                    io.execute(() -> {
                        try {
                            Elm327Client.UchSnapshot snapshot = null;
                            for (UchCatalog.Config config
                                    : UchCatalog.Config.values()) {
                                boolean target = prefs.getBoolean(
                                        config.name(), false);
                                Boolean current = uchConfigState.get(config.name());
                                if (current != null && current != target) {
                                    snapshot = elm.writeUchConfig(
                                            config, target, current);
                                    uchConfigState.put(config.name(), target);
                                }
                            }
                            for (UchCatalog.Parameter parameter
                                    : UchCatalog.Parameter.values()) {
                                if (!parameter.writable || !prefs.contains(
                                        "param_" + parameter.name())) {
                                    continue;
                                }
                                int target = prefs.getInt(
                                        "param_" + parameter.name(), -1);
                                Integer current = uchParameterState.get(
                                        parameter.name());
                                if (current != null && current != target
                                        && target >= parameter.minRaw
                                        && target <= parameter.maxRaw) {
                                    snapshot = elm.writeUchParameter(
                                            parameter, target, current);
                                    uchParameterState.put(
                                            parameter.name(), target);
                                }
                            }
                            if (snapshot == null) snapshot = elm.readUch();
                            Elm327Client.UchSnapshot result = snapshot;
                            ui.post(() -> applyUchSnapshot(result,
                                    "Backup restaurado"));
                        } catch (Exception e) {
                            ui.post(() -> uchStatusView.setText(
                                    "Falha: " + e.getMessage()));
                        } finally {
                            busy = false; ui.post(this::updateBusyUi);
                        }
                    });
                })
                .setNegativeButton("Cancelar", null).show();
    }

    /**
     * Pagina do Terminal inteira: sem titulo, perfil, aviso nem
     * cartao de conexao; so status de conexao, terminal e log
     * (alem das abas de navegacao). Atuadores mantem o compacto.
     */
    private void applyHeaderVisibility() {
        boolean hide = currentModule == 4
                || (currentModule == 0 && currentSection == 1);
        for (View view : compactHiddenViews) {
            view.setVisibility(hide ? View.GONE : View.VISIBLE);
        }
    }

    private void showModule(int module) {
        currentModule = module;
        applyHeaderVisibility();
        if (motorSection != null) {
            motorSection.setVisibility(module == 0
                    ? View.VISIBLE : View.GONE);
        }
        if (uchSection != null) {
            uchSection.setVisibility(module == 1
                    ? View.VISIBLE : View.GONE);
        }
        if (panelSection != null) {
            panelSection.setVisibility(module == 2
                    ? View.VISIBLE : View.GONE);
        }
        if (mileageSection != null) {
            mileageSection.setVisibility(module == 3
                    ? View.VISIBLE : View.GONE);
        }
        if (terminalSection != null) {
            terminalSection.setVisibility(module == 4
                    ? View.VISIBLE : View.GONE);
        }
        styleTab(motorTab, module == 0);
        styleTab(uchTab, module == 1);
        styleTab(panelTab, module == 2);
        styleTab(mileageTab, module == 3);
        styleTab(terminalTab, module == 4);
        if (module == 4) refreshTerminalLog();
    }

    /** 0 = Dados ao vivo (com gráfico), 1 = Atuadores. */
    private void showSection(int section) {
        currentSection = section;
        applyHeaderVisibility();
        if (sensorsSection != null) {
            sensorsSection.setVisibility(
                    section == 0 ? View.VISIBLE : View.GONE);
        }
        if (actuatorsSection != null) {
            actuatorsSection.setVisibility(
                    section == 1 ? View.VISIBLE : View.GONE);
        }
        boolean compact = section == 1;
        if (modelFrame != null) {
            modelFrame.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(compact ? 230 : 300)));
        }
        if (modelMarkerView != null) {
            modelMarkerView.setVisibility(modelMarkerVisible
                    ? View.VISIBLE : View.GONE);
            if (modelMarkerVisible) modelMarkerView.bringToFront();
        }
        if (modelRecenterButton != null) {
            modelRecenterButton.setVisibility(
                    compact ? View.GONE : View.VISIBLE);
        }
        styleTab(sensorsTab, section == 0);
        styleTab(actuatorsTab, section == 1);
        if (section == 0) refreshChart();
    }

    private void styleTab(Button button, boolean active) {
        if (button == null) return;
        if (active) {
            GradientDrawable bg = new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{Color.rgb(2, 132, 199), Color.rgb(8, 145, 178)});
            bg.setCornerRadius(dp(16));
            button.setBackground(bg);
            button.setTextColor(Color.WHITE);
        } else {
            button.setBackground(rounded(Color.rgb(17, 25, 38), dp(16),
                    CARD_BORDER));
            button.setTextColor(TEXT);
        }
    }

    private void selectTest(DdtDefinition.RealTest test) {
        if (testingTest != null && test != testingTest) return;
        selectedTest = test;
        if (testingTest == null) resultTest = null;
        modelOverlayLabel = test.title;
        modelMarkerKey = test.name();
        modelMarkerVisible = true;
        car3d.setSelectedTest(test);
        setCarVisualState(testingTest == test
                ? Car3DView.VisualState.RUNNING
                : Car3DView.VisualState.SELECTED);
        if (testStatusView != null && testingTest == null) {
            testStatusView.setText("Selecionado: " + test.title);
            testStatusView.setTextColor(ACCENT);
        }
        refreshActuatorSelection();
    }

    private void styleQuickButton(Button button, String label,
                                  boolean selected, boolean testing,
                                  boolean result, boolean confirmed) {
        if (button == null) return;
        button.setSelected(selected || testing);
        if (testing) {
            button.setText("● " + label);
            button.setBackground(rounded(
                    pulseOn ? Color.rgb(180, 83, 9)
                            : Color.rgb(120, 53, 15),
                    dp(14), AMBER, pulseOn ? 4 : 2));
            button.setTextColor(Color.WHITE);
            button.setScaleX(pulseOn ? 1.04f : 1f);
            button.setScaleY(pulseOn ? 1.04f : 1f);
        } else if (result) {
            button.setText((confirmed ? "✓ " : "✕ ") + label);
            button.setBackground(rounded(
                    confirmed ? Color.rgb(5, 46, 22)
                            : Color.rgb(69, 10, 10),
                    dp(14), confirmed ? GREEN : RED, 3));
            button.setTextColor(Color.WHITE);
            button.setScaleX(1f);
            button.setScaleY(1f);
        } else if (selected) {
            button.setText("● " + label);
            button.setBackground(rounded(Color.rgb(8, 47, 73),
                    dp(14), ACCENT, 3));
            button.setTextColor(Color.WHITE);
            button.setScaleX(1f);
            button.setScaleY(1f);
        } else {
            button.setText(label);
            button.setBackground(rounded(Color.rgb(17, 25, 38),
                    dp(14), CARD_BORDER, 1));
            button.setTextColor(TEXT);
            button.setScaleX(1f);
            button.setScaleY(1f);
        }
    }

    private void refreshActuatorSelection() {
        for (DdtDefinition.RealTest test : actuatorTests()) {
            boolean selected = test == selectedTest;
            boolean testing = test == testingTest;
            boolean result = test == resultTest && testingTest == null;
            List<Button> buttons = actuatorQuickButtons.get(test);
            if (buttons != null) {
                for (Button button : buttons) {
                    String label = compactLabel(test);
                    styleQuickButton(button, label, selected, testing,
                            result, resultConfirmed);
                }
            }

            List<LinearLayout> cards = actuatorCards.get(test);
            if (cards != null) {
                for (LinearLayout card : cards) {
                    // Cartões de grupo aparecem uma vez por teste do grupo;
                    // o estado final é recalculado abaixo por cartão único.
                    card.setSelected(selected || testing);
                }
            }
        }


        // Rótulos de grupo uma única vez, pelo estado de qualquer item.
        Map<TextView, List<DdtDefinition.RealTest>> labelTests =
                new java.util.IdentityHashMap<>();
        for (Map.Entry<DdtDefinition.RealTest, List<TextView>> e
                : actuatorSelectionLabels.entrySet()) {
            for (TextView label : e.getValue()) {
                List<DdtDefinition.RealTest> tests = labelTests.get(label);
                if (tests == null) {
                    tests = new ArrayList<>();
                    labelTests.put(label, tests);
                }
                tests.add(e.getKey());
            }
        }
        for (Map.Entry<TextView, List<DdtDefinition.RealTest>> e
                : labelTests.entrySet()) {
            TextView label = e.getKey();
            boolean testing = e.getValue().contains(testingTest);
            boolean selected = e.getValue().contains(selectedTest);
            boolean result = testingTest == null
                    && e.getValue().contains(resultTest);
            Object tag = label.getTag();
            String base = tag == null ? "" : tag.toString();
            if (testing) {
                label.setText(base + " • ● TESTANDO");
                label.setTextColor(AMBER);
            } else if (result) {
                label.setText(base + (resultConfirmed
                        ? " • ✓ CONCLUÍDO" : " • ✕ FALHA"));
                label.setTextColor(resultConfirmed ? GREEN : RED);
            } else if (selected) {
                label.setText(base + " • ● SELECIONADO");
                label.setTextColor(ACCENT);
            } else {
                label.setText(base);
                label.setTextColor(MUTED);
            }
        }

        // Fundo/borda dos cartões, sem duplicar cartão de grupo.
        java.util.Set<LinearLayout> seen =
                java.util.Collections.newSetFromMap(
                        new java.util.IdentityHashMap<>());
        for (Map.Entry<DdtDefinition.RealTest, List<LinearLayout>> e
                : actuatorCards.entrySet()) {
            for (LinearLayout card : e.getValue()) {
                if (!seen.add(card)) continue;
                boolean testing = false;
                boolean selected = false;
                boolean result = false;
                for (Map.Entry<DdtDefinition.RealTest,
                        List<LinearLayout>> other
                        : actuatorCards.entrySet()) {
                    if (!other.getValue().contains(card)) continue;
                    testing |= other.getKey() == testingTest;
                    selected |= other.getKey() == selectedTest;
                    result |= other.getKey() == resultTest
                            && testingTest == null;
                }
                if (testing) {
                    card.setBackground(rounded(
                            pulseOn ? Color.rgb(69, 26, 3)
                                    : Color.rgb(41, 20, 4),
                            dp(16), AMBER, pulseOn ? 4 : 3));
                } else if (result) {
                    card.setBackground(rounded(
                            resultConfirmed ? Color.rgb(5, 46, 22)
                                    : Color.rgb(69, 10, 10),
                            dp(16), resultConfirmed ? GREEN : RED, 3));
                } else if (selected) {
                    card.setBackground(rounded(Color.rgb(8, 47, 73),
                            dp(16), ACCENT, 3));
                } else {
                    card.setBackground(rounded(Color.rgb(15, 23, 36),
                            dp(16), CARD_BORDER, 1));
                }
                card.setSelected(selected || testing);
            }
        }
        refreshGroupActionButtons();
    }

    private void refreshGroupActionButtons() {
        for (GroupActionButton group : groupActionButtons) {
            boolean testing = false;
            for (DdtDefinition.RealTest test : group.tests) {
                testing |= test == testingTest;
            }
            boolean ok = motorIdentified && !busy && !testing;
            group.button.setEnabled(ok);
            group.button.setText(testing ? "Testando"
                    : ok ? "Testar" : "Bloqueado");
            group.button.setContentDescription(testing
                    ? "Teste em andamento"
                    : ok ? "Testar selecionado"
                    : "Bloqueado: identificar motor 6180 primeiro");
        }
    }

    private void selectUchActuator(UchCatalog.Actuator actuator) {
        selectedUchActuator = actuator;
        modelOverlayLabel = actuator.title;
        modelMarkerKey = "UCH";
        modelMarkerVisible = true;
        refreshModelOverlay();
        if (uchActuatorStatusView != null) {
            uchActuatorStatusView.setText(
                    "Selecionado: " + actuator.title);
        }
        refreshUchActuatorSelection();
    }

    private void refreshUchActuatorSelection() {
        for (Map.Entry<UchCatalog.Actuator, LinearLayout> entry
                : uchActuatorCards.entrySet()) {
            boolean selected = entry.getKey() == selectedUchActuator;
            LinearLayout item = entry.getValue();
            item.setSelected(selected);
            item.setContentDescription((selected ? "Selecionado: "
                    : "Selecionar ") + entry.getKey().title);
            item.setBackground(rounded(
                    selected ? Color.rgb(8, 47, 73)
                            : Color.rgb(15, 23, 36),
                    dp(16), selected ? ACCENT : CARD_BORDER,
                    selected ? 3 : 1));
            TextView label =
                    uchActuatorSelectionLabels.get(entry.getKey());
            if (label != null) {
                label.setText(selected ? "● SELECIONADO"
                        : "○ Toque para selecionar");
                label.setTextColor(selected ? ACCENT : MUTED);
            }
        }
    }

    private void selectSensor(String key, String name,
                              Car3DView.SensorPoint point) {
        selectedSensorKey = key;
        selectChartSensorFromKey(key);
        modelOverlayLabel = name;
        modelMarkerKey = point.name();
        modelMarkerVisible = true;
        car3d.setSelectedSensor(point);
        refreshModelOverlay();
        if (sensorStatusView != null) {
            sensorStatusView.setText("Selecionado: " + name);
        }
        refreshSensorSelection();
    }

    private void refreshSensorSelection() {
        for (Map.Entry<String, LinearLayout> entry
                : sensorCards.entrySet()) {
            boolean selected = entry.getKey().equals(selectedSensorKey);
            LinearLayout item = entry.getValue();
            item.setSelected(selected);
            item.setBackground(rounded(
                    selected ? Color.rgb(8, 47, 73)
                            : Color.rgb(15, 23, 36),
                    dp(16), selected ? ACCENT : CARD_BORDER,
                    selected ? 3 : 1));
            TextView label = sensorSelectionLabels.get(entry.getKey());
            if (label != null) {
                label.setText(selected
                        ? "● SELECIONADO • GRÁFICO ACIMA" : "");
                label.setTextColor(ACCENT);
            }
        }
    }

    private Car3DView.SensorPoint sensorPoint(SensorCatalog.Sensor sensor) {
        switch (sensor.pid) {
            case 0x0C:
            case 0x1F: return Car3DView.SensorPoint.RPM;
            case 0x0D:
            case 0x21: return Car3DView.SensorPoint.SPEED;
            case 0x05: return Car3DView.SensorPoint.COOLANT;
            case 0x0F: return Car3DView.SensorPoint.INTAKE;
            case 0x11:
            case 0x45:
            case 0x4C: return Car3DView.SensorPoint.THROTTLE;
            case 0x49:
            case 0x4A: return Car3DView.SensorPoint.PEDAL;
            case 0x0B:
            case 0x33: return Car3DView.SensorPoint.MAP;
            case 0x14: return Car3DView.SensorPoint.LAMBDA1;
            case 0x15: return Car3DView.SensorPoint.LAMBDA2;
            case 0x42: return Car3DView.SensorPoint.VOLTAGE;
            case 0x06:
            case 0x07:
            case 0x2F: return Car3DView.SensorPoint.FUEL_TRIM;
            case 0x0E: return Car3DView.SensorPoint.TIMING;
            case 0x04: return Car3DView.SensorPoint.LOAD;
            default: return Car3DView.SensorPoint.KNOCK;
        }
    }

    private Car3DView.SensorPoint sensorPoint(String point) {
        try {
            return Car3DView.SensorPoint.valueOf(point);
        } catch (Exception e) {
            return Car3DView.SensorPoint.KNOCK;
        }
    }

    // ================= Teste de atuador =================

    private void identifyMotor() {
        // Auditoria D: tentativa manual libera nova leitura V42.
        skipV42 = false;
        if (liveRunning) { toast("Parar leitura contínua"); return; }
        if (busy) { toast("Aguardando operação"); return; }
        if (!requireConnected()) return;
        busy = true; updateBusyUi();
        testStatusView.setText("Identificando motor (6180)...");
        io.execute(() -> {
            try {
                String result = elm.identifyMotor(definition);
                motorIdentified = true;
                ui.post(() -> {
                    testStatusView.setText(result);
                    testStatusView.setTextColor(GREEN);
                    toast(result);
                    updateActuatorAvailability();
                });
            } catch (Exception e) {
                motorIdentified = false;
                ui.post(() -> {
                    testStatusView.setText("Motor não identificado: "
                            + e.getMessage());
                    testStatusView.setTextColor(RED);
                    toast("Motor não identificado: " + e.getMessage());
                    updateActuatorAvailability();
                });
            } finally {
                busy = false; ui.post(this::updateBusyUi);
            }
        });
    }

    /** Sem 6180 compativel do modulo, Testar fica desabilitado. */
    private void updateActuatorAvailability() {
        for (Map.Entry<DdtDefinition.RealTest, List<Button>> e
                : actuatorTestButtons.entrySet()) {
            DdtDefinition.TestPlan plan = definition.plans.get(e.getKey());
            boolean testing = e.getKey() == testingTest;
            boolean ok = motorIdentified && plan != null
                    && plan.executable() && !busy && !testing;
            for (Button button : e.getValue()) {
                button.setEnabled(ok);
                button.setText(testing ? "Testando"
                        : ok ? "Testar" : "Bloqueado");
                button.setContentDescription(testing
                        ? "Teste em andamento"
                        : ok ? "Testar " + e.getKey().title
                        : "Bloqueado: identificar motor 6180 primeiro");
            }
        }
        for (List<Button> buttons : cylinderTestButtons.values()) {
            for (Button button : buttons) {
                button.setEnabled(motorIdentified && !busy);
                button.setText(motorIdentified ? "Testar" : "Bloqueado");
            }
        }
        for (List<Button> buttons : actuatorQuickButtons.values()) {
            for (Button button : buttons) {
                button.setEnabled(!busy);
            }
        }
        for (List<Button> buttons : cylinderQuickButtons.values()) {
            for (Button button : buttons) {
                button.setEnabled(!busy);
            }
        }
        refreshGroupActionButtons();
        for (Map.Entry<UchCatalog.Actuator, Button> e
                : uchTestButtons.entrySet()) {
            e.getValue().setEnabled(uchRead && !busy);
            e.getValue().setText(uchRead ? "Testar" : "Bloqueado");
            e.getValue().setContentDescription(uchRead ? "Testar UCH"
                    : "Bloqueado: Ler UCH e identificar 6180 primeiro");
        }
    }

    private void confirmTest(DdtDefinition.RealTest test) {
        confirmTest(test, 0);
    }

    private void confirmTest(DdtDefinition.RealTest test, int cylinder) {
        if (!motorIdentified) {
            toast("Bloqueado: identificar motor (6180) primeiro");
            return;
        }
        DdtDefinition.TestPlan plan = definition.plans.get(test);
        if (plan == null || !plan.executable()) {
            showMessage("Teste indisponível",
                    plan == null ? test.title : plan.describe());
            return;
        }
        if (liveRunning) {
            toast("Parar leitura contínua");
            return;
        }
        if (busy) { toast("Aguardando operação"); return; }
        if (!requireConnected()) return;

        LinearLayout box = column();
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        Car3DView model = new Car3DView(this);
        model.setSelectedTest(test);
        model.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(240)));
        box.addView(model);
        box.addView(body(cylinder > 0
                ? "Cilindro " + cylinder + " • Bico • 3 s"
                : "Duração: 3 s"));
        if (test.optionalEquipment) {
            box.addView(body("Equipamento opcional"));
        }
        CheckBox parked = check(box, "Carro parado • freio • neutro");
        CheckBox ignition = check(box, "Motor desligado • ignição ligada");
        CheckBox area = check(box, "Área livre");
        CheckBox understood = check(box, "Aciona a peça");
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(cylinder > 0
                        ? "Cilindro " + cylinder : test.title)
                .setView(box)
                .setPositiveButton("Testar", null)
                .setNegativeButton("Cancelar", null)
                .create();
        dialog.setOnShowListener(d -> {
            Button ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            ok.setEnabled(false);
            Runnable refresh = () -> ok.setEnabled(
                    parked.isChecked() && ignition.isChecked()
                            && area.isChecked() && understood.isChecked());
            parked.setOnCheckedChangeListener((b, checked) -> refresh.run());
            ignition.setOnCheckedChangeListener((b, checked) -> refresh.run());
            area.setOnCheckedChangeListener((b, checked) -> refresh.run());
            understood.setOnCheckedChangeListener((b, checked) -> refresh.run());
            ok.setOnClickListener(v -> {
                dialog.dismiss();
                runTest(plan, cylinder);
            });
        });
        dialog.show();
    }

    private CheckBox check(LinearLayout parent, String label) {
        CheckBox box = new CheckBox(this);
        box.setText(label);
        box.setTextSize(16);
        box.setTextColor(TEXT);
        box.setButtonTintList(
                android.content.res.ColorStateList.valueOf(ACCENT));
        box.setMinHeight(dp(52));
        box.setPadding(dp(4), dp(8), dp(4), dp(8));
        parent.addView(box);
        return box;
    }

    private String readRpm() {
        try {
            String response = elm.readObd("010C", 5000);
            Double rpm = ObdParser.pidValue(response, 0x0C);
            return rpm == null ? "Sem dados"
                    : Math.round(rpm) + " rpm";
        } catch (Exception e) {
            return "Sem dados";
        }
    }

    private String cylinderSnapshot(int cylinder, String when,
                                    boolean required)
            throws IOException {
        String rpm = readRpm();
        Map<String, String> counters =
                elm.readCylinderCounters(definition, cylinder);
        String counter = counters.get("284" + cylinder);
        String total = counters.get("2874");
        if (required && counter == null && total == null) {
            // A identificação já foi validada; contador ausente não
            // bloqueia o teste verificado do bico.
            counter = "Sem dados";
        }
        return when + " • RPM " + rpm
                + " • Falhas " + (counter == null ? "Sem dados" : counter)
                + " • Total " + (total == null ? "Sem dados" : total);
    }

    private void runTest(DdtDefinition.TestPlan plan, int cylinder) {
        busy = true;
        updateBusyUi();
        selectedTest = plan.test;
        testingTest = plan.test;
        testingCylinder = cylinder;
        resultTest = null;
        pulseOn = true;
        ui.removeCallbacks(pulseRunnable);
        ui.postDelayed(pulseRunnable, 350);
        car3d.setSelectedTest(plan.test);
        setCarVisualState(Car3DView.VisualState.RUNNING);
        String title = cylinder > 0
                ? "Cilindro " + cylinder + " • Bico" : plan.test.title;
        testStatusView.setText("● TESTANDO • " + title);
        testStatusView.setTextColor(AMBER);
        refreshActuatorSelection();

        LinearLayout box = column();
        box.setPadding(dp(18), dp(8), dp(18), dp(8));
        Car3DView model = new Car3DView(this);
        model.setSelectedTest(plan.test);
        model.setVisualState(Car3DView.VisualState.RUNNING);
        model.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(280)));
        box.addView(model);
        TextView state = body("● TESTANDO");
        state.setTextColor(AMBER);
        box.addView(state);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(box)
                .setCancelable(false)
                .setPositiveButton("Aguardando", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(
                AlertDialog.BUTTON_POSITIVE).setEnabled(false));
        dialog.show();
        appendLog("Teste iniciado: " + title);

        io.execute(() -> {
            String before = "";
            String after = "";
            try {
                if (cylinder > 0) {
                    before = cylinderSnapshot(cylinder, "Antes", true);
                    String beforeText = before;
                    ui.post(() -> state.setText(
                            "● TESTANDO\n" + beforeText));
                }
                String result = elm.executeDdtPlan(definition, plan);
                appendLog("Teste concluído: " + title + "\n" + result);
                if (cylinder > 0) {
                    try {
                        after = cylinderSnapshot(cylinder, "Depois", false);
                    } catch (Exception e) {
                        after = "Depois • Sem dados";
                    }
                }
                String identified = firstLine(result);
                String beforeText = before;
                String afterText = after;
                ui.post(() -> {
                    testingTest = null;
                    testingCylinder = 0;
                    ui.removeCallbacks(pulseRunnable);
                    resultTest = plan.test;
                    resultConfirmed = true;
                    model.setVisualState(Car3DView.VisualState.CONFIRMED);
                    setCarVisualState(Car3DView.VisualState.CONFIRMED);
                    testStatusView.setText("✓ CONCLUÍDO • " + title);
                    testStatusView.setTextColor(GREEN);
                    state.setText("✓ CONCLUÍDO"
                            + (beforeText.isEmpty() ? ""
                                    : "\n" + beforeText)
                            + (afterText.isEmpty() ? ""
                                    : "\n" + afterText)
                            + (identified.isEmpty() ? ""
                                    : "\n" + identified));
                    refreshActuatorSelection();
                    finishDialog(dialog);
                });
            } catch (Exception e) {
                appendLog("Teste falhou: " + title + " — "
                        + e.getMessage());
                String beforeText = before;
                ui.post(() -> {
                    testingTest = null;
                    testingCylinder = 0;
                    ui.removeCallbacks(pulseRunnable);
                    resultTest = plan.test;
                    resultConfirmed = false;
                    model.setVisualState(Car3DView.VisualState.FAILED);
                    setCarVisualState(Car3DView.VisualState.FAILED);
                    testStatusView.setText("✕ FALHA • " + title);
                    testStatusView.setTextColor(RED);
                    state.setText("✕ FALHA"
                            + (beforeText.isEmpty() ? ""
                                    : "\n" + beforeText)
                            + "\n" + e.getMessage());
                    refreshActuatorSelection();
                    finishDialog(dialog);
                });
            } finally {
                busy = false;
                ui.post(this::updateBusyUi);
            }
        });
    }

    private void finishDialog(AlertDialog dialog) {
        Button ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        ok.setText("OK");
        ok.setEnabled(true);
        ok.setOnClickListener(v -> dialog.dismiss());
    }

    // ================= Sensores =================

    private void readFaults() {
        if (liveRunning) { toast("Leitura contínua ligada"); return; }
        if (busy) { toast("Aguardando operação"); return; }
        if (!requireConnected()) return;
        busy = true;
        updateBusyUi();
        io.execute(() -> {
            try {
                String[] responses = elm.readFaults();
                java.util.List<String> confirmed =
                        ObdParser.dtcs(responses[0], 0x03);
                java.util.List<String> pending =
                        ObdParser.dtcs(responses[1], 0x07);
                StringBuilder out = new StringBuilder();
                boolean confirmedOk = !ObdParser.isNoData(responses[0]);
                boolean pendingOk = !ObdParser.isNoData(responses[1]);
                out.append("Confirmadas: ")
                        .append(!confirmedOk ? "sem resposta"
                                : confirmed.isEmpty() ? "nenhuma"
                                : String.join(", ", confirmed));
                out.append("\nPendentes: ")
                        .append(!pendingOk ? "sem resposta"
                                : pending.isEmpty() ? "nenhuma"
                                : String.join(", ", pending));
                for (String code : confirmed) {
                    out.append("\n").append(code).append(" • ")
                            .append(ObdParser.describeDtc(code));
                }
                for (String code : pending) {
                    if (!confirmed.contains(code)) {
                        out.append("\n").append(code).append(" • ")
                                .append(ObdParser.describeDtc(code));
                    }
                }
                ui.post(() -> faultsView.setText(out.toString()));
            } catch (Exception e) {
                ui.post(() -> toast("Falha: " + e.getMessage()));
            } finally {
                busy = false;
                ui.post(this::updateBusyUi);
            }
        });
    }

    private void confirmClearFaults() {
        if (liveRunning) { toast("Leitura contínua ligada"); return; }
        if (busy) { toast("Aguardando operação"); return; }
        if (!requireConnected()) return;
        new AlertDialog.Builder(this)
                .setTitle("Apagar falhas OBD2?")
                .setMessage("Apaga os códigos de falha do motor e "
                        + "zera os monitores de prontidão. A luz de "
                        + "injeção pode apagar e voltar se o defeito "
                        + "continuar. Não apaga falhas da UCH.")
                .setPositiveButton("Apagar", (d, w) -> clearFaults())
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void clearFaults() {
        if (busy) { toast("Aguardando operação"); return; }
        if (!requireConnected()) return;
        busy = true;
        updateBusyUi();
        io.execute(() -> {
            try {
                elm.clearFaults();
                ui.post(() -> {
                    faultsView.setText("Falhas apagadas. "
                            + "Ler falhas para conferir.");
                    toast("Falhas OBD2 apagadas");
                });
            } catch (Exception e) {
                ui.post(() -> toast("Falha: " + e.getMessage()));
            } finally {
                busy = false;
                ui.post(this::updateBusyUi);
            }
        });
    }

    private void toggleLive() {
        if (liveRunning) {
            liveWanted = false;
            liveRunning = false;
            io.execute(() -> elm.restoreSafeTiming());
            updateLiveButton();
            refreshChart();
            return;
        }
        if (busy) {
            toast("Aguardando operação");
            return;
        }
        if (!requireConnected()) return;
        liveWanted = true;
        startLive();
    }

    /**
     * Leitura continua em tiers (ElmTransport.shouldReadLivePid):
     * rapidos todo ciclo, medios a cada 3, lentos a cada 10;
     * ciclo 0 le todos. V42 a cada 5 ciclos, so apos identificado.
     */
    private void startLive() {
        if (liveRunning || !elm.isConnected()) return;
        skipV42 = false;
        liveCycle = 0;
        liveRunning = true;
        elm.enableFastObdPolling();
        ui.post(() -> {
            updateLiveButton();
            refreshChart();
        });
        io.execute(() -> {
            while (liveRunning && elm.isConnected()) {
                try {
                    // Auditoria: V42 no loop so apos 6180 compativel;
                    // antes disso nao atrasar o OBD2 generico.
                    readSensors(motorIdentified && liveCycle % 5 == 0,
                            true, liveCycle);
                    liveCycle++;
                    ui.post(() -> {
                        updateSensorValues();
                        refreshChart();
                    });
                } catch (Exception e) {
                    liveRunning = false;
                    liveWanted = false;
                    ui.post(() -> {
                        updateLiveButton();
                        refreshChart();
                        toast("Falha: " + e.getMessage());
                    });
                    break;
                }
                try {
                    Thread.sleep(15);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            if (!elm.isConnected()) {
                liveRunning = false;
                ui.post(() -> {
                    updateLiveButton();
                    refreshChart();
                });
            }
        });
    }

    private void updateLiveButton() {
        // Melhoria: tela ligada durante a leitura continua.
        if (liveRunning) {
            getWindow().addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(
                    android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        if (liveButton != null) {
            liveButton.setText(liveRunning
                    ? "Parar leitura" : "Retomar leitura");
        }
        updateBusyUi();
    }

    /** Vazio = nao foi possivel descobrir: le todos, como antes. */
    private java.util.Set<Integer> discoverPids() throws IOException {
        java.util.Set<Integer> all = supportedPids == null
                ? new java.util.HashSet<>() : new java.util.HashSet<>(supportedPids);
        int firstBase = all.contains(0x40) ? 0x40
                : all.contains(0x20) ? 0x20 : 0;
        if (!all.isEmpty() && firstBase == 0) return all;
        for (int base = firstBase; base <= 0x40; base += 0x20) {
            java.util.Set<Integer> found = ObdParser.supportedPids(
                    elm.readObd(String.format(Locale.US, "01%02X", base),
                            6000), base);
            if (found == null) {
                // Faixa anunciada mas sem resposta: nao filtrar nada.
                return new java.util.HashSet<>();
            }
            all.addAll(found);
            if (!found.contains(base + 0x20)) break;
        }
        appendLog("PIDs suportados pelo carro: " + all.size());
        return all;
    }

    private void readSensors() throws IOException {
        readSensors(true);
    }

    private void readSensors(boolean includeV42) throws IOException {
        readSensors(includeV42, false);
    }

    // RPM e sondas primeiro: sao os valores que mudam rapido.
    private static final int[] LIVE_PID_ORDER = {
            0x0C, 0x14, 0x15, 0x0B, 0x05, 0x11, 0x0D, 0x04,
            0x0F, 0x0E, 0x06, 0x07, 0x49, 0x4A, 0x45, 0x4C,
            0x33, 0x1F, 0x21, 0x2F, 0x42
    };

    private void readSensors(boolean includeV42, boolean publishEach)
            throws IOException {
        readSensors(includeV42, publishEach, -1);
    }

    private void readSensors(boolean includeV42, boolean publishEach,
                             int cycle) throws IOException {
        if (supportedPids == null) supportedPids = discoverPids();
        for (int pid : LIVE_PID_ORDER) {
            if (cycle >= 0
                    && !ElmTransport.shouldReadLivePid(pid, cycle)) {
                continue;
            }
            if (!supportedPids.isEmpty() && !supportedPids.contains(pid)) {
                lastValues.remove(pid);
                continue;
            }
            String cmd = String.format(Locale.US, "01%02X", pid);
            String response = elm.readObd(cmd, 6000);
            Double value = ObdParser.pidValue(response, pid);
            if (value == null || ObdParser.isNoData(response)) {
                // Sem resposta nova nao ha leitura: remover
                // sempre, tambem na leitura continua. Manter o
                // ultimo valor fazia RPM velho (222) repetir
                // em amostras novas com o motor desligado.
                lastValues.remove(pid);
            } else {
                lastValues.put(pid, value);
            }
            if (publishEach) {
                boolean fastPid = ElmTransport.livePidTier(pid) == 1;
                ui.post(() -> {
                    updateSensorValues();
                    if (fastPid) refreshChart();
                });
            }
        }
        if (cycle <= 0 || cycle % 10 == 0) {
            String voltage = elm.safeCommand("ATRV", 3000);
            if (!voltage.isEmpty()) {
                connectorVoltage = firstLine(voltage);
            }
        }
        if (includeV42) lastV42Values.clear();
        if (includeV42 && !skipV42) {
            try {
                lastV42Values.putAll(elm.readV42Sensors(definition));
                motorIdentified = true;
            } catch (IOException e) {
                if (!elm.isConnected()) throw e;
                // Mantem o OBD2 e nao repete a identificacao a cada ciclo.
                skipV42 = true;
                motorIdentified = false;
                appendLog("Sensores V42 indisponiveis: " + e.getMessage());
                ui.post(() -> {
                    updateActuatorAvailability();
                    toast("OBD2 lido. V42 sem identificacao.");
                });
            }
        }
        synchronized (sensorSamples) {
            sensorSamples.add(new DataSnapshot(System.currentTimeMillis(),
                    "sensores", lastValues, connectorVoltage));
            sensorV42Samples.add(new HashMap<>(lastV42Values));
            while (sensorSamples.size() > 5000) {
                sensorSamples.remove(0);
                sensorV42Samples.remove(0);
            }
        }
    }

    private void shareSensorCsv() {
        if (csvBusy) return;
        final List<DataSnapshot> samplesCopy;
        final List<Map<String, String>> v42Copy;
        synchronized (sensorSamples) {
            if (sensorSamples.isEmpty()) {
                toast("Sem amostras ainda.");
                return;
            }
            samplesCopy = new ArrayList<>(sensorSamples);
            v42Copy = new ArrayList<>(sensorV42Samples);
        }
        // Gerar o CSV fora da thread da interface: com milhares de
        // amostras isso travava a tela e a leitura ao vivo.
        csvBusy = true;
        io.execute(() -> {
            String csv = DataSnapshot.csv(samplesCopy, v42Copy);
            ui.post(() -> {
                csvBusy = false;
                Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType("text/plain");
                intent.putExtra(Intent.EXTRA_SUBJECT,
                        "Sensores Sandero Scan CSV");
                intent.putExtra(Intent.EXTRA_TEXT, csv);
                try {
                    startActivity(Intent.createChooser(intent,
                            "Compartilhar CSV sensores"));
                } catch (RuntimeException e) {
                    toast("Sem aplicativo para compartilhar");
                }
            });
        });
    }

    private void clearSensorSamples() {
        synchronized (sensorSamples) {
            sensorSamples.clear();
            sensorV42Samples.clear();
        }
        refreshChart();
        toast("Registro de sensores limpo");
    }

    private void updateSensorValues() {
        for (SensorCatalog.Sensor sensor : SensorCatalog.ALL) {
            TextView view = sensorValues.get(sensor.name);
            if (view == null) continue;
            if (sensor.pid < 0) {
                view.setText("Sem leitura");
                view.setTextColor(AMBER);
                continue;
            }
            Double value = lastValues.get(sensor.pid);
            if (value == null && sensor.pid == 0x42
                    && !connectorVoltage.isEmpty()) {
                view.setText(connectorVoltage);
                view.setTextColor(GREEN);
            } else if (value == null) {
                view.setText("Sem dados");
                view.setTextColor(AMBER);
            } else {
                view.setText(DataSnapshot.formatValue(sensor.pid, value));
                view.setTextColor(GREEN);
            }
        }
        Double trimVoltage = lastValues.get(0x42);
        if (trimVoltage == null) {
            trimVoltage = DataSnapshot.parseVoltage(connectorVoltage);
        }
        String trimContext = DataSnapshot.fuelTrimContext(
                lastValues.get(0x0C), trimVoltage,
                lastValues.get(0x05), lastValues.get(0x0D));
        for (TextView context : fuelTrimContextViews) {
            context.setText(trimContext);
            context.setTextColor(trimContext.contains("⚠")
                    ? AMBER : MUTED);
        }
        for (V42SensorCatalog.Sensor sensor : V42SensorCatalog.ALL) {
            TextView view = sensorValues.get(
                    "V42:" + sensor.name + ":" + sensor.did);
            if (view == null) continue;
            String value = lastV42Values.get(sensor.did);
            if (value == null) {
                view.setText("Sem dados");
                view.setTextColor(AMBER);
            } else {
                view.setText(value);
                view.setTextColor(GREEN);
            }
        }
    }

    private void updateBusyUi() {
        boolean enabled = !busy;
        if (connectButton != null) connectButton.setEnabled(enabled);
        if (chooseButton != null) chooseButton.setEnabled(enabled);
        if (disconnectButton != null) disconnectButton.setEnabled(enabled);
        if (terminalSendButton != null) {
            // Terminal envia mesmo com leitura continua: o envio
            // pausa a leitura e entra na fila apos o ciclo atual.
            terminalSendButton.setEnabled(enabled);
        }
        if (liveButton != null) liveButton.setEnabled(enabled);
        if (faultsButton != null) {
            faultsButton.setEnabled(enabled && !liveRunning);
        }
        if (clearFaultsButton != null) {
            clearFaultsButton.setEnabled(enabled && !liveRunning);
        }
        updateActuatorAvailability();
    }

    // ================= Bluetooth =================

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(
                        "android.permission.POST_NOTIFICATIONS")
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{
                    "android.permission.POST_NOTIFICATIONS"},
                    REQ_NOTIFICATIONS);
        }
    }

    private boolean hasBtPermission() {
        if (Build.VERSION.SDK_INT < 31) return true;
        return checkSelfPermission("android.permission.BLUETOOTH_CONNECT")
                == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_BT_CONNECT) return;
        boolean reopen = reopenChooserAfterPermission;
        reopenChooserAfterPermission = false;
        refreshSelectedDevice();
        if (hasBtPermission()) {
            if (reopen) ui.post(this::chooseDevice);
        } else if (reopen) {
            showPermissionDialog();
        } else {
            toast("Sem permissão Bluetooth");
        }
    }

    private void showPermissionDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Bluetooth")
                .setMessage("Permissão necessária")
                .setPositiveButton("Autorizar", (d, w) -> {
                    reopenChooserAfterPermission = true;
                    requestPermissions(new String[]{
                            "android.permission.BLUETOOTH_CONNECT"},
                            REQ_BT_CONNECT);
                })
                .setNeutralButton("Configurações", (d, w) -> {
                    reopenChooserOnResume = true;
                    startActivity(new Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + getPackageName())));
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private List<BluetoothDevice> bondedDevices() {
        List<BluetoothDevice> list = new ArrayList<>();
        lastBondedError = "";
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null || !hasBtPermission()) return list;
        try {
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded != null) list.addAll(bonded);
        } catch (RuntimeException e) {
            lastBondedError = String.valueOf(e.getMessage());
            appendLog("Erro Bluetooth: " + e);
        }
        list.sort((a, b) -> safeName(a).compareToIgnoreCase(safeName(b)));
        return list;
    }

    private String safeAddress(BluetoothDevice device) {
        try {
            String address = device.getAddress();
            return address == null ? "—" : address;
        } catch (RuntimeException e) {
            return "—";
        }
    }

    private String safeName(BluetoothDevice device) {
        try {
            String name = device.getName();
            return name == null ? "Sem nome" : name;
        } catch (RuntimeException e) {
            return "Sem permissão";
        }
    }

    private void refreshSelectedDevice() {
        List<BluetoothDevice> devices = bondedDevices();
        BluetoothDevice preferred = null;
        int preferredCount = 0;
        for (BluetoothDevice device : devices) {
            if ("OBDII".equalsIgnoreCase(safeName(device))) {
                preferred = device;
                preferredCount++;
            }
        }
        if (!manualDeviceSelection) {
            selectedDevice = preferredCount == 1 ? preferred : null;
        } else if (selectedDevice != null && hasBtPermission()) {
            boolean stillBonded = false;
            for (BluetoothDevice device : devices) {
                if (safeAddress(device).equals(safeAddress(selectedDevice))) {
                    stillBonded = true;
                    selectedDevice = device;
                    break;
                }
            }
            if (!stillBonded) {
                manualDeviceSelection = false;
                selectedDevice = preferredCount == 1 ? preferred : null;
            }
        }
        if (deviceView != null) {
            deviceView.setText(selectedDevice == null
                    ? "Adaptador: —"
                    : "Adaptador: " + safeName(selectedDevice)
                            + " • " + safeAddress(selectedDevice));
        }
    }

    private void chooseDevice() {
        if (busy || liveRunning) {
            toast("Aguardando operação");
            return;
        }
        try {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            boolean hasHardware = adapter != null;
            boolean enabled = false;
            if (adapter != null) {
                try {
                    enabled = adapter.isEnabled();
                } catch (RuntimeException e) {
                    appendLog("Erro Bluetooth: " + e);
                }
            }
            List<BluetoothDevice> devices = hasBtPermission()
                    ? bondedDevices() : new ArrayList<>();
            BluetoothChoiceState.Action action = BluetoothChoiceState.decide(
                    hasHardware, hasBtPermission(), enabled, devices.size());
            switch (action) {
                case NO_HARDWARE:
                    showMessage("Bluetooth", "Bluetooth não encontrado");
                    return;
                case REQUEST_PERMISSION:
                    new AlertDialog.Builder(this)
                            .setTitle("Bluetooth")
                            .setMessage("Permissão necessária")
                            .setPositiveButton("Autorizar", (d, w) -> {
                                reopenChooserAfterPermission = true;
                                requestPermissions(new String[]{
                                        "android.permission.BLUETOOTH_CONNECT"},
                                        REQ_BT_CONNECT);
                            })
                            .setNegativeButton("Cancelar", null)
                            .show();
                    return;
                case ENABLE_BLUETOOTH:
                    showBluetoothSettings("Bluetooth desligado");
                    return;
                case PAIR_FIRST:
                    showBluetoothSettings(lastBondedError.isEmpty()
                            ? "Nenhum adaptador pareado"
                            : "Erro: " + lastBondedError);
                    return;
                case SHOW_LIST:
                default:
                    break;
            }

            String[] labels = new String[devices.size()];
            int checked = -1;
            for (int i = 0; i < devices.size(); i++) {
                BluetoothDevice device = devices.get(i);
                String name = safeName(device);
                labels[i] = name
                        + ("OBDII".equalsIgnoreCase(name) ? " • OBDII" : "")
                        + "\n" + safeAddress(device);
                if (selectedDevice != null && safeAddress(device)
                        .equals(safeAddress(selectedDevice))) {
                    checked = i;
                }
            }
            new AlertDialog.Builder(this)
                    .setTitle("Adaptador")
                    .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                        selectedDevice = devices.get(which);
                        manualDeviceSelection = true;
                        refreshSelectedDevice();
                        dialog.dismiss();
                    })
                    .setNegativeButton("Cancelar", null)
                    .show();
        } catch (Throwable e) {
            appendLog("Erro ao listar adaptadores: " + e);
            showMessage("Erro", String.valueOf(e.getMessage()));
        }
    }

    private void showBluetoothSettings(String message) {
        new AlertDialog.Builder(this)
                .setTitle("Bluetooth")
                .setMessage(message)
                .setPositiveButton("Abrir Bluetooth", (d, w) -> {
                    reopenChooserOnResume = true;
                    try {
                        startActivity(new Intent(
                                Settings.ACTION_BLUETOOTH_SETTINGS));
                    } catch (RuntimeException e) {
                        reopenChooserOnResume = false;
                        toast("Bluetooth indisponível");
                    }
                })
                .setNeutralButton("Tentar novamente", (d, w) -> chooseDevice())
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void connect() {
        requestNotificationPermission();
        if (busy || liveRunning) {
            toast("Aguardando operação");
            return;
        }
        if (elm.isConnected()) {
            toast("Já conectado");
            return;
        }
        if (!hasBtPermission()) {
            chooseDevice();
            return;
        }
        refreshSelectedDevice();
        if (selectedDevice == null) {
            chooseDevice();
            return;
        }
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        boolean enabled = false;
        if (adapter != null) {
            try {
                enabled = adapter.isEnabled();
            } catch (RuntimeException e) {
                appendLog("Erro Bluetooth: " + e);
            }
        }
        if (adapter == null || !enabled) {
            showBluetoothSettings("Bluetooth desligado");
            return;
        }
        BluetoothDevice device = selectedDevice;
        String name = safeName(device);
        String message = name + "\n" + safeAddress(device)
                + ("OBDII".equalsIgnoreCase(name)
                        ? "" : "\nNome diferente de OBDII");
        new AlertDialog.Builder(this)
                .setTitle("Conectar")
                .setMessage(message)
                .setPositiveButton("Conectar", (d, w) -> doConnect(device))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void doConnect(BluetoothDevice device) {
        if (busy) return;
        motorIdentified = false;
        uchRead = false;
        supportedPids = null;
        updateActuatorAvailability();
        busy = true;
        updateBusyUi();
        setStatus("Conectando");
        io.execute(() -> {
            try {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter != null) {
                    try {
                        adapter.cancelDiscovery();
                    } catch (RuntimeException ignored) {}
                }
                elm.connect(device);
                Elm327Client.InitResult init = elm.initialize();
                connectorVoltage = firstLine(init.voltage);
                boolean carResponded = !ObdParser.isNoData(init.supported);
                if (carResponded) {
                    supportedPids = ObdParser.supportedPids(init.supported, 0);
                }
                liveWanted = true;
                BackgroundConnectionService.setLiveWanted(true);
                BackgroundConnectionService.start(this);
                setStatus(carResponded ? "Conectado" : "Sem resposta da central");
                ui.post(() -> {
                    if (flowView != null) {
                        flowView.setText(carResponded
                                ? "Protocolo detectado • Dados ao vivo/Falhas → Módulos"
                                : "Adaptador conectado • protocolo não detectado");
                    }
                    refreshMileage();
                    updateSensorValues();
                    refreshChart();
                    showSection(0);
                });
                startLive();
                appendLog("Conexão: " + firstLine(init.banner)
                        + " • " + firstLine(init.protocol)
                        + " • OBD2 " + init.transport);
            } catch (Exception e) {
                setStatus("Falha de conexão");
                appendLog("Erro de conexão: " + e.getMessage());
                liveWanted = false;
                BackgroundConnectionService.setLiveWanted(false);
                BackgroundConnectionService.stop(this);
                elm.closeQuietly();
                ui.post(() -> showMessage("Falha de conexão",
                        String.valueOf(e.getMessage())));
            } finally {
                busy = false;
                ui.post(this::updateBusyUi);
            }
        });
    }

    private void disconnect() {
        boolean wasConnected = elm.isConnected() || liveRunning;
        liveWanted = false;
        BackgroundConnectionService.setLiveWanted(false);
        BackgroundConnectionService.stop(this);
        liveRunning = false;
        motorIdentified = false;
        uchRead = false;
        updateLiveButton();
        updateActuatorAvailability();
        elm.closeQuietly();
        setStatus("Desconectado");
        refreshChart();
        appendLog("Desconectado.");
        toast(wasConnected ? "Desconectado" : "Já desconectado");
    }


    // ================= Terminal manual somente leitura =================

    /**
     * Terminal modelo Car Scanner: campo de comando, Enviar, log
     * rolavel com "> comando" e resposta, Copiar log e Limpar.
     * Somente leitura (TerminalPolicy): AT e pedidos de leitura;
     * escrita/atuador/apagar sempre bloqueado, sem liberacao manual.
     */
    private LinearLayout buildTerminalSection() {
        LinearLayout section = column();
        LinearLayout card = card();
        terminalConnectionStatusView = text(
                statusView == null ? "Desconectado"
                        : String.valueOf(statusView.getText()),
                18, TEXT, true);
        card.addView(terminalConnectionStatusView);
        terminalInput = new EditText(this);
        terminalInput.setHint("Comando (ex.: 2180)");
        terminalInput.setSingleLine(true);
        terminalInput.setImeOptions(EditorInfo.IME_ACTION_SEND);
        terminalInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        terminalInput.setTextColor(TEXT);
        terminalInput.setHintTextColor(MUTED);
        terminalInput.setTextSize(16);
        terminalInput.setMinHeight(dp(52));
        terminalInput.setPadding(dp(12), dp(8), dp(12), dp(8));
        terminalInput.setBackground(rounded(
                Color.rgb(17, 25, 38), dp(16), CARD_BORDER));
        terminalInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendTerminalCommand();
                return true;
            }
            return false;
        });
        card.addView(terminalInput);
        terminalSendButton = primaryButton("Enviar",
                v -> sendTerminalCommand());
        card.addView(terminalSendButton);
        LinearLayout logButtons = row();
        logButtons.addView(ghostButton("Copiar log",
                v -> copyTerminalLog()), weight());
        logButtons.addView(spacerW(10));
        logButtons.addView(ghostButton("Limpar",
                v -> clearTerminalLog()), weight());
        card.addView(logButtons);
        LinearLayout diagnosticButtons = row();
        diagnosticButtons.addView(ghostButton("Diagnóstico de conexão",
                v -> runConnectionDiagnostic()), weight());
        diagnosticButtons.addView(spacerW(10));
        diagnosticButtons.addView(ghostButton("Compartilhar log",
                v -> {
                    String logText = connectionLogText("");
                    shareConnectionLog(logText);
                }), weight());
        card.addView(diagnosticButtons);
        terminalStatusView = body("");
        card.addView(terminalStatusView);
        terminalLogView = text("", 13, TEXT, false);
        terminalLogView.setTypeface(Typeface.MONOSPACE);
        terminalLogView.setTextIsSelectable(true);
        terminalLogView.setPadding(dp(12), dp(10), dp(12), dp(10));
        terminalScroll = new ScrollView(this);
        terminalScroll.setFillViewport(true);
        terminalScroll.setNestedScrollingEnabled(true);
        terminalScroll.setVerticalScrollBarEnabled(true);
        terminalScroll.setBackground(rounded(
                Color.rgb(10, 15, 24), dp(16), CARD_BORDER));
        terminalScroll.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (v.getParent() != null) {
                v.getParent().requestDisallowInterceptTouchEvent(
                        action == MotionEvent.ACTION_DOWN
                                || action == MotionEvent.ACTION_MOVE);
            }
            onTerminalLogTouch(action);
            return false;
        });
        terminalLogView.setOnTouchListener((v, event) -> {
            onTerminalLogTouch(event.getActionMasked());
            return false;
        });
        terminalScroll.setOnScrollChangeListener(
                (v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
                    if (terminalLogPaused && !terminalLogTouching
                            && terminalLogAtBottom()) {
                        resumeTerminalLog();
                    }
                });
        terminalScroll.addView(terminalLogView);
        terminalScroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(terminalLogHeightDp())));
        card.addView(terminalScroll);
        section.addView(card);
        return section;
    }

    /**
     * Altura do log calculada pela tela para a pagina do Terminal
     * caber inteira, sem rolagem da pagina. Reserva abas, status,
     * campo, botoes e margens; so o log rola por dentro.
     */
    private int terminalLogHeightDp() {
        float density = getResources().getDisplayMetrics().density;
        int screenDp = Math.round(
                getResources().getDisplayMetrics().heightPixels / density);
        return Math.max(180, Math.min(420, screenDp - 455));
    }

    private void sendTerminalCommand() {
        if (busy) {
            toast("Aguardando operação");
            return;
        }
        String raw = terminalInput == null ? ""
                : String.valueOf(terminalInput.getText());
        TerminalPolicy.Decision decision = TerminalPolicy.check(raw);
        String cmd = decision.command.isEmpty()
                ? raw.trim() : decision.command;
        if (cmd.isEmpty()) {
            toast("Digite um comando");
            return;
        }
        if (!decision.allowed) {
            appendLog("> " + cmd);
            appendLog("< " + decision.message);
            setTerminalStatus(decision.message);
            return;
        }
        if (!elm.isConnected()) {
            appendLog("> " + cmd);
            appendLog("< Adaptador não conectado.");
            setTerminalStatus("Adaptador não conectado.");
            toast("Conectar adaptador");
            return;
        }
        boolean pauseLive = liveRunning;
        if (pauseLive) {
            // A leitura continua automatica ocupava o adaptador e
            // desabilitava/bloqueava o Enviar. Pausa agora; a fila
            // unica do io executa o terminal apos o ciclo atual.
            liveWanted = false;
            liveRunning = false;
            updateLiveButton();
            refreshChart();
        }
        busy = true;
        updateBusyUi();
        setTerminalStatus(pauseLive
                ? "Pausando leitura e enviando " + cmd
                : "Enviando " + cmd);
        if (terminalInput != null) terminalInput.setText("");
        io.execute(() -> {
            try {
                if (pauseLive) elm.restoreSafeTiming();
                String response = elm.terminalCommand(cmd);
                motorIdentified = false;
                uchRead = false;
                supportedPids = null;
                boolean noData = ObdParser.isNoData(response);
                ui.post(() -> {
                    setTerminalStatus(noData
                            ? cmd + " sem resposta" : cmd + " concluído");
                    updateBusyUi();
                });
            } catch (Exception e) {
                String message = String.valueOf(e.getMessage());
                if (e instanceof SecurityException) {
                    appendLog("> " + cmd);
                    appendLog("< " + message);
                }
                ui.post(() -> setTerminalStatus(message));
            } finally {
                busy = false;
                ui.post(this::updateBusyUi);
            }
        });
    }

    private void setTerminalStatus(String message) {
        if (terminalStatusView != null) {
            terminalStatusView.setText(message);
        }
    }

    private void onTerminalLogTouch(int action) {
        if (action == MotionEvent.ACTION_DOWN
                || action == MotionEvent.ACTION_MOVE) {
            terminalLogTouching = true;
            if (!terminalLogPaused) {
                terminalLogPaused = true;
                setTerminalStatus("Log pausado para leitura • "
                        + "role até o fim para retomar");
            }
        } else if (action == MotionEvent.ACTION_UP
                || action == MotionEvent.ACTION_CANCEL) {
            terminalLogTouching = false;
            if (terminalScroll != null) {
                // Espera a rolagem assentar; so retoma se o
                // senhor soltou ja no fim do log.
                terminalScroll.postDelayed(() -> {
                    if (terminalLogPaused && !terminalLogTouching
                            && terminalLogAtBottom()) {
                        resumeTerminalLog();
                    }
                }, 250L);
            }
        }
    }

    private boolean terminalLogAtBottom() {
        if (terminalScroll == null
                || terminalScroll.getChildCount() == 0) {
            return true;
        }
        View child = terminalScroll.getChildAt(0);
        int remaining = child.getHeight()
                - (terminalScroll.getScrollY()
                + terminalScroll.getHeight());
        return remaining <= dp(32);
    }

    private void resumeTerminalLog() {
        terminalLogPaused = false;
        if (terminalLogView != null
                && terminalLogPendingReset != null) {
            String text = terminalLogPendingReset.toString();
            terminalLogView.setText(text.trim().isEmpty()
                    ? "Sem registros." : text);
        } else if (terminalLogView != null
                && terminalLogPendingAppend.length() > 0) {
            if ("Sem registros.".contentEquals(
                    terminalLogView.getText())) {
                terminalLogView.setText(
                        terminalLogPendingAppend.toString());
            } else {
                terminalLogView.append(
                        terminalLogPendingAppend.toString());
            }
        }
        terminalLogPendingReset = null;
        terminalLogPendingAppend.setLength(0);
        setTerminalStatus("Log retomado");
        if (terminalScroll != null) {
            terminalScroll.post(() -> terminalScroll.fullScroll(
                    View.FOCUS_DOWN));
        }
    }

    private void refreshTerminalLog() {
        if (terminalLogView == null) return;
        AsyncLogBuffer.Drain drain = logBuffer.drain();
        if (terminalLogPaused) {
            // Congela a tela para leitura: nada de append,
            // setText ou fullScroll enquanto o senhor le.
            if (drain.reset) {
                terminalLogPendingReset =
                        new StringBuilder(drain.text);
                terminalLogPendingAppend.setLength(0);
            } else if (!drain.text.isEmpty()) {
                if (terminalLogPendingReset != null) {
                    terminalLogPendingReset.append(drain.text);
                } else {
                    terminalLogPendingAppend.append(drain.text);
                }
            }
            return;
        }
        if (drain.reset) {
            terminalLogView.setText(drain.text.trim().isEmpty()
                    ? "Sem registros." : drain.text);
        } else if (!drain.text.isEmpty()) {
            if ("Sem registros.".contentEquals(
                    terminalLogView.getText())) {
                terminalLogView.setText(drain.text);
            } else {
                terminalLogView.append(drain.text);
            }
        }
        if (terminalScroll != null && !drain.text.isEmpty()) {
            terminalScroll.post(() -> {
                if (!terminalLogPaused) {
                    terminalScroll.fullScroll(View.FOCUS_DOWN);
                }
            });
        }
    }

    private void copyTerminalLog() {
        ClipboardManager clipboard = (ClipboardManager)
                getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null) {
            toast("Não foi possível copiar");
            return;
        }
        String logText = connectionLogText("");
        clipboard.setPrimaryClip(ClipData.newPlainText(
                "Sandero Scan log", logText));
        setTerminalStatus("Log copiado");
        toast("Log copiado");
    }

    private void clearTerminalLog() {
        ui.removeCallbacks(logRefreshRunnable);
        logRefreshScheduled = false;
        terminalLogPaused = false;
        terminalLogTouching = false;
        terminalLogPendingReset = null;
        terminalLogPendingAppend.setLength(0);
        logBuffer.clear();
        refreshTerminalLog();
        setTerminalStatus("Log limpo");
    }

    private void runConnectionDiagnostic() {
        if (busy) {
            toast("Aguardando operação");
            return;
        }
        if (!elm.isConnected()) {
            appendLog("Diagnóstico de conexão: adaptador não "
                    + "conectado.");
            setTerminalStatus("Adaptador não conectado.");
            toast("Conectar adaptador");
            return;
        }
        boolean pauseLive = liveRunning;
        if (pauseLive) {
            liveWanted = false;
            liveRunning = false;
            updateLiveButton();
            refreshChart();
        }
        busy = true;
        updateBusyUi();
        setTerminalStatus("Diagnóstico de conexão");
        io.execute(() -> {
            try {
                if (pauseLive) elm.restoreSafeTiming();
                String diagnostic = elm.connectionDiagnostic();
                appendLog("Diagnóstico de conexão\n" + diagnostic);
                ui.post(() -> setTerminalStatus(
                        "Diagnóstico de conexão concluído"));
            } catch (Exception e) {
                appendLog("Diagnóstico de conexão falhou: "
                        + e.getMessage());
                ui.post(() -> setTerminalStatus(
                        String.valueOf(e.getMessage())));
            } finally {
                busy = false;
                ui.post(this::updateBusyUi);
            }
        });
    }

    private String connectionLogText(String diagnostic) {
        StringBuilder out = new StringBuilder();
        out.append("Diagnóstico de conexão\n");
        if (diagnostic != null && !diagnostic.trim().isEmpty()) {
            out.append(diagnostic.trim()).append("\n\n");
        }
        out.append("Registro\n");
        out.append(logBuffer.snapshot());
        return ElmTransport.sanitizeLog(out.toString());
    }

    private void shareConnectionLog(String logText) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_SUBJECT,
                "Diagnóstico de conexão Sandero Scan");
        intent.putExtra(Intent.EXTRA_TEXT, logText);
        try {
            startActivity(Intent.createChooser(intent,
                    "Compartilhar diagnóstico"));
        } catch (RuntimeException e) {
            toast("Sem aplicativo para compartilhar");
        }
    }

    private boolean requireConnected() {
        if (elm.isConnected()) return true;
        toast("Conectar adaptador");
        return false;
    }

    // ================= Interface =================

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        return layout;
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    private LinearLayout card() {
        LinearLayout card = column();
        card.setBackground(rounded(CARD, dp(20), CARD_BORDER));
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        return card;
    }

    private GradientDrawable rounded(int fill, int radius, int stroke) {
        return rounded(fill, radius, stroke, 1);
    }

    private GradientDrawable rounded(int fill, int radius, int stroke,
                                     int strokeDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(radius);
        drawable.setStroke(dp(strokeDp), stroke);
        return drawable;
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setLineSpacing(0, 1.12f);
        return view;
    }

    private TextView body(String value) {
        TextView view = text(value, 15, MUTED, false);
        view.setPadding(0, dp(4), 0, dp(4));
        return view;
    }

    private Button primaryButton(String label, View.OnClickListener listener) {
        Button button = baseButton(label, listener);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.rgb(2, 132, 199), Color.rgb(8, 145, 178)});
        bg.setCornerRadius(dp(16));
        button.setBackground(bg);
        button.setTextColor(Color.WHITE);
        return button;
    }

    private Button ghostButton(String label, View.OnClickListener listener) {
        Button button = baseButton(label, listener);
        button.setBackground(rounded(Color.rgb(17, 25, 38), dp(16),
                CARD_BORDER));
        button.setTextColor(TEXT);
        return button;
    }

    private Button baseButton(String label, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(15);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setAllCaps(false);
        button.setMinHeight(dp(52));
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(5), 0, dp(5));
        button.setLayoutParams(lp);
        button.setOnClickListener(listener);
        return button;
    }

    private View spacer(int heightDp) {
        View view = new View(this);
        view.setLayoutParams(new LinearLayout.LayoutParams(1, dp(heightDp)));
        return view;
    }

    private View spacerW(int widthDp) {
        View view = new View(this);
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(widthDp), 1));
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void setStatus(String value) {
        ui.post(() -> {
            int color;
            if ("Conectado".equals(value)) color = GREEN;
            else if ("Conectando".equals(value)) color = AMBER;
            else if (value.startsWith("Falha")
                    || value.startsWith("Sem resposta")) {
                color = RED;
            } else color = TEXT;
            if (statusView != null) {
                statusView.setText(value);
                statusView.setTextColor(color);
            }
            if (terminalConnectionStatusView != null) {
                terminalConnectionStatusView.setText(value);
                terminalConnectionStatusView.setTextColor(color);
            }
        });
    }

    private void appendLog(String line) {
        // Apenas enfileira: nao redesenha a tela nem segura o loop
        // de comunicacao. A aba Terminal drena em lote a cada
        // FLUSH_INTERVAL_MS, e so quando esta visivel.
        logBuffer.log(line);
        if (terminalSection != null
                && terminalSection.getVisibility() == View.VISIBLE
                && !logRefreshScheduled) {
            logRefreshScheduled = true;
            ui.postDelayed(logRefreshRunnable,
                    AsyncLogBuffer.FLUSH_INTERVAL_MS);
        }
    }

    private String firstLine(String value) {
        if (value == null) return "";
        String[] lines = value.trim().split("[\\r\\n]+");
        return lines.length == 0 ? "" : lines[0].trim();
    }

    private void showMessage(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
