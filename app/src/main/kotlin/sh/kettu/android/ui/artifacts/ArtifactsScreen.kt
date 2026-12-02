package sh.kettu.android.ui.artifacts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sh.kettu.android.app.AppModel
import sh.kettu.android.app.AppRoute
import sh.kettu.android.app.HostModel
import sh.kettu.android.app.KettuStrings
import sh.kettu.android.app.NewSessionTarget
import sh.kettu.android.app.SessionRef
import sh.kettu.android.system.KettuHaptic
import sh.kettu.android.system.LocalKettuHaptics
import sh.kettu.android.theme.AgentMark
import sh.kettu.android.theme.HostSystemIcon
import sh.kettu.android.theme.KettuIcon
import sh.kettu.android.theme.KettuIconView
import sh.kettu.android.theme.KettuType
import sh.kettu.android.theme.LocalLanguageVersion
import sh.kettu.android.theme.Palette
import sh.kettu.android.ui.common.AlertDialog
import sh.kettu.android.ui.common.DotMatrix
import sh.kettu.android.ui.common.KettuButton
import sh.kettu.android.ui.common.KettuButtonStyle
import sh.kettu.android.ui.common.KettuCard
import sh.kettu.android.ui.common.KettuSectionHeader
import sh.kettu.android.ui.common.KettuTag
import sh.kettu.android.ui.common.ModalBottomSheet
import sh.kettu.android.ui.common.ProjectIconMark
import sh.kettu.android.ui.glass.LocalMainTopBarHeight
import sh.kettu.kit.client.artifactComments
import sh.kettu.kit.client.artifacts
import sh.kettu.kit.client.deleteArtifact
import sh.kettu.kit.client.publishes
import sh.kettu.kit.client.renameArtifact
import sh.kettu.kit.client.sharingStatus
import sh.kettu.kit.client.undeleteArtifact
import sh.kettu.kit.core.KettuJson
import sh.kettu.kit.core.str
import sh.kettu.kit.model.ArtifactEvent
import sh.kettu.kit.model.ArtifactKind
import sh.kettu.kit.model.ArtifactSummary
import sh.kettu.kit.model.Artifacts
import sh.kettu.kit.model.ShareAccess
import sh.kettu.kit.model.SharingStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

// ============================================================================
// Artifact 视觉语义色与辅助格式化工具（同包内供 ArtifactViewerScreen 复用）
// ============================================================================

/** Artifact 分类的语义配色（与桌面端及 iOS 端 ArtifactKinds.swift 1:1 保持一致）。 */
internal data class ArtifactKindPalette(
    val color: Color,
    val tint: Color,
    val glowPrimary: Color,
    val glowSecondary: Color,
    val tileIcon: KettuIcon,
    val symbolIcon: KettuIcon,
)

@Composable
internal fun artifactKindPalette(kind: ArtifactKind): ArtifactKindPalette {
    val isDark = Palette.colors.isDark
    val glowWeb = Color(0xFF6CC0D2)
    val glowCanvas = Color(0xFFA88BEB)
    val glowDocument = Color(0xFF7FA9F2)
    val glowSlides = Color(0xFFF2A066)
    return when (kind) {
        ArtifactKind.WEB -> ArtifactKindPalette(
            color = if (isDark) Color(0xFF6CC0D2) else Color(0xFF2D6E7E),
            tint = if (isDark) Color(0xFF1E3236) else Color(0xFFE6F2F4),
            glowPrimary = glowWeb,
            glowSecondary = glowDocument,
            tileIcon = KettuIcon.Globe,
            symbolIcon = KettuIcon.Browser,
        )
        ArtifactKind.CANVAS -> ArtifactKindPalette(
            color = if (isDark) Color(0xFFA88BEB) else Color(0xFF7653C9),
            tint = if (isDark) Color(0xFF2B2540) else Color(0xFFF1EDFB),
            glowPrimary = glowCanvas,
            glowSecondary = glowDocument,
            tileIcon = KettuIcon.Paint,
            symbolIcon = KettuIcon.Shapes,
        )
        ArtifactKind.DOCUMENT -> ArtifactKindPalette(
            color = if (isDark) Color(0xFF7FA9F2) else Color(0xFF2F6BD1),
            tint = if (isDark) Color(0xFF1F2A3D) else Color(0xFFE8F0FC),
            glowPrimary = glowDocument,
            glowSecondary = glowWeb,
            tileIcon = KettuIcon.File,
            symbolIcon = KettuIcon.Doc,
        )
        ArtifactKind.SLIDES -> ArtifactKindPalette(
            color = if (isDark) Color(0xFFF2A066) else Color(0xFFC65A14),
            tint = if (isDark) Color(0xFF3A271B) else Color(0xFFFCEFE5),
            glowPrimary = glowSlides,
            glowSecondary = glowCanvas,
            tileIcon = KettuIcon.Slides,
            symbolIcon = KettuIcon.Slides,
        )
    }
}

internal fun artifactKindShortName(kind: ArtifactKind): String = when (kind) {
    ArtifactKind.WEB -> KettuStrings.t("Page")
    ArtifactKind.CANVAS -> KettuStrings.t("Canvas")
    ArtifactKind.DOCUMENT -> KettuStrings.t("Document")
    ArtifactKind.SLIDES -> KettuStrings.t("Slides")
}

internal fun artifactKindPluralName(kind: ArtifactKind): String = when (kind) {
    ArtifactKind.WEB -> KettuStrings.t("Pages")
    ArtifactKind.CANVAS -> KettuStrings.t("Canvases")
    ArtifactKind.DOCUMENT -> KettuStrings.t("Documents")
    ArtifactKind.SLIDES -> KettuStrings.t("Slides")
}

internal fun artifactHostProjectName(host: HostModel, projectPath: String, scratch: Boolean): String {
    if (scratch || projectPath.isBlank()) return KettuStrings.t("No project")
    val matched = host.state.value.projects.firstOrNull { it.path == projectPath }
    if (matched != null && matched.name.isNotBlank()) return matched.name
    return projectPath.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifBlank { projectPath }
}

internal fun artifactHostAgentName(host: HostModel, agentId: String?): String {
    if (agentId.isNullOrBlank()) return KettuStrings.t("Agent")
    return host.state.value.agents.firstOrNull { it.id == agentId }?.name
        ?: agentId.substringBefore("~").replaceFirstChar { it.uppercase() }
}

private val FMT_HH_MM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val FMT_ZH_MD: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日", Locale.SIMPLIFIED_CHINESE)
private val FMT_EN_MD: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val FMT_ZH_YMD: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy/M/d", Locale.SIMPLIFIED_CHINESE)
private val FMT_EN_YMD: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
private val FMT_ZH_M: DateTimeFormatter = DateTimeFormatter.ofPattern("M月", Locale.SIMPLIFIED_CHINESE)
private val FMT_EN_M: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM", Locale.US)
private val FMT_ZH_YM: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月", Locale.SIMPLIFIED_CHINESE)
private val FMT_EN_YM: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)

/** 紧凑格式化 Artifact 更新时间（当天显示 HH:mm，昨天显示 Yesterday，今年显示月日，跨年含年份）。 */
internal fun formatArtifactShortTime(epochMs: Double): String {
    if (epochMs <= 0.0) return ""
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val zoned = Instant.ofEpochMilli(epochMs.toLong()).atZone(zone)
    val date = zoned.toLocalDate()
    val isZh = KettuStrings.isChinese()
    return when {
        date == today -> FMT_HH_MM.format(zoned)
        date == today.minusDays(1) -> KettuStrings.t("Yesterday")
        date.year == today.year -> (if (isZh) FMT_ZH_MD else FMT_EN_MD).format(date)
        else -> (if (isZh) FMT_ZH_YMD else FMT_EN_YMD).format(date)
    }
}

/** 按日期分组时的自然日标题。 */
private fun formatArtifactDateGroup(epochMs: Double): String {
    if (epochMs <= 0.0) return KettuStrings.t("Earlier")
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val date = Instant.ofEpochMilli(epochMs.toLong()).atZone(zone).toLocalDate()
    val dayDiff = ChronoUnit.DAYS.between(date, today)
    val isZh = KettuStrings.isChinese()
    return when {
        dayDiff == 0L -> KettuStrings.t("Today")
        dayDiff == 1L -> KettuStrings.t("Yesterday")
        dayDiff in 2L..6L -> KettuStrings.t("This week")
        date.year == today.year && date.month == today.month -> KettuStrings.t("This month")
        date.year == today.year -> (if (isZh) FMT_ZH_M else FMT_EN_M).format(date)
        else -> (if (isZh) FMT_ZH_YM else FMT_EN_YM).format(date)
    }
}

// ============================================================================
// 画廊筛选、排序与分组枚举
// ============================================================================

private enum class ArtifactTabFilter {
    ALL,
    PAGES,
    DOCUMENTS,
    SLIDES,
    CANVASES,
    TRASH,
}

private enum class ArtifactSortMode {
    NEWEST,
    TITLE,
}

private enum class ArtifactGroupMode {
    FLAT,
    PROJECT,
    DATE,
}

/** 单条渲染在画廊中的 Artifact 条目。 */
private data class GalleryArtifactItem(
    val host: HostModel,
    val artifact: ArtifactSummary,
    val access: ShareAccess? = null,
    val openComments: Int = 0,
) {
    val key: String get() = "${host.id}/${artifact.id}"
}

