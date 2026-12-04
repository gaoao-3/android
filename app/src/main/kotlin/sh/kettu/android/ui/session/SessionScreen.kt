package sh.kettu.android.ui.session

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sh.kettu.android.app.AppModel
import sh.kettu.android.app.AppRoute
import sh.kettu.android.app.HostModel
import sh.kettu.android.app.KettuStrings
import sh.kettu.android.app.SessionModel
import sh.kettu.android.app.SessionPanelKind
import sh.kettu.android.app.SessionRef
import sh.kettu.android.system.KettuHaptic
import sh.kettu.android.system.LocalKettuHaptics
import sh.kettu.android.system.Traces
import sh.kettu.android.theme.AgentMark
import sh.kettu.android.theme.KettuIcon
import sh.kettu.android.theme.KettuIconView
import sh.kettu.android.theme.KettuType
import sh.kettu.android.theme.Palette
import sh.kettu.android.ui.bots.BotChangeTimelineCard
import sh.kettu.android.ui.bots.BotDispatchCard
import sh.kettu.android.ui.bots.BotHandoffRow
import sh.kettu.android.ui.bots.BotWorkAttributionChip
import sh.kettu.android.ui.bots.resolveBotSessionSourceLabel
import sh.kettu.android.ui.common.AlertDialog
import sh.kettu.android.ui.glass.GlassBackdrop
import sh.kettu.android.ui.glass.GlassSurfaceRole
import sh.kettu.android.ui.glass.LocalEffectiveSurfaceMaterial
import sh.kettu.android.ui.glass.SurfaceMaterial
import sh.kettu.android.ui.glass.glassBackdropSource
import sh.kettu.android.ui.glass.kettuGlassSurface
import sh.kettu.android.ui.glass.rememberGlassBackdrop
import sh.kettu.android.ui.glass.rememberInteractiveGlassHighlight
import sh.kettu.android.ui.common.AttentionCountBadge
import sh.kettu.android.ui.common.AttentionDot
import sh.kettu.android.ui.common.ConnectionStatusDot
import sh.kettu.android.ui.common.DotMatrix
import sh.kettu.android.ui.common.HostLinkVisual
import sh.kettu.android.ui.common.ImageViewerDialog
import sh.kettu.android.ui.common.KettuButton
import sh.kettu.android.ui.common.KettuButtonStyle
import sh.kettu.android.ui.common.KettuMarkdown
import sh.kettu.android.ui.common.KettuMotion
import sh.kettu.android.ui.common.KettuSwitch
import sh.kettu.android.ui.common.KettuTag
import sh.kettu.android.ui.common.LinkConfirmationDialog
import sh.kettu.android.ui.common.LinkTapDecision
import sh.kettu.android.ui.common.ModalBottomSheet
import sh.kettu.android.ui.common.PlanProgressRing
import sh.kettu.android.ui.common.ViewerImage
import sh.kettu.android.ui.common.kettuPressScale
import sh.kettu.android.ui.common.bottomSafeWithImePadding
import sh.kettu.android.ui.common.createRemoteMediaViewerImage
import sh.kettu.android.ui.common.routeLinkTap
import sh.kettu.android.ui.common.shareImage
import sh.kettu.android.ui.composer.ComposerTray
import sh.kettu.android.ui.composer.SessionInfoSheet
import sh.kettu.android.ui.genui.GenUiTimelineCard
import sh.kettu.android.ui.home.formatRelativeClock
import sh.kettu.android.ui.requests.EditProblemReportSheet
import sh.kettu.android.ui.requests.RequestDock
import sh.kettu.android.ui.requests.createProblemReportDraft
import sh.kettu.android.ui.requests.formatProblemReportFailure
import sh.kettu.android.ui.requests.isReportSignedOutError
import sh.kettu.android.ui.requests.launchSaveOrShareReport
import sh.kettu.android.ui.requests.problemReportDraftDescription
import sh.kettu.android.ui.requests.problemReportSaveOnly
import sh.kettu.android.ui.requests.sendDraftedProblemReport
import sh.kettu.android.ui.requests.writeReportZipToUri
import sh.kettu.android.ui.routines.RoutineChangeTimelineCard
import sh.kettu.kit.client.buildReport
import sh.kettu.kit.client.cloudEnabled
import sh.kettu.kit.client.find
import sh.kettu.kit.client.inspectWorktree
import sh.kettu.kit.client.outline
import sh.kettu.kit.client.readMedia
import sh.kettu.kit.client.removeWorktree
import sh.kettu.kit.client.retryWorktreeSetup
import sh.kettu.kit.client.sideAgents
import sh.kettu.kit.client.skipWorktreeSetup
import sh.kettu.kit.client.undoMemory
import sh.kettu.kit.client.undoSettingsChange
import sh.kettu.kit.client.worktreeSetupLog
import sh.kettu.kit.model.EditFromFacts
import sh.kettu.kit.model.OutlineEntry
import sh.kettu.kit.model.PlanEntry
import sh.kettu.kit.model.PlanItem
import sh.kettu.kit.model.ReportContext
import sh.kettu.kit.model.ReportRange
import sh.kettu.kit.model.SessionAttention
import sh.kettu.kit.model.SessionOrigin
import sh.kettu.kit.model.SessionStatus
import sh.kettu.kit.model.SessionSummary
import sh.kettu.kit.model.SessionWorktree
import sh.kettu.kit.model.SideChatAgent
import sh.kettu.kit.model.SideChatEntry
import sh.kettu.kit.model.SideChatView
import sh.kettu.kit.model.ThreadEntry
import sh.kettu.kit.model.ThreadRequest
import sh.kettu.kit.model.ToolEntry
import sh.kettu.kit.model.WorktreeInspection
import sh.kettu.kit.model.computeEditFromFacts
import sh.kettu.kit.model.editableUserEntryIds
import sh.kettu.kit.model.knownPromptCacheExpiry
import sh.kettu.kit.model.lastUserEntryId
import sh.kettu.kit.model.plainText
import sh.kettu.kit.model.sessionTitle
import kotlin.math.roundToInt

// ============================================================================
// Kettu 原生会话主屏幕（1:1 复刻 iOS SessionScreen / SessionBar / PlanStrip / SideChatSheet）
// ============================================================================

/**
 * 核心会话详情页顶层入口。
 *
 * 负责接入 `SessionModel` 生命周期、顶部导航栏与菜单/面板弹窗、Plan 进度条与会话内搜索、
 * 高性能流式消息 `LazyColumn`、右侧大纲快速定位滑块、底部 `RequestDock` / `ComposerTray` 切换，
 * 以及侧聊 `SideChatSheet`。
 */
