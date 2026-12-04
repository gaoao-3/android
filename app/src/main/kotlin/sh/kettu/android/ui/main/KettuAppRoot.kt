package sh.kettu.android.ui.main

import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import sh.kettu.android.app.AppModel
import sh.kettu.android.app.AppPhase
import sh.kettu.android.app.AppRoute
import sh.kettu.android.app.AppSection
import sh.kettu.android.app.HostModel
import sh.kettu.android.app.HostUiState
import sh.kettu.android.app.KettuStrings
import sh.kettu.android.app.NewSessionTarget
import sh.kettu.android.system.BiometricHelper
import sh.kettu.android.system.KettuHaptic
import sh.kettu.android.system.LocalKettuHaptics
import sh.kettu.android.theme.KettuBrandIcon
import sh.kettu.android.theme.HostSystemIcon
import sh.kettu.android.theme.KettuIcon
import sh.kettu.android.theme.KettuIconView
import sh.kettu.android.theme.KettuType
import sh.kettu.android.theme.LocalLanguageVersion
import sh.kettu.android.theme.Palette
import sh.kettu.android.ui.common.AlertDialog
import sh.kettu.android.ui.common.AttentionCountBadge
import sh.kettu.android.ui.common.AppUpdateDialogHost
import sh.kettu.android.ui.common.AuroraOverscrollFactory
import sh.kettu.android.ui.common.ConnectionStatusDot
import sh.kettu.android.ui.common.HostLinkVisual
import sh.kettu.android.ui.common.KettuButton
import sh.kettu.android.ui.common.KettuButtonStyle
import sh.kettu.android.ui.common.KettuCard
import sh.kettu.android.ui.common.KettuMotion
import sh.kettu.android.ui.common.KettuMotionScheduler
import sh.kettu.android.ui.common.KettuToastBar
import sh.kettu.android.ui.common.LocalKettuAnimatedVisibilityScope
import sh.kettu.android.ui.common.LocalMotionBoost
import sh.kettu.android.ui.common.LocalMotionScheduler
import sh.kettu.android.ui.common.LocalMotionStyle
import sh.kettu.android.ui.common.LocalRouteLifecycle
import sh.kettu.android.ui.common.MotionPriority
import sh.kettu.android.ui.common.MotionStyle
import sh.kettu.android.ui.common.RouteLifecycleState
import sh.kettu.android.ui.common.bottomSafeInsetPadding
import sh.kettu.android.ui.common.kettuPressScale
import sh.kettu.android.ui.glass.GlassBackdrop
import sh.kettu.android.ui.glass.GlassHighlight
import sh.kettu.android.ui.glass.GlassHighlightStyle
import sh.kettu.android.ui.glass.GlassInnerShadow
import sh.kettu.android.ui.glass.GlassShadow
import sh.kettu.android.ui.glass.GlassSurfaceRole
import sh.kettu.android.ui.glass.LocalEffectiveSurfaceMaterial
import sh.kettu.android.ui.glass.LocalMainTopBarHeight
import sh.kettu.android.ui.glass.SurfaceMaterial
import sh.kettu.android.ui.glass.drawGlassBackdrop
import sh.kettu.android.ui.glass.glassBackdropSource
import sh.kettu.android.ui.glass.kettuGlassSurface
import sh.kettu.android.ui.glass.lens
import sh.kettu.android.ui.glass.rememberCombinedGlassBackdrop
import sh.kettu.android.ui.glass.rememberGlassBackdrop
import sh.kettu.android.ui.glass.rememberInteractiveGlassHighlight
import kotlin.math.roundToInt
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import sh.kettu.android.ui.home.HomeScreen
import sh.kettu.android.ui.hosts.PairingRequestSheetHost
import sh.kettu.kit.remote.RelayRegionService
import sh.kettu.android.ui.newsession.NewSessionScreen
import sh.kettu.android.ui.overview.OverviewDetailScreen
import sh.kettu.android.ui.overview.OverviewScreen
import sh.kettu.android.ui.overview.computeOverviewAttentionCount
import sh.kettu.android.ui.search.SearchScreen
import sh.kettu.android.ui.session.SessionScreen
import sh.kettu.android.ui.welcome.WelcomeScreen
import sh.kettu.kit.account.AccountProfile
import sh.kettu.kit.core.KettuJson

private fun emptyBackStacks(): SnapshotStateMap<AppSection, List<AppRoute>> =
    mutableStateMapOf<AppSection, List<AppRoute>>().apply { AppSection.entries.forEach { put(it, emptyList()) } }

/** Each tab's pages, kept for a recreated activity, as after a font size change, and a process death. */
private val BackStacksSaver = Saver<SnapshotStateMap<AppSection, List<AppRoute>>, String>(
    save = { KettuJson.encodeToString<Map<AppSection, List<AppRoute>>>(it.toMap()) },
    restore = { saved ->
        // Pages another build saved and this one can't read start over at each tab's first page.
        val stacks = runCatching { KettuJson.decodeFromString<Map<AppSection, List<AppRoute>>>(saved) }.getOrNull()
        emptyBackStacks().apply { stacks?.let(::putAll) }
    },
)

/**
 * Kettu Android 全局根入口与外壳（1:1 复刻 iOS MainView.swift + TabTopBar.swift + ComputerMenu.swift）。
 * - 统一管理 4-Tab 独立返回栈、`BackHandler` 返回手势与 `app.pendingRoute` 深链路由
 * - 窄屏（Phone < 720dp）：顶部用户头像/电脑胶囊/总览/搜索顶栏 + 底部悬浮毛玻璃 4-Tab 胶囊栏与独立圆形新建按钮
 * - 宽屏（Tablet >= 720dp）：左侧持久化导航列（4-Tab + 电脑列表 + 新建）+ 右侧内容/分屏详情
 * - 全局覆盖层：实色 ComputerMenuCard 菜单、崩溃报告提示横幅、主机操作错误弹窗、悬浮 KettuToastBar、生物识别锁屏遮罩
 */
