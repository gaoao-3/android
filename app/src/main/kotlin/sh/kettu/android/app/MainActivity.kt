package sh.kettu.android.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.Process
import android.view.FrameMetrics
import android.view.MotionEvent
import android.view.Window
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import sh.kettu.android.BuildConfig
import sh.kettu.android.system.AppLockController
import sh.kettu.android.system.DisplayFrameRateController
import sh.kettu.android.system.KettuNotificationManager
import sh.kettu.android.system.KettuShortcuts
import sh.kettu.android.system.LiveUpdatesController
import sh.kettu.android.system.Traces
import sh.kettu.android.theme.KettuBrandIcon
import sh.kettu.android.theme.KettuIcon
import sh.kettu.android.theme.KettuIconView
import sh.kettu.android.theme.KettuTheme
import sh.kettu.android.theme.KettuType
import sh.kettu.android.theme.Palette
import sh.kettu.android.theme.SystemBarsFollowTheme
import sh.kettu.android.ui.common.AppOrientationLock
import sh.kettu.android.ui.common.KettuMotionScheduler
import sh.kettu.android.ui.common.LocalAppLocked
import sh.kettu.android.ui.common.LocalMotionBoost
import sh.kettu.android.ui.common.RichBlockRenderer
import sh.kettu.android.ui.glass.LocalEffectiveSurfaceMaterial
import sh.kettu.android.ui.glass.LocalSurfaceMaterial
import sh.kettu.android.ui.settings.createSecureScreenObserver
import sh.kettu.kit.push.PushNotice

/**
 * Kettu Android 主 Activity。
 * 支持 Edge-to-Edge 全屏绘制、预测性返回、OAuth/AppLinks 深度链接、生物识别锁屏遮罩与 0.2s 后台模糊保护。
 */
class MainActivity : AppCompatActivity() {

    private companion object {
        /** The saved instance state's key for the tab in front. */
        const val SECTION = "section"
    }

    private val appModel: AppModel
        get() = (application as KettuApplication).appModel

    private val secureScreen by lazy { createSecureScreenObserver(this) }
    private val frameRateController by lazy { DisplayFrameRateController(this) }
    private var frameMetricsThread: HandlerThread? = null
    private var frameMetricsListener: Window.OnFrameMetricsAvailableListener? = null
    @Volatile
    private var activeFrameBudgetNs: Long = KettuMotionScheduler.DEFAULT_FRAME_BUDGET_120HZ_NS