@Composable
fun SessionScreen(
    app: AppModel,
    host: HostModel,
    sessionRef: SessionRef,
    onBack: () -> Unit,
    onNavigate: (AppRoute) -> Unit,
) {
    val colors = Palette.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val haptics = LocalKettuHaptics.current
    val scope = rememberCoroutineScope()

    val sessionModel = remember(host.id, sessionRef.sessionId) { host.sessionModel(sessionRef.sessionId) }
    val appState by app.state.collectAsState()
    val sessionState by sessionModel.state.collectAsState()
    val hostState by host.state.collectAsState()

    // 生命周期接入：进页面打开并监听补丁，离开页面关闭监听
    DisposableEffect(sessionRef) {
        sessionModel.open()
        onDispose { sessionModel.close() }
    }

    // A session seen on screen no longer needs its notification.
    LifecycleResumeEffect(sessionRef) {
        app.notifications.cancelForSession(sessionRef.hostId, sessionRef.sessionId)
        onPauseOrDispose { }
    }

    var activeFloatingPopover by remember(sessionRef.sessionId) {
        mutableStateOf(ComposerFloatingPopover.NONE)
    }

    // System Back closes any expanded composer-side popover, find bar, then Reply instead, before leaving.
    BackHandler(enabled = sessionState.replyInsteadMode) { sessionModel.setReplyInstead(false) }
    BackHandler(enabled = sessionState.findOpen) { sessionModel.toggleFind(false) }
    BackHandler(enabled = activeFloatingPopover != ComposerFloatingPopover.NONE) {
        activeFloatingPopover = ComposerFloatingPopover.NONE
    }

    // 监听主机动作报错并统一弹出 Toast
    LaunchedEffect(hostState.actionError) {
        val err = hostState.actionError
        if (!err.isNullOrBlank()) {
            app.showToast(err)
            host.clearActionError()
        }
    }

    val summary = sessionState.summary ?: host.sessionSummary(sessionRef.sessionId)
    val view = sessionState.sessionView
    val agentId = view?.agentId ?: summary?.agentId ?: "claude-code"
    val projectFolder = summary?.folder ?: view?.projectPath ?: ""
    val title = sessionTitle(summary, view)?.takeIf { it.isNotBlank() } ?: KettuStrings.t("New session")
    val isArchived = summary?.archivedAt != null || hostState.isSessionArchived(sessionRef.sessionId)
    val isOnline = host.isOnline
    val currentAgent = remember(hostState.agents, agentId) {
        hostState.agents.firstOrNull { it.id == agentId }
    }
    val editableEntryIds = remember(sessionState.entries, view, currentAgent, isArchived, isOnline) {
        if (!isOnline) emptySet()
        else editableUserEntryIds(
            entries = sessionState.entries,
            session = view,
            agent = currentAgent,
            archived = isArchived,
        )
    }
    val lastTurnUserId = remember(sessionState.entries) { lastUserEntryId(sessionState.entries) }
    val lastTurnEndId = remember(sessionState.entries) {
        sessionState.entries.lastOrNull { it is ThreadEntry.TurnEnd }?.id
    }
    var pendingEditFacts by remember(sessionRef) { mutableStateOf<EditFromFacts?>(null) }

    fun requestEditFrom(entryId: String) {
        val currentView = sessionState.sessionView ?: return
        val facts = computeEditFromFacts(
            entries = sessionState.entries,
            session = currentView,
            agent = currentAgent,
            entryId = entryId,
        ) ?: return
        if (!facts.needsConfirmation) {
            sessionModel.editFromMessage(entryId)
        } else {
            pendingEditFacts = facts
        }
    }

    val pendingRequests = sessionState.pendingRequests
    val activeRequestIndex = sessionState.activeRequestIndex.coerceIn(0, (pendingRequests.size - 1).coerceAtLeast(0))

    // 其他会话的待办数角标（显示在返回按钮旁）
    val otherWaitingCount = remember(hostState.sessions, sessionRef.sessionId) {
        hostState.sessions
            .filter { it.id != sessionRef.sessionId && it.prepared == null && !hostState.isSessionArchived(it.id) }
            .sumOf { it.permissionCount }
    }

    // 分组后的对话时间线与本地兜底大纲（按用户轮次增量复用，避免流式期间全表重建）
    val timelineGrouper = remember(sessionRef) { IncrementalTimelineGrouper() }
    val timelineGroupResult = remember(sessionState.entries, sessionState.suggestions) {
        Traces.section(Traces.BUILD_ROWS) { timelineGrouper.group(sessionState.entries, sessionState.suggestions) }
    }
    val timelineItems = timelineGroupResult.items
    val localOutline = timelineGroupResult.localOutline

    // 按需加载的完整工具条目缓存（针对 isDigested 摘要条目）
    val expandedTools = remember(sessionRef) { mutableStateMapOf<String, ToolEntry>() }
    var loadingToolIds by remember(sessionRef) { mutableStateOf<Set<String>>(emptySet()) }

    fun fetchFullTool(entryId: String) {
        if (entryId in loadingToolIds || !isOnline) return
        loadingToolIds = loadingToolIds + entryId
        scope.launch {
            runCatching {
                val json = host.client.entry(sessionRef.sessionId, entryId)
                (ThreadEntry.fromJson(json) as? ThreadEntry.Tool)?.entry
            }.onSuccess { full ->
                if (full != null) expandedTools[entryId] = full
            }.onFailure { err ->
                app.showToast(err.message ?: KettuStrings.t("Failed to load full content"))
            }
            loadingToolIds = loadingToolIds - entryId
        }
    }

    // 对话流滚动状态与智能跟底
    @OptIn(ExperimentalFoundationApi::class)
    val listState = rememberLazyListState(
        prefetchStrategy = remember { LazyListPrefetchStrategy(nestedPrefetchItemCount = 4) },
    )
    // 滚动对话流期间向全局动画调度器申请 INTERACTIVE 租约，平滑合并高频 AI 流式吐字以锁定 120 Hz 帧率
    val motionScheduler = sh.kettu.android.ui.common.LocalMotionScheduler.current
    LaunchedEffect(listState, motionScheduler) {
        var scrollLease: sh.kettu.android.ui.common.MotionLease? = null
        try {
            snapshotFlow { listState.isScrollInProgress }
                .collect { scrolling ->
                    if (scrolling && scrollLease == null) {
                        scrollLease = motionScheduler.beginMotion(sh.kettu.android.ui.common.MotionPriority.INTERACTIVE)
                    } else if (!scrolling && scrollLease != null) {
                        scrollLease?.close()
                        scrollLease = null
                    }
                }
        } finally {
            scrollLease?.close()
        }
    }
    var initialScrollDone by remember(sessionRef) { mutableStateOf(false) }

    val isNearBottom by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            if (total == 0) return@derivedStateOf true
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= total - 3
        }
    }

    // 首帧进入滚到底部
    LaunchedEffect(timelineItems.isNotEmpty()) {
        if (timelineItems.isEmpty() || initialScrollDone) return@LaunchedEffect
        val targetIndex = listState.layoutInfo.totalItemsCount.let { if (it > 0) it - 1 else timelineItems.lastIndex }
        listState.scrollToItem(targetIndex.coerceAtLeast(0))
        listState.scrollToEnd()
        initialScrollDone = true
    }

    // Follows the end while the reader is at it, as rows come in and as a reply grows; scrolling
    // away from it stops that until the reader comes back.
    val followSlop = with(LocalDensity.current) { 24.dp.toPx() }
    val readerScroll = remember { ReaderScroll() }
    LaunchedEffect(listState) {
        var atEnd = true
        snapshotFlow { listState.layoutInfo }.collect {
            // A slow phone can finish a whole drag before this runs, so the reader's scroll is noted as it happens.
            val readerMoved = readerScroll.take()
            if (atEnd && !readerMoved && !listState.isScrollInProgress) {
                // Launched, so a drag that takes the list over ends this scroll and not the watch.
                launch { listState.scrollToEnd() }
            } else {
                atEnd = listState.layoutInfo.distanceToEnd() <= followSlop
            }
        }
    }

    // 上滑到顶部自动加载更早一页历史
    // The cursor of the page asked for, until it lands or fails.
    var pageAsked by remember(sessionRef) { mutableStateOf<Int?>(null) }
    fun loadOlder() {
        val before = sessionState.olderCursor ?: return
        val loading = sessionModel.loadOlderPage() ?: return
        pageAsked = before
        scope.launch {
            loading.join()
            // A page that did not land leaves nothing to keep in place.
            if (sessionModel.state.value.olderCursor == before) pageAsked = null
        }
    }
    val nearTop by remember { derivedStateOf { listState.firstVisibleItemIndex <= 1 } }
    // Keyed on the page's cursor, so a page that failed is asked again only on coming back to the top.
    LaunchedEffect(nearTop, initialScrollDone, sessionState.olderCursor) {
        if (nearTop && initialScrollDone) loadOlder()
    }
    // The entry on top keeps its place once the older page lands above it.
    val asked = pageAsked
    if (asked != null && sessionState.olderCursor != asked) {
        val items = timelineItems
        val keyAliases = sessionState.entryKeyAliases
        val headerCount = if (sessionState.hasOlder) 1 else 0
        SideEffect {
            // The layout is still the one from before the page landed: where the reader is now, not
            // when they asked. A work group can take in the page's last steps and change its key, so
            // an entry holds the place.
            val top = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { (it.key as? String)?.startsWith("entry:") == true }
            val index = top?.let { t -> items.indexOfFirst { it.displayKey(keyAliases) == t.key } } ?: -1
            if (top != null && index >= 0) listState.requestScrollToItem(index + headerCount, -top.offset)
            pageAsked = null
        }
    }

    // 右侧大纲数据：优先调用主机 sessions.outline（仅在首次有内容或用户消息数变化时拉取），离线/空列表时复用增量本地兜底大纲
    var remoteOutline by remember(sessionRef) { mutableStateOf<List<OutlineEntry>>(emptyList()) }
    LaunchedEffect(sessionRef, isOnline, sessionState.entries.isNotEmpty(), localOutline.size) {
        if (isOnline && sessionState.entries.isNotEmpty()) {
            runCatching { host.client.outline(sessionRef.sessionId) }
                .onSuccess { if (it.isNotEmpty()) remoteOutline = it }
        }
    }
    val outlineEntries = remember(remoteOutline, localOutline) {
        remoteOutline.ifEmpty { localOutline }
    }

    // 按 entryId 查找其在 LazyColumn 中的索引（含顶部 loadOlder 占位偏移）
    val topHeaderCount = if (sessionState.hasOlder) 1 else 0
    fun findTimelineIndexForEntry(entryId: String): Int {
        val idx = timelineItems.indexOfFirst { item ->
            when (item) {
                is SessionTimelineItem.Entry -> item.entry.id == entryId
                is SessionTimelineItem.WorkGroup -> item.steps.any { it.id == entryId }
                is SessionTimelineItem.WorkflowCard -> item.suggestion.id == entryId
                is SessionTimelineItem.TurnFooter -> item.id == entryId || item.reply.id == entryId
            }
        }
        return if (idx >= 0) idx + topHeaderCount else -1
    }

    // 会话内搜索状态（支持主机 sessions.find + 本地匹配兜底）
    var findMatchIds by remember(sessionRef) { mutableStateOf<List<String>>(emptyList()) }
    var findMatchIndex by remember(sessionRef) { mutableIntStateOf(0) }
    var findingRemote by remember(sessionRef) { mutableStateOf(false) }

    LaunchedEffect(sessionState.findOpen, sessionState.findQuery, sessionState.entries.size) {
        val q = sessionState.findQuery.trim()
        if (!sessionState.findOpen || q.isEmpty()) {
            findMatchIds = emptyList()
            findMatchIndex = 0
            return@LaunchedEffect
        }
        delay(220)
        findingRemote = true
        val remoteIds = if (isOnline) {
            runCatching { host.client.find(sessionRef.sessionId, q).matches.map { it.entryId } }
                .getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val ids = if (remoteIds.isNotEmpty()) {
            remoteIds
        } else {
            // 本地兜底全文检索
            sessionState.entries.filter { entryMatchesQuery(it, q) }.map { it.id }
        }
        findMatchIds = ids
        findMatchIndex = 0
        findingRemote = false
        ids.firstOrNull()?.let { firstId ->
            val target = findTimelineIndexForEntry(firstId)
            if (target >= 0) listState.animateScrollToItem(target)
        }
    }

    fun jumpToFindMatch(nextIndex: Int) {
        if (findMatchIds.isEmpty()) return
        val wrapped = ((nextIndex % findMatchIds.size) + findMatchIds.size) % findMatchIds.size
        findMatchIndex = wrapped
        val entryId = findMatchIds[wrapped]
        val idx = findTimelineIndexForEntry(entryId)
        scope.launch {
            if (idx >= 0) {
                listState.animateScrollToItem(idx)
            } else if (sessionState.hasOlder) {
                loadOlder()
                app.showToast(KettuStrings.t("Loading earlier messages…"))
            }
        }
    }

    // 各类菜单、弹窗与状态
    var showTitleMenu by remember { mutableStateOf(false) }
    var showPanelsSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showSessionInfo by remember { mutableStateOf(false) }
    var showWorktreeSheet by remember { mutableStateOf(false) }
    var worktreeLogText by remember { mutableStateOf<String?>(null) }
    var worktreeBusy by remember { mutableStateOf(false) }
    var showSideChat by remember { mutableStateOf(false) }
    var sideChatInitialQuote by remember { mutableStateOf<String?>(null) }
    var pendingExternalUrl by remember { mutableStateOf<String?>(null) }
    var viewingImages by remember { mutableStateOf<Pair<List<ViewerImage>, Int>?>(null) }

    // Drafted problem report state: host cloud availability, edit sheet, and local ZIP export.
    var hostCloudEnabled by remember(host.id) { mutableStateOf(true) }
    var hostReportSignedOut by remember(host.id, hostState.accountId) { mutableStateOf(false) }
    var editingReportRequest by remember(sessionRef) { mutableStateOf<ThreadRequest.ProblemReport?>(null) }
    var problemReportBusy by remember(sessionRef) { mutableStateOf<String?>(null) }
    val problemReportFailures = remember(sessionRef) { mutableStateMapOf<String, String>() }
    var pendingReportSave by remember(sessionRef) {
        mutableStateOf<Triple<ThreadRequest.ProblemReport, ByteArray, () -> Unit>?>(null)
    }

    val hasPendingProblemReport = pendingRequests.any { it is ThreadRequest.ProblemReport }
    LaunchedEffect(host.id, isOnline, hasPendingProblemReport, editingReportRequest != null) {
        if (!isOnline || (!hasPendingProblemReport && editingReportRequest == null)) return@LaunchedEffect
        runCatching { host.client.cloudEnabled() }.onSuccess { enabled ->
            hostCloudEnabled = enabled
        }
    }
    val reportSaveOnly = problemReportSaveOnly(
        localMode = appState.localMode,
        hostCloudEnabled = hostCloudEnabled,
        hostAccountId = hostState.accountId,
    ) || hostReportSignedOut

    val saveReportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        val pending = pendingReportSave
        pendingReportSave = null
        if (pending == null || uri == null) {
            problemReportBusy = null
            return@rememberLauncherForActivityResult
        }
        val (reportRequest, zipBytes, onSaved) = pending
        scope.launch {
            try {
                withContext(Dispatchers.IO) { writeReportZipToUri(context, uri, zipBytes) }
                problemReportFailures.remove(reportRequest.entry.id)
                sessionModel.answerRequest(reportRequest, "saved", emptyMap()) {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                }
                app.showToast(KettuStrings.t("Saved locally"))
                onSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val message = e.message?.takeIf { it.isNotBlank() } ?: KettuStrings.t("Couldn't save it")
                problemReportFailures[reportRequest.entry.id] = message
                app.showToast(message)
            } finally {
                problemReportBusy = null
            }
        }
    }

    fun startSaveReportZip(
        reportRequest: ThreadRequest.ProblemReport,
        zipBytes: ByteArray,
        onSaved: () -> Unit = {},
    ) {
        pendingReportSave = Triple(reportRequest, zipBytes, onSaved)
        launchSaveOrShareReport(
            context = context,
            zip = zipBytes,
            launchDocumentSaver = { filename -> saveReportLauncher.launch(filename) },
            onSharedFallback = {
                pendingReportSave = null
                problemReportBusy = null
                problemReportFailures.remove(reportRequest.entry.id)
                sessionModel.answerRequest(reportRequest, "saved", emptyMap()) {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                }
                onSaved()
            },
            onError = { err ->
                pendingReportSave = null
                problemReportBusy = null
                val message = err.message?.takeIf { it.isNotBlank() } ?: KettuStrings.t("Couldn't save it")
                problemReportFailures[reportRequest.entry.id] = message
                app.showToast(message)
            },
        )
    }

    fun sendProblemReportCard(reportRequest: ThreadRequest.ProblemReport) {
        if (problemReportBusy != null || reportSaveOnly) return
        val entry = reportRequest.entry
        problemReportBusy = "send"
        problemReportFailures.remove(entry.id)
        scope.launch {
            try {
                val submitted = sendDraftedProblemReport(
                    client = host.client,
                    sessionId = sessionRef.sessionId,
                    entryId = entry.id,
                    description = problemReportDraftDescription(entry),
                    range = ReportRange.HOUR,
                    extras = emptyList(),
                    context = ReportContext(sessionId = sessionRef.sessionId, agentId = agentId, error = entry.error),
                    recordOutcome = false,
                )
                sessionModel.answerRequest(
                    reportRequest,
                    "sent",
                    mapOf("reportId" to submitted.id),
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (isReportSignedOutError(e)) hostReportSignedOut = true
                problemReportFailures[entry.id] = formatProblemReportFailure(e, hostState.name)
            } finally {
                problemReportBusy = null
            }
        }
    }

    fun saveProblemReportCard(reportRequest: ThreadRequest.ProblemReport) {
        if (problemReportBusy != null) return
        val entry = reportRequest.entry
        problemReportBusy = "save"
        problemReportFailures.remove(entry.id)
        scope.launch {
            try {
                val built = host.client.buildReport(
                    description = problemReportDraftDescription(entry),
                    range = ReportRange.HOUR,
                    extras = emptyList(),
                    context = ReportContext(sessionId = sessionRef.sessionId, agentId = agentId, error = entry.error),
                )
                startSaveReportZip(reportRequest, built.zip)
            } catch (e: CancellationException) {
                problemReportBusy = null
                throw e
            } catch (e: Throwable) {
                problemReportBusy = null
                problemReportFailures[entry.id] = formatProblemReportFailure(e, hostState.name)
            }
        }
    }

    // Opens a picture (including sent image attachments) with the conversation's other pictures to swipe through.
    val openImage: (ConversationImage, ByteArray?) -> Unit = { picked, preloadedBytes ->
        viewingImages = buildViewerGallery(
            entries = sessionModel.state.value.entries,
            expandedTools = expandedTools,
            picked = picked,
            preloadedFullBytes = preloadedBytes,
            loadBytes = { item -> loadConversationImageBytes(host, sessionRef.sessionId, item) },
        )
    }

    // Routes tapped Markdown links: project files open in FileViewer, local images open in-app,
    // out-of-project or invalid local paths show an in-app toast, and external links confirm first.
    fun handleMarkdownLink(url: String, closeSideChat: Boolean = false) {
        when (val decision = routeLinkTap(rawUrl = url, projectPath = projectFolder)) {
            is LinkTapDecision.OpenProjectFile -> {
                if (closeSideChat) {
                    showSideChat = false
                    sideChatInitialQuote = null
                }
                onNavigate(AppRoute.FileViewer(host.id, projectFolder, decision.relativePath, decision.line))
            }
            is LinkTapDecision.OpenMediaImage -> {
                val viewerImage = createRemoteMediaViewerImage(
                    host = host,
                    projectPath = projectFolder,
                    path = decision.path,
                    title = decision.title,
                    sessionId = sessionRef.sessionId,
                )
                viewingImages = listOf(viewerImage) to 0
            }
            is LinkTapDecision.OpenKettuUri -> {
                if (closeSideChat) {
                    showSideChat = false
                    sideChatInitialQuote = null
                }
                app.handleIncomingUri(Uri.parse(decision.uri), preferredHostId = host.id)
            }
            is LinkTapDecision.ConfirmExternalUrl -> {
                pendingExternalUrl = decision.url
            }
            is LinkTapDecision.ShowNotice -> {
                app.showToast(KettuStrings.t(decision.messageKey))
            }
            LinkTapDecision.Ignore -> Unit
        }
    }

    // 子会话列表与计数（用于面板网格徽标 + 输入框上方悬浮子会话胶囊）
    val floatingSubSessionsPresentation = remember(hostState.sessions, sessionRef.sessionId) {
        resolveFloatingSubSessionsPresentation(
            sessions = hostState.sessions,
            parentSessionId = sessionRef.sessionId,
            isArchived = { hostState.isSessionArchived(it) },
        )
    }
    val subSessionCount = floatingSubSessionsPresentation?.total ?: 0

    val openFailure = sessionState.error?.takeIf { sessionState.thread == null }
    val effectiveMaterial = LocalEffectiveSurfaceMaterial.current
    val useGlassChrome = effectiveMaterial != SurfaceMaterial.Solid
    val threadBgColor = colors.app
    val chatBackdrop = rememberGlassBackdrop {
        drawRect(threadBgColor)
        drawContent()
    }
    val captureChatBackdrop = effectiveMaterial.requiresBackdropCapture
    val showJumpToBottom = !isNearBottom && timelineItems.isNotEmpty()
    val floatingPlan = sessionState.plan?.takeIf { openFailure == null && it.items.isNotEmpty() }
    val floatingPlanPresentation = remember(floatingPlan) {
        resolveFloatingPlanPresentation(floatingPlan)
    }
    var cachedFloatingPlan by remember(sessionRef.sessionId) {
        mutableStateOf<Pair<PlanEntry, FloatingPlanCapsulePresentation>?>(null)
    }
    val currentFloatingPlanPair = if (floatingPlan != null && floatingPlanPresentation != null) {
        floatingPlan to floatingPlanPresentation
    } else {
        null
    }
    val activeSubSessionsPresentation = floatingSubSessionsPresentation.takeIf { openFailure == null }
    var cachedFloatingSubSessions by remember(sessionRef.sessionId) {
        mutableStateOf<FloatingSubSessionsCapsulePresentation?>(null)
    }
    SideEffect {
        if (currentFloatingPlanPair != null && cachedFloatingPlan != currentFloatingPlanPair) {
            cachedFloatingPlan = currentFloatingPlanPair
        }
        if (activeSubSessionsPresentation != null && cachedFloatingSubSessions != activeSubSessionsPresentation) {
            cachedFloatingSubSessions = activeSubSessionsPresentation
        }
    }
    val displayFloatingPlanPair = currentFloatingPlanPair ?: cachedFloatingPlan
    val displayFloatingSubSessions = activeSubSessionsPresentation ?: cachedFloatingSubSessions
    val hasFloatingPlan = currentFloatingPlanPair != null
    val hasFloatingSubSessions = activeSubSessionsPresentation != null
    val hasAnyFloatingCapsule = hasFloatingPlan || hasFloatingSubSessions
    LaunchedEffect(hasFloatingPlan, hasFloatingSubSessions) {
        if (!hasFloatingPlan && activeFloatingPopover == ComposerFloatingPopover.PLAN) {
            activeFloatingPopover = ComposerFloatingPopover.NONE
        }
        if (!hasFloatingSubSessions && activeFloatingPopover == ComposerFloatingPopover.SUB_SESSIONS) {
            activeFloatingPopover = ComposerFloatingPopover.NONE
        }
    }
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    var topChromeHeightPx by remember { mutableIntStateOf(0) }
    var bottomChromeHeightPx by remember { mutableIntStateOf(0) }
    val topPadDp = if (topChromeHeightPx > 0) with(density) { topChromeHeightPx.toDp() } else 96.dp
    val bottomPadDp = if (bottomChromeHeightPx > 0) with(density) { bottomChromeHeightPx.toDp() } else 148.dp
    val floatingPlanClearanceDp = computeFloatingPlanBottomClearanceDp(hasAnyFloatingCapsule).dp

    val topChrome: @Composable () -> Unit = {
        // 1. 顶部导航栏（液态玻璃模式下为悬浮三段式玻璃胶囊）
        SessionTopBar(
            agentId = agentId,
            title = title,
            branch = summary?.branch ?: summary?.worktree?.branch,
            prNumber = summary?.pr?.number,
            otherWaitingCount = otherWaitingCount,
            isRunning = sessionState.isRunning,
            backdrop = chatBackdrop,
            onBack = onBack,
            onTitleClick = { showTitleMenu = true },
            onPanelsClick = { showPanelsSheet = true },
        )

        // 2. 顶部状态条组合：FindBar / 已归档 / 主机离线 / 其他设备打开 / Worktree 状态卡

        AnimatedVisibility(
            visible = sessionState.findOpen,
            enter = KettuMotion.expandEnter(),
            exit = KettuMotion.shrinkExit(),
        ) {
            SessionFindBar(
                query = sessionState.findQuery,
                matchIndex = findMatchIndex,
                matchCount = findMatchIds.size,
                searching = findingRemote,
                onQueryChange = { sessionModel.updateFindQuery(it) },
                onPrev = { jumpToFindMatch(findMatchIndex - 1) },
                onNext = { jumpToFindMatch(findMatchIndex + 1) },
                onClose = { sessionModel.toggleFind(false) },
                backdrop = chatBackdrop,
            )
        }

        if (isArchived) {
            StatusStripBanner(
                icon = KettuIcon.Archive,
                message = KettuStrings.t("This session is archived"),
                bg = colors.subtle,
                fg = colors.ink2,
                actionLabel = KettuStrings.t("Unarchive"),
                onAction = { host.unarchiveSession(sessionRef.sessionId) },
                backdrop = chatBackdrop,
            )
        }

        // D9/D10: Show Bot attribution strip and quick Detach action for bot_work sessions.
        val botSessionRef = summary?.bot ?: view?.bot
        if (summary?.isBotWork == true && botSessionRef != null) {
            val botStripShape = RoundedCornerShape(18.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (useGlassChrome) {
                            Modifier
                                .padding(horizontal = 12.dp)
                                .padding(top = 2.dp, bottom = 6.dp)
                                .kettuGlassSurface(
                                    shape = botStripShape,
                                    role = GlassSurfaceRole.ComposerCard,
                                    backdrop = chatBackdrop,
                                    solidColor = colors.subtle,
                                )
                                .clip(botStripShape)
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        } else {
                            Modifier
                                .background(colors.subtle)
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        },
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onNavigate(AppRoute.BotChat(host.id, botSessionRef.botId)) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BotWorkAttributionChip(
                        ref = botSessionRef,
                        sourceBadgeLabel = resolveBotSessionSourceLabel(botSessionRef, hostState.botRequests),
                    )
                    Text(
                        text = KettuStrings.t("Bot work session"),
                        style = KettuType.tag,
                        color = colors.ink3,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isOnline && !isArchived) {
                    Text(
                        text = KettuStrings.t("Detach"),
                        style = KettuType.tag.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.control,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                host.detachBotSession(sessionRef.sessionId) {
                                    app.showToast(KettuStrings.t("Detached to normal session"))
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            if (!useGlassChrome) {
                HorizontalDivider(thickness = 0.5.dp, color = colors.lineSubtle)
            }
        }

        if (!isOnline) {
            val notice = hostState.displayNotice()
            val stripMessage = when (hostState.linkVisual) {
                HostLinkVisual.Connecting -> KettuStrings.t("Connecting…")
                HostLinkVisual.Reconnecting ->
                    if (!notice.isNullOrBlank()) {
                        KettuStrings.tf("Reconnecting… · %@", notice)
                    } else {
                        KettuStrings.t("Reconnecting…")
                    }
                HostLinkVisual.Failed, HostLinkVisual.Offline ->
                    if (!notice.isNullOrBlank()) {
                        KettuStrings.tf("%@ · viewing cached history", notice)
                    } else {
                        KettuStrings.t("Host offline · viewing cached history")
                    }
                HostLinkVisual.Online -> ""
            }
            val showRetry = hostState.canRetry &&
                host.remote != null &&
                (hostState.linkVisual == HostLinkVisual.Failed || hostState.linkVisual == HostLinkVisual.Offline)
            StatusStripBanner(
                icon = KettuIcon.Relay,
                message = stripMessage,
                bg = colors.warningTint,
                fg = colors.warning,
                actionLabel = if (showRetry) KettuStrings.t("Retry") else null,
                onAction = if (showRetry) ({ host.remote?.retry() }) else null,
                leading = { ConnectionStatusDot(state = hostState.linkVisual, size = 7.dp) },
                backdrop = chatBackdrop,
                glassAccentTint = colors.warning.copy(alpha = 0.14f),
            )
        }

        val elsewhereNames = buildList {
            addAll(sessionState.openedElsewhere)
            if (view?.heldOutside == true && isEmpty()) add(KettuStrings.t("another terminal"))
        }
        if (elsewhereNames.isNotEmpty()) {
            StatusStripBanner(
                icon = KettuIcon.Devices,
                message = KettuStrings.tf("Also open on %@", elsewhereNames.joinToString(", ")),
                bg = colors.infoTint,
                fg = colors.info,
                backdrop = chatBackdrop,
                glassAccentTint = colors.info.copy(alpha = 0.12f),
            )
        }

        val worktree = summary?.worktree
        if (worktree != null && worktree.state in setOf("setup", "setup-failed", "missing", "gone")) {
            WorktreeStatusCard(
                worktree = worktree,
                busy = worktreeBusy,
                onRetry = {
                    worktreeBusy = true
                    scope.launch {
                        runCatching { host.client.retryWorktreeSetup(sessionRef.sessionId) }
                            .onFailure { app.showToast(it.message ?: KettuStrings.t("Retry failed")) }
                        worktreeBusy = false
                    }
                },
                onSkip = {
                    worktreeBusy = true
                    scope.launch {
                        runCatching { host.client.skipWorktreeSetup(sessionRef.sessionId) }
                            .onFailure { app.showToast(it.message ?: KettuStrings.t("Skip failed")) }
                        worktreeBusy = false
                    }
                },
                onViewLog = {
                    worktreeBusy = true
                    scope.launch {
                        runCatching { host.client.worktreeSetupLog(sessionRef.sessionId) }
                            .onSuccess { log -> worktreeLogText = log.ifBlank { KettuStrings.t("No setup log available.") } }
                            .onFailure { app.showToast(it.message ?: KettuStrings.t("Failed to load log")) }
                        worktreeBusy = false
                    }
                },
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.app),
    ) {
        // 3. 全屏底层对话流（供顶部悬浮玻璃导航栏、底部悬浮玻璃输入卡与回到底部胶囊统一实时折射/模糊）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassBackdropSource(chatBackdrop, enabled = captureChatBackdrop),
        ) {
            // Opening until its thread was read or failed, so it never shows as empty before that.
            if (sessionState.thread == null && openFailure == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topPadDp, bottom = bottomPadDp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DotMatrix(size = 20.dp, color = colors.fox, animated = true)
                        Text(KettuStrings.t("Opening session…"), style = KettuType.facts, color = colors.ink3)
                    }
                }
            } else if (openFailure != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topPadDp, bottom = bottomPadDp),
                ) {
                    SessionOpenFailure(message = openFailure, onRetry = { sessionModel.open() })
                }
            } else if (timelineItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topPadDp, bottom = bottomPadDp),
                ) {
                    EmptySessionPlaceholder(
                        agentId = agentId,
                        agentName = hostState.agents.firstOrNull { it.id == agentId }?.name ?: agentId,
                        projectFolder = projectFolder,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(readerScroll)
                        .testTag("thread"),
                    contentPadding = PaddingValues(
                        top = topPadDp + 8.dp,
                        bottom = bottomPadDp + 18.dp + floatingPlanClearanceDp,
                    ),
                ) {
                    // 顶部加载更早历史按钮
                    if (sessionState.hasOlder) {
                        item(key = "load_older_header", contentType = "load_older") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(colors.subtle)
                                        .clickable(enabled = !sessionState.loadingOlder) { loadOlder() }
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (sessionState.loadingOlder) {
                                        DotMatrix(size = 10.dp, color = colors.fox, animated = true)
                                        Text(KettuStrings.t("Loading earlier…"), style = KettuType.tag, color = colors.ink3)
                                    } else {
                                        KettuIconView(icon = KettuIcon.ArrowUp, size = 12.dp, tint = colors.ink2)
                                        Text(KettuStrings.t("Load earlier messages"), style = KettuType.tag, color = colors.ink2)
                                    }
                                }
                            }
                        }
                    }

                    // 对话流全部时间线条目
                    // Disable fadeOutSpec here: in an auto-scrolling LazyColumn, LazyLayoutItemAnimator
                    // draws disappearing items at their frozen pre-scroll offset behind active content,
                    // which leaves ghost bubbles overlapping newly scrolled rows (e.g. device footnote / working footer).
                    val entryKeyAliases = sessionState.entryKeyAliases
                    items(
                        items = timelineItems,
                        key = { it.displayKey(entryKeyAliases) },
                        contentType = { it.contentType },
                    ) { item ->
                        Box(
                            modifier = Modifier.animateItem(
                                fadeInSpec = KettuMotion.effectFast(),
                                placementSpec = KettuMotion.spatialSpringIntOffset(),
                                fadeOutSpec = null,
                            ),
                        ) {
                        when (item) {
                            is SessionTimelineItem.WorkGroup -> {
                                WorkGroupRow(
                                    group = item,
                                    sessionId = sessionRef.sessionId,
                                    projectFolder = projectFolder,
                                    host = host,
                                    expandedTools = expandedTools,
                                    loadingToolIds = loadingToolIds,
                                    onFetchFullTool = ::fetchFullTool,
                                    onOpenFile = { relPath, line ->
                                        onNavigate(AppRoute.FileViewer(host.id, projectFolder, relPath, line))
                                    },
                                    onOpenImage = openImage,
                                    onUndoMemory = { memId ->
                                        scope.launch {
                                            runCatching { host.client.undoMemory(sessionRef.sessionId, memId) }
                                                .onFailure { app.showToast(it.message ?: KettuStrings.t("Undo failed")) }
                                        }
                                    },
                                    toolStartMillis = { sessionModel.toolStartMillis(it) },
                                    toolDurationMillis = { sessionModel.toolDurationMillis(it) },
                                )
                            }

                            is SessionTimelineItem.WorkflowCard -> {
                                WorkflowSuggestionTimelineCard(
                                    suggestion = item.suggestion,
                                    host = host,
                                    onJumpToPendingRequest = { reqId ->
                                        val idx = pendingRequests.indexOfFirst { it.id == reqId }
                                        if (idx >= 0) {
                                            sessionModel.setActiveRequestIndex(idx)
                                            sessionModel.setReplyInstead(false)
                                        }
                                    },
                                    onNavigate = onNavigate,
                                )
                            }

                            is SessionTimelineItem.TurnFooter -> {
                                TurnFooterRow(
                                    item = item,
                                    onCopied = { app.showToast(KettuStrings.t("Copied")) },
                                )
                            }

                            is SessionTimelineItem.Entry -> {
                                when (val entry = item.entry) {
                                    is ThreadEntry.User -> UserMessageBubble(
                                        entry = entry.entry,
                                        sessionId = sessionRef.sessionId,
                                        host = host,
                                        highlightQuery = if (sessionState.findOpen) sessionState.findQuery else "",
                                        onOpenFile = { path ->
                                            onNavigate(
                                                AppRoute.FileViewer(
                                                    host.id,
                                                    projectFolder,
                                                    relativeToProject(path, projectFolder),
                                                ),
                                            )
                                        },
                                        onOpenImage = openImage,
                                        onLinkClick = { url -> handleMarkdownLink(url) },
                                        onCopied = { app.showToast(KettuStrings.t("Copied")) },
                                        onEditFromHere = if (entry.id in editableEntryIds && !sessionState.rewinding) {
                                            { requestEditFrom(entry.id) }
                                        } else {
                                            null
                                        },
                                        stableKey = item.displayKey(entryKeyAliases),
                                    )

                                    is ThreadEntry.Agent -> AgentReplyBlock(
                                        entry = entry.entry,
                                        sessionId = sessionRef.sessionId,
                                        host = host,
                                        highlightQuery = if (sessionState.findOpen) sessionState.findQuery else "",
                                        onLinkClick = { url -> handleMarkdownLink(url) },
                                        onRunShellCommand = { command, notifyAgent ->
                                            sessionModel.runShellCommand(command, notifyAgent)
                                        },
                                        onOpenFile = { path ->
                                            onNavigate(
                                                AppRoute.FileViewer(
                                                    host.id,
                                                    projectFolder,
                                                    relativeToProject(path, projectFolder),
                                                ),
                                            )
                                        },
                                        onOpenImage = openImage,
                                        onAddAnnotation = { quote, note ->
                                            sessionModel.addAnnotation(quote, note)
                                            app.showToast(KettuStrings.t("Added to composer"))
                                        },
                                        onAskSideChat = { quote ->
                                            sideChatInitialQuote = quote
                                            showSideChat = true
                                        },
                                    )

                                    is ThreadEntry.Subagent -> SubagentCard(
                                        entry = entry.entry,
                                        host = host,
                                        sessions = hostState.sessions,
                                        onNavigate = onNavigate,
                                    )

                                    is ThreadEntry.Takeover -> TakeoverDivider(
                                        entry = entry.entry,
                                        agentName = hostState.agents.firstOrNull { it.id == entry.entry.agentId }?.name
                                            ?: entry.entry.agentId,
                                    )

                                    is ThreadEntry.Compaction -> CompactionCard(entry.entry)

                                    is ThreadEntry.Notice -> NoticeCard(
                                        entry = entry.entry,
                                        onRetry = { sessionModel.retryTurn() },
                                    )

                                    is ThreadEntry.ControlNote -> ControlNoteRow(entry.entry)

                                    is ThreadEntry.Git -> GitEventRow(
                                        entry = entry.entry,
                                        onOpenUrl = { url -> pendingExternalUrl = url },
                                    )

                                    is ThreadEntry.Artifact -> ArtifactRow(
                                        entry = entry.entry,
                                        host = host,
                                        onNavigate = onNavigate,
                                    )

                                    is ThreadEntry.TaskDelivery -> TaskDeliveryCard(
                                        entry = entry.entry,
                                        host = host,
                                        projectFolder = projectFolder,
                                        onNavigate = onNavigate,
                                        onOpenUrl = { url -> pendingExternalUrl = url },
                                    )

                                    is ThreadEntry.PluginDenial -> PluginDenialCard(entry.entry)

                                    is ThreadEntry.BotDispatch -> {
                                        val dispatchHost = entry.entry.targetHostId
                                            ?.takeIf { it.isNotBlank() }
                                            ?.let { app.hostById(it) }
                                            ?: host
                                        val dispatchHostState = if (dispatchHost.id == host.id) {
                                            hostState
                                        } else {
                                            dispatchHost.state.collectAsState().value
                                        }
                                        BotDispatchCard(
                                            entry = entry.entry,
                                            projectIcon = dispatchHostState.projectIcon(entry.entry.projectPath),
                                            onOpenSession = entry.entry.sessionId?.let { sid ->
                                                {
                                                    val targetHostId = entry.entry.targetHostId?.takeIf { it.isNotBlank() } ?: host.id
                                                    onNavigate(AppRoute.Session(SessionRef(targetHostId, sid)))
                                                }
                                            },
                                            onDetachSession = entry.entry.sessionId?.takeIf { isOnline }?.let { sid ->
                                                {
                                                    dispatchHost.detachBotSession(sid) {
                                                        app.showToast(KettuStrings.t("Detached to normal session"))
                                                    }
                                                }
                                            },
                                            onRetry = if (isOnline) {
                                                { host.retryPendingBotRequest(entry.entry.requestId) }
                                            } else {
                                                null
                                            },
                                            onCancel = if (isOnline) {
                                                { host.cancelBotRequest(entry.entry.requestId) }
                                            } else {
                                                null
                                            },
                                        )
                                    }

                                    is ThreadEntry.BotHandoff -> BotHandoffRow(
                                        entry = entry.entry,
                                        onOpenBot = entry.entry.botId.takeIf { it.isNotBlank() }?.let { bid ->
                                            { onNavigate(AppRoute.BotChat(host.id, bid)) }
                                        },
                                    )

                                    is ThreadEntry.BotChange -> BotChangeTimelineCard(
                                        entry = entry.entry,
                                        onJumpToPending = {
                                            val idx = pendingRequests.indexOfFirst { it.id == entry.id }
                                            if (idx >= 0) {
                                                sessionModel.setActiveRequestIndex(idx)
                                                sessionModel.setReplyInstead(false)
                                            }
                                        },
                                    )

                                    is ThreadEntry.RoutineChange -> RoutineChangeTimelineCard(
                                        entry = entry.entry,
                                        agentName = hostState.agents.firstOrNull { it.id == agentId }?.name ?: agentId,
                                        hostName = hostState.name,
                                        onJumpToPending = if (entry.entry.outcome == null) {
                                            {
                                                val idx = pendingRequests.indexOfFirst { it.id == entry.id }
                                                if (idx >= 0) {
                                                    sessionModel.setActiveRequestIndex(idx)
                                                    sessionModel.setReplyInstead(false)
                                                }
                                            }
                                        } else {
                                            null
                                        },
                                        onOpenRoutine = { routineId ->
                                            onNavigate(AppRoute.RoutineDetail(host.id, routineId))
                                        },
                                    )

                                    is ThreadEntry.GenUi -> GenUiTimelineCard(
                                        entry = entry.entry,
                                        sessionId = sessionRef.sessionId,
                                        host = host,
                                        isOnline = isOnline,
                                        onOpenArtifact = { artifactId ->
                                            onNavigate(AppRoute.Artifact(host.id, artifactId))
                                        },
                                        onToast = { app.showToast(it) },
                                    )

                                    is ThreadEntry.TurnEnd -> TurnEndRow(
                                        entry = entry.entry,
                                        onEditCancelledTurn = if (
                                            entry.id == lastTurnEndId &&
                                            lastTurnUserId != null &&
                                            lastTurnUserId in editableEntryIds &&
                                            !sessionState.rewinding
                                        ) {
                                            { requestEditFrom(lastTurnUserId) }
                                        } else {
                                            null
                                        },
                                    )

                                    is ThreadEntry.Unsupported -> UnsupportedRow(entry.kind)

                                    // 全部请求条目在对话流中的历史回执 / 未回答待办卡
                                    is ThreadEntry.Tool,
                                    is ThreadEntry.DeviceAccess,
                                    is ThreadEntry.ProjectMcp,
                                    is ThreadEntry.HostRequest,
                                    is ThreadEntry.Memory,
                                    is ThreadEntry.ControlAsk,
                                    is ThreadEntry.ProjectHooks,
                                    is ThreadEntry.ProblemReport,
                                    is ThreadEntry.MarketPublish,
                                    is ThreadEntry.SettingsChange,
                                    is ThreadEntry.SurfaceAccess,
                                    -> ThreadRequestTimelineCard(
                                        entry = entry,
                                        onJumpToPendingRequest = { reqId ->
                                            val idx = pendingRequests.indexOfFirst { it.id == reqId }
                                            if (idx >= 0) {
                                                sessionModel.setActiveRequestIndex(idx)
                                                sessionModel.setReplyInstead(false)
                                            }
                                        },
                                        onUndoMemory = { memId ->
                                            scope.launch {
                                                runCatching { host.client.undoMemory(sessionRef.sessionId, memId) }
                                                    .onFailure { app.showToast(it.message ?: KettuStrings.t("Undo failed")) }
                                            }
                                        },
                                        onUndoSettings = { entryId ->
                                            scope.launch {
                                                runCatching { host.client.undoSettingsChange(sessionRef.sessionId, entryId) }
                                                    .onFailure { app.showToast(it.message ?: KettuStrings.t("Undo failed")) }
                                            }
                                        },
                                    )

                                    is ThreadEntry.Thought,
                                    is ThreadEntry.Plan,
                                    -> Unit
                                }
                            }
                        }
                        }
                    }

                    // 底部正在工作状态指示
                    if (sessionState.isRunning && pendingRequests.isEmpty()) {
                        item(key = "working_footer", contentType = "working_footer") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(
                                        fadeInSpec = KettuMotion.effectFast(),
                                        placementSpec = KettuMotion.spatialSpringIntOffset(),
                                        fadeOutSpec = null,
                                    )
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                DotMatrix(size = 13.dp, color = colors.fox, animated = true)
                                Text(
                                    text = KettuStrings.t("Working…"),
                                    style = KettuType.facts,
                                    color = colors.threadMuted,
                                )
                            }
                        }
                    }
                }
            }

            // 右侧消息大纲快速滚动条（1:1 对齐 iOS OutlineScrubber：滚动/搜索/拖动时淡入，停止 1.2s 后自动淡出）
            if (outlineEntries.size >= 2) {
                MessageOutlineScrubber(
                    entries = outlineEntries,
                    scrolling = listState.isScrollInProgress,
                    pinned = sessionState.findOpen,
                    onJumpToEntry = { outline ->
                        val target = findTimelineIndexForEntry(outline.entryId)
                        scope.launch {
                            if (target >= 0) {
                                listState.animateScrollToItem(target)
                            } else if (sessionState.hasOlder) {
                                loadOlder()
                                app.showToast(KettuStrings.t("Loading earlier messages…"))
                            }
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(top = topPadDp, bottom = bottomPadDp)
                        .fillMaxHeight(0.72f),
                )
            }
        }

        // Floating composer-side overlay: mutually exclusive Todo / Sub-sessions upward popovers +
        // mini capsules (start) and jump-to-bottom pill (end).
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = (bottomPadDp - 2.dp).coerceAtLeast(0.dp)),
        ) {
            AnimatedVisibility(
                visible = hasFloatingPlan &&
                    activeFloatingPopover == ComposerFloatingPopover.PLAN &&
                    displayFloatingPlanPair != null,
                enter = fadeIn(animationSpec = KettuMotion.effectFast()) +
                    expandVertically(
                        animationSpec = KettuMotion.spatialSpringIntSize(),
                        expandFrom = Alignment.Bottom,
                    ) +
                    scaleIn(
                        initialScale = 0.94f,
                        transformOrigin = TransformOrigin(0.18f, 1f),
                        animationSpec = KettuMotion.anchorPopupSpringFloat(),
                    ),
                exit = fadeOut(animationSpec = KettuMotion.effectExit()) +
                    shrinkVertically(
                        animationSpec = KettuMotion.spatialSpringIntSize(),
                        shrinkTowards = Alignment.Bottom,
                    ) +
                    scaleOut(
                        targetScale = 0.94f,
                        transformOrigin = TransformOrigin(0.18f, 1f),
                        animationSpec = KettuMotion.effectExit(),
                    ),
            ) {
                displayFloatingPlanPair?.let { (planEntry, presentation) ->
                    FloatingPlanPopoverCard(
                        plan = planEntry,
                        presentation = presentation,
                        imeVisible = imeVisible,
                        backdrop = chatBackdrop,
                        onCollapse = {
                            haptics.perform(KettuHaptic.Tick)
                            activeFloatingPopover = ComposerFloatingPopover.NONE
                        },
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
            }

            AnimatedVisibility(
                visible = hasFloatingSubSessions &&
                    activeFloatingPopover == ComposerFloatingPopover.SUB_SESSIONS &&
                    displayFloatingSubSessions != null,
                enter = fadeIn(animationSpec = KettuMotion.effectFast()) +
                    expandVertically(
                        animationSpec = KettuMotion.spatialSpringIntSize(),
                        expandFrom = Alignment.Bottom,
                    ) +
                    scaleIn(
                        initialScale = 0.94f,
                        transformOrigin = TransformOrigin(if (hasFloatingPlan) 0.72f else 0.18f, 1f),
                        animationSpec = KettuMotion.anchorPopupSpringFloat(),
                    ),
                exit = fadeOut(animationSpec = KettuMotion.effectExit()) +
                    shrinkVertically(
                        animationSpec = KettuMotion.spatialSpringIntSize(),
                        shrinkTowards = Alignment.Bottom,
                    ) +
                    scaleOut(
                        targetScale = 0.94f,
                        transformOrigin = TransformOrigin(if (hasFloatingPlan) 0.72f else 0.18f, 1f),
                        animationSpec = KettuMotion.effectExit(),
                    ),
            ) {
                displayFloatingSubSessions?.let { presentation ->
                    FloatingSubSessionsPopoverCard(
                        presentation = presentation,
                        imeVisible = imeVisible,
                        canCreateSubSession = !isArchived,
                        backdrop = chatBackdrop,
                        onOpenSession = { targetId ->
                            haptics.perform(KettuHaptic.Tick)
                            activeFloatingPopover = ComposerFloatingPopover.NONE
                            onNavigate(AppRoute.Session(SessionRef(host.id, targetId)))
                        },
                        onCreateSubSession = {
                            haptics.perform(KettuHaptic.Tick)
                            activeFloatingPopover = ComposerFloatingPopover.NONE
                            onNavigate(AppRoute.NewSubSession(sessionRef))
                        },
                        onCollapse = {
                            haptics.perform(KettuHaptic.Tick)
                            activeFloatingPopover = ComposerFloatingPopover.NONE
                        },
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(modifier = Modifier.weight(1f, fill = false)) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = hasFloatingPlan && displayFloatingPlanPair != null,
                            enter = KettuMotion.floatingPillEnter(),
                            exit = KettuMotion.floatingPillExit(),
                        ) {
                            displayFloatingPlanPair?.let { (_, presentation) ->
                                FloatingPlanCapsule(
                                    presentation = presentation,
                                    expanded = activeFloatingPopover == ComposerFloatingPopover.PLAN,
                                    backdrop = chatBackdrop,
                                    onClick = {
                                        haptics.perform(KettuHaptic.Tick)
                                        activeFloatingPopover = toggleFloatingPopover(
                                            current = activeFloatingPopover,
                                            target = ComposerFloatingPopover.PLAN,
                                        )
                                    },
                                )
                            }
                        }
                    }

                    Box(modifier = if (!hasFloatingPlan) Modifier.weight(1f, fill = false) else Modifier) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = hasFloatingSubSessions && displayFloatingSubSessions != null,
                            enter = KettuMotion.floatingPillEnter(),
                            exit = KettuMotion.floatingPillExit(),
                        ) {
                            displayFloatingSubSessions?.let { presentation ->
                                FloatingSubSessionsCapsule(
                                    presentation = presentation,
                                    compact = hasFloatingPlan,
                                    expanded = activeFloatingPopover == ComposerFloatingPopover.SUB_SESSIONS,
                                    backdrop = chatBackdrop,
                                    onClick = {
                                        haptics.perform(KettuHaptic.Tick)
                                        activeFloatingPopover = toggleFloatingPopover(
                                            current = activeFloatingPopover,
                                            target = ComposerFloatingPopover.SUB_SESSIONS,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }

                // 远离底部时右下角浮显跳转到底部胶囊（弹簧缩放 + 实时背景折射/模糊）
                AnimatedVisibility(
                    visible = showJumpToBottom,
                    enter = KettuMotion.floatingPillEnter(),
                    exit = KettuMotion.floatingPillExit(),
                ) {
                    val jumpInteraction = remember { MutableInteractionSource() }
                    val jumpHighlight = rememberInteractiveGlassHighlight()
                    val jumpShape = CircleShape
                    Box(
                        modifier = Modifier
                            .kettuPressScale(jumpInteraction, pressedScale = 0.93f)
                            .kettuGlassSurface(
                                shape = jumpShape,
                                role = GlassSurfaceRole.FloatingPill,
                                backdrop = chatBackdrop,
                                solidColor = colors.raised,
                                accentTint = if (pendingRequests.isNotEmpty()) colors.attDot else null,
                                interactiveHighlight = jumpHighlight,
                                layerBlock = if (effectiveMaterial == SurfaceMaterial.LiquidGlass) {
                                    jumpHighlight.jellyLayerBlock(maxLiftDp = 2.5f)
                                } else {
                                    null
                                },
                            )
                            .clip(jumpShape)
                            .clickable(
                                interactionSource = jumpInteraction,
                                indication = LocalIndication.current,
                            ) {
                                haptics.perform(KettuHaptic.Tick)
                                scope.launch { listState.scrollToEnd(animated = true) }
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            KettuIconView(
                                icon = KettuIcon.ArrowDown,
                                size = 14.dp,
                                tint = if (pendingRequests.isNotEmpty()) Color.White else colors.ink,
                            )
                            if (pendingRequests.isNotEmpty()) {
                                Text(
                                    text = KettuStrings.t("Waiting below"),
                                    style = KettuType.tag.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Floating top bar + status strips.
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    if (!isLookingAhead) {
                        val restingHeight = computeRestingTopChromeHeightPx(
                            totalChromeHeightPx = placeable.height,
                            transientOverlayHeightPx = 0,
                        )
                        if (restingHeight != topChromeHeightPx) {
                            topChromeHeightPx = restingHeight
                        }
                    }
                    layout(placeable.width, placeable.height) {
                        placeable.place(0, 0)
                    }
                },
        ) {
            topChrome()
        }

        // 4. 底部交互区：待办请求停靠区 RequestDock vs 浮动液态玻璃输入托盘 ComposerTray（会话无法打开时不展示）
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { if (it.height != bottomChromeHeightPx) bottomChromeHeightPx = it.height },
        ) {
            if (openFailure == null && pendingRequests.isNotEmpty() && !sessionState.replyInsteadMode) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (useGlassChrome) {
                                Modifier.background(
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        0.25f to colors.app.copy(alpha = if (colors.isDark) 0.65f else 0.55f),
                                        1f to colors.app.copy(alpha = 0.94f),
                                    ),
                                )
                            } else {
                                Modifier.background(colors.tray)
                            },
                        )
                        .bottomSafeWithImePadding(minBottomWhenNoNavBar = 14.dp)
                        .padding(bottom = 4.dp),
                ) {
                    RequestDock(
                        requests = pendingRequests,
                        activeIndex = activeRequestIndex,
                        onSelectIndex = { sessionModel.setActiveRequestIndex(it) },
                        replyInstead = sessionState.replyInsteadMode,
                        onToggleReplyInstead = { sessionModel.setReplyInstead(it) },
                        onAnswer = { req, decision, payload ->
                            val isReject = decision.contains("reject", ignoreCase = true) ||
                                decision.contains("deny", ignoreCase = true) ||
                                decision.contains("cancel", ignoreCase = true)
                            sessionModel.answerRequest(req, decision, payload) {
                                haptics.perform(if (isReject) KettuHaptic.Reject else KettuHaptic.Confirm)
                            }
                        },
                        failure = { req ->
                            sessionState.answers.failure(req)
                                ?: (req as? ThreadRequest.ProblemReport)?.let { problemReportFailures[it.entry.id] }
                        },
                        problemReportSaveOnly = reportSaveOnly,
                        problemReportBusy = problemReportBusy,
                        onProblemReportSend = { sendProblemReportCard(it) },
                        onProblemReportSave = { saveProblemReportCard(it) },
                        onProblemReportEdit = { req ->
                            problemReportFailures.remove(req.entry.id)
                            editingReportRequest = req
                        },
                        onJumpToEntry = { entryId ->
                            val target = findTimelineIndexForEntry(entryId)
                            if (target >= 0) {
                                scope.launch { listState.animateScrollToItem(target) }
                            }
                        },
                        hostState = hostState,
                        onOpenRoutine = { routineId ->
                            onNavigate(AppRoute.RoutineDetail(host.id, routineId))
                        },
                    )
                }
            } else if (openFailure == null) {
                ComposerTray(
                    sessionModel = sessionModel,
                    host = host,
                    onNavigate = onNavigate,
                    onOpenSideChat = { quote ->
                        sideChatInitialQuote = quote
                        showSideChat = true
                    },
                    backdrop = chatBackdrop,
                )
            }
        }
    }

    // ========================================================================
    // 各类菜单、面板网格、Worktree、重命名、删除、侧聊、图片预览与外链确认弹窗
    // ========================================================================

    if (showTitleMenu) {
        SessionTitleMenuSheet(
            title = title,
            summary = summary,
            agentId = agentId,
            sessionId = sessionRef.sessionId,
            isOnline = isOnline,
            archived = isArchived,
            subSession = (summary?.parentId ?: view?.parentId) != null,
            onRename = {
                showTitleMenu = false
                showRenameDialog = true
            },
            onFork = {
                showTitleMenu = false
                scope.launch {
                    runCatching { host.client.fork(sessionRef.sessionId) }
                        .onSuccess { forked ->
                            host.refreshAll()
                            onNavigate(AppRoute.Session(SessionRef(host.id, forked.id)))
                        }
                        .onFailure { app.showToast(it.message ?: KettuStrings.t("Fork failed")) }
                }
            },
            onManageWorktree = {
                showTitleMenu = false
                showWorktreeSheet = true
            },
            onCopySessionId = {
                showTitleMenu = false
                val targetId = summary?.acpSessionId?.takeIf { it.isNotBlank() } ?: sessionRef.sessionId
                clipboard.setText(AnnotatedString(targetId))
                app.showToast(KettuStrings.t("Session ID copied"))
            },
            onCopyResumeCommand = {
                showTitleMenu = false
                val resumeCmd = buildCliResumeCommand(agentId, summary?.acpSessionId ?: sessionRef.sessionId)
                clipboard.setText(AnnotatedString(resumeCmd))
                app.showToast(KettuStrings.t("Resume command copied"))
            },
            onFind = {
                showTitleMenu = false
                sessionModel.toggleFind(true)
            },
            onOpenSideChat = {
                showTitleMenu = false
                sideChatInitialQuote = null
                showSideChat = true
            },
            onSessionInfo = {
                showTitleMenu = false
                showSessionInfo = true
            },
            onTogglePin = {
                showTitleMenu = false
                host.togglePinSession(sessionRef.sessionId, summary?.isPinned != true)
            },
            onToggleArchive = {
                showTitleMenu = false
                if (isArchived) {
                    host.unarchiveSession(sessionRef.sessionId)
                } else {
                    host.archiveSession(sessionRef.sessionId)
                    onBack()
                }
            },
            onDetachFromBot = if (summary?.isBotWork == true) {
                {
                    showTitleMenu = false
                    host.detachBotSession(sessionRef.sessionId) {
                        app.showToast(KettuStrings.t("Detached to normal session"))
                    }
                }
            } else {
                null
            },
            onDelete = {
                showTitleMenu = false
                showDeleteConfirm = true
            },
            onDismiss = { showTitleMenu = false },
        )
    }

    if (showPanelsSheet) {
        SessionPanelsGridSheet(
            subSessionCount = subSessionCount,
            pendingRequestCount = pendingRequests.size,
            onSelect = { kind ->
                showPanelsSheet = false
                onNavigate(AppRoute.SessionPanel(sessionRef, kind))
            },
            onDismiss = { showPanelsSheet = false },
        )
    }

    if (showRenameDialog) {
        RenameSessionDialog(
            currentTitle = summary?.title.orEmpty(),
            onConfirm = { next ->
                host.renameSession(sessionRef.sessionId, next)
                showRenameDialog = false
            },
            onDismiss = { showRenameDialog = false },
        )
    }

    val editFacts = pendingEditFacts
    if (editFacts != null) {
        EditFromHereDialog(
            facts = editFacts,
            cacheExpiry = knownPromptCacheExpiry(view, currentAgent?.account),
            onDismiss = { pendingEditFacts = null },
            onConfirm = {
                pendingEditFacts = null
                sessionModel.editFromMessage(editFacts.entryId)
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colors.card,
            title = { Text(KettuStrings.t("Delete session?"), style = KettuType.navTitle, color = colors.ink) },
            text = {
                Text(
                    text = KettuStrings.t("This permanently deletes the session history on this computer."),
                    style = KettuType.body,
                    color = colors.ink2,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        host.deleteSession(sessionRef.sessionId)
                        onBack()
                    },
                ) {
                    Text(KettuStrings.t("Delete"), color = colors.dangerStrong)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(KettuStrings.t("Cancel"), color = colors.ink2)
                }
            },
        )
    }

    if (showSessionInfo) {
        SessionInfoSheet(
            sessionModel = sessionModel,
            host = host,
            onNavigate = onNavigate,
            onDismiss = { showSessionInfo = false },
        )
    }

    if (showWorktreeSheet && summary?.worktree != null) {
        WorktreeInspectRemoveSheet(
            worktree = summary.worktree!!,
            sessionId = sessionRef.sessionId,
            host = host,
            onRemoved = {
                showWorktreeSheet = false
                app.showToast(KettuStrings.t("Worktree removed"))
                scope.launch { host.refreshAll() }
            },
            onError = { msg -> app.showToast(msg) },
            onDismiss = { showWorktreeSheet = false },
        )
    }

    val logContent = worktreeLogText
    if (logContent != null) {
        AlertDialog(
            onDismissRequest = { worktreeLogText = null },
            containerColor = colors.card,
            title = { Text(KettuStrings.t("Worktree setup log"), style = KettuType.navTitle, color = colors.ink) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.codeBlock)
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                ) {
                    SelectionContainer {
                        Text(text = logContent, style = KettuType.code, color = colors.threadInk)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { worktreeLogText = null }) {
                    Text(KettuStrings.t("Close"), color = colors.control)
                }
            },
        )
    }

    if (showSideChat) {
        SideChatSheet(
            sessionModel = sessionModel,
            host = host,
            sessionId = sessionRef.sessionId,
            sideChat = sessionState.sideChat,
            initialQuote = sideChatInitialQuote,
            onLinkClick = { url -> handleMarkdownLink(url, closeSideChat = true) },
            onDismiss = {
                showSideChat = false
                sideChatInitialQuote = null
            },
        )
    }

    val gallery = viewingImages
    if (gallery != null) {
        ImageViewerDialog(
            images = gallery.first,
            startIndex = gallery.second,
            title = KettuStrings.t("Image"),
            onShare = { bytes, mimeType -> scope.launch { shareImage(context, bytes, mimeType) } },
            onDismiss = { viewingImages = null },
        )
    }

    val editingReport = editingReportRequest
    if (editingReport != null) {
        val draft = remember(editingReport.entry.id, sessionRef.sessionId, agentId) {
            createProblemReportDraft(sessionRef.sessionId, agentId, editingReport.entry)
        }
        EditProblemReportSheet(
            draft = draft,
            host = host,
            hostName = hostState.name,
            isOnline = isOnline,
            saveOnly = reportSaveOnly,
            onHostSignedOut = { hostReportSignedOut = true },
            onRequestSaveZip = { zipBytes, onSaved ->
                startSaveReportZip(editingReport, zipBytes, onSaved)
            },
            onReportSent = { submitted ->
                problemReportFailures.remove(editingReport.entry.id)
                sessionModel.answerRequest(
                    editingReport,
                    "sent",
                    mapOf("reportId" to submitted.id),
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                }
            },
            onCopyId = { id ->
                clipboard.setText(AnnotatedString(id))
                app.showToast(KettuStrings.t("Copied"))
            },
            onOpenUrl = { url -> pendingExternalUrl = url },
            onDismiss = { editingReportRequest = null },
        )
    }

    val extUrl = pendingExternalUrl
    if (extUrl != null) {
        LinkConfirmationDialog(
            url = extUrl,
            onConfirm = {
                pendingExternalUrl = null
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(extUrl)))
                }.onFailure {
                    app.showToast(KettuStrings.t("Cannot open link"))
                }
            },
            onDismiss = { pendingExternalUrl = null },
        )
    }
}