@Composable
fun KettuAppRoot(
    app: AppModel,
    activity: AppCompatActivity,
) {
    val langVersion = LocalLanguageVersion.current
    val _langGuard = langVersion
    val ui by app.state.collectAsState()
    val accountStatus by app.account.status.collectAsState()
    val regionSnapshot by app.regionSnapshot.collectAsState()
    val locked by app.lock.locked.collectAsState()
    val crashNotice by app.crashReports.notice.collectAsState()
    val pendingRoute by app.pendingRoute.collectAsState()
    val colors = Palette.colors

    // 为 4 个主 Tab 各自维护独立的返回栈
    val backStacks = rememberSaveable(saver = BackStacksSaver) { emptyBackStacks() }

    val currentStack = backStacks[ui.section].orEmpty()
    val activeRoute = currentStack.lastOrNull()

    fun pushRoute(route: AppRoute) {
        app.setComputerMenuOpen(false)
        val stack = backStacks[ui.section].orEmpty()
        val top = stack.lastOrNull()
        if (top == route) return
        // Deduplicate rapid taps on the same modal trigger (+ NewSession, Search, etc.)
        // even if a parameter differs slightly or while the modal is mid-open.
        if (top != null && KettuMotion.isModalRoute(route) && top::class == route::class) return
        backStacks[ui.section] = stack + route
    }

    fun popRoute() {
        val stack = backStacks[ui.section].orEmpty()
        if (stack.isNotEmpty()) {
            backStacks[ui.section] = stack.dropLast(1)
        }
    }

    fun selectSection(targetSection: AppSection) {
        app.setComputerMenuOpen(false)
        if (ui.section == targetSection) {
            // 再次点击当前 Tab 返回该 Tab 根目录
            backStacks[targetSection] = emptyList()
        } else {
            app.setSection(targetSection)
        }
    }

    // 响应外部深链或通知快捷跳转
    LaunchedEffect(pendingRoute) {
        val target = pendingRoute ?: return@LaunchedEffect
        if (ui.phase == AppPhase.Welcome && target !is AppRoute.Pairing) {
            app.finishWelcome()
        }
        if (target is AppRoute.Session) {
            // A session opened from a notification or the share sheet opens over the session list, as
            // on iPhone, so Back lands there.
            app.setSection(AppSection.Sessions)
            backStacks[AppSection.Sessions] = listOf(target)
        } else {
            pushRoute(target)
        }
        app.consumePendingRoute()
    }

    // 顶部悬浮 Toast 自动消失（带操作按钮停留 4.5 秒，普通提示停留 2.6 秒）
    LaunchedEffect(ui.toast?.id) {
        val t = ui.toast ?: return@LaunchedEffect
        val durationMs = if (t.actionLabel != null && t.onAction != null) 4500L else 2600L
        delay(durationMs)
        if (app.state.value.toast?.id == t.id) {
            app.dismissToast()
        }
    }

    // Android 14+ Predictive Back state (Animatable, read strictly in Draw phase for zero-recomp swipes).
    // Uses continuous Animatable handoff so cancelling springs back smoothly and committing continues
    // seamlessly from the exact release scale/offset without snapping back to 100%.
    val motionScope = rememberCoroutineScope()
    val motionBoost = LocalMotionBoost.current
    val motionScheduler = remember { KettuMotionScheduler.Global }
    DisposableEffect(motionScheduler, motionBoost) {
        motionScheduler.bindBoostCallback(motionBoost)
        onDispose { motionScheduler.bindBoostCallback(null) }
    }
    val backProgress = remember { Animatable(0f) }
    val backTouchYDelta = remember { Animatable(0f) }
    var backSwipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    var backTouchYStart by remember { mutableFloatStateOf(-1f) }
    val predictiveExitAnim = remember { Animatable(0f) }
    var predictiveExitActive by remember { mutableStateOf(false) }
    var predictiveExitStartProgress by remember { mutableFloatStateOf(0f) }
    var predictiveExitEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    var predictiveExitYDelta by remember { mutableFloatStateOf(0f) }
    val menuBackProgress = remember { Animatable(0f) }
    val rootTabBackProgress = remember { Animatable(0f) }

    LaunchedEffect(ui.section, currentStack.size, ui.computerMenuOpen) {
        motionBoost()
    }

    LaunchedEffect(ui.computerMenuOpen) {
        if (ui.computerMenuOpen) {
            menuBackProgress.snapTo(0f)
        }
    }

    LaunchedEffect(ui.predictiveBackEnabled) {
        if (!ui.predictiveBackEnabled) {
            predictiveExitActive = false
            backProgress.snapTo(0f)
            backTouchYDelta.snapTo(0f)
            menuBackProgress.snapTo(0f)
            rootTabBackProgress.snapTo(0f)
        }
    }

    val routeBackEnabled = ui.phase == AppPhase.Main && !ui.computerMenuOpen && currentStack.isNotEmpty()
    val menuBackEnabled = ui.phase == AppPhase.Main && ui.computerMenuOpen
    val rootTabBackEnabled = ui.phase == AppPhase.Main && !ui.computerMenuOpen && currentStack.isEmpty() && ui.section != AppSection.Sessions

    PredictiveBackHandler(
        enabled = ui.predictiveBackEnabled && routeBackEnabled,
    ) { progressFlow ->
        backTouchYStart = -1f
        backTouchYDelta.snapTo(0f)
        val backLease = motionScheduler.beginMotion(MotionPriority.CRITICAL)
        try {
            progressFlow.collect { event ->
                if (backTouchYStart < 0f) backTouchYStart = event.touchY
                backProgress.snapTo(event.progress.coerceIn(0f, 1f))
                backSwipeEdge = event.swipeEdge
                backTouchYDelta.snapTo(event.touchY - backTouchYStart)
                motionBoost()
            }
            val releaseProgress = backProgress.value
            val releaseEdge = backSwipeEdge
            val releaseYDelta = backTouchYDelta.value
            motionBoost()
            if (releaseProgress > 0.01f) {
                predictiveExitStartProgress = releaseProgress
                predictiveExitEdge = releaseEdge
                predictiveExitYDelta = releaseYDelta
                predictiveExitActive = true
                predictiveExitAnim.snapTo(releaseProgress)
                backProgress.snapTo(0f)
                backTouchYDelta.snapTo(0f)
                popRoute()
                motionScope.launch {
                    motionScheduler.withMotion(MotionPriority.CRITICAL) {
                        try {
                            predictiveExitAnim.animateTo(1f, KettuMotion.predictiveCommitSpring())
                        } finally {
                            predictiveExitActive = false
                        }
                    }
                }
            } else {
                predictiveExitActive = false
                backProgress.snapTo(0f)
                backTouchYDelta.snapTo(0f)
                popRoute()
            }
        } catch (e: CancellationException) {
            motionScope.launch {
                motionScheduler.withMotion(MotionPriority.CRITICAL) {
                    launch { backProgress.animateTo(0f, KettuMotion.predictiveCancelSpring()) }
                    launch { backTouchYDelta.animateTo(0f, KettuMotion.predictiveCancelSpring()) }
                }
            }
            throw e
        } finally {
            backLease.close()
        }
    }
    BackHandler(enabled = !ui.predictiveBackEnabled && routeBackEnabled) {
        motionBoost()
        popRoute()
    }

    // Predictive Back for Computer Menu Overlay (smooth finger-following shrink & spring-back on cancel).
    PredictiveBackHandler(
        enabled = ui.predictiveBackEnabled && menuBackEnabled,
    ) { progressFlow ->
        try {
            progressFlow.collect { event ->
                menuBackProgress.snapTo(event.progress.coerceIn(0f, 1f))
                motionBoost()
            }
            motionBoost()
            app.setComputerMenuOpen(false)
        } catch (e: CancellationException) {
            motionScope.launch {
                menuBackProgress.animateTo(0f, KettuMotion.predictiveCancelSpring())
            }
            throw e
        }
    }
    BackHandler(enabled = !ui.predictiveBackEnabled && menuBackEnabled) {
        motionBoost()
        app.setComputerMenuOpen(false)
    }

    // Predictive Back on secondary root tabs (Bots / Artifacts / Usage -> Sessions).
    PredictiveBackHandler(
        enabled = ui.predictiveBackEnabled && rootTabBackEnabled,
    ) { progressFlow ->
        try {
            progressFlow.collect { event ->
                rootTabBackProgress.snapTo(event.progress.coerceIn(0f, 1f))
                motionBoost()
            }
            motionBoost()
            rootTabBackProgress.snapTo(0f)
            app.setSection(AppSection.Sessions)
        } catch (e: CancellationException) {
            motionScope.launch {
                rootTabBackProgress.animateTo(0f, KettuMotion.predictiveCancelSpring())
            }
            throw e
        }
    }
    BackHandler(enabled = !ui.predictiveBackEnabled && rootTabBackEnabled) {
        motionBoost()
        app.setSection(AppSection.Sessions)
    }

    // 采集全部主机状态，供顶栏、底栏角标、电脑菜单与错误弹窗复用
    val hostPairs: List<Pair<HostModel, HostUiState>> = ui.hosts.map { it to it.state.collectAsState().value }
    val totalWaiting = remember(hostPairs) { hostPairs.sumOf { it.second.waitingCount } }
    val totalBotWaiting = remember(hostPairs) {
        hostPairs.sumOf { pair -> pair.second.bots.sumOf { it.needsYouCount } }
    }
    val overviewAttention = remember(hostPairs) { computeOverviewAttentionCount(hostPairs) }
    val firstActionError = remember(hostPairs) {
        hostPairs.firstOrNull { !it.second.actionError.isNullOrBlank() }
    }

    val effectiveSurfaceMaterial = LocalEffectiveSurfaceMaterial.current
    val appBgColor = colors.app
    val overlayBackdrop = rememberGlassBackdrop {
        drawRect(appBgColor)
        drawContent()
    }
    val captureOverlayBackdrop = effectiveSurfaceMaterial.requiresBackdropCapture &&
        (ui.computerMenuOpen || ui.toast != null)

    androidx.compose.runtime.SideEffect {
        KettuMotion.style = ui.motionStyle
    }
    val overscrollScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val defaultOverscrollFactory = LocalOverscrollFactory.current
    val auroraOverscrollFactory = remember(overscrollScope, density, motionScheduler) {
        AuroraOverscrollFactory(scope = overscrollScope, density = density, scheduler = motionScheduler)
    }
    val activeOverscrollFactory = if (ui.motionStyle == MotionStyle.Aurora) {
        auroraOverscrollFactory
    } else {
        defaultOverscrollFactory
    }

    CompositionLocalProvider(
        LocalMotionStyle provides ui.motionStyle,
        LocalMotionScheduler provides motionScheduler,
        LocalOverscrollFactory provides activeOverscrollFactory,
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.app),
    ) {
        AnimatedContent(
            targetState = ui.phase,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                (fadeIn(tween(260, easing = KettuMotion.DecelerateEasing)) +
                    scaleIn(KettuMotion.pagePushSpringFloat(), initialScale = 0.975f))
                    .togetherWith(fadeOut(tween(180, easing = KettuMotion.StandardEasing))) using null
            },
            label = "app_phase_transition",
        ) { phase ->
            if (phase == AppPhase.Welcome) {
                WelcomeScreen(app = app, activity = activity)
            } else {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .glassBackdropSource(overlayBackdrop, enabled = captureOverlayBackdrop),
                ) {
                    val isTablet = maxWidth >= 720.dp
                    val isWideSplit = maxWidth >= 1040.dp

                    if (isTablet) {
                        TabletMainShell(
                            app = app,
                            activity = activity,
                            section = ui.section,
                            hostFilter = ui.hostFilter,
                            hostPairs = hostPairs,
                            profile = accountStatus.accountOrNull?.profile,
                            totalWaiting = totalWaiting,
                            totalBotWaiting = totalBotWaiting,
                            overviewAttention = overviewAttention,
                            activeRoute = activeRoute,
                            wideSplit = isWideSplit,
                            onSelectSection = ::selectSection,
                            onSelectHost = { app.setHostFilter(it) },
                            onNavigate = ::pushRoute,
                            onBack = ::popRoute,
                        )
                    } else {
                        PhoneMainShell(
                            app = app,
                            activity = activity,
                            section = ui.section,
                            hostFilter = ui.hostFilter,
                            computerMenuOpen = ui.computerMenuOpen,
                            showTabBarLabels = ui.showTabBarLabels,
                            hostPairs = hostPairs,
                            profile = accountStatus.accountOrNull?.profile,
                            totalWaiting = totalWaiting,
                            totalBotWaiting = totalBotWaiting,
                            overviewAttention = overviewAttention,
                            routeStack = currentStack,
                            backProgressProvider = { backProgress.value },
                            backSwipeEdgeProvider = { backSwipeEdge },
                            backTouchYDeltaProvider = { backTouchYDelta.value },
                            predictiveExitActive = predictiveExitActive,
                            predictiveExitProgressProvider = { predictiveExitAnim.value },
                            predictiveExitStartProgressProvider = { predictiveExitStartProgress },
                            predictiveExitEdgeProvider = { predictiveExitEdge },
                            predictiveExitYDeltaProvider = { predictiveExitYDelta },
                            rootTabBackProgressProvider = { rootTabBackProgress.value },
                            onSelectSection = ::selectSection,
                            onOpenComputerMenu = { app.setComputerMenuOpen(true) },
                            onNavigate = ::pushRoute,
                            onBack = ::popRoute,
                        )
                    }
                }
            }
        }

        // 电脑切换弹窗遮罩（实色 ComputerMenuCard + 弹簧缩放与预测性返回跟手收起）
        AnimatedVisibility(
            visible = ui.phase == AppPhase.Main && ui.computerMenuOpen,
            enter = fadeIn(KettuMotion.effectStandard()),
            exit = fadeOut(KettuMotion.effectExit()),
        ) {
            ComputerMenuOverlay(
                hostPairs = hostPairs,
                selectedHostId = ui.hostFilter,
                regionSnapshot = regionSnapshot,
                relayMain = app.regions.main,
                backdrop = overlayBackdrop,
                backProgressProvider = { menuBackProgress.value },
                onSelectHost = { app.setHostFilter(it) },
                onManageComputers = {
                    app.setComputerMenuOpen(false)
                    pushRoute(AppRoute.Hosts)
                },
                onAddComputer = {
                    app.setComputerMenuOpen(false)
                    pushRoute(AppRoute.AddComputer)
                },
                onDismiss = { app.setComputerMenuOpen(false) },
            )
        }

        // 全局悬浮 Toast：固定在顶部状态栏下方居中弹出，避免遮挡引导页/配对页底部按钮与软键盘
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 10.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            AnimatedVisibility(
                visible = ui.toast != null,
                enter = slideInVertically(KettuMotion.spatialSpringIntOffset()) { -it } +
                    scaleIn(
                        animationSpec = KettuMotion.anchorPopupSpringFloat(),
                        initialScale = 0.90f,
                        transformOrigin = TransformOrigin(0.5f, 0f),
                    ) +
                    fadeIn(KettuMotion.effectFast()),
                exit = if (ui.motionStyle == MotionStyle.Aurora) {
                    slideOutVertically(KettuMotion.spatialSpringIntOffset()) { -it } +
                        scaleOut(
                            animationSpec = KettuMotion.anchorPopupSpringFloat(),
                            targetScale = 0.92f,
                            transformOrigin = TransformOrigin(0.5f, 0f),
                        ) +
                        fadeOut(KettuMotion.effectExit())
                } else {
                    slideOutVertically(tween(180, easing = KettuMotion.StandardEasing)) { -it } +
                        scaleOut(tween(160, easing = KettuMotion.StandardEasing), targetScale = 0.95f) +
                        fadeOut(KettuMotion.effectExit())
                },
            ) {
                ui.toast?.let { toast ->
                    KettuToastBar(
                        toast = toast,
                        onDismiss = { app.dismissToast() },
                        backdrop = overlayBackdrop,
                        modifier = Modifier.widthIn(max = 520.dp),
                    )
                }
            }
        }

        // 崩溃报告提示横幅（仅在主页根视图底部胶囊上方展示，避免遮挡二级页操作按钮）
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 86.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            AnimatedVisibility(
                visible = ui.phase == AppPhase.Main && activeRoute == null && crashNotice,
                enter = slideInVertically(KettuMotion.spatialSpringIntOffset()) { it } +
                    scaleIn(
                        animationSpec = KettuMotion.anchorPopupSpringFloat(),
                        initialScale = 0.94f,
                        transformOrigin = TransformOrigin(0.5f, 1f),
                    ) +
                    fadeIn(KettuMotion.effectFast()),
                exit = if (ui.motionStyle == MotionStyle.Aurora) {
                    slideOutVertically(KettuMotion.spatialSpringIntOffset()) { it } +
                        scaleOut(
                            animationSpec = KettuMotion.snappySpringFloat(),
                            targetScale = 0.94f,
                            transformOrigin = TransformOrigin(0.5f, 1f),
                        ) +
                        fadeOut(KettuMotion.effectExit())
                } else {
                    slideOutVertically(tween(180, easing = KettuMotion.StandardEasing)) { it } +
                        fadeOut(KettuMotion.effectExit())
                },
            ) {
                CrashReportBanner(
                    onSend = { pushRoute(AppRoute.PhoneReport(includeCrash = true)) },
                    onDismiss = { app.crashReports.closeNotice() },
                )
            }
        }

        // 全局应用内在线更新对话框（支持下载进度、SHA-256 校验与系统安装权限引导）
        AppUpdateDialogHost(updater = app.updater)

        // Global same-account discovery pairing approval sheet above all tabs and overlays.
        PairingRequestSheetHost(app = app, activity = activity)

        // 主机操作错误统一提示弹窗
        if (firstActionError != null) {
            val (errHost, errState) = firstActionError
            AlertDialog(
                onDismissRequest = { errHost.clearActionError() },
                containerColor = colors.card,
                title = {
                    Text(
                        text = errState.name,
                        style = KettuType.navTitle,
                        color = colors.ink,
                    )
                },
                text = {
                    SelectionContainer {
                        Text(
                            text = errState.actionError.orEmpty(),
                            style = KettuType.body,
                            color = colors.ink2,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { errHost.clearActionError() }) {
                        Text(KettuStrings.t("OK"), color = colors.control)
                    }
                },
            )
        }

        // 生物识别锁由 MainActivity 统一挂载 LockCoverScreen 与 20dp 高斯模糊保护，避免重复弹窗
    }
    }
}

// ============================================================================
// 窄屏 Phone 主外壳（统一顶栏 + 内容区 + 底部毛玻璃胶囊栏与圆形新建按钮）
// ============================================================================