/** 单台主机在画廊中的拉取快照。 */
private data class HostArtifactsBucket(
    val live: List<ArtifactSummary> = emptyList(),
    val deleted: List<ArtifactSummary> = emptyList(),
    val sharing: SharingStatus? = null,
    val commentCounts: Map<String, Int> = emptyMap(),
    val loaded: Boolean = false,
    val error: String? = null,
)

/**
 * In-memory gallery cache retained across bottom-dock tab switches so returning to the Artifacts
 * tab renders cached cards immediately on frame 0 without flashing a skeleton grid mid-transition.
 */
private val ArtifactsTabBucketCache = mutableStateMapOf<String, HostArtifactsBucket>()

// ============================================================================
// 1. ArtifactsTabScreen：全主机 Artifacts 画廊主 Tab
// ============================================================================

/**
 * Artifacts 主画廊页面（1:1 复刻 iOS ArtifactsView + ArtifactCard + RecentlyDeletedView）。
 * 聚合当前筛选范围下所有在线主机的 Artifacts，支持分类胶囊、废纸篓管理、排序与分组切换、
 * 两列语义色带卡片、加载光带骨架、长按菜单操作与空状态快捷提问入口。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtifactsTabScreen(
    app: AppModel,
    onNavigate: (AppRoute) -> Unit,
) {
    val langVersion = LocalLanguageVersion.current
    val _langGuard = langVersion
    val ui by app.state.collectAsState()
    val colors = Palette.colors
    val scope = rememberCoroutineScope()

    val scopedHosts = remember(ui.hosts, ui.hostFilter) {
        val chosen = ui.hostFilter?.let { id -> ui.hosts.firstOrNull { it.id == id } }
        if (chosen != null) listOf(chosen) else ui.hosts
    }
    // 采集各主机连接状态以便连接变更时重新拉取
    val hostStates = scopedHosts.map { it to it.state.collectAsState().value }
    val hostStateById = remember(hostStates) { hostStates.associate { (h, st) -> h.id to st } }
    val onlineHosts = hostStates.filter { it.second.linkVisual == sh.kettu.android.ui.common.HostLinkVisual.Online }.map { it.first }
    val offlineHosts = hostStates.filter { it.second.linkVisual != sh.kettu.android.ui.common.HostLinkVisual.Online }.map { it.first }
    val onlineKey = onlineHosts.joinToString(",") { it.id }

    val buckets = ArtifactsTabBucketCache
    val haptic = LocalHapticFeedback.current
    var refreshing by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }

    var activeFilter by remember { mutableStateOf(ArtifactTabFilter.ALL) }
    var sortMode by remember { mutableStateOf(ArtifactSortMode.NEWEST) }
    var groupMode by remember { mutableStateOf(ArtifactGroupMode.FLAT) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedAgents by remember { mutableStateOf(emptySet<String>()) }
    var selectedProjects by remember { mutableStateOf(emptySet<String>()) }

    var showSortSheet by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var actionTarget by remember { mutableStateOf<GalleryArtifactItem?>(null) }
    var renameTarget by remember { mutableStateOf<GalleryArtifactItem?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var permanentDeleteTarget by remember { mutableStateOf<GalleryArtifactItem?>(null) }

    suspend fun loadHost(host: HostModel) {
        try {
            val (liveList, deletedList, sharing) = coroutineScope {
                val liveDeferred = async { host.client.artifacts(deleted = false) }
                val deletedDeferred = async { runCatching { host.client.artifacts(deleted = true) }.getOrDefault(emptyList()) }
                val sharingDeferred = async {
                    runCatching {
                        if (host.client.publishes()) host.client.sharingStatus() else null
                    }.getOrNull()
                }
                Triple(liveDeferred.await(), deletedDeferred.await(), sharingDeferred.await())
            }
            val prev = buckets[host.id]
            val prevCounts = prev?.commentCounts.orEmpty()
            val nextBucket = HostArtifactsBucket(
                live = liveList,
                deleted = deletedList,
                sharing = sharing,
                commentCounts = prevCounts,
                loaded = true,
                error = null,
            )
            if (prev != nextBucket) {
                buckets[host.id] = nextBucket
            }
            // Defer and throttle comment-count enrichment (4 concurrent RPCs at a time) so it never
            // competes with the tab transition animation or floods the host channel with 24 RPCs at once.
            if (liveList.isNotEmpty()) {
                scope.launch {
                    delay(260)
                    val counts = LinkedHashMap<String, Int>(prevCounts)
                    liveList.take(24).chunked(4).forEach { batch ->
                        coroutineScope {
                            batch.map { summary ->
                                async {
                                    val threads = runCatching { host.client.artifactComments(summary.id) }.getOrNull()
                                    if (threads != null) {
                                        summary.id to threads.count { !it.isResolved }
                                    } else {
                                        null
                                    }
                                }
                            }.awaitAll().filterNotNull().forEach { (id, count) ->
                                counts[id] = count
                            }
                        }
                    }
                    buckets[host.id]?.let { cur ->
                        if (cur.commentCounts != counts) {
                            buckets[host.id] = cur.copy(commentCounts = counts)
                        }
                    }
                }
            }
        } catch (e: Throwable) {
            val prev = buckets[host.id] ?: HostArtifactsBucket()
            buckets[host.id] = prev.copy(loaded = true, error = e.message ?: KettuStrings.t("Failed to load"))
        }
    }

    // 并发加载所有在线主机列表，并订阅实时变更事件；非手动刷新时等切页过渡动画落定再触发网络与大面积重组
    LaunchedEffect(onlineKey, refreshTick) {
        if (onlineHosts.isEmpty()) {
            refreshing = false
            return@LaunchedEffect
        }
        if (!refreshing) {
            // Let the 190ms bottom-dock tab glide finish at locked 120 Hz before mutating list content.
            delay(220)
        }
        coroutineScope {
            onlineHosts.map { host -> async { loadHost(host) } }.awaitAll()
        }
        refreshing = false
        // 持续监听各主机推送的 Artifact 与分享变更事件
        coroutineScope {
            for (host in onlineHosts) {
                launch {
                    host.channel.events.collect { raw ->
                        val type = raw.payload.str("type") ?: raw.name
                        if (type == "sharing.changed") {
                            val statusEl = (raw.payload as? kotlinx.serialization.json.JsonObject)?.get("status")
                            val parsed = statusEl?.let {
                                runCatching { KettuJson.decodeFromJsonElement(SharingStatus.serializer(), it) }.getOrNull()
                            }
                            if (parsed != null) {
                                buckets[host.id]?.let { cur ->
                                    if (cur.sharing != parsed) buckets[host.id] = cur.copy(sharing = parsed)
                                }
                            }
                        } else {
                            when (val ev = ArtifactEvent.fromJson(raw.payload)) {
                                is ArtifactEvent.Changed, is ArtifactEvent.Version -> loadHost(host)
                                is ArtifactEvent.Comments -> {
                                    val threads = runCatching { host.client.artifactComments(ev.id) }.getOrNull()
                                    if (threads != null) {
                                        buckets[host.id]?.let { cur ->
                                            val nextCount = threads.count { !it.isResolved }
                                            if (cur.commentCounts[ev.id] != nextCount) {
                                                val updated = cur.commentCounts.toMutableMap()
                                                updated[ev.id] = nextCount
                                                buckets[host.id] = cur.copy(commentCounts = updated)
                                            }
                                        }
                                    }
                                }
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
    }

    val isLoadingInitial = onlineHosts.isNotEmpty() && onlineHosts.any { buckets[it.id]?.loaded != true }
    val scopedBuckets = scopedHosts.map { host -> host to buckets[host.id] }

    val allLiveItems = remember(scopedBuckets) {
        scopedBuckets.flatMap { (host, bucket) ->
            if (bucket == null) return@flatMap emptyList()
            bucket.live.map { art ->
                GalleryArtifactItem(
                    host = host,
                    artifact = art,
                    access = bucket.sharing?.page(art.id)?.access,
                    openComments = bucket.commentCounts[art.id] ?: 0,
                )
            }
        }
    }
    val allTrashItems = remember(scopedBuckets) {
        scopedBuckets.flatMap { (host, bucket) ->
            if (bucket == null) return@flatMap emptyList()
            bucket.deleted.map { art ->
                GalleryArtifactItem(host = host, artifact = art, access = null, openComments = 0)
            }
        }
    }

    val activeSourceItems = if (activeFilter == ArtifactTabFilter.TRASH) allTrashItems else allLiveItems

    val filteredItems = remember(
        activeSourceItems,
        activeFilter,
        sortMode,
        searchQuery,
        selectedAgents,
        selectedProjects,
    ) {
        val q = searchQuery.trim().lowercase()
        val filtered = activeSourceItems.filter { item ->
            val kindOk = when (activeFilter) {
                ArtifactTabFilter.ALL, ArtifactTabFilter.TRASH -> true
                ArtifactTabFilter.PAGES -> item.artifact.kind == ArtifactKind.WEB
                ArtifactTabFilter.DOCUMENTS -> item.artifact.kind == ArtifactKind.DOCUMENT
                ArtifactTabFilter.SLIDES -> item.artifact.kind == ArtifactKind.SLIDES
                ArtifactTabFilter.CANVASES -> item.artifact.kind == ArtifactKind.CANVAS
            }
            if (!kindOk) return@filter false
            if (q.isNotEmpty() && !item.artifact.title.lowercase().contains(q)) return@filter false
            val agentId = item.host.sessionSummary(item.artifact.sessionId)?.agentId.orEmpty()
            if (selectedAgents.isNotEmpty() && agentId !in selectedAgents) return@filter false
            val projKey = "${item.host.id}|${if (item.artifact.scratch) "" else item.artifact.project}"
            if (selectedProjects.isNotEmpty() && projKey !in selectedProjects) return@filter false
            true
        }
        when (sortMode) {
            ArtifactSortMode.NEWEST -> filtered.sortedByDescending { it.artifact.deletedAt ?: it.artifact.updatedAt }
            ArtifactSortMode.TITLE -> filtered.sortedBy { it.artifact.title.lowercase() }
        }
    }

    val writingItems = remember(allLiveItems) { allLiveItems.filter { it.artifact.editing.isNotEmpty() } }
    val filteredPairs = remember(filteredItems) { filteredItems.chunked(2) }
    val projectGroups = remember(filteredItems, groupMode) {
        if (groupMode != ArtifactGroupMode.PROJECT) emptyList()
        else filteredItems.groupBy { item ->
            "${item.host.id}|${if (item.artifact.scratch) "" else item.artifact.project}"
        }.values.map { list -> list to list.chunked(2) }
    }
    val dateGroups = remember(filteredItems, groupMode, langVersion) {
        if (groupMode != ArtifactGroupMode.DATE) emptyList()
        else filteredItems.groupBy { formatArtifactDateGroup(it.artifact.updatedAt) }
            .entries.map { (label, list) -> Triple(label, list.size, list.chunked(2)) }
    }
    val hasActiveSubFilters = selectedAgents.isNotEmpty() || selectedProjects.isNotEmpty() || searchQuery.isNotBlank()
    val nothingAnywhere = !isLoadingInitial && allLiveItems.isEmpty() && allTrashItems.isEmpty() && onlineHosts.isNotEmpty()

    val mainTopBarHeight = LocalMainTopBarHeight.current
    val pullRefreshState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            refreshing = true
            refreshTick++
        },
        state = pullRefreshState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullRefreshState,
                isRefreshing = refreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = mainTopBarHeight),
            )
        },
        modifier = Modifier
            .fillMaxSize()
            .background(colors.app),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = mainTopBarHeight + 8.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            // 空库状态：引导用户通过新建会话向 Agent 请求产物
            if (nothingAnywhere) {
                item(key = "empty_library") {
                    ArtifactsEmptyGuide(onNavigate = onNavigate)
                }
            } else {
                // 顶部问候标题与状态行
                item(key = "header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val titleText = when {
                                isLoadingInitial -> KettuStrings.t("Artifacts")
                                activeFilter == ArtifactTabFilter.TRASH ->
                                    "${KettuStrings.t("Recently deleted")} · ${allTrashItems.size}"
                                else -> KettuStrings.tf("%lld artifacts", filteredItems.size)
                            }
                            Text(
                                text = titleText,
                                style = KettuType.hello,
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(3.dp))
                            when {
                                isLoadingInitial -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(12.dp),
                                            strokeWidth = 1.6.dp,
                                            color = colors.ink3,
                                        )
                                        Text(
                                            text = KettuStrings.t("Reading the artifacts…"),
                                            style = KettuType.facts,
                                            color = colors.ink3,
                                        )
                                    }
                                }
                                writingItems.isNotEmpty() -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        DotMatrix(size = 12.dp)
                                        Text(
                                            text = KettuStrings.tf("%lld is being written", writingItems.size),
                                            style = KettuType.facts.copy(fontWeight = FontWeight.Medium),
                                            color = colors.ink,
                                        )
                                    }
                                }
                                else -> {
                                    Text(
                                        text = KettuStrings.t("Pages, documents, and decks created in your sessions."),
                                        style = KettuType.facts,
                                        color = colors.ink3,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        if (scopedHosts.isNotEmpty()) {
                            val haptics = LocalKettuHaptics.current
                            Spacer(Modifier.width(8.dp))
                            // 标题快速筛选切换按钮
                            RoundToolIconButton(
                                icon = KettuIcon.Search,
                                active = searchOpen || searchQuery.isNotBlank(),
                                contentDescription = KettuStrings.t("Filter by title"),
                                onClick = {
                                    haptics.perform(KettuHaptic.Tick)
                                    searchOpen = !searchOpen
                                    if (!searchOpen) searchQuery = ""
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                            // 手动刷新按钮
                            RoundToolIconButton(
                                icon = KettuIcon.Refresh,
                                active = refreshing,
                                contentDescription = KettuStrings.t("Refresh"),
                                onClick = {
                                    haptics.perform(KettuHaptic.Tick)
                                    refreshing = true
                                    refreshTick++
                                },
                            )
                        }
                    }
                }

                // 可展开标题搜索框
                if (scopedHosts.isNotEmpty()) {
                item(key = "search_bar") {
                    AnimatedVisibility(visible = searchOpen) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.subtle)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            KettuIconView(icon = KettuIcon.Search, size = 16.dp, tint = colors.ink3)
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = KettuStrings.t("Filter by title"),
                                        style = KettuType.button,
                                        color = colors.faint,
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = KettuType.button.copy(color = colors.ink),
                                    cursorBrush = SolidColor(colors.control),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                KettuIconView(
                                    icon = KettuIcon.XCircle,
                                    size = 16.dp,
                                    tint = colors.ink3,
                                    modifier = Modifier.clickable { searchQuery = "" },
                                )
                            }
                        }
                    }
                }

                // 顶部分类胶囊栏 + 右侧筛选与排序分组圆形按钮
                item(key = "filter_bar") {
                    val haptics = LocalKettuHaptics.current
                    val chipScrollState = rememberScrollState()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(chipScrollState)
                                    .padding(start = 16.dp, end = 24.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val chips = listOf(
                                    ArtifactTabFilter.ALL to KettuStrings.t("All"),
                                    ArtifactTabFilter.PAGES to KettuStrings.t("Pages"),
                                    ArtifactTabFilter.DOCUMENTS to KettuStrings.t("Documents"),
                                    ArtifactTabFilter.SLIDES to KettuStrings.t("Slides"),
                                    ArtifactTabFilter.CANVASES to KettuStrings.t("Canvases"),
                                    ArtifactTabFilter.TRASH to if (allTrashItems.isNotEmpty()) {
                                        "${KettuStrings.t("Trash")} ${allTrashItems.size}"
                                    } else {
                                        KettuStrings.t("Trash")
                                    },
                                )
                                chips.forEach { (kind, label) ->
                                    ArtifactFilterChip(
                                        label = label,
                                        selected = activeFilter == kind,
                                        danger = kind == ArtifactTabFilter.TRASH,
                                        onClick = {
                                            if (activeFilter != kind) haptics.perform(KettuHaptic.Tick)
                                            activeFilter = kind
                                        },
                                    )
                                }
                            }
                            if (chipScrollState.canScrollBackward) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .width(16.dp)
                                        .height(34.dp)
                                        .background(Brush.horizontalGradient(listOf(colors.app, Color.Transparent))),
                                )
                            }
                            if (chipScrollState.canScrollForward) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .width(28.dp)
                                        .height(34.dp)
                                        .background(Brush.horizontalGradient(listOf(Color.Transparent, colors.app))),
                                )
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        Row(
                            modifier = Modifier.padding(end = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RoundToolIconButton(
                                icon = KettuIcon.Filter,
                                active = selectedAgents.isNotEmpty() || selectedProjects.isNotEmpty(),
                                contentDescription = KettuStrings.t("Filter"),
                                onClick = {
                                    haptics.perform(KettuHaptic.Tick)
                                    showFilterSheet = true
                                },
                            )
                            RoundToolIconButton(
                                icon = KettuIcon.Sort,
                                active = sortMode != ArtifactSortMode.NEWEST || groupMode != ArtifactGroupMode.FLAT,
                                contentDescription = KettuStrings.t("Sort and layout"),
                                onClick = {
                                    haptics.perform(KettuHaptic.Tick)
                                    showSortSheet = true
                                },
                            )
                        }
                    }
                }
                }

                // 加载态骨架卡片（2 列 × 3 行带 1.5s 扫光动画）
                if (isLoadingInitial && allLiveItems.isEmpty()) {
                    item(key = "skeleton_grid") {
                        ArtifactSkeletonGrid()
                    }
                } else if (scopedHosts.isEmpty()) {
                    item(key = "no_hosts") {
                        KettuCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Text(
                                text = KettuStrings.t("No computer yet"),
                                style = KettuType.rowTitle,
                                color = colors.ink,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = KettuStrings.t("Artifacts show here once a computer is added."),
                                style = KettuType.facts,
                                color = colors.ink3,
                            )
                            Spacer(Modifier.height(12.dp))
                            KettuButton(
                                text = KettuStrings.t("Add a computer"),
                                icon = KettuIcon.Plus,
                                onClick = { onNavigate(AppRoute.AddComputer) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                } else if (filteredItems.isEmpty()) {
                    item(key = "empty_filtered") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            KettuIconView(
                                icon = if (activeFilter == ArtifactTabFilter.TRASH) KettuIcon.Trash else KettuIcon.Artifacts,
                                size = 32.dp,
                                tint = colors.faint,
                            )
                            Text(
                                text = if (activeFilter == ArtifactTabFilter.TRASH) {
                                    KettuStrings.t("Recently deleted is empty.")
                                } else {
                                    KettuStrings.t("No artifact matches these filters.")
                                },
                                style = KettuType.rowTitle,
                                color = colors.ink2,
                            )
                            if (activeFilter != ArtifactTabFilter.ALL || hasActiveSubFilters) {
                                KettuButton(
                                    text = KettuStrings.t("Clear filters"),
                                    style = KettuButtonStyle.Subtle,
                                    compact = true,
                                    onClick = {
                                        activeFilter = ArtifactTabFilter.ALL
                                        selectedAgents = emptySet()
                                        selectedProjects = emptySet()
                                        searchQuery = ""
                                    },
                                )
                            }
                        }
                    }
                } else if (activeFilter == ArtifactTabFilter.TRASH) {
                    // 废纸篓提示脚注 + 两列废纸篓网格
                    item(key = "trash_note", contentType = "note") {
                        Text(
                            text = KettuStrings.t("Items stay in Recently deleted for 30 days, then are permanently deleted with all versions."),
                            style = KettuType.facts,
                            color = colors.ink3,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        )
                    }
                    items(
                        items = filteredPairs,
                        key = { row -> "trash_" + row.joinToString("_") { it.key } },
                        contentType = { "artifact_row" },
                    ) { pair ->
                        ArtifactTwoColumnRow(
                            pair = pair,
                            showHostName = scopedHosts.size > 1,
                            inTrash = true,
                            sessionTagId = null,
                            haptic = haptic,
                            onClick = { item ->
                                onNavigate(AppRoute.Artifact(item.host.id, item.artifact.id))
                            },
                            onLongClick = { item -> actionTarget = item },
                        )
                    }
                } else {
                    // 按分组模式（Flat / By project / By date）渲染 2 列网格
                    when (groupMode) {
                        ArtifactGroupMode.FLAT -> {
                            items(
                                items = filteredPairs,
                                key = { row -> "flat_" + row.joinToString("_") { it.key } },
                                contentType = { "artifact_row" },
                            ) { pair ->
                                ArtifactTwoColumnRow(
                                    pair = pair,
                                    showHostName = scopedHosts.size > 1,
                                    inTrash = false,
                                    sessionTagId = null,
                                    haptic = haptic,
                                    onClick = { item ->
                                        onNavigate(AppRoute.Artifact(item.host.id, item.artifact.id))
                                    },
                                    onLongClick = { item -> actionTarget = item },
                                )
                            }
                        }
                        ArtifactGroupMode.PROJECT -> {
                            projectGroups.forEach { (groupItems, pairs) ->
                                val first = groupItems.first()
                                val projTitle = artifactHostProjectName(
                                    first.host,
                                    first.artifact.project,
                                    first.artifact.scratch,
                                )
                                val projIcon = if (first.artifact.scratch) {
                                    null
                                } else {
                                    hostStateById[first.host.id]?.projectIcon(first.artifact.project)
                                }
                                item(
                                    key = "proj_hdr_${first.host.id}_${first.artifact.project}_${first.artifact.scratch}",
                                    contentType = "project_header",
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (first.artifact.scratch) {
                                            KettuIconView(icon = KettuIcon.Chat, size = 14.dp, tint = colors.ink3)
                                        } else {
                                            ProjectIconMark(
                                                icon = projIcon,
                                                size = 15.dp,
                                                defaultTint = colors.folder,
                                                iconDefaultTint = colors.iconInk,
                                            )
                                        }
                                        Text(
                                            text = projTitle,
                                            style = KettuType.section,
                                            color = colors.ink2,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        Text(
                                            text = groupItems.size.toString(),
                                            style = KettuType.facts,
                                            color = colors.faint,
                                        )
                                        Spacer(Modifier.weight(1f))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            HostSystemIcon(
                                                system = first.host.state.value.effectiveSystem,
                                                size = 12.dp,
                                                tint = colors.ink3,
                                            )
                                            Text(
                                                text = first.host.state.value.name,
                                                style = KettuType.facts,
                                                color = colors.ink3,
                                            )
                                        }
                                    }
                                }
                                items(
                                    items = pairs,
                                    key = { row -> "proj_" + row.joinToString("_") { it.key } },
                                    contentType = { "artifact_row" },
                                ) { pair ->
                                    ArtifactTwoColumnRow(
                                        pair = pair,
                                        showHostName = false,
                                        inTrash = false,
                                        sessionTagId = null,
                                        haptic = haptic,
                                        onClick = { item ->
                                            onNavigate(AppRoute.Artifact(item.host.id, item.artifact.id))
                                        },
                                        onLongClick = { item -> actionTarget = item },
                                    )
                                }
                            }
                        }
                        ArtifactGroupMode.DATE -> {
                            dateGroups.forEach { (dateLabel, count, pairs) ->
                                item(key = "date_hdr_$dateLabel", contentType = "date_header") {
                                    KettuSectionHeader(
                                        title = dateLabel,
                                        count = count,
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                }
                                items(
                                    items = pairs,
                                    key = { row -> "date_${dateLabel}_" + row.joinToString("_") { it.key } },
                                    contentType = { "artifact_row" },
                                ) { pair ->
                                    ArtifactTwoColumnRow(
                                        pair = pair,
                                        showHostName = scopedHosts.size > 1,
                                        inTrash = false,
                                        sessionTagId = null,
                                        haptic = haptic,
                                        onClick = { item ->
                                            onNavigate(AppRoute.Artifact(item.host.id, item.artifact.id))
                                        },
                                        onLongClick = { item -> actionTarget = item },
                                    )
                                }
                            }
                        }
                    }
                }

                // 离线主机与读取失败提示行
                offlineHosts.forEach { host ->
                    item(key = "offline_${host.id}") {
                        Text(
                            text = KettuStrings.tf("%@ is offline. Its artifacts show here once it is back.", host.state.value.name),
                            style = KettuType.facts,
                            color = colors.ink3,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        )
                    }
                }
                onlineHosts.forEach { host ->
                    val err = buckets[host.id]?.error
                    if (!err.isNullOrBlank()) {
                        item(key = "err_${host.id}") {
                            SelectionContainer {
                                Text(
                                    text = "${host.state.value.name}: $err",
                                    style = KettuType.facts,
                                    color = colors.danger,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 排序与分组选择 BottomSheet
    if (showSortSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSortSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.card,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = KettuStrings.t("Sort"),
                    style = KettuType.section,
                    color = colors.ink3,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
                SheetCheckRow(
                    icon = KettuIcon.Clock,
                    title = KettuStrings.t("Newest"),
                    checked = sortMode == ArtifactSortMode.NEWEST,
                    onClick = { sortMode = ArtifactSortMode.NEWEST },
                )
                SheetCheckRow(
                    icon = KettuIcon.Text,
                    title = KettuStrings.t("Title"),
                    checked = sortMode == ArtifactSortMode.TITLE,
                    onClick = { sortMode = ArtifactSortMode.TITLE },
                )
                HorizontalDivider(color = colors.line, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 6.dp))
                Text(
                    text = KettuStrings.t("Layout"),
                    style = KettuType.section,
                    color = colors.ink3,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
                SheetCheckRow(
                    icon = KettuIcon.Grid,
                    title = KettuStrings.t("Flat"),
                    checked = groupMode == ArtifactGroupMode.FLAT,
                    onClick = { groupMode = ArtifactGroupMode.FLAT },
                )
                SheetCheckRow(
                    icon = KettuIcon.Folder,
                    title = KettuStrings.t("By project"),
                    checked = groupMode == ArtifactGroupMode.PROJECT,
                    onClick = { groupMode = ArtifactGroupMode.PROJECT },
                )
                SheetCheckRow(
                    icon = KettuIcon.Calendar,
                    title = KettuStrings.t("By date"),
                    checked = groupMode == ArtifactGroupMode.DATE,
                    onClick = { groupMode = ArtifactGroupMode.DATE },
                )
                Spacer(Modifier.height(18.dp))
            }
        }
    }

    // 按 Agent / 项目筛选 BottomSheet
    if (showFilterSheet) {
        val agentChoices = remember(allLiveItems) {
            allLiveItems.mapNotNull { item ->
                val aid = item.host.sessionSummary(item.artifact.sessionId)?.agentId ?: return@mapNotNull null
                aid to artifactHostAgentName(item.host, aid)
            }.distinctBy { it.first }.sortedBy { it.second }
        }
        val projectChoices = remember(allLiveItems, scopedHosts.size, hostStateById) {
            allLiveItems.map { item ->
                val key = "${item.host.id}|${if (item.artifact.scratch) "" else item.artifact.project}"
                val pName = artifactHostProjectName(item.host, item.artifact.project, item.artifact.scratch)
                val hostState = hostStateById[item.host.id]
                val display = if (scopedHosts.size > 1) "$pName · ${hostState?.name ?: item.host.knownHost.name}" else pName
                val pIcon = if (item.artifact.scratch) null else hostState?.projectIcon(item.artifact.project)
                Triple(key, display, Pair(item.artifact.scratch, pIcon))
            }.distinctBy { it.first }.sortedBy { it.second }
        }
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.card,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = KettuStrings.t("Filter"),
                        style = KettuType.navTitle,
                        color = colors.ink,
                        modifier = Modifier.weight(1f),
                    )
                    if (selectedAgents.isNotEmpty() || selectedProjects.isNotEmpty()) {
                        Text(
                            text = KettuStrings.t("Reset"),
                            style = KettuType.buttonSmall,
                            color = colors.control,
                            modifier = Modifier
                                .clickable {
                                    selectedAgents = emptySet()
                                    selectedProjects = emptySet()
                                }
                                .padding(6.dp),
                        )
                    }
                }
                if (agentChoices.isNotEmpty()) {
                    Text(
                        text = KettuStrings.t("Agent"),
                        style = KettuType.section,
                        color = colors.ink3,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                    SheetCheckRow(
                        icon = KettuIcon.Bot,
                        title = KettuStrings.t("Any agent"),
                        checked = selectedAgents.isEmpty(),
                        onClick = { selectedAgents = emptySet() },
                    )
                    agentChoices.forEach { (aid, name) ->
                        val checked = aid in selectedAgents
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedAgents = if (checked) selectedAgents - aid else selectedAgents + aid
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AgentMark(agentId = aid, size = 18.dp)
                            Text(
                                text = name,
                                style = KettuType.rowTitle,
                                color = colors.ink,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (checked) {
                                KettuIconView(icon = KettuIcon.Check, size = 18.dp, tint = colors.control)
                            }
                        }
                    }
                }
                if (projectChoices.isNotEmpty()) {
                    HorizontalDivider(color = colors.line, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 6.dp))
                    Text(
                        text = KettuStrings.t("Project"),
                        style = KettuType.section,
                        color = colors.ink3,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                    SheetCheckRow(
                        icon = KettuIcon.FolderLibrary,
                        title = KettuStrings.t("All projects"),
                        checked = selectedProjects.isEmpty(),
                        onClick = { selectedProjects = emptySet() },
                    )
                    projectChoices.forEach { (key, label, meta) ->
                        val checked = key in selectedProjects
                        val (isScratch, projectIcon) = meta
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedProjects = if (checked) selectedProjects - key else selectedProjects + key
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (isScratch) {
                                KettuIconView(icon = KettuIcon.Chat, size = 18.dp, tint = colors.iconInk)
                            } else {
                                ProjectIconMark(
                                    icon = projectIcon,
                                    size = 18.dp,
                                    defaultTint = colors.folder,
                                    iconDefaultTint = colors.iconInk,
                                )
                            }
                            Text(
                                text = label,
                                style = KettuType.rowTitle,
                                color = colors.ink,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (checked) {
                                KettuIconView(icon = KettuIcon.Check, size = 18.dp, tint = colors.control)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }

    // 长按操作菜单 BottomSheet（重命名、打开关联会话、版本、评论、分享、移入废纸篓/恢复/永久删除）
    actionTarget?.let { item ->
        val isDeleted = item.artifact.deletedAt != null
        ModalBottomSheet(
            onDismissRequest = { actionTarget = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.card,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.artifact.title,
                    style = KettuType.navTitle,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
                HorizontalDivider(color = colors.line, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 4.dp))
                if (isDeleted) {
                    SheetActionRow(
                        icon = KettuIcon.Undo,
                        title = KettuStrings.t("Restore"),
                        onClick = {
                            actionTarget = null
                            scope.launch {
                                runCatching { item.host.client.undeleteArtifact(item.artifact.id) }
                                    .onSuccess {
                                        loadHost(item.host)
                                        app.showToast(KettuStrings.t("Restored"))
                                    }
                                    .onFailure { app.showToast(it.message ?: KettuStrings.t("Failed")) }
                            }
                        },
                    )
                    SheetActionRow(
                        icon = KettuIcon.Trash,
                        title = KettuStrings.t("Delete permanently…"),
                        danger = true,
                        onClick = {
                            actionTarget = null
                            permanentDeleteTarget = item
                        },
                    )
                } else {
                    SheetActionRow(
                        icon = KettuIcon.Rename,
                        title = KettuStrings.t("Rename…"),
                        onClick = {
                            actionTarget = null
                            renameDraft = item.artifact.title
                            renameTarget = item
                        },
                    )
                    if (item.artifact.sessionId.isNotBlank() && !item.artifact.isImported) {
                        SheetActionRow(
                            icon = KettuIcon.Chat,
                            title = KettuStrings.t("Open session"),
                            onClick = {
                                actionTarget = null
                                onNavigate(AppRoute.Session(SessionRef(item.host.id, item.artifact.sessionId)))
                            },
                        )
                    }
                    SheetActionRow(
                        icon = KettuIcon.History,
                        title = KettuStrings.t("Version history"),
                        onClick = {
                            actionTarget = null
                            onNavigate(AppRoute.Artifact(item.host.id, item.artifact.id, initialSheet = "versions"))
                        },
                    )
                    SheetActionRow(
                        icon = KettuIcon.Comment,
                        title = KettuStrings.t("Comments"),
                        onClick = {
                            actionTarget = null
                            onNavigate(AppRoute.Artifact(item.host.id, item.artifact.id, initialSheet = "comments"))
                        },
                    )
                    SheetActionRow(
                        icon = KettuIcon.Share,
                        title = KettuStrings.t("Share"),
                        onClick = {
                            actionTarget = null
                            onNavigate(AppRoute.Artifact(item.host.id, item.artifact.id, initialSheet = "share"))
                        },
                    )
                    HorizontalDivider(color = colors.line, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 4.dp))
                    SheetActionRow(
                        icon = KettuIcon.Trash,
                        title = KettuStrings.t("Move to Recently deleted"),
                        danger = true,
                        onClick = {
                            actionTarget = null
                            scope.launch {
                                runCatching { item.host.client.deleteArtifact(item.artifact.id, permanently = false) }
                                    .onSuccess {
                                        loadHost(item.host)
                                        app.showToast(
                                            message = KettuStrings.t("Moved to Recently deleted"),
                                            actionLabel = KettuStrings.t("Undo"),
                                            onAction = {
                                                scope.launch {
                                                    runCatching { item.host.client.undeleteArtifact(item.artifact.id) }
                                                    loadHost(item.host)
                                                }
                                            },
                                        )
                                    }
                                    .onFailure { app.showToast(it.message ?: KettuStrings.t("Failed")) }
                            }
                        },
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // 重命名对话框
    renameTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = colors.card,
            title = { Text(KettuStrings.t("Rename artifact"), style = KettuType.navTitle, color = colors.ink) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { if (it.length <= Artifacts.TITLE_CHARS) renameDraft = it },
                    singleLine = true,
                    placeholder = { Text(KettuStrings.t("Title")) },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = renameDraft.trim().isNotEmpty(),
                    onClick = {
                        val trimmed = renameDraft.trim()
                        renameTarget = null
                        scope.launch {
                            runCatching { item.host.client.renameArtifact(item.artifact.id, trimmed) }
                                .onSuccess { loadHost(item.host) }
                                .onFailure { app.showToast(it.message ?: KettuStrings.t("Failed")) }
                        }
                    },
                ) {
                    Text(KettuStrings.t("Rename"), color = colors.control)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(KettuStrings.t("Cancel"), color = colors.ink2)
                }
            },
        )
    }

    // 永久删除二次确认对话框
    permanentDeleteTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { permanentDeleteTarget = null },
            containerColor = colors.card,
            title = { Text(KettuStrings.t("Delete permanently?"), style = KettuType.navTitle, color = colors.ink) },
            text = {
                Text(
                    text = KettuStrings.tf("“%@” and all of its versions will be permanently deleted. This can't be undone.", item.artifact.title),
                    style = KettuType.body,
                    color = colors.ink2,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        permanentDeleteTarget = null
                        scope.launch {
                            runCatching { item.host.client.deleteArtifact(item.artifact.id, permanently = true) }
                                .onSuccess {
                                    loadHost(item.host)
                                    app.showToast(KettuStrings.t("Deleted"))
                                }
                                .onFailure { app.showToast(it.message ?: KettuStrings.t("Failed")) }
                        }
                    },
                ) {
                    Text(KettuStrings.t("Delete"), color = colors.dangerStrong)
                }
            },
            dismissButton = {
                TextButton(onClick = { permanentDeleteTarget = null }) {
                    Text(KettuStrings.t("Cancel"), color = colors.ink2)
                }
            },
        )
    }
}

// ============================================================================
// 2. SessionArtifactsPanelScreen：单会话 / 项目 Artifacts 面板页
// ============================================================================

/**
 * 单个会话产出的 Artifacts 面板页。
 * 展示该会话（及所在项目）创建的全部 Artifact，标出「This session」，点击进入 ArtifactViewerScreen。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionArtifactsPanelScreen(
    app: AppModel,
    host: HostModel,
    sessionRef: SessionRef,
    onBack: () -> Unit,
    onNavigate: (AppRoute) -> Unit,
) {
    val langVersion = LocalLanguageVersion.current
    val _langGuard = langVersion
    val colors = Palette.colors
    val hostUi by host.state.collectAsState()
    val summary = host.sessionSummary(sessionRef.sessionId)
    val projectPath = summary?.projectPath.orEmpty()
    val projectName = artifactHostProjectName(host, projectPath, summary?.scratch == true)

    var allArtifacts by remember { mutableStateOf<List<ArtifactSummary>>(emptyList()) }
    var sharing by remember { mutableStateOf<SharingStatus?>(null) }
    var commentCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var onlyThisSession by remember { mutableStateOf(true) }
    var reloadTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(host.id, sessionRef.sessionId, reloadTick) {
        loading = true
        error = null
        runCatching {
            val list = host.client.artifacts(deleted = false)
            val sh = runCatching { if (host.client.publishes()) host.client.sharingStatus() else null }.getOrNull()
            allArtifacts = list
            sharing = sh
            // 若当前会话尚无产物但同项目下有产物，自动切到展示同项目产物，避免空屏幕
            if (list.none { it.sessionId == sessionRef.sessionId } &&
                projectPath.isNotBlank() &&
                list.any { it.project == projectPath && !it.scratch }
            ) {
                onlyThisSession = false
            }
            val relevant = list.filter {
                it.sessionId == sessionRef.sessionId || (projectPath.isNotBlank() && it.project == projectPath && !it.scratch)
            }
            val counts = LinkedHashMap<String, Int>()
            coroutineScope {
                relevant.take(20).map { art ->
                    async {
                        val threads = runCatching { host.client.artifactComments(art.id) }.getOrNull()
                        if (threads != null) art.id to threads.count { !it.isResolved } else null
                    }
                }.awaitAll().filterNotNull().forEach { (id, cnt) -> counts[id] = cnt }
            }
            commentCounts = counts
        }.onFailure {
            error = it.message ?: KettuStrings.t("Failed to load")
        }
        loading = false
    }

    val sessionItems = remember(allArtifacts, sharing, commentCounts, sessionRef.sessionId) {
        allArtifacts
            .filter { it.sessionId == sessionRef.sessionId }
            .sortedByDescending { it.updatedAt }
            .map { art ->
                GalleryArtifactItem(
                    host = host,
                    artifact = art,
                    access = sharing?.page(art.id)?.access,
                    openComments = commentCounts[art.id] ?: 0,
                )
            }
    }

    val projectItems = remember(allArtifacts, sharing, commentCounts, projectPath, sessionRef.sessionId) {
        allArtifacts
            .filter {
                it.sessionId == sessionRef.sessionId ||
                    (projectPath.isNotBlank() && it.project == projectPath && !it.scratch)
            }
            .sortedByDescending { it.updatedAt }
            .map { art ->
                GalleryArtifactItem(
                    host = host,
                    artifact = art,
                    access = sharing?.page(art.id)?.access,
                    openComments = commentCounts[art.id] ?: 0,
                )
            }
    }

    val shownItems = if (onlyThisSession) sessionItems else projectItems

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.app),
    ) {
        // 顶部导航栏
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
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(colors.card)
                        .border(0.5.dp, colors.line, CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    KettuIconView(icon = KettuIcon.Back, size = 18.dp, tint = colors.ink)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = KettuStrings.t("Artifacts"),
                        style = KettuType.navTitle,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = summary?.title?.takeIf { it.isNotBlank() } ?: projectName,
                        style = KettuType.facts,
                        color = colors.ink3,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                RoundToolIconButton(
                    icon = KettuIcon.Refresh,
                    active = loading,
                    contentDescription = KettuStrings.t("Refresh"),
                    onClick = { reloadTick++ },
                )
            }
            HorizontalDivider(color = colors.lineSubtle, thickness = 0.5.dp)
        }

        // 会话 / 项目范围切换胶囊
        if (projectPath.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArtifactFilterChip(
                    label = "${KettuStrings.t("This session")} (${sessionItems.size})",
                    selected = onlyThisSession,
                    onClick = { onlyThisSession = true },
                )
                ArtifactFilterChip(
                    label = "${KettuStrings.t("In this project")} (${projectItems.size})",
                    selected = !onlyThisSession,
                    onClick = { onlyThisSession = false },
                )
            }
        }

        if (loading) {
            ArtifactSkeletonGrid()
        } else if (error != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SelectionContainer {
                    Text(text = error.orEmpty(), style = KettuType.facts, color = colors.danger)
                }
                KettuButton(
                    text = KettuStrings.t("Retry"),
                    style = KettuButtonStyle.Subtle,
                    compact = true,
                    onClick = { reloadTick++ },
                )
            }
        } else if (shownItems.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KettuIconView(icon = KettuIcon.Artifacts, size = 32.dp, tint = colors.faint)
                Text(
                    text = KettuStrings.t("No artifacts in this session yet"),
                    style = KettuType.rowTitle,
                    color = colors.ink2,
                )
                Text(
                    text = KettuStrings.t("Ask the agent for a report, a deck or a prototype."),
                    style = KettuType.facts,
                    color = colors.ink3,
                )
            }
        } else {
            val haptic = LocalHapticFeedback.current
            val shownPairs = remember(shownItems) { shownItems.chunked(2) }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 36.dp),
            ) {
                items(
                    items = shownPairs,
                    key = { row -> "sess_art_" + row.joinToString("_") { it.key } },
                    contentType = { "artifact_row" },
                ) { pair ->
                    ArtifactTwoColumnRow(
                        pair = pair,
                        showHostName = false,
                        inTrash = false,
                        sessionTagId = sessionRef.sessionId,
                        haptic = haptic,
                        onClick = { item ->
                            onNavigate(AppRoute.Artifact(host.id, item.artifact.id))
                        },
                        onLongClick = { item ->
                            onNavigate(AppRoute.Artifact(host.id, item.artifact.id, initialSheet = "versions"))
                        },
                    )
                }
            }
        }
        // 保持 hostUi 订阅避免未使用告警
        if (hostUi.id.isEmpty()) Spacer(Modifier.height(0.dp))
    }
}

// ============================================================================
// 画廊卡片与视觉子组件
// ============================================================================

private val ArtifactCardShape = RoundedCornerShape(16.dp)
private val ArtifactPanelShape = RoundedCornerShape(11.dp)

@Composable
private fun ArtifactTwoColumnRow(
    pair: List<GalleryArtifactItem>,
    showHostName: Boolean,
    inTrash: Boolean,
    sessionTagId: String?,
    haptic: HapticFeedback,
    onClick: (GalleryArtifactItem) -> Unit,
    onLongClick: (GalleryArtifactItem) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        pair.forEach { item ->
            ArtifactGalleryCard(
                item = item,
                showHostName = showHostName,
                inTrash = inTrash,
                isFromThisSession = sessionTagId != null && item.artifact.sessionId == sessionTagId,
                haptic = haptic,
                onClick = { onClick(item) },
                onLongClick = { onLongClick(item) },
                modifier = Modifier.weight(1f),
            )
        }
        if (pair.size == 1) {
            Spacer(Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArtifactGalleryCard(
    item: GalleryArtifactItem,
    showHostName: Boolean,
    inTrash: Boolean,
    isFromThisSession: Boolean,
    haptic: HapticFeedback,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Palette.colors
    val haptics = LocalKettuHaptics.current
    val art = item.artifact
    val kindPal = artifactKindPalette(art.kind)
    val agentId = remember(item.host, art.sessionId) { item.host.sessionSummary(art.sessionId)?.agentId }
    val projectName = remember(item.host, art.project, art.scratch) {
        artifactHostProjectName(item.host, art.project, art.scratch)
    }
    val versionLabel = if (art.kind == ArtifactKind.CANVAS && art.pages >= 2) {
        KettuStrings.tf("%lld pages", art.pages)
    } else {
        "v${art.version}"
    }
    val timeLabel = remember(art.updatedAt) { formatArtifactShortTime(art.updatedAt) }

    Column(
        modifier = modifier
            .clip(ArtifactCardShape)
            .background(colors.card)
            .border(0.5.dp, colors.line, ArtifactCardShape)
            .combinedClickable(
                onClick = {
                    haptics.perform(KettuHaptic.Tick)
                    onClick()
                },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .padding(12.dp)
            .alpha(if (inTrash) 0.78f else 1f),
    ) {
        // 标题行（允许 2 行显示避免中英文长标题过早截断）
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            KettuIconView(
                icon = kindPal.symbolIcon,
                size = 13.dp,
                tint = kindPal.color,
                modifier = Modifier.padding(top = 3.dp),
            )
            Text(
                text = art.title.ifBlank { KettuStrings.t("Untitled") },
                style = KettuType.rowTitle.copy(fontSize = 14.5.sp, lineHeight = 19.sp),
                color = colors.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(5.dp))

        // 元信息行：Agent 标志 + 种类/版本 + 时间 + 评论数/分享徽章
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (agentId != null) {
                AgentMark(agentId = agentId, size = 12.dp)
            }
            Text(
                text = "${artifactKindShortName(art.kind)} · $versionLabel · $timeLabel",
                style = KettuType.tag.copy(fontSize = 11.5.sp),
                color = colors.ink3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (item.openComments > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    KettuIconView(icon = KettuIcon.Comment, size = 11.dp, tint = colors.control)
                    Text(
                        text = item.openComments.toString(),
                        style = KettuType.tag.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.control,
                    )
                }
            }
            when (item.access) {
                ShareAccess.PUBLIC -> KettuIconView(icon = KettuIcon.Globe, size = 12.dp, tint = colors.ink3)
                ShareAccess.CODE -> KettuIconView(icon = KettuIcon.Lock, size = 12.dp, tint = colors.ink3)
                ShareAccess.PRIVATE, null -> Unit
            }
        }

        // 所属项目与主机信息
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(top = 2.dp),
        ) {
            Text(
                text = if (showHostName) "$projectName · ${item.host.state.value.name}" else projectName,
                style = KettuType.tag,
                color = colors.faint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (inTrash && art.deletedAt != null) {
                val daysLeft = Artifacts.daysLeft(art.deletedAt!!, System.currentTimeMillis().toDouble())
                Text(
                    text = KettuStrings.tf("%lld days left", daysLeft),
                    style = KettuType.tag.copy(fontWeight = FontWeight.Medium),
                    color = if (daysLeft <= 3) colors.dangerStrong else colors.ink3,
                )
            }
        }

        Spacer(Modifier.height(9.dp))

        // 内嵌语义色带预览面板（对标 iOS ArtifactCardPanel）
        ArtifactCardPreviewPanel(
            kind = art.kind,
            writing = art.editing.isNotEmpty() && !inTrash,
            thisSession = isFromThisSession,
            shimmering = false,
        )
    }
}

/**
 * Artifact 卡片内嵌预览面板：单节点 drawWithCache 绘制底部语义径向柔光 + 种类草图（以及可选共享扫光带），
 * 相比嵌套 25+ Compose 布局节点大幅降低首屏与切页瞬间的组合与测量耗时。
 */