// ============================================================================
// 顶部导航栏
// ============================================================================

@Composable
private fun SessionTopBar(
    agentId: String,
    title: String,
    branch: String?,
    prNumber: Int?,
    otherWaitingCount: Int,
    isRunning: Boolean,
    backdrop: GlassBackdrop? = null,
    onBack: () -> Unit,
    onTitleClick: () -> Unit,
    onPanelsClick: () -> Unit,
) {
    val colors = Palette.colors
    val haptics = LocalKettuHaptics.current
    val effectiveMaterial = LocalEffectiveSurfaceMaterial.current
    val useGlass = effectiveMaterial != SurfaceMaterial.Solid

    if (useGlass) {
        val backInteraction = remember { MutableInteractionSource() }
        val titleInteraction = remember { MutableInteractionSource() }
        val panelsInteraction = remember { MutableInteractionSource() }
        val backHighlight = rememberInteractiveGlassHighlight()
        val titleHighlight = rememberInteractiveGlassHighlight()
        val panelsHighlight = rememberInteractiveGlassHighlight()
        val isLiquid = effectiveMaterial == SurfaceMaterial.LiquidGlass
        val topScrim = Brush.verticalGradient(
            0f to colors.app.copy(alpha = 0.99f),
            0.54f to colors.app.copy(alpha = if (colors.isDark) 0.94f else 0.92f),
            0.80f to colors.app.copy(alpha = if (colors.isDark) 0.62f else 0.54f),
            1f to Color.Transparent,
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(topScrim)
                .statusBarsPadding()
                .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // 左侧悬浮液态玻璃返回圆钮 / 胶囊（含其他会话待办角标）
                val backLabel = KettuStrings.t("Back")
                Row(
                    modifier = Modifier
                        .height(42.dp)
                        .widthIn(min = 42.dp)
                        .kettuPressScale(backInteraction, pressedScale = 0.92f)
                        .semantics {
                            contentDescription = backLabel
                            role = Role.Button
                        }
                        .kettuGlassSurface(
                            shape = CircleShape,
                            role = GlassSurfaceRole.FloatingPill,
                            backdrop = backdrop,
                            interactiveHighlight = backHighlight,
                            layerBlock = if (isLiquid) backHighlight.jellyLayerBlock(2.5f) else null,
                        )
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = backInteraction,
                            indication = LocalIndication.current,
                            onClick = {
                                haptics.perform(KettuHaptic.Tick)
                                onBack()
                            },
                        )
                        .padding(horizontal = if (otherWaitingCount > 0) 11.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                ) {
                    KettuIconView(icon = KettuIcon.Back, size = 19.dp, tint = colors.ink)
                    if (otherWaitingCount > 0) {
                        AttentionCountBadge(count = otherWaitingCount)
                    }
                }

                // 中央悬浮液态玻璃标题胶囊
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .kettuPressScale(titleInteraction, pressedScale = 0.97f)
                        .kettuGlassSurface(
                            shape = CircleShape,
                            role = GlassSurfaceRole.FloatingBar,
                            backdrop = backdrop,
                            interactiveHighlight = titleHighlight,
                        )
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = titleInteraction,
                            indication = LocalIndication.current,
                            onClick = {
                                haptics.perform(KettuHaptic.Tick)
                                onTitleClick()
                            },
                        )
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AgentMark(agentId = agentId, size = 19.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = title,
                                style = KettuType.navTitle.copy(fontSize = 15.sp),
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (isRunning) {
                                DotMatrix(size = 9.dp, color = colors.fox, animated = true)
                            }
                            KettuIconView(icon = KettuIcon.ChevronDown, size = 12.dp, tint = colors.faint)
                        }
                        if (!branch.isNullOrBlank() || prNumber != null) {
                            val sub = listOfNotNull(
                                branch?.takeIf { it.isNotBlank() },
                                prNumber?.let { "PR #$it" },
                            ).joinToString(" · ")
                            Text(
                                text = sub,
                                style = KettuType.tag.copy(fontSize = 10.5.sp),
                                color = colors.ink3,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // 右侧悬浮液态玻璃面板圆钮
                val panelsLabel = KettuStrings.t("Panels")
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .kettuPressScale(panelsInteraction, pressedScale = 0.92f)
                        .semantics {
                            contentDescription = panelsLabel
                            role = Role.Button
                        }
                        .kettuGlassSurface(
                            shape = CircleShape,
                            role = GlassSurfaceRole.FloatingPill,
                            backdrop = backdrop,
                            interactiveHighlight = panelsHighlight,
                            layerBlock = if (isLiquid) panelsHighlight.jellyLayerBlock(2.5f) else null,
                        )
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = panelsInteraction,
                            indication = LocalIndication.current,
                            onClick = {
                                haptics.perform(KettuHaptic.Tick)
                                onPanelsClick()
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    KettuIconView(icon = KettuIcon.Board, size = 19.dp, tint = colors.ink)
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.app)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // 返回按钮 + 其他会话待办数角标（保障 48dp 无障碍触控热区与 TalkBack 语义）
            val backLabel = KettuStrings.t("Back")
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .semantics {
                        contentDescription = backLabel
                        role = Role.Button
                    }
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onBack)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                KettuIconView(icon = KettuIcon.Back, size = 20.dp, tint = colors.ink)
                if (otherWaitingCount > 0) {
                    AttentionCountBadge(count = otherWaitingCount)
                }
            }

            // 中间标题区（点击弹出标题操作菜单）
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onTitleClick)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AgentMark(agentId = agentId, size = 20.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = title,
                            style = KettuType.navTitle.copy(fontSize = 16.sp),
                            color = colors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isRunning) {
                            DotMatrix(size = 10.dp, color = colors.fox, animated = true)
                        }
                        KettuIconView(icon = KettuIcon.ChevronDown, size = 13.dp, tint = colors.faint)
                    }
                    if (!branch.isNullOrBlank() || prNumber != null) {
                        val sub = listOfNotNull(
                            branch?.takeIf { it.isNotBlank() },
                            prNumber?.let { "PR #$it" },
                        ).joinToString(" · ")
                        Text(
                            text = sub,
                            style = KettuType.tag,
                            color = colors.ink3,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // 右侧面板菜单按钮（48dp 无障碍触控热区 + TalkBack 语义）
            val panelsLabel = KettuStrings.t("Panels")
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .semantics {
                        contentDescription = panelsLabel
                        role = Role.Button
                    }
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onPanelsClick),
                contentAlignment = Alignment.Center,
            ) {
                KettuIconView(icon = KettuIcon.Board, size = 20.dp, tint = colors.ink2)
            }
        }
        HorizontalDivider(color = colors.lineSubtle, thickness = 0.5.dp)
    }
}