@Composable
private fun PhoneMainShell(
    app: AppModel,
    activity: AppCompatActivity,
    section: AppSection,
    hostFilter: String?,
    computerMenuOpen: Boolean,
    showTabBarLabels: Boolean,
    hostPairs: List<Pair<HostModel, HostUiState>>,
    profile: AccountProfile?,
    totalWaiting: Int,
    totalBotWaiting: Int,
    overviewAttention: Int,
    routeStack: List<AppRoute>,
    backProgressProvider: () -> Float,
    backSwipeEdgeProvider: () -> Int,
    backTouchYDeltaProvider: () -> Float,
    predictiveExitActive: Boolean,
    predictiveExitProgressProvider: () -> Float,
    predictiveExitStartProgressProvider: () -> Float,
    predictiveExitEdgeProvider: () -> Int,
    predictiveExitYDeltaProvider: () -> Float,
    rootTabBackProgressProvider: () -> Float,
    onSelectSection: (AppSection) -> Unit,
    onOpenComputerMenu: () -> Unit,
    onNavigate: (AppRoute) -> Unit,
    onBack: () -> Unit,
) {
    val colors = Palette.colors
    val activeRoute = routeStack.lastOrNull()
    val previousRoute = if (routeStack.size >= 2) routeStack[routeStack.size - 2] else null
    val hasActiveRoute = activeRoute != null

    val motionScheduler = LocalMotionScheduler.current
    // Continuous parallax depth for Layer 0 (0f = root in foreground, 1f = covered by pushed route).
    // Keeps Layer 0 and scrim moving in spring lockstep with Layer 2 during push, pop, and predictive back.
    val routeOverlayDepth = remember { Animatable(if (hasActiveRoute) 1f else 0f) }
    LaunchedEffect(hasActiveRoute, predictiveExitActive) {
        when {
            !hasActiveRoute && predictiveExitActive -> {
                // Predictive back commit drives Layer 0 via `predictiveExitProgressProvider` -> snap
                // underlying depth to 0f so releasing `predictiveExitActive` has zero discontinuity.
                routeOverlayDepth.snapTo(0f)
            }
            hasActiveRoute -> {
                motionScheduler.withMotion(MotionPriority.CRITICAL) {
                    routeOverlayDepth.animateTo(1f, KettuMotion.pagePushSpringFloat())
                }
            }
            else -> {
                motionScheduler.withMotion(MotionPriority.CRITICAL) {
                    routeOverlayDepth.animateTo(0f, KettuMotion.pagePopSpringFloat())
                }
            }
        }
    }

    val rootFullyOccluded by remember(hasActiveRoute, previousRoute) {
        derivedStateOf {
            hasActiveRoute && (previousRoute != null || (routeOverlayDepth.value > 0.995f && backProgressProvider() < 0.001f))
        }
    }
    // Pause live Liquid Glass backdrop capture & per-pill AGSL shaders during route transitions
    // (proven via Pixel 9 Pro framestats to keep 50th GPU = 3ms, 99th GPU = 7ms without full-screen
    // Offscreen FBO allocation overhead).
    val pauseBackdropForRoute by remember(hasActiveRoute, predictiveExitActive) {
        derivedStateOf {
            hasActiveRoute || predictiveExitActive || routeOverlayDepth.value > 0.002f
        }
    }
    val hasActiveRouteState = rememberUpdatedState(hasActiveRoute)
    val edgeShadowAlpha = if (colors.isDark) 0.38f else 0.14f
    val maxScrimAlpha = if (colors.isDark) 0.34f else 0.18f

    val motionStyle = LocalMotionStyle.current
    val isAurora = motionStyle == MotionStyle.Aurora

    // Keep Layer 0 (root tabs) composed directly without a LookaheadScope wrapper so scrolling,
    // tab switches, and route push/pop run single-pass measure at locked 120 Hz.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.app),
    ) {
        // Layer 0: Root tab shell with continuous spring parallax underneath pushed routes, plus
        // gentle predictive-back preview when swiping back from secondary root tabs to Sessions.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (hasActiveRoute && previousRoute != null) {
                        // Fully occluded by stack depth >= 2: skip drawing root tabs.
                        alpha = 0f
                    } else {
                        val depth = when {
                            hasActiveRoute -> {
                                val p = backProgressProvider().coerceIn(0f, 1f)
                                (routeOverlayDepth.value * (1f - KettuMotion.predictiveBackEase(p))).coerceIn(0f, 1f)
                            }
                            predictiveExitActive -> {
                                val p = predictiveExitProgressProvider().coerceIn(0f, 1f)
                                (1f - KettuMotion.predictiveBackEase(p)).coerceIn(0f, 1f)
                            }
                            else -> routeOverlayDepth.value.coerceIn(0f, 1f)
                        }
                        if (depth > 0.001f) {
                            val underScale = 1f - (if (isAurora) 0.052f else 0.045f) * depth
                            scaleX = underScale
                            scaleY = underScale
                            translationX = -(if (isAurora) 30.dp else 26.dp).toPx() * depth
                            alpha = 1f - (if (isAurora) 0.10f else 0.08f) * depth
                        } else if (!hasActiveRoute) {
                            val tabP = rootTabBackProgressProvider().coerceIn(0f, 1f)
                            if (tabP > 0.001f) {
                                val eased = KettuMotion.predictiveBackEase(tabP)
                                val s = 1f - eased * 0.045f
                                scaleX = s
                                scaleY = s
                                translationX = eased * 18.dp.toPx()
                                shape = KettuMotion.PredictiveTabBackShape
                                clip = true
                            }
                        }
                    }
                },
        ) {
            PhoneLayer0Root(
                app = app,
                section = section,
                hostFilter = hostFilter,
                computerMenuOpen = computerMenuOpen,
                showTabBarLabels = showTabBarLabels,
                hostPairs = hostPairs,
                profile = profile,
                totalWaiting = totalWaiting,
                totalBotWaiting = totalBotWaiting,
                overviewAttention = overviewAttention,
                captureAllowed = !rootFullyOccluded && !pauseBackdropForRoute,
                onSelectSection = onSelectSection,
                onOpenComputerMenu = onOpenComputerMenu,
                onNavigate = onNavigate,
            )
        }

        // Layer 1: Underlying previous route when stack depth >= 2, kept composed for zero-hitch
        // Predictive Back reveal and hidden (alpha = 0f) when not actively dragging to avoid double-draw.
        if (previousRoute != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clearAndSetSemantics {}
                    .background(colors.desk)
                    .graphicsLayer {
                        val p = backProgressProvider().coerceIn(0f, 1f)
                        if (p > 0.001f) {
                            val eased = KettuMotion.predictiveBackEase(p)
                            val depth = 1f - eased
                            val underScale = 1f - 0.045f * depth
                            scaleX = underScale
                            scaleY = underScale
                            translationX = -26.dp.toPx() * depth
                            alpha = 1f - 0.08f * depth
                        } else {
                            alpha = 0f
                        }
                    },
            ) {
                RouteDispatcher(
                    app = app,
                    route = previousRoute,
                    activity = activity,
                    onBack = {},
                    onNavigate = {},
                )
            }
        }

        // Scrim between background layer and foreground route card during transitions & predictive back.
        // Kept permanently mounted (zero cold node/pointerInput creation on Frame 0): the draw-only
        // scrim skips drawing when depth ~ 0, and the touch shield toggles strictly in the placement
        // phase so exiting routes release touches to Layer 0 at t = 0ms.
        val predictiveExitActiveState = rememberUpdatedState(predictiveExitActive)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val active = hasActiveRouteState.value
                    val predExit = predictiveExitActiveState.value
                    val depth = when {
                        active -> {
                            val p = backProgressProvider().coerceIn(0f, 1f)
                            (routeOverlayDepth.value * (1f - KettuMotion.predictiveBackEase(p))).coerceIn(0f, 1f)
                        }
                        predExit -> {
                            val p = predictiveExitProgressProvider().coerceIn(0f, 1f)
                            (1f - KettuMotion.predictiveBackEase(p)).coerceIn(0f, 1f)
                        }
                        else -> routeOverlayDepth.value.coerceIn(0f, 1f)
                    }
                    val scrimAlpha = (maxScrimAlpha * depth).coerceIn(0f, maxScrimAlpha)
                    if (scrimAlpha > 0.001f) {
                        drawRect(Color.Black.copy(alpha = scrimAlpha))
                    }
                },
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) {
                        if (hasActiveRouteState.value) {
                            placeable.place(0, 0)
                        }
                    }
                }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                },
        )

        // Layer 2: Active pushed route with GPU-only Draw-phase springs, dynamic 28dp rounded corners,
        // and Predictive Back. Root-level NewSession (+), Search, and You are served from the
        // Hot-Standby Pre-Composition Buffer below (scheduled strictly in quiet idle VSync slices).
        val hotNewSessionOpen = routeStack.size == 1 && activeRoute is AppRoute.NewSession
        val hotSearchOpen = routeStack.size == 1 && activeRoute is AppRoute.Search
        val hotYouOpen = routeStack.size == 1 && activeRoute is AppRoute.You
        val hotNewSessionCovered = routeStack.size >= 2 && routeStack.firstOrNull() is AppRoute.NewSession
        val hotSearchCovered = routeStack.size >= 2 && routeStack.firstOrNull() is AppRoute.Search
        val hotYouCovered = routeStack.size >= 2 && routeStack.firstOrNull() is AppRoute.You
        val animatedRouteStack = if (hotNewSessionOpen || hotSearchOpen || hotYouOpen) emptyList() else routeStack
        var latestNewSessionTarget by remember { mutableStateOf(NewSessionTarget(hostId = hostFilter)) }
        if (activeRoute is AppRoute.NewSession && routeStack.size == 1) {
            latestNewSessionTarget = activeRoute.target
        } else if (!hotNewSessionOpen && !hotNewSessionCovered && latestNewSessionTarget.hostId != hostFilter && latestNewSessionTarget.projectPath == null) {
            latestNewSessionTarget = NewSessionTarget(hostId = hostFilter)
        }

        AnimatedContent(
            targetState = animatedRouteStack,
            modifier = Modifier.fillMaxSize(),
            contentKey = { stack -> stack.size to stack.lastOrNull() },
            transitionSpec = {
                val pushing = targetState.size > initialState.size
                val targetRoute = targetState.lastOrNull()
                val initialRoute = initialState.lastOrNull()
                val morphOriginPush = if (isAurora && pushing && initialRoute == null) {
                    when (targetRoute) {
                        is AppRoute.NewSession -> TransformOrigin(0.89f, 0.94f)
                        is AppRoute.Search -> TransformOrigin(0.90f, 0.08f)
                        else -> null
                    }
                } else {
                    null
                }
                val morphOriginPop = if (isAurora && !pushing && targetRoute == null) {
                    when (initialRoute) {
                        is AppRoute.NewSession -> TransformOrigin(0.89f, 0.94f)
                        is AppRoute.Search -> TransformOrigin(0.90f, 0.08f)
                        else -> null
                    }
                } else {
                    null
                }
                val transform = when {
                    !pushing && predictiveExitActive -> {
                        EnterTransition.None.togetherWith(
                            fadeOut(tween(210, easing = KettuMotion.DecelerateEasing)),
                        )
                    }
                    morphOriginPush != null -> {
                        (scaleIn(
                            animationSpec = KettuMotion.containerMorphEnterSpring(),
                            initialScale = 0.22f,
                            transformOrigin = morphOriginPush,
                        ) + fadeIn(tween(110, easing = KettuMotion.DecelerateEasing)))
                            .togetherWith(ExitTransition.None)
                    }
                    morphOriginPop != null -> {
                        EnterTransition.None.togetherWith(
                            scaleOut(
                                animationSpec = KettuMotion.containerMorphExitSpring(),
                                targetScale = 0.22f,
                                transformOrigin = morphOriginPop,
                            ) + fadeOut(tween(135, easing = KettuMotion.AccelerateEasing)),
                        )
                    }
                    pushing && KettuMotion.isModalRoute(targetRoute) -> {
                        (slideInVertically(
                            animationSpec = KettuMotion.pagePushSpringIntOffset(),
                            initialOffsetY = { fullHeight -> (fullHeight * 0.20f).toInt() },
                        ) + scaleIn(
                            animationSpec = KettuMotion.pagePushSpringFloat(),
                            initialScale = 0.945f,
                        ) + fadeIn(tween(150, easing = KettuMotion.DecelerateEasing)))
                            .togetherWith(
                                if (initialRoute != null) {
                                    scaleOut(
                                        animationSpec = KettuMotion.pagePushSpringFloat(),
                                        targetScale = 0.955f,
                                    ) + fadeOut(tween(200, easing = KettuMotion.StandardEasing))
                                } else {
                                    ExitTransition.None
                                },
                            )
                    }
                    pushing -> {
                        slideInHorizontally(
                            animationSpec = KettuMotion.pagePushSpringIntOffset(),
                            initialOffsetX = { fullWidth -> fullWidth },
                        )
                            .togetherWith(
                                if (initialRoute != null) {
                                    slideOutHorizontally(
                                        animationSpec = KettuMotion.pagePushSpringIntOffset(),
                                        targetOffsetX = { fullWidth -> -(fullWidth * 0.24f).toInt() },
                                    ) + scaleOut(
                                        animationSpec = KettuMotion.pagePushSpringFloat(),
                                        targetScale = 0.955f,
                                    ) + fadeOut(tween(260, easing = KettuMotion.StandardEasing))
                                } else {
                                    ExitTransition.None
                                },
                            )
                    }
                    KettuMotion.isModalRoute(initialRoute) -> {
                        (if (targetRoute != null) {
                            scaleIn(
                                animationSpec = KettuMotion.pagePopSpringFloat(),
                                initialScale = 0.955f,
                            ) + fadeIn(tween(180, easing = KettuMotion.DecelerateEasing))
                        } else {
                            EnterTransition.None
                        })
                            .togetherWith(
                                slideOutVertically(
                                    animationSpec = KettuMotion.pagePopSpringIntOffset(),
                                    targetOffsetY = { fullHeight -> (fullHeight * 0.18f).toInt() },
                                ) + scaleOut(
                                    animationSpec = KettuMotion.pagePopSpringFloat(),
                                    targetScale = 0.945f,
                                ) + fadeOut(tween(170, easing = KettuMotion.AccelerateEasing)),
                            )
                    }
                    else -> {
                        (if (targetRoute != null) {
                            slideInHorizontally(
                                animationSpec = KettuMotion.pagePopSpringIntOffset(),
                                initialOffsetX = { fullWidth -> -(fullWidth * 0.24f).toInt() },
                            ) + scaleIn(
                                animationSpec = KettuMotion.pagePopSpringFloat(),
                                initialScale = 0.955f,
                            ) + fadeIn(tween(200, easing = KettuMotion.DecelerateEasing))
                        } else {
                            EnterTransition.None
                        })
                            .togetherWith(
                                slideOutHorizontally(
                                    animationSpec = KettuMotion.pagePopSpringIntOffset(),
                                    targetOffsetX = { fullWidth -> fullWidth },
                                ),
                            )
                    }
                }
                (transform using null).apply {
                    // Keep higher stack depth above lower stack depth during both Push and Pop.
                    targetContentZIndex = targetState.size.toFloat()
                }
            },
            label = "route_stack_transition",
        ) { targetStack ->
            val targetRoute = targetStack.lastOrNull()
            if (targetRoute == null) {
                // Keep empty-stack state full-sized so AnimatedContent never clips from 0x0 on push/pop.
                Spacer(modifier = Modifier.fillMaxSize())
            } else {
                val isCurrentTop = targetStack == animatedRouteStack
                val routeTransitionSettled = isCurrentTop && transition.currentState == transition.targetState
                // Hardware RenderNode snapshot for exiting pure-Compose routes:
                // 1) Immediately unmounts exiting child pointer handlers at t=0ms so rapid taps on
                //    `+`, Search, tabs, or Home cards during a pop animation are NEVER swallowed.
                // 2) Composites the shrinking/sliding exit as a single GPU RenderNode at locked 120 Hz.
                val canSnapshotExit = targetRoute !is AppRoute.Artifact &&
                    targetRoute !is AppRoute.Pairing &&
                    targetRoute !is AppRoute.Session &&
                    targetRoute !is AppRoute.SessionPanel
                val exitSnapshotLayer = rememberGraphicsLayer()
                val exitSnapshotRecorded = remember { BooleanArray(1) }
                // Draw-phase progress for dynamic 28dp rounded screen corners while route is mid-flight
                // (zero RenderNode shadow rasterization — uses cheap edge gradient instead).
                val routeFlightProgress = transition.animateFloat(
                    transitionSpec = { KettuMotion.pagePushSpringFloat() },
                    label = "route_flight_progress",
                ) { enterExit ->
                    if (enterExit == EnterExitState.Visible) 1f else 0f
                }
                val routeLifecycle = remember {
                    RouteLifecycleState(
                        initialVisible = isCurrentTop,
                        initialSettled = routeTransitionSettled,
                    )
                }
                SideEffect {
                    routeLifecycle.visible = isCurrentTop
                    routeLifecycle.settled = routeTransitionSettled
                }
                CompositionLocalProvider(
                    LocalKettuAnimatedVisibilityScope provides this@AnimatedContent,
                    LocalRouteLifecycle provides routeLifecycle,
                ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (isCurrentTop) {
                                val p = backProgressProvider().coerceIn(0f, 1f)
                                if (p > 0.001f) {
                                    val eased = KettuMotion.predictiveBackEase(p)
                                    val scale = 1f - eased * 0.11f
                                    val edgeSign = if (backSwipeEdgeProvider() == BackEventCompat.EDGE_RIGHT) -1f else 1f
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = edgeSign * eased * 34.dp.toPx()
                                    translationY = (backTouchYDeltaProvider() * 0.06f).coerceIn(-28.dp.toPx(), 28.dp.toPx())
                                    shape = KettuMotion.PredictiveBackCardShape
                                    shadowElevation = 22.dp.toPx() * eased
                                    clip = true
                                } else if (predictiveExitActive) {
                                    // Stack depth 2 -> 1 predictive-back commit: glide revealed page
                                    // smoothly from its Layer-1 parallax pose back to full scale.
                                    val curP = predictiveExitProgressProvider().coerceIn(0f, 1f)
                                    val depth = (1f - KettuMotion.predictiveBackEase(curP)).coerceIn(0f, 1f)
                                    val underScale = 1f - (if (isAurora) 0.052f else 0.045f) * depth
                                    scaleX = underScale
                                    scaleY = underScale
                                    translationX = -(if (isAurora) 30.dp else 26.dp).toPx() * depth
                                    alpha = 1f - (if (isAurora) 0.10f else 0.08f) * depth
                                } else if (isAurora) {
                                    val flight = routeFlightProgress.value.coerceIn(0f, 1f)
                                    if (flight > 0.008f && flight < 0.992f) {
                                        shape = KettuMotion.AuroraSheetCornerShape
                                        clip = true
                                    }
                                }
                            } else if (predictiveExitActive) {
                                val startP = predictiveExitStartProgressProvider().coerceIn(0f, 1f)
                                val curP = predictiveExitProgressProvider().coerceIn(startP, 1f)
                                val startEased = KettuMotion.predictiveBackEase(startP)
                                val extra = ((curP - startP) / (1f - startP).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
                                val scale = (1f - startEased * 0.11f) - extra * 0.085f
                                val edgeSign = if (predictiveExitEdgeProvider() == BackEventCompat.EDGE_RIGHT) -1f else 1f
                                scaleX = scale
                                scaleY = scale
                                translationX = edgeSign * (startEased * 34.dp.toPx() + extra * 92.dp.toPx())
                                translationY = (predictiveExitYDeltaProvider() * 0.06f).coerceIn(-28.dp.toPx(), 28.dp.toPx())
                                shape = KettuMotion.PredictiveBackCardShape
                                shadowElevation = 22.dp.toPx() * (1f - extra * 0.5f)
                                clip = true
                            } else if (isAurora) {
                                val flight = routeFlightProgress.value.coerceIn(0f, 1f)
                                if (flight > 0.008f && flight < 0.992f) {
                                    shape = KettuMotion.AuroraSheetCornerShape
                                    clip = true
                                }
                            }
                        }
                        .drawBehind {
                            // Soft left-edge elevation shadow separating sliding sheet from receding page.
                            val shadowW = 20.dp.toPx()
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = edgeShadowAlpha)),
                                    startX = -shadowW,
                                    endX = 0f,
                                ),
                                topLeft = Offset(-shadowW, 0f),
                                size = Size(shadowW, size.height),
                            )
                        }
                        .background(colors.desk),
                ) {
                    if (!isCurrentTop && canSnapshotExit && exitSnapshotRecorded[0]) {
                        Spacer(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawBehind { drawLayer(exitSnapshotLayer) },
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (canSnapshotExit) {
                                        Modifier.drawWithContent {
                                            exitSnapshotLayer.record {
                                                this@drawWithContent.drawContent()
                                            }
                                            exitSnapshotRecorded[0] = true
                                            drawLayer(exitSnapshotLayer)
                                        }
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            RouteDispatcher(
                                app = app,
                                route = targetRoute,
                                activity = activity,
                                onBack = onBack,
                                onNavigate = onNavigate,
                            )
                        }
                    }
                }
                }
            }
        }

        // Layer 2B: Hot-Standby Pre-Composition + RenderNode Buffer for `+` (NewSession), Search, & You.
        // Pre-warmed & pre-baked strictly in quiet idle VSync slices via KettuMotionScheduler so
        // opening any primary overlay incurs ~0.5ms CPU, zero cold composition, and zero measure.
        val langVersion = LocalLanguageVersion.current
        RetainedModalBufferSlot(
            visible = hotNewSessionOpen,
            coveredByDeeperRoute = hotNewSessionCovered,
            prewarmDelayMs = 450L,
            snapshotKey = Triple(colors.isDark, langVersion, latestNewSessionTarget),
            transitionStyle = ModalBufferTransitionStyle.ContainerMorph,
            auroraOrigin = TransformOrigin(0.89f, 0.94f),
            isAurora = isAurora,
            backgroundColor = colors.desk,
            backProgressProvider = backProgressProvider,
            backSwipeEdgeProvider = backSwipeEdgeProvider,
            backTouchYDeltaProvider = backTouchYDeltaProvider,
            predictiveExitActive = predictiveExitActive,
            predictiveExitProgressProvider = predictiveExitProgressProvider,
            predictiveExitStartProgressProvider = predictiveExitStartProgressProvider,
            predictiveExitEdgeProvider = predictiveExitEdgeProvider,
            predictiveExitYDeltaProvider = predictiveExitYDeltaProvider,
        ) {
            NewSessionScreen(
                app = app,
                target = latestNewSessionTarget,
                onBack = onBack,
                onNavigate = onNavigate,
            )
        }

        RetainedModalBufferSlot(
            visible = hotSearchOpen,
            coveredByDeeperRoute = hotSearchCovered,
            prewarmDelayMs = 650L,
            snapshotKey = Triple(colors.isDark, langVersion, hostPairs.size),
            transitionStyle = ModalBufferTransitionStyle.ContainerMorph,
            auroraOrigin = TransformOrigin(0.90f, 0.08f),
            isAurora = isAurora,
            backgroundColor = colors.desk,
            backProgressProvider = backProgressProvider,
            backSwipeEdgeProvider = backSwipeEdgeProvider,
            backTouchYDeltaProvider = backTouchYDeltaProvider,
            predictiveExitActive = predictiveExitActive,
            predictiveExitProgressProvider = predictiveExitProgressProvider,
            predictiveExitStartProgressProvider = predictiveExitStartProgressProvider,
            predictiveExitEdgeProvider = predictiveExitEdgeProvider,
            predictiveExitYDeltaProvider = predictiveExitYDeltaProvider,
        ) {
            SearchScreen(
                app = app,
                onBack = onBack,
                onNavigate = onNavigate,
            )
        }

        RetainedModalBufferSlot(
            visible = hotYouOpen,
            coveredByDeeperRoute = hotYouCovered,
            prewarmDelayMs = 1250L,
            snapshotKey = Triple(colors.isDark, langVersion, profile?.email ?: profile?.name ?: ""),
            transitionStyle = ModalBufferTransitionStyle.HorizontalSlide,
            auroraOrigin = TransformOrigin(0.10f, 0.08f),
            isAurora = isAurora,
            backgroundColor = colors.desk,
            backProgressProvider = backProgressProvider,
            backSwipeEdgeProvider = backSwipeEdgeProvider,
            backTouchYDeltaProvider = backTouchYDeltaProvider,
            predictiveExitActive = predictiveExitActive,
            predictiveExitProgressProvider = predictiveExitProgressProvider,
            predictiveExitStartProgressProvider = predictiveExitStartProgressProvider,
            predictiveExitEdgeProvider = predictiveExitEdgeProvider,
            predictiveExitYDeltaProvider = predictiveExitYDeltaProvider,
        ) {
            SecondaryRouteHost(
                app = app,
                route = AppRoute.You,
                activity = activity,
                onBack = onBack,
                onNavigate = onNavigate,
            )
        }
    }
}