@Composable
internal fun ArtifactCardPreviewPanel(
    kind: ArtifactKind,
    writing: Boolean,
    thisSession: Boolean,
    shimmering: Boolean,
    modifier: Modifier = Modifier,
    shimmerPhaseProvider: (() -> Float)? = null,
) {
    val colors = Palette.colors
    val kindPal = artifactKindPalette(kind)
    val pageBg = if (colors.isDark) Color(0xFF303034) else Color.White
    val lineColor = if (colors.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.09f)
    val strongColor = if (colors.isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.17f)
    val borderStrokeColor = colors.line
    val shimmerLight = Color.White.copy(alpha = if (colors.isDark) 0.12f else 0.72f)
    val glowPrimary = kindPal.glowPrimary.copy(alpha = if (colors.isDark) 0.36f else 0.48f)
    val glowSecondary = kindPal.glowSecondary.copy(alpha = if (colors.isDark) 0.14f else 0.20f)
    val accentColor = kindPal.color
    val accentTint = kindPal.tint

    val ownedShimmerState = if (shimmering && shimmerPhaseProvider == null) {
        val transition = rememberInfiniteTransition(label = "artifactShimmer")
        transition.animateFloat(
            initialValue = -0.5f,
            targetValue = 1.5f,
            animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
            label = "artifactShimmerX",
        )
    } else {
        null
    }
    val effectiveShimmerProvider: (() -> Float)? = when {
        !shimmering -> null
        shimmerPhaseProvider != null -> shimmerPhaseProvider
        ownedShimmerState != null -> ({ ownedShimmerState.value })
        else -> null
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(110.dp)
            .clip(ArtifactPanelShape)
            .background(colors.subtle)
            .drawWithCache {
                val glowBrush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to glowPrimary,
                        0.55f to glowSecondary,
                        1f to Color.Transparent,
                    ),
                    center = Offset(size.width * 0.5f, size.height * 1.05f),
                    radius = maxOf(size.width * 0.65f, 80f),
                )
                val borderStroke = Stroke(width = 0.5.dp.toPx())
                val band = size.width * 0.45f
                onDrawBehind {
                    drawRect(brush = glowBrush)
                    drawArtifactWireframe(
                        kind = kind,
                        pageBg = pageBg,
                        borderColor = borderStrokeColor,
                        borderStroke = borderStroke,
                        accentColor = accentColor,
                        accentTint = accentTint,
                        lineColor = lineColor,
                        strongColor = strongColor,
                    )
                    if (effectiveShimmerProvider != null) {
                        val cx = size.width * effectiveShimmerProvider()
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.Transparent, shimmerLight, Color.Transparent),
                                start = Offset(cx - band, 0f),
                                end = Offset(cx + band, size.height),
                            ),
                        )
                    }
                }
            },
        contentAlignment = Alignment.TopStart,
    ) {
        // 左上角状态标签（正在写入优先于 This session）
        if (writing) {
            Row(
                modifier = Modifier
                    .padding(7.dp)
                    .clip(CircleShape)
                    .background(colors.card)
                    .border(0.5.dp, colors.line, CircleShape)
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                DotMatrix(size = 9.dp)
                Text(
                    text = KettuStrings.t("Writing…"),
                    style = KettuType.tag.copy(fontWeight = FontWeight.Medium),
                    color = colors.att,
                )
            }
        } else if (thisSession) {
            Box(
                modifier = Modifier
                    .padding(7.dp)
                    .clip(CircleShape)
                    .background(colors.card)
                    .border(0.5.dp, colors.line, CircleShape)
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text(
                    text = KettuStrings.t("This session"),
                    style = KettuType.tag.copy(fontWeight = FontWeight.Medium),
                    color = colors.primaryInk,
                )
            }
        }
    }
}