// ============================================================================
// 悬浮 Todo 胶囊 & 状态条：FloatingPlanCapsule / SessionFindBar / 通用状态横条
// ============================================================================

/**
 * Computes the resting height of the floating top chrome by subtracting transient expanded
 * overlay height, keeping [LazyColumn] top padding stable while overlays animate open or closed.
 */
internal fun computeRestingTopChromeHeightPx(
    totalChromeHeightPx: Int,
    transientOverlayHeightPx: Int,
): Int = (totalChromeHeightPx - transientOverlayHeightPx.coerceAtLeast(0)).coerceAtLeast(0)

/** Which composer-side floating popover (if any) is currently expanded above the capsule bar. */
internal enum class ComposerFloatingPopover { NONE, PLAN, SUB_SESSIONS }

/** Toggles a composer-side floating popover while keeping Todo and Sub-sessions mutually exclusive. */
internal fun toggleFloatingPopover(
    current: ComposerFloatingPopover,
    target: ComposerFloatingPopover,
): ComposerFloatingPopover = if (current == target) ComposerFloatingPopover.NONE else target

/** Compact presentation snapshot for the floating composer-side todo capsule and popover. */
internal data class FloatingPlanCapsulePresentation(
    val completed: Int,
    val total: Int,
    val activeSummary: String?,
    val allCompleted: Boolean,
)