/**
 * Isolated Layer-0 root shell (tabs + floating Liquid Glass top/bottom chrome) kept separate from
 * `routeStack` state so route push/pop recompositions in [PhoneMainShell] skip Layer 0 entirely.
 */
@Composable
private fun BoxScope.PhoneLayer0Root(
    app: AppModel,
    section: AppSection,
    hostFilter: String?,
    computerMenuOpen: Boolean,
    showTabBarLabels: Boolean,
    hostPairs: List<Pair<HostModel, HostUiState>>,
    profile: AccountProfile?,
    totalWaiting: Int,
    totalBotWaiting: Int,
    overviewAttention: Int,
    captureAllowed: Boolean,
    onSelectSection: (AppSection) -> Unit,
    onOpenComputerMenu: () -> Unit,
    onNavigate: (AppRoute) -> Unit,
) {
    val colors = Palette.colors
    val effectiveMaterial = LocalEffectiveSurfaceMaterial.current
    val useGlassTopBar = effectiveMaterial != SurfaceMaterial.Solid
    val dockBgColor = colors.app
    val dockBackdrop = rememberGlassBackdrop {
        drawRect(dockBgColor)
        drawContent()
    }
    val captureDockBackdrop = effectiveMaterial.requiresBackdropCapture && captureAllowed
    val density = LocalDensity.current
    val defaultTopBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 54.dp
    var measuredTopBarPx by remember { mutableIntStateOf(0) }
    val floatingTopBarHeight = if (useGlassTopBar) {
        if (measuredTopBarPx > 0) with(density) { measuredTopBarPx.toDp() } else defaultTopBarHeight
    } else {
        0.dp
    }

    if (useGlassTopBar) {
        CompositionLocalProvider(LocalMainTopBarHeight provides floatingTopBarHeight) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .glassBackdropSource(dockBackdrop, enabled = captureDockBackdrop),
            ) {
                RetainedTabTransitionHost(
                    activeSection = section,
                    app = app,
                    onNavigate = onNavigate,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Floating Liquid Glass top bar (avatar medallion + scope pill + overview/search pills)
        // sampling live pixels from the shared `dockBackdrop` with zero extra capture pass.
        PhoneUnifiedTopBar(
            hostFilter = hostFilter,
            computerMenuOpen = computerMenuOpen,
            hostPairs = hostPairs,
            profile = profile,
            overviewAttention = overviewAttention,
            backdrop = dockBackdrop,
            suppressHeavyScrim = section == AppSection.Usage,
            onOpenYou = { onNavigate(AppRoute.You) },
            onOpenComputerMenu = onOpenComputerMenu,
            onOpenOverview = { onNavigate(AppRoute.Overview) },
            onOpenSearch = { onNavigate(AppRoute.Search) },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { measuredTopBarPx = it.height },
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .glassBackdropSource(dockBackdrop, enabled = captureDockBackdrop),
        ) {
            PhoneUnifiedTopBar(
                hostFilter = hostFilter,
                computerMenuOpen = computerMenuOpen,
                hostPairs = hostPairs,
                profile = profile,
                overviewAttention = overviewAttention,
                backdrop = null,
                suppressHeavyScrim = false,
                onOpenYou = { onNavigate(AppRoute.You) },
                onOpenComputerMenu = onOpenComputerMenu,
                onOpenOverview = { onNavigate(AppRoute.Overview) },
                onOpenSearch = { onNavigate(AppRoute.Search) },
            )
            RetainedTabTransitionHost(
                activeSection = section,
                app = app,
                onNavigate = onNavigate,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    }

    // Bottom floating frosted/liquid glass dock pill + circular `+` new session button.
    PhoneFloatingBottomBar(
        section = section,
        waitingBadge = totalWaiting,
        botWaitingBadge = totalBotWaiting,
        showLabels = showTabBarLabels,
        backdrop = dockBackdrop,
        onSelectSection = onSelectSection,
        onNewSession = { onNavigate(AppRoute.NewSession(NewSessionTarget(hostId = hostFilter))) },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .bottomSafeInsetPadding(minBottomWhenNoNavBar = 10.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

private enum class ModalBufferTransitionStyle {
    ContainerMorph,
    HorizontalSlide,
}

/**
 * Hot-standby pre-composition & RenderNode buffer slot for high-frequency routes
 * (`+` NewSession / Search / You).
 *
 * - Motion-scheduled idle pre-warm & 1-frame RenderNode pre-bake: mounts via
 *   [KettuMotionScheduler.runInIdleSlice] strictly during quiet healthy VSync frames.
 * - Zero-jank Frame 0: opening replays the pre-baked RenderNode during rapid spring flight
 *   (`progress < 0.88f`) and hands off seamlessly to already-composed, already-measured live
 *   [content] (~0.1ms placement) right before settle.
 * - Instant touch pass-through on exit: unplaces live [content] at `t = 0ms` on close and replays
 *   the cached RenderNode snapshot during the exit spring.
 */
@Composable
private fun RetainedModalBufferSlot(
    visible: Boolean,
    coveredByDeeperRoute: Boolean,
    prewarmDelayMs: Long,
    snapshotKey: Any,
    transitionStyle: ModalBufferTransitionStyle = ModalBufferTransitionStyle.ContainerMorph,
    auroraOrigin: TransformOrigin,
    isAurora: Boolean,
    backgroundColor: Color,
    backProgressProvider: () -> Float,
    backSwipeEdgeProvider: () -> Int,
    backTouchYDeltaProvider: () -> Float,
    predictiveExitActive: Boolean,
    predictiveExitProgressProvider: () -> Float,
    predictiveExitStartProgressProvider: () -> Float,
    predictiveExitEdgeProvider: () -> Int,
    predictiveExitYDeltaProvider: () -> Float,
    content: @Composable () -> Unit,
) {
    val scheduler = LocalMotionScheduler.current
    var mounted by remember { mutableStateOf(visible) }
    if (visible && !mounted) {
        mounted = true
    }
    LaunchedEffect(scheduler) {
        if (!mounted) {
            scheduler.runInIdleSlice(initialDelayMs = prewarmDelayMs) {
                mounted = true
            }
        }
    }
    if (!mounted) return

    val progress = remember { Animatable(if (visible) 1f else 0f) }
    var isAnimating by remember { mutableStateOf(false) }
    var settled by remember { mutableStateOf(visible) }
    var exitingViaPredictive by remember { mutableStateOf(false) }
    var prewarmingFrame by remember { mutableStateOf(false) }
    val exitSnapshotLayer = rememberGraphicsLayer()
    val exitSnapshotRecorded = remember { BooleanArray(1) }
    var bakedSnapshotKey by remember { mutableStateOf<Any?>(null) }
    val routeLifecycle = remember {
        RouteLifecycleState(initialVisible = visible, initialSettled = visible)
    }
    SideEffect {
        routeLifecycle.visible = visible
        routeLifecycle.settled = settled
    }

    // Motion-scheduled 1-frame RenderNode pre-bake: captures the DisplayList + Skia glyph cache
    // strictly inside a quiet healthy VSync slice so the very first tap has ~0.5ms Frame 0 CPU.
    LaunchedEffect(scheduler, snapshotKey, visible, coveredByDeeperRoute) {
        if (!visible && !coveredByDeeperRoute && bakedSnapshotKey != snapshotKey) {
            scheduler.runInIdleSlice(initialDelayMs = 60L) {
                if (!visible && !coveredByDeeperRoute && bakedSnapshotKey != snapshotKey) {
                    prewarmingFrame = true
                    try {
                        withFrameNanos { }
                        withFrameNanos { }
                        if (exitSnapshotRecorded[0]) {
                            bakedSnapshotKey = snapshotKey
                        }
                    } finally {
                        prewarmingFrame = false
                    }
                }
            }
        }
    }

    LaunchedEffect(visible, coveredByDeeperRoute, predictiveExitActive) {
        val enterSpec = if (transitionStyle == ModalBufferTransitionStyle.HorizontalSlide) {
            KettuMotion.pagePushSpringFloat()
        } else {
            KettuMotion.containerMorphEnterSpring()
        }
        val exitSpec = if (transitionStyle == ModalBufferTransitionStyle.HorizontalSlide) {
            KettuMotion.pagePopSpringFloat()
        } else {
            KettuMotion.containerMorphExitSpring()
        }
        when {
            visible -> {
                exitingViaPredictive = false
                prewarmingFrame = false
                if (progress.value >= 0.995f) {
                    isAnimating = false
                    settled = true
                } else {
                    settled = false
                    isAnimating = true
                    scheduler.withMotion(MotionPriority.CRITICAL) {
                        try {
                            progress.animateTo(1f, enterSpec)
                        } finally {
                            isAnimating = false
                            if (visible) settled = true
                        }
                    }
                }
            }
            coveredByDeeperRoute -> {
                settled = false
                exitingViaPredictive = false
                isAnimating = false
                prewarmingFrame = false
                progress.snapTo(1f)
            }
            predictiveExitActive && (progress.value > 0.01f || exitingViaPredictive) -> {
                settled = false
                exitingViaPredictive = true
                isAnimating = true
            }
            exitingViaPredictive && !predictiveExitActive -> {
                exitingViaPredictive = false
                isAnimating = false
                settled = false
                progress.snapTo(0f)
            }
            progress.value > 0.004f -> {
                settled = false
                isAnimating = true
                scheduler.withMotion(MotionPriority.CRITICAL) {
                    try {
                        progress.animateTo(0f, exitSpec)
                    } finally {
                        isAnimating = false
                    }
                }
            }
            else -> {
                settled = false
                isAnimating = false
            }
        }
    }

    val hasVisibleProgress by remember { derivedStateOf { progress.value > 0.004f } }
    val enterLiveReady by remember { derivedStateOf { progress.value >= 0.88f } }
    val snapshotFreshForEnter = exitSnapshotRecorded[0] && bakedSnapshotKey == snapshotKey
    val useEnterSnapshot = visible && !enterLiveReady && snapshotFreshForEnter
    val isPlaced = prewarmingFrame || (!coveredByDeeperRoute && (visible || isAnimating || exitingViaPredictive || hasVisibleProgress))
    val placeLiveContent = prewarmingFrame || (visible && !useEnterSnapshot)
    val showSnapshot = !prewarmingFrame && !coveredByDeeperRoute && isPlaced && exitSnapshotRecorded[0] && (!visible || useEnterSnapshot)
    SideEffect {
        // Keep `exitSnapshotLayer` on default `Auto` compositing strategy (DisplayList RenderNode):
        // avoids allocating 14.6 MB full-screen Vulkan FBOs while still delivering instant t=0ms
        // touch pass-through and pre-warmed Skia glyph/RenderNode replay (~3ms GPU, locked 120 Hz).
        if (visible && !useEnterSnapshot && exitSnapshotRecorded[0]) {
            bakedSnapshotKey = snapshotKey
        }
    }

    val visibleState = rememberUpdatedState(visible)
    val isPlacedState = rememberUpdatedState(isPlaced)
    val placeLiveContentState = rememberUpdatedState(placeLiveContent)
    val prewarmingFrameState = rememberUpdatedState(prewarmingFrame)
    val isAuroraState = rememberUpdatedState(isAurora)
    val transitionStyleState = rememberUpdatedState(transitionStyle)
    val exitingViaPredictiveState = rememberUpdatedState(exitingViaPredictive)
    val showSnapshotState = rememberUpdatedState(showSnapshot)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                // Read placement state ONLY inside the placement lambda so toggling `visible`
                // skips both Composition AND Measure on Frame 0 (pure 0.1ms placement + GPU layer).
                layout(placeable.width, placeable.height) {
                    if (isPlacedState.value) {
                        placeable.placeWithLayer(0, 0) {
                            if (prewarmingFrameState.value) {
                                alpha = 0f
                                return@placeWithLayer
                            }
                            val vis = visibleState.value
                            val aurora = isAuroraState.value
                            val style = transitionStyleState.value
                            if (vis) {
                                val backP = backProgressProvider().coerceIn(0f, 1f)
                                if (backP > 0.001f) {
                                    val eased = KettuMotion.predictiveBackEase(backP)
                                    val s = 1f - eased * 0.11f
                                    val edgeSign = if (backSwipeEdgeProvider() == BackEventCompat.EDGE_RIGHT) -1f else 1f
                                    scaleX = s
                                    scaleY = s
                                    translationX = edgeSign * eased * 34.dp.toPx()
                                    translationY = (backTouchYDeltaProvider() * 0.06f).coerceIn(-28.dp.toPx(), 28.dp.toPx())
                                    shape = KettuMotion.PredictiveBackCardShape
                                    shadowElevation = 22.dp.toPx() * eased
                                    clip = true
                                } else {
                                    val p = progress.value.coerceIn(0f, 1f)
                                    if (p < 0.996f) {
                                        if (style == ModalBufferTransitionStyle.HorizontalSlide) {
                                            translationX = (1f - p) * placeable.width
                                            if (aurora && p > 0.008f) {
                                                shape = KettuMotion.AuroraSheetCornerShape
                                                clip = true
                                            }
                                        } else if (aurora) {
                                            val s = lerp(0.22f, 1f, p)
                                            transformOrigin = auroraOrigin
                                            scaleX = s
                                            scaleY = s
                                            alpha = (p / 0.35f).coerceIn(0f, 1f)
                                            if (p > 0.008f) {
                                                shape = KettuMotion.AuroraSheetCornerShape
                                                clip = true
                                            }
                                        } else {
                                            val s = lerp(0.955f, 1f, p)
                                            scaleX = s
                                            scaleY = s
                                            translationY = (1f - p) * placeable.height * 0.16f
                                            alpha = (p / 0.45f).coerceIn(0f, 1f)
                                        }
                                    }
                                }
                            } else if (exitingViaPredictiveState.value) {
                                val startP = predictiveExitStartProgressProvider().coerceIn(0f, 1f)
                                val curP = predictiveExitProgressProvider().coerceIn(startP, 1f)
                                val startEased = KettuMotion.predictiveBackEase(startP)
                                val extra = ((curP - startP) / (1f - startP).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
                                val s = (1f - startEased * 0.11f) - extra * 0.085f
                                val edgeSign = if (predictiveExitEdgeProvider() == BackEventCompat.EDGE_RIGHT) -1f else 1f
                                scaleX = s
                                scaleY = s
                                translationX = edgeSign * (startEased * 34.dp.toPx() + extra * 92.dp.toPx())
                                translationY = (predictiveExitYDeltaProvider() * 0.06f).coerceIn(-28.dp.toPx(), 28.dp.toPx())
                                alpha = (1f - extra).coerceIn(0f, 1f)
                                shape = KettuMotion.PredictiveBackCardShape
                                clip = true
                            } else {
                                val p = progress.value.coerceIn(0f, 1f)
                                if (style == ModalBufferTransitionStyle.HorizontalSlide) {
                                    translationX = (1f - p) * placeable.width
                                    if (aurora && p > 0.008f) {
                                        shape = KettuMotion.AuroraSheetCornerShape
                                        clip = true
                                    }
                                } else if (aurora) {
                                    val s = lerp(0.22f, 1f, p)
                                    transformOrigin = auroraOrigin
                                    scaleX = s
                                    scaleY = s
                                    alpha = (p / 0.55f).coerceIn(0f, 1f)
                                    if (p > 0.008f) {
                                        shape = KettuMotion.AuroraSheetCornerShape
                                        clip = true
                                    }
                                } else {
                                    val s = lerp(0.955f, 1f, p)
                                    scaleX = s
                                    scaleY = s
                                    translationY = (1f - p) * placeable.height * 0.16f
                                    alpha = (p / 0.55f).coerceIn(0f, 1f)
                                }
                            }
                        }
                    }
                }
            }
    ) {
        // Keep live content permanently composed AND measured; during rapid morph flight
        // (`useEnterSnapshot` or exit), blit the GPU-cached snapshot (~0.2ms) instead of
        // re-rasterizing text/cards at every fractional scale.
        CompositionLocalProvider(LocalRouteLifecycle provides routeLifecycle) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) {
                            if (placeLiveContentState.value) {
                                placeable.place(0, 0)
                            }
                        }
                    }
                    .drawWithContent {
                        exitSnapshotLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        exitSnapshotRecorded[0] = true
                        drawLayer(exitSnapshotLayer)
                    }
                    .background(backgroundColor),
            ) {
                content()
            }
        }
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    if (showSnapshotState.value) {
                        drawLayer(exitSnapshotLayer)
                    }
                },
        )
    }
}