private fun DrawScope.drawArtifactWireframe(
    kind: ArtifactKind,
    pageBg: Color,
    borderColor: Color,
    borderStroke: Stroke,
    accentColor: Color,
    accentTint: Color,
    lineColor: Color,
    strongColor: Color,
) {
    when (kind) {
        ArtifactKind.CANVAS -> {
            val padH = 10.dp.toPx()
            val padTop = 14.dp.toPx()
            val gap = 6.dp.toPx()
            val cardW = ((size.width - padH * 2f - gap * 2f) / 3f).coerceAtLeast(0f)
            val cardH = 84.dp.toPx()
            val cardCorner = CornerRadius(5.dp.toPx())
            val innerPad = 6.dp.toPx()
            val innerW = (cardW - innerPad * 2f).coerceAtLeast(0f)
            val barGap = 4.dp.toPx()
            val pill4 = CornerRadius(2.dp.toPx())
            val pill3 = CornerRadius(1.5.dp.toPx())
            val blockCorner = CornerRadius(3.dp.toPx())
            val h4 = 4.dp.toPx()
            val h3 = 3.dp.toPx()
            for (idx in 0 until 3) {
                val left = padH + idx * (cardW + gap)
                drawRoundRect(pageBg, Offset(left, padTop), Size(cardW, cardH), cardCorner)
                drawRoundRect(borderColor, Offset(left, padTop), Size(cardW, cardH), cardCorner, style = borderStroke)
                var y = padTop + innerPad
                drawRoundRect(accentColor.copy(alpha = 0.78f), Offset(left + innerPad, y), Size(innerW * 0.75f, h4), pill4)
                y += h4 + barGap
                if (idx != 2) {
                    val blockH = if (idx == 0) 20.dp.toPx() else 14.dp.toPx()
                    drawRoundRect(accentTint, Offset(left + innerPad, y), Size(innerW, blockH), blockCorner)
                    y += blockH + barGap
                }
                drawRoundRect(lineColor, Offset(left + innerPad, y), Size(innerW, h3), pill3)
                y += h3 + barGap
                drawRoundRect(lineColor, Offset(left + innerPad, y), Size(innerW * 0.7f, h3), pill3)
            }
        }
        ArtifactKind.SLIDES -> {
            val padH = 12.dp.toPx()
            val padTop = 20.dp.toPx()
            val cardW = (size.width - padH * 2f).coerceAtLeast(0f)
            val cardH = 84.dp.toPx()
            val cardCorner = CornerRadius(6.dp.toPx())
            val innerPad = 9.dp.toPx()
            val innerW = (cardW - innerPad * 2f).coerceAtLeast(0f)
            drawRoundRect(pageBg, Offset(padH, padTop), Size(cardW, cardH), cardCorner)
            drawRoundRect(borderColor, Offset(padH, padTop), Size(cardW, cardH), cardCorner, style = borderStroke)
            val x0 = padH + innerPad
            var y = padTop + innerPad
            val h6 = 6.dp.toPx()
            val h4 = 4.dp.toPx()
            drawRoundRect(accentColor.copy(alpha = 0.80f), Offset(x0, y), Size(innerW * 0.58f, h6), CornerRadius(h6 * 0.5f))
            y += h6 + 5.dp.toPx()
            drawRoundRect(lineColor, Offset(x0, y), Size(innerW * 0.42f, h4), CornerRadius(h4 * 0.5f))
            val chartH = 32.dp.toPx()
            val chartBottom = padTop + cardH - innerPad
            val barGap = 5.dp.toPx()
            val barW = ((innerW - barGap * 4f) / 5f).coerceAtLeast(0f)
            val barCorner = CornerRadius(2.dp.toPx())
            val heights = floatArrayOf(0.42f, 0.72f, 0.56f, 1.0f, 0.64f)
            for (idx in heights.indices) {
                val bh = chartH * heights[idx]
                drawRoundRect(
                    color = accentColor.copy(alpha = if (idx == 3) 0.85f else 0.45f),
                    topLeft = Offset(x0 + idx * (barW + barGap), chartBottom - bh),
                    size = Size(barW, bh),
                    cornerRadius = barCorner,
                )
            }
        }
        ArtifactKind.DOCUMENT -> {
            val cardW = minOf(104.dp.toPx(), size.width - 16.dp.toPx()).coerceAtLeast(0f)
            val cardH = 104.dp.toPx()
            val left = (size.width - cardW) * 0.5f
            val padTop = 14.dp.toPx()
            val cardCorner = CornerRadius(6.dp.toPx())
            val innerPad = 9.dp.toPx()
            val innerW = (cardW - innerPad * 2f).coerceAtLeast(0f)
            drawRoundRect(pageBg, Offset(left, padTop), Size(cardW, cardH), cardCorner)
            drawRoundRect(borderColor, Offset(left, padTop), Size(cardW, cardH), cardCorner, style = borderStroke)
            val x0 = left + innerPad
            var y = padTop + innerPad
            val h6 = 6.dp.toPx()
            val h4 = 4.dp.toPx()
            val gap = 5.dp.toPx()
            val pill4 = CornerRadius(h4 * 0.5f)
            drawRoundRect(accentColor.copy(alpha = 0.82f), Offset(x0, y), Size(innerW * 0.62f, h6), CornerRadius(h6 * 0.5f))
            y += h6 + gap
            drawRoundRect(lineColor, Offset(x0, y), Size(innerW, h4), pill4); y += h4 + gap
            drawRoundRect(lineColor, Offset(x0, y), Size(innerW * 0.88f, h4), pill4); y += h4 + gap
            drawRoundRect(lineColor, Offset(x0, y), Size(innerW * 0.72f, h4), pill4); y += h4 + gap + 2.dp.toPx()
            drawRoundRect(lineColor, Offset(x0, y), Size(innerW, h4), pill4); y += h4 + gap
            drawRoundRect(lineColor, Offset(x0, y), Size(innerW * 0.82f, h4), pill4)
        }
        ArtifactKind.WEB -> {
            val cardW = minOf(108.dp.toPx(), size.width - 16.dp.toPx()).coerceAtLeast(0f)
            val cardH = 104.dp.toPx()
            val left = (size.width - cardW) * 0.5f
            val padTop = 14.dp.toPx()
            val cardCorner = CornerRadius(6.dp.toPx())
            val innerPad = 8.dp.toPx()
            val innerW = (cardW - innerPad * 2f).coerceAtLeast(0f)
            drawRoundRect(pageBg, Offset(left, padTop), Size(cardW, cardH), cardCorner)
            drawRoundRect(borderColor, Offset(left, padTop), Size(cardW, cardH), cardCorner, style = borderStroke)
            val x0 = left + innerPad
            var y = padTop + innerPad
            val dotR = 2.dp.toPx()
            val dotStep = 7.dp.toPx()
            for (i in 0 until 3) {
                drawCircle(strongColor, radius = dotR, center = Offset(x0 + dotR + i * dotStep, y + dotR))
            }
            val gap = 5.dp.toPx()
            y += dotR * 2f + gap
            val h5 = 5.dp.toPx()
            val h4 = 4.dp.toPx()
            val heroH = 28.dp.toPx()
            drawRoundRect(accentColor.copy(alpha = 0.82f), Offset(x0, y), Size(innerW * 0.60f, h5), CornerRadius(h5 * 0.5f))
            y += h5 + gap
            drawRoundRect(accentTint, Offset(x0, y), Size(innerW, heroH), CornerRadius(4.dp.toPx()))
            y += heroH + gap
            drawRoundRect(lineColor, Offset(x0, y), Size(innerW, h4), CornerRadius(h4 * 0.5f))
            y += h4 + gap
            drawRoundRect(lineColor, Offset(x0, y), Size(innerW * 0.75f, h4), CornerRadius(h4 * 0.5f))
        }
    }
}