    private fun startFrameMetricsTelemetry() {
        if (frameMetricsListener != null) return
        val hz = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display?.refreshRate else null
        }.getOrNull()?.takeIf { it > 1f } ?: 120f
        activeFrameBudgetNs = (1_000_000_000.0 / hz.toDouble()).toLong().coerceAtLeast(4_000_000L)
        val thread = HandlerThread("kettu-frame-metrics", Process.THREAD_PRIORITY_BACKGROUND).apply {
            start()
        }
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            val totalNs = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            if (totalNs > 0L) {
                KettuMotionScheduler.Global.recordFrameDurationNs(
                    totalDurationNs = totalNs,
                    targetBudgetNs = activeFrameBudgetNs,
                )
            }
        }
        frameMetricsThread = thread
        frameMetricsListener = listener
        runCatching {
            window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
        }
    }

    private fun stopFrameMetricsTelemetry() {
        val listener = frameMetricsListener
        frameMetricsListener = null
        if (listener != null) {
            runCatching { window.removeOnFrameMetricsAvailableListener(listener) }
        }
        val thread = frameMetricsThread
        frameMetricsThread = null
        thread?.quitSafely()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Traces.section(Traces.START_ACTIVITY) {
            installSplashScreen()
            super.onCreate(savedInstanceState)
            // 手机默认锁定竖屏，仅在查看器内动态放开横屏；平板自由旋转（对齐 iOS OrientationLock）
            AppOrientationLock.apply(this)
            enableEdgeToEdge()
            secureScreen.sync()
            loadDemoHost(intent)
            if (savedInstanceState == null) {
                handleIntent(intent)
            } else {
                // Recreated, as after a font size change or a process death: its intent was handled
                // before, and the pages come back from the saved state, the tab in front from here.
                savedInstanceState.getString(SECTION)
                    ?.let { name -> AppSection.entries.firstOrNull { it.name == name } }
                    ?.takeIf { it != appModel.state.value.section }
                    ?.let(appModel::setSection)
            }
        }

        setContent {
            val ui by appModel.state.collectAsState()
            val powerManager = remember { getSystemService(PowerManager::class.java) }
            var isPowerSaveMode by remember { mutableStateOf(powerManager?.isPowerSaveMode == true) }

            DisposableEffect(powerManager) {
                isPowerSaveMode = powerManager?.isPowerSaveMode == true
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context?, intent: Intent?) {
                        isPowerSaveMode = powerManager?.isPowerSaveMode == true
                    }
                }
                ContextCompat.registerReceiver(
                    this@MainActivity,
                    receiver,
                    IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
                onDispose {
                    runCatching { unregisterReceiver(receiver) }
                }
            }

            val effectiveSurfaceMaterial = remember(ui.surfaceMaterial, isPowerSaveMode) {
                ui.surfaceMaterial.effectiveFor(
                    sdkInt = Build.VERSION.SDK_INT,
                    isPowerSaveMode = isPowerSaveMode,
                )
            }

            LaunchedEffect(ui.frameRateMode) {
                frameRateController.setMode(ui.frameRateMode)
            }

            // Pre-warm off-screen Chromium + KaTeX fonts strictly inside a quiet healthy VSync slice
            // via KettuMotionScheduler so cold-start or active transitions never compete with WebView.
            LaunchedEffect(ui.phase) {
                if (ui.phase == AppPhase.Main && !BuildConfig.BENCH) {
                    KettuMotionScheduler.Global.runInIdleSlice(initialDelayMs = 1500L) {
                        if (!isFinishing && !isDestroyed) {
                            RichBlockRenderer.prewarm(this@MainActivity)
                        }
                    }
                }
            }

            KettuTheme(
                appearance = ui.appearance,
                colorTheme = ui.colorTheme,
                themeOptions = ui.themeOptions,
                fontConfig = ui.fontConfig,
                textSizeStep = ui.textSizeStep,
                languageVersion = ui.languageVersion,
                appIcon = ui.appIcon,
                hapticsEnabled = ui.hapticsEnabled,
            ) {
                SystemBarsFollowTheme(this@MainActivity)
                CompositionLocalProvider(
                    LocalMotionBoost provides frameRateController::notifyMotionActive,
                    LocalSurfaceMaterial provides ui.surfaceMaterial,
                    LocalEffectiveSurfaceMaterial provides effectiveSurfaceMaterial,
                ) {
                    // The benches find views by their test tags.
                    AppLockGate(
                        lock = appModel.lock,
                        activity = this@MainActivity,
                        modifier = Modifier.semantics { testTagsAsResourceId = true },
                    ) {
                        KettuRootEntry(app = appModel, activity = this@MainActivity)
                    }
                }
            }
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        frameRateController.notifyMotionActive()
        return super.dispatchTouchEvent(ev)
    }

    override fun onStart() {
        super.onStart()
        secureScreen.start()
        frameRateController.setMode(appModel.state.value.frameRateMode)
        frameRateController.start()
        KettuMotionScheduler.Global.bindBoostCallback(frameRateController::notifyMotionActive)
        startFrameMetricsTelemetry()
        appModel.lock.attach(this)
        appModel.onActivityStarted()
    }

    override fun onResume() {
        super.onResume()
        appModel.syncLanguageFromSystem()
        secureScreen.sync()
        frameRateController.apply()
        appModel.onActivityResumed()
        // Re-warm off-screen renderer strictly inside a quiet healthy VSync slice if reclaimed.
        if (appModel.state.value.phase == AppPhase.Main && !BuildConfig.BENCH) {
            lifecycleScope.launch {
                KettuMotionScheduler.Global.runInIdleSlice(initialDelayMs = 1200L) {
                    if (!isFinishing && !isDestroyed) {
                        RichBlockRenderer.prewarm(this@MainActivity)
                    }
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        appModel.syncLanguageFromSystem()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        appModel.onActivityLeavingForeground()
    }

    override fun onStop() {
        stopFrameMetricsTelemetry()
        secureScreen.stop()
        frameRateController.stop()
        appModel.lock.detach(this)
        if (!isChangingConfigurations) {
            appModel.onActivityLeavingForeground()
        }
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(SECTION, appModel.state.value.section.name)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        loadDemoHost(intent)
        handleIntent(intent)
    }

    /** The demo computer of Debug and bench builds, which a recreated activity's pages need too. */
    private fun loadDemoHost(intent: Intent?) {
        if ((BuildConfig.DEBUG || BuildConfig.BENCH) && intent?.getBooleanExtra("kettu_demo", false) == true) {
            appModel.loadDemoHostIfEmpty(bench = intent.getBooleanExtra("kettu_bench", false))
        }
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if ((BuildConfig.DEBUG || BuildConfig.BENCH) && intent.getBooleanExtra("kettu_bench_stream", false)) {
            appModel.playBenchTurn()
        }
        if ((BuildConfig.DEBUG || BuildConfig.BENCH) && intent.getBooleanExtra("kettu_demo_multi", false)) {
            appModel.playMultiAgentDemo()
        }
        if ((BuildConfig.DEBUG || BuildConfig.BENCH) && intent.getBooleanExtra("kettu_demo_subs", false)) {
            appModel.playSubSessionsDemo()
        }
        intent.data?.let { appModel.handleIncomingUri(it) }
        when (intent.action) {
            KettuShortcuts.ACTION_OPEN_NEW_SESSION -> {
                KettuShortcuts.reportShortcutUsed(this, KettuShortcuts.SHORTCUT_ID_NEW_SESSION)
                appModel.navigateTo(AppRoute.NewSession(NewSessionTarget(hostId = appModel.state.value.hostFilter)))
                return
            }
            KettuShortcuts.ACTION_OPEN_SEARCH -> {
                KettuShortcuts.reportShortcutUsed(this, KettuShortcuts.SHORTCUT_ID_SEARCH)
                appModel.navigateTo(AppRoute.Search)
                return
            }
            KettuShortcuts.ACTION_OPEN_OVERVIEW -> {
                KettuShortcuts.reportShortcutUsed(this, KettuShortcuts.SHORTCUT_ID_OVERVIEW)
                appModel.navigateTo(AppRoute.Overview)
                return
            }
            KettuShortcuts.ACTION_OPEN_SESSION -> {
                val shortcutHostId = intent.getStringExtra(KettuShortcuts.EXTRA_HOST_ID)
                val shortcutSessionId = intent.getStringExtra(KettuShortcuts.EXTRA_SESSION_ID)
                if (!shortcutHostId.isNullOrBlank() && !shortcutSessionId.isNullOrBlank()) {
                    val ref = SessionRef(shortcutHostId, shortcutSessionId)
                    KettuShortcuts.reportSessionUsed(this, ref)
                    appModel.navigateTo(AppRoute.Session(ref))
                    return
                }
            }
        }
        val discoveryHostId = intent.getStringExtra(KettuNotificationManager.EXTRA_DISCOVERY_HOST_ID)
        if (!discoveryHostId.isNullOrBlank()) {
            appModel.openDiscoveryRequest(discoveryHostId)
            return
        }
        val pushRaw = intent.getStringExtra(PushNotice.USER_INFO_KEY)
        if (!pushRaw.isNullOrBlank()) {
            val notice = PushNotice.fromUserInfo(mapOf(PushNotice.USER_INFO_KEY to pushRaw))
            if (notice?.kind == PushNotice.Kind.DISCOVERY_REQUEST) {
                appModel.openDiscoveryRequest(notice.host)
                return
            }
        }
        if (intent.getBooleanExtra(KettuNotificationManager.EXTRA_OPEN_OVERVIEW, false) ||
            intent.getBooleanExtra(LiveUpdatesController.EXTRA_OPEN_OVERVIEW, false)
        ) {
            appModel.navigateTo(AppRoute.Overview)
            return
        }
        val hostId = intent.getStringExtra(KettuNotificationManager.EXTRA_HOST_ID)
        val sessionId = intent.getStringExtra(KettuNotificationManager.EXTRA_SESSION_ID)
        if (!hostId.isNullOrBlank() && !sessionId.isNullOrBlank()) {
            appModel.navigateTo(AppRoute.Session(SessionRef(hostId, sessionId)))
        }
    }
}

/**
 * Kettu's screens behind the app lock: blurred while Kettu is out of sight or locked, under the
 * lock cover while locked, asking to unlock as soon as it locks.
 */
@Composable
internal fun AppLockGate(
    lock: AppLockController,
    activity: FragmentActivity,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val locked by lock.locked.collectAsState()
    val obscured by lock.obscured.collectAsState()
    val focusManager = LocalFocusManager.current

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (obscured || locked) Modifier.blur(20.dp) else Modifier)
                .then(if (locked) Modifier.clearAndSetSemantics { } else Modifier),
        ) {
            CompositionLocalProvider(LocalAppLocked provides locked) {
                content()
            }
        }

        // Modifier.blur draws nothing before Android 12, so the content is hidden outright there.
        if ((obscured || locked) && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            Box(modifier = Modifier.fillMaxSize().background(Palette.colors.app))
        }

        AnimatedVisibility(
            visible = locked,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            LockCoverScreen(
                onUnlock = { lock.unlock(activity, KettuStrings.t("Unlock Kettu")) },
            )
        }

        LaunchedEffect(locked) {
            if (locked) {
                // A field under the cover would keep the keyboard and take what is typed.
                focusManager.clearFocus(force = true)
                lock.unlock(activity, KettuStrings.t("Unlock Kettu"))
            }
        }
    }
}

/** 生物识别锁定遮罩页（对应 iOS LockCover.swift）。 */
@Composable
private fun LockCoverScreen(onUnlock: () -> Unit) {
    val colors = Palette.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            // Takes every touch, which would otherwise reach the content under the cover.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            }
            .background(colors.app.copy(alpha = 0.96f))
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Spacer(Modifier.weight(1f))
        KettuBrandIcon(size = 64.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            text = KettuStrings.t("Kettu is locked"),
            style = KettuType.navTitle,
            color = colors.ink,
        )
        Spacer(Modifier.weight(1f))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onUnlock)
                .padding(16.dp),
        ) {
            KettuIconView(icon = KettuIcon.Lock, size = 34.dp, tint = colors.control)
            Spacer(Modifier.height(8.dp))
            Text(
                text = KettuStrings.t("Tap to unlock"),
                style = KettuType.facts,
                color = colors.ink3,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * 根界面入口委托，由 `ui/main/MainScreen.kt` 替换实现。
 */
@Composable
internal fun KettuRootEntry(app: AppModel, activity: AppCompatActivity) {
    sh.kettu.android.ui.main.KettuAppRoot(app = app, activity = activity)
}