/** Compact presentation snapshot for the floating composer-side sub-sessions capsule and popover. */
internal data class FloatingSubSessionsCapsulePresentation(
    val items: List<SessionSummary>,
    val waitingCount: Int,
    val runningCount: Int,
    val subAgentCount: Int,
    val leadTitle: String?,
) {
    val total: Int get() = items.size
}

private fun SessionSummary.isSubSessionWaiting(): Boolean =
    permissionCount > 0 ||
        attention == SessionAttention.PERMISSION ||
        status == SessionStatus.AWAITING_PERMISSION

private fun SessionSummary.isSubSessionRunning(): Boolean =
    status.isRunning || status == SessionStatus.STARTING

/** Builds the sorted sub-sessions presentation for a parent session, or null when it has none. */
internal fun resolveFloatingSubSessionsPresentation(
    sessions: List<SessionSummary>,
    parentSessionId: String,
    isArchived: (String) -> Boolean = { it.isNotEmpty() && false },
): FloatingSubSessionsCapsulePresentation? {
    val children = sessions
        .filter { it.parentId == parentSessionId && it.prepared == null && !isArchived(it.id) }
        .sortedWith(
            compareByDescending<SessionSummary> { it.isSubSessionWaiting() }
                .thenByDescending { it.isSubSessionRunning() }
                .thenByDescending { it.updatedAt },
        )
    if (children.isEmpty()) return null
    val waitingCount = children.count { it.isSubSessionWaiting() }
    val runningCount = children.count { !it.isSubSessionWaiting() && it.isSubSessionRunning() }
    val subAgentCount = children.count { it.origin == SessionOrigin.SUBAGENT }
    val leadTitle = children.firstOrNull()?.title?.trim()?.takeIf { it.isNotEmpty() }
    return FloatingSubSessionsCapsulePresentation(
        items = children,
        waitingCount = waitingCount,
        runningCount = runningCount,
        subAgentCount = subAgentCount,
        leadTitle = leadTitle,
    )
}