private val SkeletonKindPairs = listOf(
    ArtifactKind.WEB,
    ArtifactKind.DOCUMENT,
    ArtifactKind.SLIDES,
    ArtifactKind.CANVAS,
    ArtifactKind.WEB,
    ArtifactKind.DOCUMENT,
).chunked(2)

/** 首次加载态 2 列草图光带骨架网格（全网格共享单个 InfiniteTransition，避免 6 路重复动画）。 */
@Composable
private fun ArtifactSkeletonGrid() {
    val colors = Palette.colors
    val transition = rememberInfiniteTransition(label = "artifactSkeletonShimmer")
    val shimmerPhase = transition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "artifactSkeletonShimmerX",
    )
    val shimmerProvider = remember(shimmerPhase) { { shimmerPhase.value } }
    val barShape = remember { RoundedCornerShape(4.dp) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SkeletonKindPairs.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { kind ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(ArtifactCardShape)
                            .background(colors.card)
                            .border(0.5.dp, colors.line, ArtifactCardShape)
                            .padding(11.dp),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(0.7f)
                                .height(12.dp)
                                .clip(barShape)
                                .background(colors.subtle),
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(
                            Modifier
                                .fillMaxWidth(0.45f)
                                .height(9.dp)
                                .clip(barShape)
                                .background(colors.subtle),
                        )
                        Spacer(Modifier.height(10.dp))
                        ArtifactCardPreviewPanel(
                            kind = kind,
                            writing = false,
                            thisSession = false,
                            shimmering = true,
                            shimmerPhaseProvider = shimmerProvider,
                        )
                    }
                }
            }
        }
    }
}