/**
 * Lazily retains each visited bottom-dock tab so switching between Sessions / Bots / Artifacts /
 * Usage never destroys and re-inflates LazyColumns, PullToRefreshBox, or Charts on frame 1.
 *
 * Inactive tabs are unplaced (`layout(0, 0) {}`), eliminating all measure/draw/GPU/hit-test overhead
 * while preserving composition slot tables and scroll positions, and active/exiting transitions run
 * strictly in the Draw phase (`placeWithLayer`) for locked 120 Hz glides.
 */
@Composable
private fun RetainedTabTransitionHost(
    activeSection: AppSection,
    app: AppModel,
    onNavigate: (AppRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheduler = LocalMotionScheduler.current
    val motionStyle = LocalMotionStyle.current
    val isAurora = motionStyle == MotionStyle.Aurora
    var visitedSections by remember { mutableStateOf(setOf(activeSection)) }
    // Continuous velocity-preserving virtual rail across tab ordinals (no snapTo(0f) reset!),
    // so rapid multi-tab taps smoothly inherit velocity and glide in parallel like ColorOS Aurora.
    val railPos = remember { Animatable(activeSection.ordinal.toFloat()) }
    var isRailAnimating by remember { mutableStateOf(false) }

    val retainedSections = remember(visitedSections, activeSection) {
        if (activeSection in visitedSections) visitedSections else visitedSections + activeSection
    }

    // Idle frame-budget pre-warming of remaining root tabs (Bots -> Artifacts -> Usage), one slot
    // per quiet healthy VSync slice, eliminating the 34–40 ms cold first-tab composition spike.
    LaunchedEffect(scheduler) {
        val warmOrder = listOf(AppSection.Bots, AppSection.Artifacts, AppSection.Usage)
        warmOrder.forEachIndexed { index, tab ->
            if (tab !in visitedSections) {
                scheduler.runInIdleSlice(initialDelayMs = if (index == 0) 850L else 0L) {
                    if (tab !in visitedSections) {
                        visitedSections = visitedSections + tab
                    }
                }
            }
        }
    }

    LaunchedEffect(activeSection) {
        if (activeSection !in visitedSections) {
            visitedSections = visitedSections + activeSection
        }
        val target = activeSection.ordinal.toFloat()
        if (abs(railPos.value - target) > 0.001f) {
            isRailAnimating = true
            scheduler.withMotion(MotionPriority.CRITICAL) {
                try {
                    railPos.animateTo(target, KettuMotion.tabSpringFloat())
                } finally {
                    if (abs(railPos.value - activeSection.ordinal.toFloat()) <= 0.005f) {
                        isRailAnimating = false
                    }
                }
            }
        } else {
            isRailAnimating = false
        }
    }

    val isAuroraState = rememberUpdatedState(isAurora)
    Box(modifier = modifier) {
        AppSection.entries.forEach { tabSection ->
            if (tabSection in retainedSections) {
                key(tabSection) {
                    val isActive = tabSection == activeSection
                    val isPlaced = isActive || isRailAnimating
                    val isActiveState = rememberUpdatedState(isActive)
                    val isPlacedState = rememberUpdatedState(isPlaced)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .layout { measurable, constraints ->
                                // Measure once and keep warm; toggle placement strictly inside the
                                // placement lambda so switching tabs incurs ZERO Frame-0 re-measure.
                                val placeable = measurable.measure(constraints)
                                layout(placeable.width, placeable.height) {
                                    if (isPlacedState.value) {
                                        val active = isActiveState.value
                                        val aurora = isAuroraState.value
                                        placeable.placeWithLayer(
                                            x = 0,
                                            y = 0,
                                            zIndex = if (active) 1f else 0f,
                                        ) {
                                            val delta = tabSection.ordinal.toFloat() - railPos.value
                                            val dist = abs(delta)
                                            if (dist >= 0.995f && !active) {
                                                alpha = 0f
                                            } else if (dist > 0.001f) {
                                                val clamped = dist.coerceIn(0f, 1f)
                                                val parallaxFactor = if (aurora) 0.15f else 0.08f
                                                val scaleDrop = if (aurora) 0.026f else 0.015f
                                                translationX = delta * (placeable.width * parallaxFactor)
                                                val s = 1f - scaleDrop * clamped
                                                scaleX = s
                                                scaleY = s
                                                alpha = (1f - clamped * 1.15f).coerceIn(0f, 1f)
                                            }
                                        }
                                    }
                                }
                            },
                    ) {
                        PrimarySectionContent(
                            section = tabSection,
                            app = app,
                            onNavigate = onNavigate,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneUnifiedTopBar(
    hostFilter: String?,
    computerMenuOpen: Boolean,
    hostPairs: List<Pair<HostModel, HostUiState>>,
    profile: AccountProfile?,
    overviewAttention: Int,
    backdrop: GlassBackdrop? = null,
    suppressHeavyScrim: Boolean = false,
    onOpenYou: () -> Unit,
    onOpenComputerMenu: () -> Unit,
    onOpenOverview: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Palette.colors
    val effectiveMaterial = LocalEffectiveSurfaceMaterial.current
    val useGlass = effectiveMaterial != SurfaceMaterial.Solid
    val pillRole = GlassSurfaceRole.TopBarPill
    val selectedPair = remember(hostFilter, hostPairs) {
        hostFilter?.let { id -> hostPairs.firstOrNull { it.first.id == id } }
    }
    val topBarBgModifier = if (useGlass && backdrop != null) {
        val scrimBrush = if (suppressHeavyScrim) {
            // Usage tab already provides a unified Gaussian blur veil from y = 0; only keep a
            // gentle status-bar readability safeguard at the very top edge so there is zero seam.
            Brush.verticalGradient(
                0f to colors.app.copy(alpha = if (colors.isDark) 0.78f else 0.82f),
                0.38f to colors.app.copy(alpha = if (colors.isDark) 0.24f else 0.26f),
                1f to Color.Transparent,
            )
        } else {
            Brush.verticalGradient(
                0f to colors.app.copy(alpha = 0.99f),
                0.38f to colors.app.copy(alpha = if (colors.isDark) 0.92f else 0.90f),
                0.68f to colors.app.copy(alpha = if (colors.isDark) 0.44f else 0.38f),
                1f to Color.Transparent,
            )
        }
        Modifier.background(scrimBrush)
    } else {
        Modifier.background(colors.app)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(topBarBgModifier)
            .statusBarsPadding()
            .height(54.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 左侧用户头像按钮（进 AppRoute.You），玻璃模式下呈现浮起玻璃圆环 / 实时折射玻璃圆钮
        val haptics = LocalKettuHaptics.current
        UserAvatarButton(
            profile = profile,
            backdrop = backdrop,
            onClick = {
                haptics.perform(KettuHaptic.Tick)
                onOpenYou()
            },
        )

        // 紧邻头像的电脑范围选择胶囊（1:1 复刻 iOS TabTopBar.ComputerScope：默认始终显示「所有电脑」）
        val scopePillInteraction = remember { MutableInteractionSource() }
        val scopePillHighlight = rememberInteractiveGlassHighlight()
        Row(
            modifier = Modifier
                .kettuPressScale(scopePillInteraction, pressedScale = 0.96f)
                .height(38.dp)
                .kettuGlassSurface(
                    shape = CircleShape,
                    role = pillRole,
                    backdrop = backdrop,
                    interactiveHighlight = scopePillHighlight,
                )
                .clip(CircleShape)
                .clickable(
                    interactionSource = scopePillInteraction,
                    indication = LocalIndication.current,
                    onClick = {
                        haptics.perform(KettuHaptic.Tick)
                        onOpenComputerMenu()
                    },
                )
                .padding(start = 10.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (selectedPair != null) {
                HostSystemIcon(
                    system = selectedPair.second.effectiveSystem,
                    size = 15.dp,
                    tint = colors.ink.copy(alpha = if (selectedPair.second.linkVisual == HostLinkVisual.Offline) 0.45f else 1f),
                )
                Text(
                    text = selectedPair.second.name,
                    style = KettuType.buttonSmall.copy(fontWeight = FontWeight.Medium),
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 126.dp),
                )
                ConnectionStatusDot(state = selectedPair.second.linkVisual, size = 7.dp)
            } else {
                KettuIconView(icon = KettuIcon.Layers, size = 16.dp, tint = colors.ink)
                Text(
                    text = KettuStrings.t("All computers"),
                    style = KettuType.buttonSmall.copy(fontWeight = FontWeight.Medium),
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 140.dp),
                )
            }
            val chevronRotation = animateFloatAsState(
                targetValue = if (computerMenuOpen) 180f else 0f,
                animationSpec = KettuMotion.microSpringFloat(),
                label = "computer_menu_chevron",
            )
            KettuIconView(
                icon = KettuIcon.ChevronDown,
                size = 13.dp,
                tint = colors.ink3,
                modifier = Modifier.graphicsLayer {
                    rotationZ = chevronRotation.value
                },
            )
        }

        Spacer(Modifier.weight(1f))

        // 右侧 Overview 总览圆钮（含待办角标）+ Search 搜索圆钮（48dp 触控热区 + TalkBack 语义）
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val overviewLabel = KettuStrings.t("Overview")
            val overviewInteraction = remember { MutableInteractionSource() }
            val overviewHighlight = rememberInteractiveGlassHighlight()
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .kettuPressScale(overviewInteraction, pressedScale = 0.92f)
                    .semantics {
                        contentDescription = overviewLabel
                        role = Role.Button
                    }
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = overviewInteraction,
                        indication = LocalIndication.current,
                        onClick = {
                            haptics.perform(KettuHaptic.Tick)
                            onOpenOverview()
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .kettuGlassSurface(
                            shape = CircleShape,
                            role = pillRole,
                            backdrop = backdrop,
                            interactiveHighlight = overviewHighlight,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    KettuIconView(icon = KettuIcon.Overview, size = 17.dp, tint = colors.ink)
                    if (overviewAttention > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp, end = 6.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(colors.attDot),
                        )
                    }
                }
            }
            val searchLabel = KettuStrings.t("Search")
            val searchInteraction = remember { MutableInteractionSource() }
            val searchHighlight = rememberInteractiveGlassHighlight()
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .kettuPressScale(searchInteraction, pressedScale = 0.92f)
                    .semantics {
                        contentDescription = searchLabel
                        role = Role.Button
                    }
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = searchInteraction,
                        indication = LocalIndication.current,
                        onClick = {
                            haptics.perform(KettuHaptic.Tick)
                            onOpenSearch()
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .kettuGlassSurface(
                            shape = CircleShape,
                            role = pillRole,
                            backdrop = backdrop,
                            interactiveHighlight = searchHighlight,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    KettuIconView(icon = KettuIcon.Search, size = 17.dp, tint = colors.ink)
                }
            }
        }
    }
}

@Composable
private fun UserAvatarButton(
    profile: AccountProfile?,
    backdrop: GlassBackdrop? = null,
    onClick: () -> Unit,
) {
    val colors = Palette.colors
    val useGlass = LocalEffectiveSurfaceMaterial.current != SurfaceMaterial.Solid
    val accountLabel = KettuStrings.t("Account")
    val interaction = remember { MutableInteractionSource() }
    val avatarHighlight = rememberInteractiveGlassHighlight()
    val avatar = profile?.avatarUrl
    val hasPhoto = !avatar.isNullOrBlank()
    val pillRole = GlassSurfaceRole.TopBarPill

    Box(
        modifier = Modifier
            .size(48.dp)
            .kettuPressScale(interaction, pressedScale = 0.92f)
            .semantics {
                contentDescription = accountLabel
                role = Role.Button
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (hasPhoto && useGlass) {
            // Photo avatar framed as a floating Liquid Glass medallion with soft elevation shadow
            // and 45° directional specular glass bezel matching the adjacent glass pills.
            val ringTop = Color.White.copy(alpha = if (colors.isDark) 0.42f else 0.95f)
            val ringMid = Color.White.copy(alpha = if (colors.isDark) 0.14f else 0.42f)
            val ringBot = if (colors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.12f)
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .shadow(
                        elevation = 8.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = if (colors.isDark) 0.45f else 0.16f),
                        spotColor = Color.Black.copy(alpha = if (colors.isDark) 0.50f else 0.18f),
                    )
                    .clip(CircleShape)
                    .background(colors.subtle)
                    .drawWithContent {
                        drawContent()
                        val strokePx = 1.4.dp.toPx()
                        val radius = (size.minDimension - strokePx) * 0.5f
                        drawCircle(
                            brush = Brush.linearGradient(
                                0f to ringTop,
                                0.5f to ringMid,
                                1f to ringBot,
                                start = Offset(0f, 0f),
                                end = Offset(size.width, size.height),
                            ),
                            radius = radius,
                            style = Stroke(width = strokePx),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = avatar,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else if (useGlass) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .kettuGlassSurface(
                        shape = CircleShape,
                        role = pillRole,
                        backdrop = backdrop,
                        interactiveHighlight = avatarHighlight,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (profile != null) {
                    val initial = profile.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "K"
                    Text(
                        text = initial,
                        style = KettuType.buttonSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.ink,
                    )
                } else {
                    KettuIconView(icon = KettuIcon.User, size = 18.dp, tint = colors.ink)
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.subtle)
                    .border(0.5.dp, colors.line, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (hasPhoto) {
                    AsyncImage(
                        model = avatar,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (profile != null) {
                    val initial = profile.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "K"
                    Text(
                        text = initial,
                        style = KettuType.buttonSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.ink,
                    )
                } else {
                    KettuIconView(icon = KettuIcon.User, size = 18.dp, tint = colors.ink2)
                }
            }
        }
    }
}

/** 底部悬浮液态玻璃/毛玻璃 4-Tab 胶囊栏（支持点击与横向滑动切换、液态透镜滑块与触控光晕）+ 右侧同材质圆形 `+` 新建按钮。 */
@Composable
private fun PhoneFloatingBottomBar(
    section: AppSection,
    waitingBadge: Int,
    botWaitingBadge: Int,
    showLabels: Boolean,
    backdrop: GlassBackdrop?,
    onSelectSection: (AppSection) -> Unit,
    onNewSession: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Palette.colors
    val isDark = colors.isDark
    val effectiveMaterial = LocalEffectiveSurfaceMaterial.current
    val haptics = LocalKettuHaptics.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val tabs = listOf(
        Triple(AppSection.Sessions, KettuStrings.t("Sessions"), KettuIcon.Sessions),
        Triple(AppSection.Bots, KettuStrings.t("Bots"), KettuIcon.Bot),
        Triple(AppSection.Artifacts, KettuStrings.t("Artifacts"), KettuIcon.Artifacts),
        Triple(AppSection.Usage, KettuStrings.t("Usage"), KettuIcon.Usage),
    )
    val selectedTabIndex = tabs.indexOfFirst { it.first == section }.coerceAtLeast(0)
    val latestSelectedTabIndex by rememberUpdatedState(selectedTabIndex)
    val latestOnSelectSection by rememberUpdatedState(onSelectSection)
    val tabIndexAnim = remember { Animatable(selectedTabIndex.toFloat()) }
    val dragLiftAnim = remember { Animatable(0f) }
    var isDraggingTabs by remember { mutableStateOf(false) }

    LaunchedEffect(selectedTabIndex, isDraggingTabs) {
        if (!isDraggingTabs) {
            tabIndexAnim.animateTo(
                targetValue = selectedTabIndex.toFloat(),
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 500f),
            )
        }
    }

    val dockHighlight = rememberInteractiveGlassHighlight()
    val fabHighlight = rememberInteractiveGlassHighlight()
    val exportedDockBackdrop = rememberGlassBackdrop()
    val nestedLensBackdrop = if (backdrop != null) {
        rememberCombinedGlassBackdrop(backdrop, exportedDockBackdrop)
    } else {
        null
    }

    val pillColor = when (effectiveMaterial) {
        SurfaceMaterial.LiquidGlass, SurfaceMaterial.BackdropBlur ->
            if (isDark) Color.White.copy(alpha = 0.17f) else Color.Black.copy(alpha = 0.08f)
        else -> colors.subtle
    }
    val dockHeight = if (showLabels) 58.dp else 54.dp

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 左侧 4-Tab 悬浮胶囊（Draw 阶段弹簧滑动 + 横向拖拽液态玻璃透镜滑块 + 实时背景折射/模糊）
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(dockHeight)
                .kettuGlassSurface(
                    shape = CircleShape,
                    role = GlassSurfaceRole.FloatingBar,
                    backdrop = backdrop,
                    interactiveHighlight = dockHighlight,
                    exportedBackdrop = if (effectiveMaterial == SurfaceMaterial.LiquidGlass && backdrop != null) {
                        exportedDockBackdrop
                    } else {
                        null
                    },
                )
                .pointerInput(tabs.size) {
                    val padPx = with(density) { 6.dp.toPx() }
                    var lastHoveredIndex = -1
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDraggingTabs = true
                            lastHoveredIndex = latestSelectedTabIndex
                            haptics.perform(KettuHaptic.Threshold)
                            scope.launch { dragLiftAnim.animateTo(1f, spring(0.60f, 440f)) }
                            val innerW = (size.width - padPx * 2f).coerceAtLeast(1f)
                            val raw = ((offset.x - padPx) / (innerW / tabs.size) - 0.5f)
                                .fastCoerceIn(0f, (tabs.size - 1).toFloat())
                            scope.launch { tabIndexAnim.snapTo(raw) }
                        },
                        onDragEnd = {
                            val target = tabIndexAnim.value.roundToInt().fastCoerceIn(0, tabs.lastIndex)
                            isDraggingTabs = false
                            if (target != lastHoveredIndex) {
                                lastHoveredIndex = target
                                haptics.perform(KettuHaptic.GlassDetent)
                                latestOnSelectSection(tabs[target].first)
                            }
                            scope.launch {
                                launch { dragLiftAnim.animateTo(0f, spring(0.68f, 420f)) }
                                launch { tabIndexAnim.animateTo(target.toFloat(), spring(0.80f, 500f)) }
                            }
                        },
                        onDragCancel = {
                            isDraggingTabs = false
                            val settleTarget = latestSelectedTabIndex.toFloat()
                            scope.launch {
                                launch { dragLiftAnim.animateTo(0f, spring(0.68f, 420f)) }
                                launch { tabIndexAnim.animateTo(settleTarget, spring(0.80f, 500f)) }
                            }
                        },
                    ) { change, _ ->
                        val innerW = (size.width - padPx * 2f).coerceAtLeast(1f)
                        val raw = ((change.position.x - padPx) / (innerW / tabs.size) - 0.5f)
                            .fastCoerceIn(0f, (tabs.size - 1).toFloat())
                        val hovered = raw.roundToInt().fastCoerceIn(0, tabs.lastIndex)
                        if (hovered != lastHoveredIndex) {
                            lastHoveredIndex = hovered
                            haptics.perform(KettuHaptic.GlassDetent)
                            latestOnSelectSection(tabs[hovered].first)
                        }
                        scope.launch { tabIndexAnim.snapTo(raw) }
                    }
                },
        ) {
            val padPx = with(density) { 6.dp.toPx() }
            val innerW = (constraints.maxWidth.toFloat() - padPx * 2f).coerceAtLeast(1f)
            val slotW = innerW / tabs.size.toFloat()

            val lensHighlight = remember(isDark) {
                GlassHighlight(
                    width = 1.0.dp,
                    blurRadius = 0.35.dp,
                    alpha = if (isDark) 0.90f else 0.95f,
                    style = GlassHighlightStyle.Directional(
                        color = if (isDark) Color.White.copy(alpha = 0.56f) else Color.White.copy(alpha = 0.92f),
                        blendMode = if (isDark) BlendMode.Plus else BlendMode.SrcOver,
                    ),
                )
            }
            val lensInnerShadow = remember(isDark) {
                GlassInnerShadow(
                    radius = 7.dp,
                    color = Color.Black.copy(alpha = if (isDark) 0.28f else 0.10f),
                )
            }
            val lensShadow = remember(isDark) {
                GlassShadow(
                    radius = 12.dp,
                    color = Color.Black.copy(alpha = if (isDark) 0.32f else 0.14f),
                )
            }

            val indicatorModifier = if (
                effectiveMaterial == SurfaceMaterial.LiquidGlass && nestedLensBackdrop != null
            ) {
                Modifier.drawGlassBackdrop(
                    backdrop = nestedLensBackdrop,
                    shape = remember { { CircleShape } },
                    effects = remember {
                        {
                            val lift = dragLiftAnim.value
                            if (lift > 0.02f) {
                                lens(
                                    refractionHeight = 9.dp.toPx() * lift,
                                    refractionAmount = 15.dp.toPx() * lift,
                                    depthEffect = true,
                                    chromaticAberration = true,
                                )
                            }
                        }
                    },
                    highlight = remember(lensHighlight) {
                        {
                            val lift = dragLiftAnim.value
                            if (lift > 0.04f) lensHighlight.copy(alpha = lensHighlight.alpha * lift) else null
                        }
                    },
                    shadow = remember(lensShadow) {
                        {
                            val lift = dragLiftAnim.value
                            if (lift > 0.04f) lensShadow.copy(alpha = lift) else null
                        }
                    },
                    innerShadow = remember(lensInnerShadow) {
                        {
                            val lift = dragLiftAnim.value
                            if (lift > 0.04f) lensInnerShadow.copy(alpha = lift) else null
                        }
                    },
                    onDrawSurface = remember(pillColor) {
                        {
                            val lift = dragLiftAnim.value
                            drawRect(pillColor, alpha = 1f - 0.68f * lift)
                        }
                    },
                )
            } else {
                Modifier
                    .clip(CircleShape)
                    .background(pillColor)
            }

            // Sliding active pill / liquid lens droplet (positioned strictly in Draw/GraphicsLayer phase).
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = 6.dp, vertical = 5.dp)
                    .fillMaxWidth(1f / tabs.size.toFloat())
                    .fillMaxHeight()
                    .graphicsLayer {
                        val idx = tabIndexAnim.value.coerceIn(0f, (tabs.size - 1).toFloat())
                        val lift = dragLiftAnim.value
                        val travel = abs(idx - selectedTabIndex.toFloat()).coerceIn(0f, 1f)
                        val stretch = 1f + 0.08f * sin(travel * PI).toFloat()
                        translationX = idx * slotW
                        scaleX = lerp(1f, 1.12f, lift) * stretch
                        scaleY = lerp(1f, 1.15f, lift)
                    }
                    .then(indicatorModifier),
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                tabs.forEach { (tabSection, label, icon) ->
                    val selected = section == tabSection
                    val tabInteraction = remember(tabSection) { MutableInteractionSource() }
                    val iconScale = animateFloatAsState(
                        targetValue = if (selected) 1.07f else 1f,
                        animationSpec = KettuMotion.microSpringFloat(),
                        label = "tab_icon_scale",
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) colors.ink else colors.ink3,
                        animationSpec = KettuMotion.effectFast(),
                        label = "tab_content_color",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .kettuPressScale(tabInteraction, pressedScale = 0.94f)
                            .semantics {
                                contentDescription = label
                                role = Role.Tab
                                this.selected = selected
                            }
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = tabInteraction,
                                indication = LocalIndication.current,
                            ) {
                                if (!selected) {
                                    haptics.perform(KettuHaptic.GlassDetent)
                                }
                                onSelectSection(tabSection)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.graphicsLayer {
                                val s = iconScale.value
                                scaleX = s
                                scaleY = s
                            },
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                KettuIconView(
                                    icon = icon,
                                    size = if (showLabels) 19.dp else 21.dp,
                                    tint = contentColor,
                                )
                                val showBadgeDot = when (tabSection) {
                                    AppSection.Sessions -> waitingBadge > 0
                                    AppSection.Bots -> botWaitingBadge > 0
                                    else -> false
                                }
                                if (showBadgeDot) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(colors.attDot),
                                    )
                                }
                            }
                            if (showLabels) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = label,
                                    style = KettuType.tag.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = contentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 右侧独立圆形新建会话 `+` 按钮：持久化挂载（零卸载闪烁与连点吞点击）+ 液态玻璃 + 轻弹性果冻按压
        val newSessionLabel = KettuStrings.t("New session")
        val newSessionInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .size(dockHeight)
                .kettuPressScale(newSessionInteraction, pressedScale = 0.92f)
                .semantics {
                    contentDescription = newSessionLabel
                    role = Role.Button
                }
                .kettuGlassSurface(
                    shape = CircleShape,
                    role = GlassSurfaceRole.FloatingBar,
                    backdrop = backdrop,
                    interactiveHighlight = fabHighlight,
                    layerBlock = if (effectiveMaterial == SurfaceMaterial.LiquidGlass) {
                        fabHighlight.jellyLayerBlock(maxLiftDp = 3.5f)
                    } else {
                        null
                    },
                )
                .clip(CircleShape)
                .clickable(
                    interactionSource = newSessionInteraction,
                    indication = LocalIndication.current,
                    onClick = {
                        haptics.perform(KettuHaptic.Tick)
                        onNewSession()
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            KettuIconView(icon = KettuIcon.Plus, size = 23.dp, tint = colors.ink)
        }
    }
}

// ============================================================================
// 宽屏 Tablet 持久化左侧导航列 + 右侧分屏内容外壳
// ============================================================================

@Composable
private fun TabletMainShell(
    app: AppModel,
    activity: AppCompatActivity,
    section: AppSection,
    hostFilter: String?,
    hostPairs: List<Pair<HostModel, HostUiState>>,
    profile: AccountProfile?,
    totalWaiting: Int,
    totalBotWaiting: Int,
    overviewAttention: Int,
    activeRoute: AppRoute?,
    wideSplit: Boolean,
    onSelectSection: (AppSection) -> Unit,
    onSelectHost: (String?) -> Unit,
    onNavigate: (AppRoute) -> Unit,
    onBack: () -> Unit,
) {
    val colors = Palette.colors
    val isDetailRoute = activeRoute is AppRoute.Session ||
        activeRoute is AppRoute.BotChat ||
        activeRoute is AppRoute.Task ||
        activeRoute is AppRoute.OverviewDetail ||
        activeRoute is AppRoute.Artifact ||
        activeRoute is AppRoute.RoutineDetail ||
        activeRoute is AppRoute.FileViewer ||
        activeRoute is AppRoute.DiffViewer

    Row(modifier = Modifier.fillMaxSize()) {
        // 左侧持久化导航列（264dp）
        Column(
            modifier = Modifier
                .width(264.dp)
                .fillMaxHeight()
                .background(colors.desk)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 品牌头 + 头像按钮
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                KettuBrandIcon(size = 28.dp, elevated = false)
                Text(
                    text = "Kettu",
                    style = KettuType.navTitle,
                    color = colors.ink,
                    modifier = Modifier.weight(1f),
                )
                UserAvatarButton(profile = profile, onClick = { onNavigate(AppRoute.You) })
            }

            // 快捷新建会话按钮
            KettuButton(
                text = KettuStrings.t("New session"),
                icon = KettuIcon.Plus,
                style = KettuButtonStyle.InkFill,
                onClick = { onNavigate(AppRoute.NewSession(NewSessionTarget(hostId = hostFilter))) },
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(4.dp))

            // 4 个主 Tab + Overview / Search
            val navItems = listOf(
                Triple(AppSection.Sessions, KettuStrings.t("Sessions"), KettuIcon.Sessions),
                Triple(AppSection.Bots, KettuStrings.t("Bots"), KettuIcon.Bot),
                Triple(AppSection.Artifacts, KettuStrings.t("Artifacts"), KettuIcon.Artifacts),
                Triple(AppSection.Usage, KettuStrings.t("Usage"), KettuIcon.Usage),
            )
            navItems.forEach { (tabSection, label, icon) ->
                val selected = section == tabSection && activeRoute == null
                val tabBadge = when (tabSection) {
                    AppSection.Sessions -> totalWaiting
                    AppSection.Bots -> totalBotWaiting
                    else -> 0
                }
                TabletNavRow(
                    label = label,
                    icon = icon,
                    selected = selected,
                    badge = tabBadge,
                    onClick = { onSelectSection(tabSection) },
                )
            }

            HorizontalDivider(thickness = 0.5.dp, color = colors.line)

            TabletNavRow(
                label = KettuStrings.t("Overview"),
                icon = KettuIcon.Overview,
                selected = activeRoute is AppRoute.Overview,
                badge = overviewAttention,
                onClick = { onNavigate(AppRoute.Overview) },
            )
            TabletNavRow(
                label = KettuStrings.t("Search"),
                icon = KettuIcon.Search,
                selected = activeRoute is AppRoute.Search,
                badge = 0,
                onClick = { onNavigate(AppRoute.Search) },
            )

            HorizontalDivider(thickness = 0.5.dp, color = colors.line)

            // 电脑范围列表
            Text(
                text = KettuStrings.t("Computers"),
                style = KettuType.tag,
                color = colors.ink3,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (hostPairs.size > 1) {
                    item(key = "tablet_all_hosts") {
                        val selected = hostFilter == null
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) colors.selected else Color.Transparent)
                                .clickable { onSelectHost(null) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            KettuIconView(icon = KettuIcon.Devices, size = 16.dp, tint = colors.ink2)
                            Text(
                                text = KettuStrings.t("All computers"),
                                style = KettuType.buttonSmall,
                                color = colors.ink,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                KettuIconView(icon = KettuIcon.Check, size = 14.dp, tint = colors.control)
                            }
                        }
                    }
                }
                items(hostPairs, key = { it.first.id }) { (host, st) ->
                    val selected = hostFilter == host.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) colors.selected else Color.Transparent)
                            .clickable { onSelectHost(host.id) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HostSystemIcon(system = st.effectiveSystem, size = 15.dp, tint = colors.ink2)
                        Text(
                            text = st.name,
                            style = KettuType.buttonSmall,
                            color = colors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (st.waitingCount > 0) {
                            AttentionCountBadge(count = st.waitingCount)
                        }
                        ConnectionStatusDot(state = st.linkVisual, size = 6.5.dp)
                    }
                }
            }

            // 底部添加电脑入口
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onNavigate(AppRoute.AddComputer) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KettuIconView(icon = KettuIcon.Plus, size = 16.dp, tint = colors.control)
                Text(
                    text = KettuStrings.t("Add a computer"),
                    style = KettuType.buttonSmall,
                    color = colors.control,
                )
            }
        }

        VerticalDivider(thickness = 0.5.dp, color = colors.line)

        // 右侧主内容 / 分屏详情区
        if (wideSplit && activeRoute != null && isDetailRoute) {
            Box(
                modifier = Modifier
                    .width(360.dp)
                    .fillMaxHeight()
                    .statusBarsPadding(),
            ) {
                PrimarySectionContent(section = section, app = app, onNavigate = onNavigate)
            }
            VerticalDivider(thickness = 0.5.dp, color = colors.line)
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                RouteDispatcher(
                    app = app,
                    route = activeRoute,
                    activity = activity,
                    onBack = onBack,
                    onNavigate = onNavigate,
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(if (activeRoute == null) Modifier.statusBarsPadding() else Modifier),
            ) {
                if (activeRoute != null) {
                    RouteDispatcher(
                        app = app,
                        route = activeRoute,
                        activity = activity,
                        onBack = onBack,
                        onNavigate = onNavigate,
                    )
                } else {
                    PrimarySectionContent(section = section, app = app, onNavigate = onNavigate)
                }
            }
        }
    }
}