/** Builds the floating todo capsule presentation from a [PlanEntry], or null when empty. */
internal fun resolveFloatingPlanPresentation(plan: PlanEntry?): FloatingPlanCapsulePresentation? {
    if (plan == null || plan.items.isEmpty()) return null
    val completed = plan.items.count { it.status == PlanItem.Status.COMPLETED }
    val total = plan.items.size
    val active = plan.items.firstOrNull { it.status == PlanItem.Status.IN_PROGRESS }
        ?: plan.items.firstOrNull { it.status == PlanItem.Status.PENDING }
    val activeSummary = active?.content
        ?.lineSequence()
        ?.map { it.trim() }
        ?.firstOrNull { it.isNotEmpty() }
    return FloatingPlanCapsulePresentation(
        completed = completed,
        total = total,
        activeSummary = activeSummary,
        allCompleted = completed >= total,
    )
}

/** Extra resting bottom padding reserved in the timeline so the last message clears the floating capsule. */
internal fun computeFloatingPlanBottomClearanceDp(hasPlan: Boolean): Int = if (hasPlan) 44 else 0

/** Caps the upward-expanding todo popover height so it stays clear of the top bar, including with IME open. */
internal fun computeFloatingPlanPopoverMaxHeightDp(imeVisible: Boolean): Int = if (imeVisible) 168 else 248

@Composable
private fun FloatingPlanCapsule(
    presentation: FloatingPlanCapsulePresentation,
    expanded: Boolean,
    backdrop: GlassBackdrop? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Palette.colors
    val effectiveMaterial = LocalEffectiveSurfaceMaterial.current
    val useGlass = effectiveMaterial != SurfaceMaterial.Solid && backdrop != null
    val interactionSource = remember { MutableInteractionSource() }
    val highlight = rememberInteractiveGlassHighlight()
    val capsuleShape = CircleShape
    val label = presentation.activeSummary ?: KettuStrings.t("Plan complete")
    val chevronRotation = animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = KettuMotion.microSpringFloat(),
        label = "floating_plan_capsule_chevron",
    )

    val activeBorderColor = if (presentation.allCompleted) {
        colors.ok.copy(alpha = 0.45f)
    } else {
        colors.control.copy(alpha = 0.45f)
    }

    Box(
        modifier = modifier
            .kettuPressScale(interactionSource, pressedScale = 0.94f)
            .kettuGlassSurface(
                shape = capsuleShape,
                role = GlassSurfaceRole.FloatingPill,
                backdrop = backdrop,
                solidColor = colors.raised,
                interactiveHighlight = highlight,
                layerBlock = if (effectiveMaterial == SurfaceMaterial.LiquidGlass) {
                    highlight.jellyLayerBlock(maxLiftDp = 2.5f)
                } else {
                    null
                },
            )
            .then(
                when {
                    expanded -> Modifier.border(1.dp, activeBorderColor, capsuleShape)
                    !useGlass -> Modifier.border(0.5.dp, colors.line, capsuleShape)
                    else -> Modifier
                },
            )
            .clip(capsuleShape)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "${KettuStrings.t("Plan")} ${presentation.completed}/${presentation.total}: $label"
            }
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PlanProgressRing(
                completed = presentation.completed,
                total = presentation.total,
                size = 14.dp,
                showLabel = true,
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(10.dp)
                    .background(colors.line.copy(alpha = 0.7f)),
            )
            Text(
                text = label,
                style = KettuType.tag.copy(fontWeight = FontWeight.Medium),
                color = if (presentation.allCompleted) colors.ok else colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            KettuIconView(
                icon = KettuIcon.ChevronUp,
                size = 13.dp,
                tint = colors.ink3,
                modifier = Modifier.graphicsLayer { rotationZ = chevronRotation.value },
            )
        }
    }
}