/** Artifacts 空库状态引导（1:1 复刻 iOS ArtifactsEmpty）。 */
@Composable
private fun ArtifactsEmptyGuide(onNavigate: (AppRoute) -> Unit) {
    val colors = Palette.colors
    val entries = listOf(
        Triple(
            ArtifactKind.DOCUMENT,
            KettuStrings.t("A write-up, spec or notes, exports to Word"),
            KettuStrings.t("Make a document artifact: "),
        ),
        Triple(
            ArtifactKind.SLIDES,
            KettuStrings.t("A deck to present, exports to PowerPoint"),
            KettuStrings.t("Make a slide deck artifact: "),
        ),
        Triple(
            ArtifactKind.WEB,
            KettuStrings.t("A web page you can open and share"),
            KettuStrings.t("Make a web page artifact: "),
        ),
        Triple(
            ArtifactKind.CANVAS,
            KettuStrings.t("Screens and flows side by side"),
            KettuStrings.t("Make a canvas artifact: "),
        ),
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 20.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Text(text = KettuStrings.t("No artifacts yet"), style = KettuType.hello, color = colors.ink)
            Spacer(Modifier.height(6.dp))
            Text(
                text = KettuStrings.t("Documents, slide decks, pages and canvases the agents made, in every project, show here."),
                style = KettuType.facts,
                color = colors.ink2,
            )
        }
        Spacer(Modifier.height(16.dp))
        KettuSectionHeader(title = KettuStrings.t("Ask an agent for one"))
        KettuCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            cornerRadius = 18.dp,
            padding = PaddingValues(0.dp),
        ) {
            entries.forEachIndexed { idx, (kind, subtitle, draft) ->
                val pal = artifactKindPalette(kind)
                if (idx > 0) {
                    HorizontalDivider(
                        color = colors.line,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(start = 64.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(AppRoute.NewSession(NewSessionTarget(draft = draft))) }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(pal.tint),
                        contentAlignment = Alignment.Center,
                    ) {
                        KettuIconView(icon = pal.tileIcon, size = 20.dp, tint = pal.color)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = artifactKindShortName(kind),
                            style = KettuType.rowTitle,
                            color = colors.ink,
                        )
                        Text(
                            text = subtitle,
                            style = KettuType.facts,
                            color = colors.ink3,
                            maxLines = 2,
                        )
                    }
                    KettuIconView(icon = KettuIcon.ChevronRight, size = 16.dp, tint = colors.faint)
                }
            }
        }
        Text(
            text = KettuStrings.t("Or ask in any session. Agents make artifacts as they work; there is no blank one to start by hand."),
            style = KettuType.facts,
            color = colors.ink3,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
        )
        KettuButton(
            text = KettuStrings.t("New session"),
            icon = KettuIcon.NewSession,
            onClick = { onNavigate(AppRoute.NewSession()) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun ArtifactFilterChip(
    label: String,
    selected: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = Palette.colors
    val bg = when {
        selected && danger -> colors.dangerTint
        selected -> colors.inkFill
        else -> colors.subtle
    }
    val fg = when {
        selected && danger -> colors.dangerStrong
        selected -> colors.onFill
        else -> colors.ink2
    }
    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = KettuType.buttonSmall.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun RoundToolIconButton(
    icon: KettuIcon,
    active: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val colors = Palette.colors
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (active) colors.inkFill else colors.subtle)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        KettuIconView(
            icon = icon,
            size = 17.dp,
            tint = if (active) colors.onFill else colors.ink2,
            contentDescription = contentDescription,
        )
    }
}

@Composable
private fun SheetCheckRow(
    icon: KettuIcon,
    title: String,
    checked: Boolean,
    onClick: () -> Unit,
) {
    val colors = Palette.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KettuIconView(icon = icon, size = 18.dp, tint = colors.iconInk)
        Text(
            text = title,
            style = KettuType.rowTitle,
            color = colors.ink,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (checked) {
            KettuIconView(icon = KettuIcon.Check, size = 18.dp, tint = colors.control)
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: KettuIcon,
    title: String,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = Palette.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KettuIconView(
            icon = icon,
            size = 18.dp,
            tint = if (danger) colors.dangerStrong else colors.iconInk,
        )
        Text(
            text = title,
            style = KettuType.rowTitle,
            color = if (danger) colors.dangerStrong else colors.ink,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