@Composable
private fun TabletNavRow(
    label: String,
    icon: KettuIcon,
    selected: Boolean,
    badge: Int,
    onClick: () -> Unit,
) {
    val colors = Palette.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.selected else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KettuIconView(
            icon = icon,
            size = 18.dp,
            tint = if (selected) colors.ink else colors.ink2,
        )
        Text(
            text = label,
            style = KettuType.buttonSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) colors.ink else colors.ink2,
            modifier = Modifier.weight(1f),
        )
        if (badge > 0) {
            AttentionCountBadge(count = badge)
        }
    }
}

// ============================================================================
// 实色 ComputerMenuCard 弹窗菜单（1:1 复刻 iOS ComputerMenu.swift）
// ============================================================================

@Composable
private fun AnimatedVisibilityScope.ComputerMenuOverlay(
    hostPairs: List<Pair<HostModel, HostUiState>>,
    selectedHostId: String?,
    regionSnapshot: RelayRegionService.Snapshot,
    relayMain: String,
    backdrop: GlassBackdrop?,
    backProgressProvider: () -> Float,
    onSelectHost: (String?) -> Unit,
    onManageComputers: () -> Unit,
    onAddComputer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Palette.colors
    val interaction = remember { MutableInteractionSource() }
    val onlineCount = hostPairs.count { it.second.linkVisual == HostLinkVisual.Online }
    val totalWait = hostPairs.sumOf { it.second.waitingCount }
    val totalRun = hostPairs.sumOf { it.second.runningCount }
    val cardShape = RoundedCornerShape(22.dp)
    val rowShape = RoundedCornerShape(15.dp)
    val tileShape = RoundedCornerShape(10.dp)
    val footBtnShape = RoundedCornerShape(13.dp)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = backProgressProvider().coerceIn(0f, 1f)
                alpha = 1f - p * 0.45f
            }
            .background(Color.Black.copy(alpha = if (colors.isDark) 0.42f else 0.14f))
            .clickable(interactionSource = interaction, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.TopStart,
    ) {
        val isAurora = LocalMotionStyle.current == MotionStyle.Aurora
        Box(
            modifier = Modifier
                .animateEnterExit(
                    enter = scaleIn(
                        animationSpec = KettuMotion.anchorPopupSpringFloat(),
                        initialScale = if (isAurora) 0.86f else 0.92f,
                        transformOrigin = TransformOrigin(0.25f, 0f),
                    ) + fadeIn(tween(150)),
                    exit = if (isAurora) {
                        scaleOut(
                            animationSpec = KettuMotion.anchorPopupSpringFloat(),
                            targetScale = 0.88f,
                            transformOrigin = TransformOrigin(0.25f, 0f),
                        ) + fadeOut(tween(120))
                    } else {
                        scaleOut(
                            animationSpec = tween(130, easing = FastOutSlowInEasing),
                            targetScale = 0.94f,
                            transformOrigin = TransformOrigin(0.25f, 0f),
                        ) + fadeOut(tween(120))
                    },
                )
                .statusBarsPadding()
                .padding(top = 56.dp, start = 16.dp, end = 16.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val p = backProgressProvider().coerceIn(0f, 1f)
                    val s = 1f - p * 0.12f
                    transformOrigin = TransformOrigin(0.25f, 0f)
                    scaleX = s
                    scaleY = s
                    translationY = -p * 18.dp.toPx()
                    alpha = 1f - p * 0.55f
                }
                .kettuGlassSurface(
                    shape = cardShape,
                    role = GlassSurfaceRole.OverlayCard,
                    backdrop = backdrop,
                    solidColor = colors.raised,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(
                modifier = Modifier.padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // 首行始终展示「所有电脑」（1:1 对齐 iOS ComputerMenuCard，即使仅绑定 1 台电脑也保留）
                val allSelected = selectedHostId == null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(rowShape)
                        .background(if (allSelected) colors.hover else Color.Transparent)
                        .clickable { onSelectHost(null) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(tileShape)
                            .background(colors.subtle)
                            .border(0.5.dp, colors.lineSubtle, tileShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        KettuIconView(icon = KettuIcon.Layers, size = 18.dp, tint = colors.ink)
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = KettuStrings.t("All computers"),
                            style = KettuType.rowTitle.copy(fontWeight = FontWeight.Medium),
                            color = colors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (hostPairs.isNotEmpty()) {
                            Text(
                                text = KettuStrings.tf("%lld of %lld online", onlineCount, hostPairs.size),
                                style = KettuType.tag,
                                color = colors.ink3,
                                maxLines = 1,
                            )
                        }
                    }
                    if (totalWait > 0 || totalRun > 0) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (totalWait > 0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(colors.attDot),
                                    )
                                    Text(
                                        text = KettuStrings.tf("%lld need you", totalWait),
                                        style = KettuType.tag.copy(fontWeight = FontWeight.Medium),
                                        color = colors.att,
                                    )
                                }
                            }
                            if (totalRun > 0) {
                                Text(
                                    text = KettuStrings.tf("%lld running", totalRun),
                                    style = KettuType.tag,
                                    color = colors.ink3,
                                )
                            }
                        }
                    }
                    Box(modifier = Modifier.width(18.dp), contentAlignment = Alignment.Center) {
                        if (allSelected) {
                            KettuIconView(icon = KettuIcon.Check, size = 17.dp, tint = colors.control)
                        }
                    }
                }

                // 每台已绑定电脑行（36dp 圆角磁贴 + 连接状态 + 待办/运行计数 + 蓝勾）
                hostPairs.forEach { (host, st) ->
                    val chosen = selectedHostId == host.id
                    val offline = st.linkVisual == HostLinkVisual.Offline
                    val contentAlpha = if (offline) 0.5f else 1f
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .background(if (chosen) colors.hover else Color.Transparent)
                            .clickable { onSelectHost(host.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(tileShape)
                                .background(colors.subtle)
                                .border(0.5.dp, colors.lineSubtle, tileShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            HostSystemIcon(
                                system = st.effectiveSystem,
                                size = 18.dp,
                                tint = colors.ink.copy(alpha = contentAlpha),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = st.name,
                                style = KettuType.rowTitle.copy(fontWeight = FontWeight.Medium),
                                color = colors.ink.copy(alpha = contentAlpha),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                ConnectionStatusDot(state = st.linkVisual, size = 6.5.dp)
                                Text(
                                    text = st.displayReachLabel(regionSnapshot, relayMain).ifBlank { st.linkVisual.name },
                                    style = KettuType.tag,
                                    color = colors.ink3.copy(alpha = contentAlpha),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (st.waitingCount > 0 || st.runningCount > 0) {
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (st.waitingCount > 0) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(colors.attDot),
                                        )
                                        Text(
                                            text = KettuStrings.tf("%lld need you", st.waitingCount),
                                            style = KettuType.tag.copy(fontWeight = FontWeight.Medium),
                                            color = colors.att,
                                        )
                                    }
                                }
                                if (st.runningCount > 0) {
                                    Text(
                                        text = KettuStrings.tf("%lld running", st.runningCount),
                                        style = KettuType.tag,
                                        color = colors.ink3,
                                    )
                                }
                            }
                        }
                        Box(modifier = Modifier.width(18.dp), contentAlignment = Alignment.Center) {
                            if (chosen) {
                                KettuIconView(icon = KettuIcon.Check, size = 17.dp, tint = colors.control)
                            }
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    thickness = 0.5.dp,
                    color = colors.line,
                )

                // 底部并排圆角操作按钮：管理 + 添加电脑（1:1 复刻 iOS ComputerMenuFootButton）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(footBtnShape)
                            .background(colors.subtle)
                            .clickable(onClick = onManageComputers)
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    ) {
                        KettuIconView(icon = KettuIcon.Computer, size = 16.dp, tint = colors.iconInk)
                        Text(
                            text = KettuStrings.t("Manage"),
                            style = KettuType.buttonSmall.copy(fontWeight = FontWeight.Medium),
                            color = colors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(footBtnShape)
                            .background(colors.subtle)
                            .clickable(onClick = onAddComputer)
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    ) {
                        KettuIconView(icon = KettuIcon.Plus, size = 16.dp, tint = colors.iconInk)
                        Text(
                            text = KettuStrings.t("Add a computer"),
                            style = KettuType.buttonSmall.copy(fontWeight = FontWeight.Medium),
                            color = colors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// 主内容区与全量路由分发
// ============================================================================

@Composable
private fun PrimarySectionContent(
    section: AppSection,
    app: AppModel,
    onNavigate: (AppRoute) -> Unit,
) {
    when (section) {
        AppSection.Sessions -> HomeScreen(app = app, onNavigate = onNavigate)
        AppSection.Bots,
        AppSection.Artifacts,
        AppSection.Usage -> SecondaryTabPlaceholder(
            section = section,
            app = app,
            onNavigate = onNavigate,
        )
    }
}

@Composable
private fun RouteDispatcher(
    app: AppModel,
    route: AppRoute,
    activity: AppCompatActivity,
    onBack: () -> Unit,
    onNavigate: (AppRoute) -> Unit,
) {
    when (route) {
        is AppRoute.Session -> {
            val host = remember(route.ref.hostId) { app.hostById(route.ref.hostId) }
            if (host != null) {
                SessionScreen(
                    app = app,
                    host = host,
                    sessionRef = route.ref,
                    onBack = onBack,
                    onNavigate = onNavigate,
                )
            } else {
                MissingHostFallback(onBack = onBack)
            }
        }
        is AppRoute.Search -> SearchScreen(
            app = app,
            onBack = onBack,
            onNavigate = onNavigate,
        )
        is AppRoute.Overview -> OverviewScreen(
            app = app,
            onBack = onBack,
            onNavigate = onNavigate,
        )
        is AppRoute.OverviewDetail -> OverviewDetailScreen(
            app = app,
            hostId = route.hostId,
            parentId = route.parentId,
            onBack = onBack,
            onNavigate = onNavigate,
        )
        is AppRoute.NewSession -> NewSessionScreen(
            app = app,
            target = route.target,
            onBack = onBack,
            onNavigate = onNavigate,
        )
        else -> SecondaryRouteHost(
            app = app,
            route = route,
            activity = activity,
            onBack = onBack,
            onNavigate = onNavigate,
        )
    }
}

@Composable
private fun MissingHostFallback(onBack: () -> Unit) {
    val colors = Palette.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.desk)
            .navigationBarsPadding(),
    ) {
        SecondaryTopBar(title = KettuStrings.t("Session"), onBack = onBack)
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = KettuStrings.t("Computer is no longer paired"),
                style = KettuType.body,
                color = colors.ink3,
            )
        }
    }
}

// ============================================================================
// 崩溃报告横幅与生物识别锁屏遮罩
// ============================================================================

@Composable
private fun CrashReportBanner(
    onSend: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Palette.colors
    KettuCard(
        modifier = Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        borderColor = colors.warning,
        padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KettuIconView(icon = KettuIcon.AlertCircle, size = 18.dp, tint = colors.warning)
            SelectionContainer(modifier = Modifier.weight(1f)) {
                Column {
                    Text(
                        text = KettuStrings.t("Kettu closed unexpectedly last time"),
                        style = KettuType.buttonSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.ink,
                    )
                    Text(
                        text = KettuStrings.t("Send the diagnostic log to help fix it."),
                        style = KettuType.tag,
                        color = colors.ink3,
                    )
                }
            }
            KettuButton(
                text = KettuStrings.t("Report"),
                compact = true,
                onClick = onSend,
            )
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                KettuIconView(icon = KettuIcon.Close, size = 14.dp, tint = colors.faint)
            }
        }
    }
}