@Composable
private fun FloatingPlanPopoverCard(
    plan: PlanEntry,
    presentation: FloatingPlanCapsulePresentation,
    imeVisible: Boolean,
    backdrop: GlassBackdrop? = null,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Palette.colors
    val effectiveMaterial = LocalEffectiveSurfaceMaterial.current
    val useGlass = effectiveMaterial != SurfaceMaterial.Solid && backdrop != null
    val cardShape = RoundedCornerShape(20.dp)
    val maxChecklistHeightDp = computeFloatingPlanPopoverMaxHeightDp(imeVisible).dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .kettuGlassSurface(
                shape = cardShape,
                role = GlassSurfaceRole.OverlayCard,
                backdrop = backdrop,
                solidColor = colors.raised,
            )
            .then(
                if (!useGlass) {
                    Modifier.border(0.5.dp, colors.line, cardShape)
                } else {
                    Modifier
                },
            )
            .clip(cardShape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onCollapse)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = KettuStrings.t("Plan"),
                style = KettuType.facts.copy(fontWeight = FontWeight.SemiBold),
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val ratioColor = if (presentation.allCompleted) colors.ok else colors.control
            Text(
                text = "${presentation.completed}/${presentation.total}",
                style = KettuType.tag.copy(fontWeight = FontWeight.SemiBold),
                color = ratioColor,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(ratioColor.copy(alpha = if (colors.isDark) 0.16f else 0.11f))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
            Spacer(modifier = Modifier.weight(1f))
            KettuIconView(
                icon = KettuIcon.ChevronDown,
                size = 15.dp,
                tint = colors.ink3,
            )
        }

        HorizontalDivider(
            color = colors.lineSubtle.copy(alpha = 0.55f),
            thickness = 0.5.dp,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxChecklistHeightDp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            plan.items.forEach { step ->
                val isCompleted = step.status == PlanItem.Status.COMPLETED
                val isInProgress = step.status == PlanItem.Status.IN_PROGRESS
                val (icon, tint) = when (step.status) {
                    PlanItem.Status.COMPLETED -> KettuIcon.CheckCircle to colors.ok
                    PlanItem.Status.IN_PROGRESS -> KettuIcon.Clock to colors.control
                    PlanItem.Status.PENDING -> KettuIcon.Circle to colors.faint
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .then(
                            if (isInProgress) {
                                Modifier.background(colors.control.copy(alpha = if (colors.isDark) 0.16f else 0.09f))
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    KettuIconView(
                        icon = icon,
                        size = 14.dp,
                        tint = tint,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    Text(
                        text = step.content,
                        style = if (isInProgress) {
                            KettuType.facts.copy(fontWeight = FontWeight.Medium)
                        } else {
                            KettuType.facts
                        },
                        color = if (isCompleted) colors.ink3 else colors.ink,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingSubSessionsCapsule(
    presentation: FloatingSubSessionsCapsulePresentation,
    compact: Boolean,
    expanded: Boolean,
    backdrop: GlassBackdrop? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Palette.colors
    val effectiveMaterial = LocalEffectiveSurfaceMaterial.current
    val useGlass = effectiveMaterial != SurfaceMaterial.Solid && backdrop != null
    val interactionSource = remember { MutableInteractionSource() }
    val highlight = rememberInteractiveGlassHighlight()
    val capsuleShape = CircleShape
    val hasWaiting = presentation.waitingCount > 0
    val hasRunning = presentation.runningCount > 0
    val statusSummary = when {
        hasWaiting -> KettuStrings.tf("%lld needs you", presentation.waitingCount)
        hasRunning -> KettuStrings.tf("%lld running", presentation.runningCount)
        else -> presentation.leadTitle
    }
    val desc = buildString {
        append(KettuStrings.t("Sub-sessions"))
        append(" ")
        append(presentation.total)
        if (!statusSummary.isNullOrBlank()) {
            append(": ")
            append(statusSummary)
        }
    }
    val chevronRotation = animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = KettuMotion.microSpringFloat(),
        label = "floating_subsessions_capsule_chevron",
    )

    val activeBorderColor = if (hasWaiting) {
        colors.att.copy(alpha = 0.50f)
    } else {
        colors.control.copy(alpha = 0.45f)
    }

    Box(
        modifier = modifier
            .kettuPressScale(interactionSource, pressedScale = 0.94f)
            .kettuGlassSurface(
                shape = capsuleShape,
                role = GlassSurfaceRole.FloatingPill,
                backdrop = backdrop,
                solidColor = colors.raised,
                interactiveHighlight = highlight,
                layerBlock = if (effectiveMaterial == SurfaceMaterial.LiquidGlass) {
                    highlight.jellyLayerBlock(maxLiftDp = 2.5f)
                } else {
                    null
                },
            )
            .then(
                when {
                    expanded -> Modifier.border(1.dp, activeBorderColor, capsuleShape)
                    !useGlass -> Modifier.border(0.5.dp, colors.line, capsuleShape)
                    else -> Modifier
                },
            )
            .clip(capsuleShape)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = desc
            }
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 10.dp else 11.dp,
                vertical = 7.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            KettuIconView(
                icon = KettuIcon.Subsession,
                size = 14.dp,
                tint = when {
                    hasWaiting -> colors.att
                    hasRunning -> colors.control
                    else -> colors.ink2
                },
            )
            if (hasWaiting) {
                AttentionDot(size = 7.dp)
            } else if (hasRunning) {
                DotMatrix(size = 8.dp, color = colors.fox, animated = true)
            }
            Text(
                text = if (compact) {
                    "${presentation.total}"
                } else {
                    "${KettuStrings.t("Sub-sessions")} ${presentation.total}"
                },
                style = KettuType.tag.copy(fontWeight = FontWeight.Medium),
                color = if (hasWaiting) colors.att else colors.ink,
                maxLines = 1,
            )
            if (!compact && !statusSummary.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(10.dp)
                        .background(colors.line.copy(alpha = 0.7f)),
                )
                Text(
                    text = statusSummary,
                    style = KettuType.tag.copy(fontWeight = FontWeight.Medium),
                    color = when {
                        hasWaiting -> colors.att
                        hasRunning -> colors.control
                        else -> colors.ink2
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            KettuIconView(
                icon = KettuIcon.ChevronUp,
                size = 13.dp,
                tint = colors.ink3,
                modifier = Modifier.graphicsLayer { rotationZ = chevronRotation.value },
            )
        }
    }
}

@Composable
private fun FloatingSubSessionsPopoverCard(
    presentation: FloatingSubSessionsCapsulePresentation,
    imeVisible: Boolean,
    canCreateSubSession: Boolean,
    backdrop: GlassBackdrop? = null,
    onOpenSession: (String) -> Unit,
    onCreateSubSession: () -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Palette.colors
    val effectiveMaterial = LocalEffectiveSurfaceMaterial.current
    val useGlass = effectiveMaterial != SurfaceMaterial.Solid && backdrop != null
    val cardShape = RoundedCornerShape(20.dp)
    val maxListHeightDp = computeFloatingPlanPopoverMaxHeightDp(imeVisible).dp
    val statusBadge = when {
        presentation.waitingCount > 0 -> KettuStrings.tf("%lld needs you", presentation.waitingCount) to colors.att
        presentation.runningCount > 0 -> KettuStrings.tf("%lld running", presentation.runningCount) to colors.control
        else -> null
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .kettuGlassSurface(
                shape = cardShape,
                role = GlassSurfaceRole.OverlayCard,
                backdrop = backdrop,
                solidColor = colors.raised,
            )
            .then(
                if (!useGlass) {
                    Modifier.border(0.5.dp, colors.line, cardShape)
                } else {
                    Modifier
                },
            )
            .clip(cardShape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onCollapse)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KettuIconView(icon = KettuIcon.Subsession, size = 15.dp, tint = colors.ink)
            Text(
                text = "${KettuStrings.t("Sub-sessions")} · ${presentation.total}",
                style = KettuType.facts.copy(fontWeight = FontWeight.SemiBold),
                color = colors.ink,
                maxLines = 1,
            )
            if (statusBadge != null) {
                Text(
                    text = statusBadge.first,
                    style = KettuType.tag.copy(fontWeight = FontWeight.Medium),
                    color = statusBadge.second,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            if (canCreateSubSession) {
                val createLabel = KettuStrings.t("New sub-session")
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(colors.subtle)
                        .semantics {
                            role = Role.Button
                            contentDescription = createLabel
                        }
                        .clickable(onClick = onCreateSubSession),
                    contentAlignment = Alignment.Center,
                ) {
                    KettuIconView(icon = KettuIcon.Plus, size = 14.dp, tint = colors.ink)
                }
            }
            KettuIconView(
                icon = KettuIcon.ChevronDown,
                size = 15.dp,
                tint = colors.ink3,
            )
        }

        HorizontalDivider(
            color = colors.lineSubtle.copy(alpha = 0.55f),
            thickness = 0.5.dp,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxListHeightDp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            presentation.items.forEach { sub ->
                val waiting = sub.isSubSessionWaiting()
                val running = !waiting && sub.isSubSessionRunning()
                val isSubAgent = sub.origin == SessionOrigin.SUBAGENT
                val rowTitle = sub.title?.trim()?.takeIf { it.isNotEmpty() } ?: KettuStrings.t("New session")
                val metaParts = buildList {
                    if (isSubAgent) add(KettuStrings.t("Sub-agent"))
                    when {
                        waiting -> add(KettuStrings.t("Needs you"))
                        running -> add(KettuStrings.t("Running"))
                    }
                    val subPlan = sub.plan
                    if (subPlan != null && subPlan.total > 0) {
                        add("${subPlan.done}/${subPlan.total}")
                    }
                    if (!waiting && !running && sub.updatedAt > 0.0) {
                        add(formatRelativeClock(sub.updatedAt))
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .then(
                            when {
                                waiting -> Modifier.background(colors.attTint)
                                running -> Modifier.background(
                                    colors.control.copy(alpha = if (colors.isDark) 0.14f else 0.08f),
                                )
                                else -> Modifier
                            },
                        )
                        .clickable { onOpenSession(sub.id) }
                        .padding(horizontal = 9.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    if (isSubAgent) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(colors.subtle),
                            contentAlignment = Alignment.Center,
                        ) {
                            KettuIconView(icon = KettuIcon.Bot, size = 14.dp, tint = colors.iconInk)
                        }
                    } else {
                        AgentMark(agentId = sub.agentId, size = 20.dp)
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = rowTitle,
                            style = if (waiting || running) {
                                KettuType.facts.copy(fontWeight = FontWeight.Medium)
                            } else {
                                KettuType.facts
                            },
                            color = colors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (metaParts.isNotEmpty()) {
                            Text(
                                text = metaParts.joinToString(" · "),
                                style = KettuType.tag,
                                color = when {
                                    waiting -> colors.att
                                    running -> colors.control
                                    else -> colors.ink3
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    when {
                        waiting -> AttentionDot(size = 8.dp)
                        running -> DotMatrix(size = 9.dp, color = colors.fox, animated = true)
                        sub.status == SessionStatus.FAILED -> KettuIconView(
                            icon = KettuIcon.Alert,
                            size = 14.dp,
                            tint = colors.dangerStrong,
                        )
                        else -> KettuIconView(
                            icon = KettuIcon.CheckCircle,
                            size = 14.dp,
                            tint = colors.ok,
                        )
                    }
                    KettuIconView(
                        icon = KettuIcon.ChevronRight,
                        size = 13.dp,
                        tint = colors.faint,
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionFindBar(
    query: String,
    matchIndex: Int,
    matchCount: Int,
    searching: Boolean,
    onQueryChange: (String) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    backdrop: GlassBackdrop? = null,
) {
    val colors = Palette.colors
    val effectiveMaterial = LocalEffectiveSurfaceMaterial.current
    val useGlass = effectiveMaterial != SurfaceMaterial.Solid && backdrop != null
    val barShape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (useGlass) {
                    Modifier
                        .padding(horizontal = 12.dp)
                        .padding(top = 2.dp, bottom = 6.dp)
                        .kettuGlassSurface(
                            shape = barShape,
                            role = GlassSurfaceRole.ComposerCard,
                            backdrop = backdrop,
                            solidColor = colors.subtle,
                        )
                        .clip(barShape)
                } else {
                    Modifier.background(colors.subtle)
                },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KettuIconView(icon = KettuIcon.Search, size = 15.dp, tint = colors.faint)
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(KettuStrings.t("Find in session…"), style = KettuType.body.copy(fontSize = 15.sp), color = colors.faint)
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = KettuType.body.copy(fontSize = 15.sp, color = colors.ink),
                    cursorBrush = SolidColor(colors.control),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotBlank()) {
                Text(
                    text = when {
                        searching -> "…"
                        matchCount == 0 -> "0/0"
                        else -> "${matchIndex + 1}/$matchCount"
                    },
                    style = KettuType.tag,
                    color = colors.ink3,
                )
            }
            KettuIconView(
                icon = KettuIcon.ChevronUp,
                size = 16.dp,
                tint = if (matchCount > 0) colors.ink else colors.disabled,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = matchCount > 0, onClick = onPrev)
                    .padding(4.dp),
            )
            KettuIconView(
                icon = KettuIcon.ChevronDown,
                size = 16.dp,
                tint = if (matchCount > 0) colors.ink else colors.disabled,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = matchCount > 0, onClick = onNext)
                    .padding(4.dp),
            )
            KettuIconView(
                icon = KettuIcon.Close,
                size = 16.dp,
                tint = colors.ink2,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onClose)
                    .padding(4.dp),
            )
        }
        if (!useGlass) {
            HorizontalDivider(color = colors.line, thickness = 0.5.dp)
        }
    }
}

@Composable
private fun StatusStripBanner(
    icon: KettuIcon,
    message: String,
    bg: Color,
    fg: Color,
    leading: (@Composable () -> Unit)? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    backdrop: GlassBackdrop? = null,
    glassAccentTint: Color? = null,
) {
    val colors = Palette.colors
    val effectiveMaterial = LocalEffectiveSurfaceMaterial.current
    val useGlass = effectiveMaterial != SurfaceMaterial.Solid && backdrop != null
    val stripShape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (useGlass) {
                    Modifier
                        .padding(horizontal = 12.dp)
                        .padding(top = 2.dp, bottom = 6.dp)
                        .kettuGlassSurface(
                            shape = stripShape,
                            role = GlassSurfaceRole.ComposerCard,
                            backdrop = backdrop,
                            solidColor = bg,
                            accentTint = glassAccentTint,
                        )
                        .clip(stripShape)
                } else {
                    Modifier.background(bg)
                },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = if (useGlass) 8.dp else 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (leading != null) {
                leading()
            } else {
                KettuIconView(icon = icon, size = 14.dp, tint = fg)
            }
            SelectionContainer(modifier = Modifier.weight(1f)) {
                Text(
                    text = message,
                    style = KettuType.facts,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (actionLabel != null && onAction != null) {
                Text(
                    text = actionLabel,
                    style = KettuType.facts.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.control,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onAction)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        if (!useGlass) {
            HorizontalDivider(color = colors.lineSubtle, thickness = 0.5.dp)
        }
    }
}

@Composable
private fun EmptySessionPlaceholder(
    agentId: String,
    agentName: String,
    projectFolder: String,
) {
    val colors = Palette.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AgentMark(agentId = agentId, size = 40.dp)
            Text(
                text = agentName,
                style = KettuType.navTitle,
                color = colors.ink,
            )
            if (projectFolder.isNotBlank()) {
                Text(
                    text = projectFolder,
                    style = KettuType.code.copy(fontSize = 12.sp),
                    color = colors.ink3,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A session whose thread could not be read, with none kept on this phone: why, and Try again. */
@Composable
private fun SessionOpenFailure(message: String, onRetry: () -> Unit) {
    val colors = Palette.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KettuIconView(icon = KettuIcon.Alert, size = 32.dp, tint = colors.faint)
            SelectionContainer {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(text = KettuStrings.t("Can't open this session"), style = KettuType.navTitle, color = colors.ink)
                    Text(text = message, style = KettuType.facts, color = colors.ink3, textAlign = TextAlign.Center)
                }
            }
            Spacer(Modifier.height(4.dp))
            KettuButton(text = KettuStrings.t("Try again"), onClick = onRetry)
        }
    }
}

/** Notes a drag or fling of the reader's own, which scrolls made in code never pass through, until [take] reads it. */
private class ReaderScroll : NestedScrollConnection {
    private var moved = false

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (consumed.y != 0f) moved = true
        return Offset.Zero
    }

    fun take(): Boolean = moved.also { moved = false }
}

/** How far the end of the list lies below its viewport, in pixels; far when its last row isn't laid out. */
private fun LazyListLayoutInfo.distanceToEnd(): Int {
    val last = visibleItemsInfo.lastOrNull() ?: return 0
    if (last.index < totalItemsCount - 1) return Int.MAX_VALUE
    return last.offset + last.size - (viewportEndOffset - afterContentPadding)
}

/** Scrolls to the very end, below the top of a last row taller than the list. */
private suspend fun LazyListState.scrollToEnd(animated: Boolean = false) {
    val last = layoutInfo.totalItemsCount - 1
    if (last < 0) return
    if (layoutInfo.visibleItemsInfo.lastOrNull()?.index != last) {
        if (animated) animateScrollToItem(last) else scrollToItem(last)
    }
    val gap = layoutInfo.distanceToEnd()
    if (gap in 1 until Int.MAX_VALUE) {
        if (animated) animateScrollBy(gap.toFloat()) else scrollBy(gap.toFloat())
    }
}

// ============================================================================
// 右侧消息大纲快速滚动条（支持竖向拖动轻震 + 浮显大纲预览气泡 + 松手平滑定位）
// ============================================================================

@Composable
private fun MessageOutlineScrubber(
    entries: List<OutlineEntry>,
    scrolling: Boolean,
    pinned: Boolean,
    onJumpToEntry: (OutlineEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Palette.colors
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var trackHeightPx by remember { mutableIntStateOf(1) }
    var dragging by remember { mutableStateOf(false) }
    var activeIndex by remember { mutableIntStateOf(-1) }
    var pointerY by remember { mutableIntStateOf(0) }
    var shown by remember { mutableStateOf(false) }

    // 对齐 iOS OutlineScrubber：仅在滑动、搜索或拖动刻度时显现，停止滚动 1.2s 后自动淡出，避免静止阅读时右侧一排杂线
    LaunchedEffect(scrolling, pinned, dragging) {
        if (scrolling || pinned || dragging) {
            shown = true
        } else {
            delay(1200L)
            shown = false
        }
    }
    val visible = shown || pinned || dragging
    val trackAlphaState = animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = if (visible) 120 else 360),
        label = "outline_scrubber_alpha",
    )
    val currentEntries by rememberUpdatedState(entries)
    val currentOnJump by rememberUpdatedState(onJumpToEntry)

    fun indexForY(y: Float): Int {
        val list = currentEntries
        if (list.isEmpty() || trackHeightPx <= 0) return -1
        val fraction = (y / trackHeightPx.toFloat()).coerceIn(0f, 1f)
        return (fraction * (list.size - 1)).roundToInt().coerceIn(0, list.lastIndex)
    }

    Box(modifier = modifier) {
        // 拖动时在滑块左侧浮显大纲预览气泡
        val activeEntry = entries.getOrNull(activeIndex)
        if (dragging && activeEntry != null) {
            val bubbleY = (pointerY - with(density) { 26.dp.roundToPx() })
                .coerceIn(0, (trackHeightPx - with(density) { 52.dp.roundToPx() }).coerceAtLeast(0))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.toast,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 26.dp)
                    .offset { IntOffset(0, bubbleY) }
                    .widthIn(min = 120.dp, max = 230.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "${activeIndex + 1} / ${entries.size}",
                        style = KettuType.tag.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.fox,
                    )
                    Text(
                        text = activeEntry.title?.takeIf { it.isNotBlank() } ?: activeEntry.text,
                        style = KettuType.facts,
                        color = colors.toastInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 右边缘可拖动的刻度轨道：隐藏态彻底不挂载 pointerInput，避免拦截下方更多按钮/外链箭头/Undo 点击；
        // 拖动期间读取 rememberUpdatedState，并在 finally 复位拖动状态，防止流式新消息打断手势导致气泡卡死。
        val interactiveModifier = if (visible) {
            Modifier
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val idx = indexForY(offset.y)
                        val target = currentEntries.getOrNull(idx)
                        if (target != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnJump(target)
                        }
                    }
                }
                .pointerInput(Unit) {
                    try {
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                dragging = true
                                pointerY = offset.y.roundToInt()
                                val idx = indexForY(offset.y)
                                if (idx != activeIndex && idx >= 0) {
                                    activeIndex = idx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onVerticalDrag = { change, _ ->
                                change.consume()
                                val y = change.position.y
                                pointerY = y.roundToInt()
                                val idx = indexForY(y)
                                if (idx != activeIndex && idx >= 0) {
                                    activeIndex = idx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onDragEnd = {
                                val chosen = currentEntries.getOrNull(activeIndex)
                                dragging = false
                                activeIndex = -1
                                if (chosen != null) currentOnJump(chosen)
                            },
                            onDragCancel = {
                                dragging = false
                                activeIndex = -1
                            },
                        )
                    } finally {
                        dragging = false
                        activeIndex = -1
                    }
                }
        } else {
            Modifier
        }

        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(24.dp)
                .graphicsLayer { alpha = trackAlphaState.value }
                .onSizeChanged { trackHeightPx = it.height.coerceAtLeast(1) }
                .then(interactiveModifier)
                .padding(end = 5.dp, top = 12.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            val shownCount = entries.size.coerceAtMost(28)
            for (i in 0 until shownCount) {
                val mappedIdx = if (shownCount == 1) 0 else (i * (entries.size - 1)) / (shownCount - 1)
                val isHighlighted = dragging && mappedIdx == activeIndex
                Box(
                    modifier = Modifier
                        .width(if (isHighlighted) 14.dp else 7.dp)
                        .height(if (isHighlighted) 3.dp else 2.dp)
                        .clip(CircleShape)
                        .background(if (isHighlighted) colors.control else colors.lineStrong),
                )
            }
        }
    }
}

// ============================================================================
// 标题操作菜单 Sheet / 面板网格 Sheet / Worktree 检视与移除 Sheet / 重命名弹窗
// ============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionTitleMenuSheet(
    title: String,
    summary: SessionSummary?,
    agentId: String,
    sessionId: String,
    isOnline: Boolean,
    archived: Boolean,
    subSession: Boolean,
    onRename: () -> Unit,
    onFork: () -> Unit,
    onManageWorktree: () -> Unit,
    onCopySessionId: () -> Unit,
    onCopyResumeCommand: () -> Unit,
    onFind: () -> Unit,
    onOpenSideChat: () -> Unit,
    onSessionInfo: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onDetachFromBot: (() -> Unit)? = null,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Palette.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.raised,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AgentMark(agentId = agentId, size = 24.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = KettuType.navTitle, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(sessionId.take(16), style = KettuType.code.copy(fontSize = 11.5.sp), color = colors.faint)
                }
            }
            HorizontalDivider(color = colors.lineSubtle, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 4.dp))

            MenuSheetRow(KettuIcon.Rename, KettuStrings.t("Rename session"), enabled = isOnline, onClick = onRename)
            MenuSheetRow(KettuIcon.GitFork, KettuStrings.t("Fork session"), enabled = isOnline, onClick = onFork)
            if (summary?.worktree != null) {
                MenuSheetRow(
                    icon = KettuIcon.Branch,
                    label = KettuStrings.tf("Worktree · %@", summary.worktree!!.branch),
                    enabled = isOnline,
                    onClick = onManageWorktree,
                )
            }
            MenuSheetRow(KettuIcon.Search, KettuStrings.t("Find in session"), onClick = onFind)
            MenuSheetRow(KettuIcon.SideChat, KettuStrings.t("Open side chat"), onClick = onOpenSideChat)
            MenuSheetRow(KettuIcon.Info, KettuStrings.t("Context & session info"), onClick = onSessionInfo)

            HorizontalDivider(color = colors.lineSubtle, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 4.dp))

            MenuSheetRow(KettuIcon.Copy, KettuStrings.t("Copy session ID"), onClick = onCopySessionId)
            MenuSheetRow(KettuIcon.Terminal, KettuStrings.t("Copy CLI resume command"), onClick = onCopyResumeCommand)
            // The computer pins and archives only top-level sessions, though it restores a sub-session's tree.
            if (!subSession) {
                MenuSheetRow(
                    icon = if (summary?.isPinned == true) KettuIcon.Unpin else KettuIcon.Pin,
                    label = if (summary?.isPinned == true) KettuStrings.t("Unpin session") else KettuStrings.t("Pin session"),
                    enabled = isOnline,
                    onClick = onTogglePin,
                )
            }
            if (onDetachFromBot != null) {
                MenuSheetRow(
                    icon = KettuIcon.Unlink,
                    label = KettuStrings.t("Detach to session"),
                    enabled = isOnline,
                    onClick = onDetachFromBot,
                )
            }
            if (!subSession || archived) {
                MenuSheetRow(
                    icon = KettuIcon.Archive,
                    label = if (archived) KettuStrings.t("Unarchive session") else KettuStrings.t("Archive session"),
                    enabled = isOnline,
                    onClick = onToggleArchive,
                )
            }
            MenuSheetRow(
                icon = KettuIcon.Trash,
                label = KettuStrings.t("Delete session"),
                tint = colors.dangerStrong,
                enabled = isOnline,
                onClick = onDelete,
            )
        }
    }
}

@Composable
private fun MenuSheetRow(
    icon: KettuIcon,
    label: String,
    tint: Color = Palette.colors.ink,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = Palette.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KettuIconView(
            icon = icon,
            size = 18.dp,
            tint = if (enabled) (if (tint == colors.ink) colors.iconInk else tint) else colors.disabled,
        )
        Text(
            text = label,
            style = KettuType.body,
            color = if (enabled) tint else colors.disabled,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionPanelsGridSheet(
    subSessionCount: Int,
    pendingRequestCount: Int,
    onSelect: (SessionPanelKind) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Palette.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    data class PanelTile(val kind: SessionPanelKind, val icon: KettuIcon, val label: String, val badge: Int = 0)
    val tiles = listOf(
        PanelTile(SessionPanelKind.Files, KettuIcon.Folder, KettuStrings.t("Files")),
        PanelTile(SessionPanelKind.Changes, KettuIcon.GitCompare, KettuStrings.t("Changes")),
        PanelTile(SessionPanelKind.Terminal, KettuIcon.Terminal, KettuStrings.t("Terminal")),
        PanelTile(SessionPanelKind.Devices, KettuIcon.Devices, KettuStrings.t("Devices")),
        PanelTile(SessionPanelKind.Board, KettuIcon.Board, KettuStrings.t("Board")),
        PanelTile(SessionPanelKind.SubSessions, KettuIcon.Subsession, KettuStrings.t("Sub-sessions"), subSessionCount),
        PanelTile(SessionPanelKind.Requests, KettuIcon.List, KettuStrings.t("Requests"), pendingRequestCount),
        PanelTile(SessionPanelKind.Artifacts, KettuIcon.Artifacts, KettuStrings.t("Artifacts")),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.raised,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(KettuStrings.t("Session panels"), style = KettuType.navTitle, color = colors.ink)
            val useGlass = LocalEffectiveSurfaceMaterial.current != SurfaceMaterial.Solid
            val tileShape = RoundedCornerShape(if (useGlass) 16.dp else 14.dp)
            val tileBg = if (useGlass) {
                if (colors.isDark) Color.White.copy(alpha = 0.075f) else Color.White.copy(alpha = 0.68f)
            } else {
                colors.subtle
            }
            val tileRim = Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (colors.isDark) 0.18f else 0.88f),
                1f to if (colors.isDark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.05f),
            )
            tiles.chunked(4).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    row.forEach { tile ->
                        val interactionSource = remember { MutableInteractionSource() }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .kettuPressScale(interactionSource, pressedScale = 0.94f)
                                .clip(tileShape)
                                .background(tileBg)
                                .then(
                                    if (useGlass) {
                                        Modifier.border(0.75.dp, tileRim, tileShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = LocalIndication.current,
                                ) { onSelect(tile.kind) }
                                .padding(vertical = 13.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box {
                                KettuIconView(icon = tile.icon, size = 22.dp, tint = colors.ink)
                                if (tile.badge > 0) {
                                    AttentionCountBadge(
                                        count = tile.badge,
                                        modifier = Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-6).dp),
                                    )
                                }
                            }
                            Text(
                                text = tile.label,
                                style = KettuType.tag.copy(fontWeight = FontWeight.Medium),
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorktreeInspectRemoveSheet(
    worktree: SessionWorktree,
    sessionId: String,
    host: HostModel,
    onRemoved: () -> Unit,
    onError: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Palette.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var inspection by remember { mutableStateOf<WorktreeInspection?>(null) }
    var loading by remember { mutableStateOf(true) }
    var removing by remember { mutableStateOf(false) }
    var deleteBranch by remember { mutableStateOf(false) }

    LaunchedEffect(sessionId) {
        loading = true
        runCatching { host.client.inspectWorktree(sessionId) }
            .onSuccess { res ->
                inspection = res
                deleteBranch = res.choice == WorktreeInspection.Choice.BRANCH
            }
            .onFailure { err -> onError(err.message ?: KettuStrings.t("Failed to inspect worktree")) }
        loading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.raised,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KettuIconView(icon = KettuIcon.Branch, size = 18.dp, tint = colors.control)
                Text(KettuStrings.t("Session worktree"), style = KettuType.navTitle, color = colors.ink)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.subtle)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(worktree.branch, style = KettuType.code.copy(fontWeight = FontWeight.SemiBold), color = colors.ink)
                Text(worktree.path, style = KettuType.code.copy(fontSize = 11.5.sp), color = colors.ink3)
                Text(
                    text = KettuStrings.tf("Base: %@ · State: %@", worktree.base, worktree.state),
                    style = KettuType.tag,
                    color = colors.ink3,
                )
            }

            if (loading) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DotMatrix(size = 12.dp, color = colors.fox, animated = true)
                    Text(KettuStrings.t("Checking worktree status…"), style = KettuType.facts, color = colors.ink3)
                }
            } else {
                val info = inspection
                if (info != null) {
                    val atStake = info.choice == WorktreeInspection.Choice.AT_STAKE
                    SelectionContainer {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (atStake) colors.dangerTint else colors.successTint)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (atStake) KettuStrings.t("Uncommitted or unpushed work") else KettuStrings.t("Clean to remove"),
                                style = KettuType.facts.copy(fontWeight = FontWeight.SemiBold),
                                color = if (atStake) colors.dangerStrong else colors.success,
                            )
                            Text(
                                text = KettuStrings.tf(
                                    "Uncommitted: %lld · Unpushed: %lld · Merged: %@",
                                    info.uncommitted,
                                    info.unpushed,
                                    if (info.merged) KettuStrings.t("Yes") else KettuStrings.t("No"),
                                ),
                                style = KettuType.tag,
                                color = colors.ink2,
                            )
                        }
                    }

                    if (info.branchExists) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = KettuStrings.t("Also delete local branch"),
                                style = KettuType.body,
                                color = colors.ink,
                                modifier = Modifier.weight(1f),
                            )
                            KettuSwitch(checked = deleteBranch, onCheckedChange = { deleteBranch = it })
                        }
                    }

                    if (worktree.canRemove) {
                        KettuButton(
                            text = if (removing) KettuStrings.t("Removing…") else KettuStrings.t("Remove worktree"),
                            onClick = {
                                removing = true
                                scope.launch {
                                    runCatching {
                                        host.client.removeWorktree(
                                            sessionId = sessionId,
                                            deleteBranch = deleteBranch,
                                            inspected = info,
                                        )
                                    }.onSuccess {
                                        onRemoved()
                                    }.onFailure { err ->
                                        onError(err.message ?: KettuStrings.t("Failed to remove worktree"))
                                    }
                                    removing = false
                                }
                            },
                            style = KettuButtonStyle.Danger,
                            icon = KettuIcon.Trash,
                            enabled = !removing,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RenameSessionDialog(
    currentTitle: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Palette.colors
    var value by remember { mutableStateOf(currentTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = { Text(KettuStrings.t("Rename session"), style = KettuType.navTitle, color = colors.ink) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                placeholder = { Text(KettuStrings.t("Leave empty for automatic title")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value.trim()) }) {
                Text(KettuStrings.t("Save"), color = colors.control)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(KettuStrings.t("Cancel"), color = colors.ink2)
            }
        },
    )
}

// ============================================================================
// 侧聊（Side Chat / `/btw`）半屏弹窗
// ============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SideChatSheet(
    sessionModel: SessionModel,
    host: HostModel,
    sessionId: String,
    sideChat: SideChatView?,
    initialQuote: String?,
    onLinkClick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Palette.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var agents by remember(sessionId) { mutableStateOf<List<SideChatAgent>>(emptyList()) }
    var selectedAgentId by remember(sessionId) { mutableStateOf(sideChat?.answerAgent) }
    var quoteText by remember(initialQuote) { mutableStateOf(initialQuote) }
    var inputText by remember { mutableStateOf("") }

    LaunchedEffect(sessionId, host.isOnline) {
        if (host.isOnline) {
            runCatching { host.client.sideAgents(sessionId) }
                .onSuccess { list ->
                    agents = list
                    if (selectedAgentId == null) selectedAgentId = sideChat?.answerAgent ?: list.firstOrNull()?.agentId
                }
        }
    }

    val entries = sideChat?.entries.orEmpty()
    val answering = entries.any { it.status == SideChatEntry.Status.ANSWERING }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.card,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 340.dp, max = 600.dp)
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 顶部栏：标题 + 清空/停止按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KettuIconView(icon = KettuIcon.SideChat, size = 18.dp, tint = colors.control)
                Text(
                    text = KettuStrings.t("Side chat"),
                    style = KettuType.navTitle,
                    color = colors.ink,
                    modifier = Modifier.weight(1f),
                )
                if (answering) {
                    KettuButton(
                        text = KettuStrings.t("Stop"),
                        onClick = { sessionModel.stopSideChat() },
                        style = KettuButtonStyle.Danger,
                        icon = KettuIcon.Stop,
                        compact = true,
                    )
                } else if (entries.isNotEmpty()) {
                    Text(
                        text = KettuStrings.t("Clear"),
                        style = KettuType.facts.copy(fontWeight = FontWeight.Medium),
                        color = colors.ink3,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { sessionModel.clearSideChat() }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // 侧聊 Agent 选择条
            if (agents.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    agents.forEach { agent ->
                        val picked = selectedAgentId == agent.agentId
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (picked) colors.primaryBg else colors.subtle)
                                .border(
                                    0.6.dp,
                                    if (picked) colors.control else colors.line,
                                    RoundedCornerShape(999.dp),
                                )
                                .clickable { selectedAgentId = agent.agentId }
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            AgentMark(agentId = agent.agentId, size = 13.dp)
                            Text(
                                text = agent.name,
                                style = KettuType.tag.copy(fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal),
                                color = if (picked) colors.primaryInk else colors.ink2,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.lineSubtle, thickness = 0.5.dp)

            // 多轮侧聊问答列表
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (entries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = KettuStrings.t("Ask a quick /btw question without changing the main thread"),
                            style = KettuType.facts,
                            color = colors.ink3,
                        )
                    }
                } else {
                    entries.forEach { item ->
                        SideChatTurnCard(entry = item, onLinkClick = onLinkClick)
                    }
                }
            }

            // 附带引用文本芯片
            if (!quoteText.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.primaryBg)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    KettuIconView(icon = KettuIcon.Quote, size = 13.dp, tint = colors.primaryInk)
                    Text(
                        text = quoteText!!.replace("\n", " "),
                        style = KettuType.tag,
                        color = colors.primaryInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    KettuIconView(
                        icon = KettuIcon.Close,
                        size = 13.dp,
                        tint = colors.primaryInk,
                        modifier = Modifier.clickable { quoteText = null },
                    )
                }
            }

            // 底部独立输入框
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.subtle)
                    .border(0.5.dp, colors.line, RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (inputText.isEmpty()) {
                        Text(
                            text = KettuStrings.t("Ask a side question…"),
                            style = KettuType.body,
                            color = colors.faint,
                        )
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        textStyle = KettuType.body.copy(color = colors.ink),
                        cursorBrush = SolidColor(colors.control),
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                val canSend = inputText.isNotBlank() && host.isOnline && !answering
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (canSend) colors.control else colors.lineStrong)
                        .clickable(enabled = canSend) {
                            val q = inputText.trim()
                            val quote = quoteText?.trim()?.takeIf { it.isNotEmpty() }
                            inputText = ""
                            quoteText = null
                            sessionModel.askSideChat(question = q, quote = quote, agentId = selectedAgentId)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    KettuIconView(icon = KettuIcon.ArrowUp, size = 16.dp, tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun SideChatTurnCard(
    entry: SideChatEntry,
    onLinkClick: (String) -> Unit,
) {
    val colors = Palette.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // 提问气泡
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.subtle)
                .padding(horizontal = 11.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!entry.quote.isNullOrBlank()) {
                Text(
                    text = "> ${entry.quote!!.replace("\n", " ")}",
                    style = KettuType.tag,
                    color = colors.ink3,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(text = entry.question, style = KettuType.body.copy(fontWeight = FontWeight.Medium), color = colors.ink)
        }

        // 工具中间步提示
        if (entry.steps.isNotEmpty()) {
            Text(
                text = entry.steps.joinToString(" · ") { it.title },
                style = KettuType.tag,
                color = colors.faint,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // 回答正文
        if (entry.answer.isNotBlank()) {
            KettuMarkdown(
                markdown = entry.answer,
                onLinkClick = onLinkClick,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (entry.status == SideChatEntry.Status.ANSWERING) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DotMatrix(size = 11.dp, color = colors.fox, animated = true)
                Text(KettuStrings.t("Answering…"), style = KettuType.tag, color = colors.ink3)
            }
        } else if (entry.status == SideChatEntry.Status.FAILED && !entry.error.isNullOrBlank()) {
            SelectionContainer {
                Text(text = entry.error!!, style = KettuType.facts, color = colors.dangerStrong)
            }
        } else if (entry.status == SideChatEntry.Status.STOPPED) {
            Text(text = KettuStrings.t("Stopped"), style = KettuType.tag, color = colors.faint)
        }
    }
}

// ============================================================================
// 辅助函数：本地搜索匹配 & CLI Resume 命令构造
// ============================================================================

private fun entryMatchesQuery(entry: ThreadEntry, query: String): Boolean {
    return when (entry) {
        is ThreadEntry.User -> entry.entry.content.plainText().contains(query, ignoreCase = true)
        is ThreadEntry.Agent -> entry.entry.markdown.contains(query, ignoreCase = true)
        is ThreadEntry.Thought -> entry.entry.markdown.contains(query, ignoreCase = true)
        is ThreadEntry.Tool -> entry.entry.title.contains(query, ignoreCase = true) ||
            (entry.entry.rawInput?.contains(query, ignoreCase = true) == true)
        is ThreadEntry.Notice -> entry.entry.title.contains(query, ignoreCase = true) ||
            (entry.entry.description?.contains(query, ignoreCase = true) == true)
        is ThreadEntry.BotDispatch -> entry.entry.title.contains(query, ignoreCase = true) ||
            entry.entry.projectName.contains(query, ignoreCase = true) ||
            (entry.entry.summary?.contains(query, ignoreCase = true) == true)
        is ThreadEntry.BotHandoff -> entry.entry.botName.contains(query, ignoreCase = true) ||
            entry.entry.prompt.contains(query, ignoreCase = true) ||
            (entry.entry.summary?.contains(query, ignoreCase = true) == true)
        is ThreadEntry.BotChange -> entry.entry.bot.name.contains(query, ignoreCase = true) ||
            entry.entry.bot.handle.contains(query, ignoreCase = true) ||
            entry.entry.bot.description.contains(query, ignoreCase = true)
        is ThreadEntry.RoutineChange -> entry.entry.routine.name.contains(query, ignoreCase = true) ||
            entry.entry.routine.prompt.contains(query, ignoreCase = true) ||
            (entry.entry.before?.name?.contains(query, ignoreCase = true) == true) ||
            (entry.entry.before?.prompt?.contains(query, ignoreCase = true) == true)
        is ThreadEntry.GenUi -> entry.entry.title.contains(query, ignoreCase = true) ||
            (entry.entry.spec?.subtitle?.contains(query, ignoreCase = true) == true) ||
            (entry.entry.fallbackMarkdown?.contains(query, ignoreCase = true) == true) ||
            (entry.entry.submission?.summary?.contains(query, ignoreCase = true) == true)
        else -> false
    }
}

private fun SessionTimelineItem.displayKey(entryKeyAliases: Map<String, String>): String = when (this) {
    is SessionTimelineItem.Entry -> "entry:${entryKeyAliases[entry.id] ?: entry.id}"
    else -> stableKey
}

private fun buildCliResumeCommand(agentId: String, sessionId: String): String {
    val harness = agentId.substringBefore("~").lowercase()
    return when {
        "claude" in harness -> "claude --resume $sessionId"
        "codex" in harness -> "codex resume $sessionId"
        "opencode" in harness -> "opencode -s $sessionId"
        "gemini" in harness -> "gemini --resume $sessionId"
        else -> "kettu resume $sessionId"
    }
}

internal fun isImageFilePath(path: String): Boolean {
    val lower = path.lowercase(java.util.Locale.ROOT)
    return lower.endsWith(".png") ||
        lower.endsWith(".jpg") ||
        lower.endsWith(".jpeg") ||
        lower.endsWith(".webp") ||
        lower.endsWith(".gif") ||
        lower.endsWith(".bmp") ||
        lower.endsWith(".heic") ||
        lower.endsWith(".heif") ||
        lower.endsWith(".avif")
}

internal fun guessImageMimeType(path: String): String {
    val lower = path.lowercase(java.util.Locale.ROOT)
    return when {
        lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
        lower.endsWith(".webp") -> "image/webp"
        lower.endsWith(".gif") -> "image/gif"
        lower.endsWith(".bmp") -> "image/bmp"
        lower.endsWith(".heic") -> "image/heic"
        lower.endsWith(".heif") -> "image/heif"
        lower.endsWith(".avif") -> "image/avif"
        else -> "image/png"
    }
}

/**
 * Builds ordered path candidates for `media.read` when opening a `file://` image link from Markdown:
 * 1. Project-relative path (or decoded absolute path if outside `projectFolder`).
 * 2. Decoded absolute path (if distinct from candidate #1).
 * 3. Raw un-decoded path after `file://` (handles percent-encoded CJK paths written verbatim in thread).
 * 4. Raw `file://...` URL without fragment/query (matches threads that reference the full URI).
 */
internal fun buildMediaReadCandidatePaths(
    url: String,
    decodedPath: String,
    projectFolder: String,
): List<String> {
    val rel = relativeToProject(decodedPath, projectFolder)
    val cleanUrl = url.substringBefore('#').substringBefore('?')
    val rawAfterScheme = cleanUrl
        .removePrefix("file://localhost")
        .removePrefix("FILE://localhost")
        .removePrefix("file://")
        .removePrefix("FILE://")
    return linkedSetOf(rel, decodedPath, rawAfterScheme, cleanUrl)
        .filter { it.isNotBlank() }
}
