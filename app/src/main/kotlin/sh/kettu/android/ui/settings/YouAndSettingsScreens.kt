package sh.kettu.android.ui.settings

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sh.kettu.android.BuildConfig
import sh.kettu.android.R
import sh.kettu.android.app.AppModel
import sh.kettu.android.app.AppRoute
import sh.kettu.android.app.HostModel
import sh.kettu.android.app.HostUiState
import sh.kettu.android.app.KettuStrings
import sh.kettu.android.app.RelayDisplay
import sh.kettu.android.app.YouSubPage
import sh.kettu.android.system.BiometricHelper
import sh.kettu.android.system.DisplayFrameRateController
import sh.kettu.android.system.FcmAvailability
import sh.kettu.android.system.FrameRateMode
import sh.kettu.android.system.HostPushSyncStatus
import sh.kettu.android.system.KettuAppIcon
import sh.kettu.android.system.KettuHaptic
import sh.kettu.android.system.LocalKettuHaptics
import sh.kettu.android.system.rememberKettuHaptics
import sh.kettu.android.theme.AppearanceMode
import sh.kettu.android.theme.KettuBrandIcon
import sh.kettu.android.theme.KettuColorTheme
import sh.kettu.android.theme.KettuColors
import sh.kettu.android.theme.previewDrawableRes
import sh.kettu.android.theme.HostSystemIcon
import sh.kettu.android.theme.KettuIcon
import sh.kettu.android.theme.KettuIconView
import sh.kettu.android.theme.KettuMonoFont
import sh.kettu.android.theme.KettuType
import sh.kettu.android.theme.LocalLanguageVersion
import sh.kettu.android.theme.Palette
import sh.kettu.android.theme.TextSizeStep
import sh.kettu.android.ui.common.AlertDialog
import sh.kettu.android.ui.common.ConcentricLimitRings
import sh.kettu.android.ui.common.ConnectionStatusDot
import sh.kettu.android.ui.common.DotMatrix
import sh.kettu.android.ui.common.HostLinkVisual
import sh.kettu.android.ui.common.KettuButton
import sh.kettu.android.ui.common.KettuButtonStyle
import sh.kettu.android.ui.common.KettuCard
import sh.kettu.android.ui.common.KettuSegmentedControl
import sh.kettu.android.ui.common.KettuSwitch
import sh.kettu.android.ui.common.MotionStyle
import sh.kettu.android.ui.common.kettuPressScale
import sh.kettu.android.ui.common.KettuTag
import sh.kettu.android.ui.common.LinkConfirmationDialog
import sh.kettu.android.ui.common.ModalBottomSheet
import sh.kettu.android.ui.glass.LocalEffectiveSurfaceMaterial
import sh.kettu.android.ui.glass.SurfaceMaterial
import sh.kettu.android.ui.glass.SurfaceMaterialPreviewStage
import sh.kettu.android.ui.glass.localizedDescription
import sh.kettu.android.ui.glass.localizedLabel
import sh.kettu.android.ui.hosts.HostBanner
import sh.kettu.android.ui.hosts.routePillColors
import sh.kettu.kit.account.AccountClient
import sh.kettu.kit.account.AccountStatus
import sh.kettu.kit.account.SignInFailure
import sh.kettu.kit.account.SignedInAccount
import sh.kettu.kit.account.SignedOutReason
import sh.kettu.kit.client.routines
import sh.kettu.kit.model.PlanLimit
import sh.kettu.kit.model.Routine
import sh.kettu.kit.remote.HostReach
import sh.kettu.kit.remote.OwnRelay
import sh.kettu.kit.remote.OwnRelayStatus
import sh.kettu.kit.remote.Relay
import sh.kettu.kit.remote.RelayHostSnapshot
import sh.kettu.kit.remote.RelayPreference
import sh.kettu.kit.remote.RelayRegionService
import sh.kettu.kit.remote.RelayRegions
import sh.kettu.kit.remote.RelayUse
import java.text.DateFormat
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

// ============================================================================
// 共享常量与设置持久化辅助
// ============================================================================

internal const val KETTU_GITHUB_URL = "https://github.com/KettuAI/Kettu"
internal const val KETTU_WEBSITE_URL = "https://www.kettu.sh"

/** 获取当前设备向主机展示的默认设备名。 */
internal fun effectiveDeviceName(chosen: String?): String =
    chosen?.trim()?.takeIf { it.isNotEmpty() } ?: (Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android")

/** 按当前界面语言返回语言名称（供 You 与 Appearance 行尾展示）。 */
internal fun shownLanguageLabel(localeCode: String): String = when (localeCode) {
    "en" -> "English"
    "zh-CN", "zh-Hans", "zh" -> "简体中文"
    else -> if (Locale.getDefault().language.startsWith("zh")) "简体中文" else "English"
}

/** 将字节数格式化为易读体积字符串（B / KB / MB / GB）。 */
internal fun formatByteSize(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    if (safe < 1024L) return "$safe B"
    val df = DecimalFormat("0.#")
    val kb = safe / 1024.0
    if (kb < 1024.0) return "${df.format(kb)} KB"
    val mb = kb / 1024.0
    if (mb < 1024.0) return "${df.format(mb)} MB"
    val gb = mb / 1024.0
    return "${df.format(gb)} GB"
}

/** 将套餐云存储配额按套餐单位格式化为 "0.2 / 1 GB"（中文）或 "0.2 of 1 GB"（英文）。 */
internal fun formatPlanStorage(usedBytes: Long, limitBytes: Long): String {
    val (unit, scale) = when {
        limitBytes >= (1L shl 40) -> "TB" to (1L shl 40).toDouble()
        limitBytes >= (1L shl 30) -> "GB" to (1L shl 30).toDouble()
        else -> "MB" to (1L shl 20).toDouble()
    }
    val df = DecimalFormat("0.#")
    val usedStr = df.format(usedBytes.coerceAtLeast(0L) / scale)
    val limitStr = df.format(limitBytes.coerceAtLeast(1L) / scale)
    return if (KettuStrings.isChinese()) "$usedStr / $limitStr $unit" else "$usedStr of $limitStr $unit"
}

/** 将账号设备最后活跃时间戳格式化为 Now / 当天时间 / Yesterday / 月日。 */
internal fun formatClientLastSeen(epochMs: Long?): String? {
    if (epochMs == null || epochMs <= 0L) return null
    val nowMs = System.currentTimeMillis()
    if (nowMs - epochMs < 5 * 60_000L) return KettuStrings.t("Now")
    val target = Calendar.getInstance().apply { timeInMillis = epochMs }
    val today = Calendar.getInstance()
    val sameDay = target.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
        target.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
    if (sameDay) {
        return DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault()).format(Date(epochMs))
    }
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val isYesterday = target.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
        target.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR)
    if (isYesterday) return KettuStrings.t("Yesterday")
    val pattern = if (KettuStrings.isChinese()) "M月d日" else "MMM d"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(epochMs))
}

/** 在外部浏览器中安全打开确认后的链接。 */
internal fun openExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

/** Opens Android's per-app notification settings screen. */
internal fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        openAppDetailsSettings(context)
    }
}

/** Opens the Android App Info page where OEM ROMs (ColorOS/HyperOS/OriginOS) place auto-start and battery controls. */
internal fun openAppDetailsSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

/** Opens Android 16+'s promoted live updates permission screen, falling back to app notification settings. */
internal fun openPromotedNotificationSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(intent) }.isSuccess) {
            return
        }
    }
    openAppNotificationSettings(context)
}

private fun formatFcmPushKind(kind: String, isZh: Boolean): String = when (kind) {
    "permission" -> if (isZh) "待审批" else "Approval"
    "turn-ended" -> if (isZh) "任务完成" else "Turn finished"
    "error" -> if (isZh) "出错" else "Error"
    "routine-ended" -> if (isZh) "例程完成" else "Routine finished"
    "routine-paused" -> if (isZh) "例程暂停" else "Routine paused"
    "task" -> if (isZh) "工作流任务" else "Task"
    "plan-limit", "limit" -> if (isZh) "用量提醒" else "Plan limit"
    "update" -> if (isZh) "版本更新" else "Update"
    "discovery-request" -> if (isZh) "设备发现" else "Discovery"
    "withdraw" -> if (isZh) "已撤回" else "Withdrawn"
    "waiting" -> if (isZh) "待处理更新" else "Waiting"
    "running" -> if (isZh) "运行中同步" else "Running"
    "activity" -> if (isZh) "活动同步" else "Activity"
    else -> kind
}

private fun formatFcmPushClock(atMs: Long?): String? {
    if (atMs == null || atMs <= 0L) return null
    val nowCal = java.util.Calendar.getInstance()
    val targetCal = java.util.Calendar.getInstance().apply { timeInMillis = atMs }
    val sameDay = nowCal.get(java.util.Calendar.YEAR) == targetCal.get(java.util.Calendar.YEAR) &&
        nowCal.get(java.util.Calendar.DAY_OF_YEAR) == targetCal.get(java.util.Calendar.DAY_OF_YEAR)
    val pattern = if (sameDay) "HH:mm" else "MM-dd HH:mm"
    return java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault()).format(java.util.Date(atMs))
}

/** Localized display names for the 6 selectable app icons. */
internal fun KettuAppIcon.localizedLabel(): String = if (KettuStrings.isChinese()) {
    when (this) {
        KettuAppIcon.Default -> "Kettu"
        KettuAppIcon.Ink -> "墨黑"
        KettuAppIcon.Paper -> "素纸"
        KettuAppIcon.OrangeFlat -> "扁平橙"
        KettuAppIcon.InkSheets -> "叠纸黑"
        KettuAppIcon.PaperSheets -> "叠纸白"
    }
} else {
    label
}

/** 外观模式双语显示名。 */
internal fun AppearanceMode.localizedName(): String = when (this) {
    AppearanceMode.System -> KettuStrings.t("System")
    AppearanceMode.Light -> KettuStrings.t("Light")
    AppearanceMode.Dark -> KettuStrings.t("Dark")
}

/** 7 档字号双语显示名。 */
internal fun TextSizeStep.localizedName(): String = if (KettuStrings.isChinese()) {
    when (this) {
        TextSizeStep.XSmall -> "特小"
        TextSizeStep.Small -> "小"
        TextSizeStep.Medium -> "适中"
        TextSizeStep.Large -> "标准"
        TextSizeStep.XLarge -> "偏大"
        TextSizeStep.XXLarge -> "大号"
        TextSizeStep.XXXLarge -> "特大"
    }
} else {
    label
}

/** 将登录失败枚举映射为清晰可读的提示说明。 */
internal fun SignInFailure.localizedNotice(): String = when (this) {
    SignInFailure.NETWORK -> if (KettuStrings.isChinese()) {
        "无法连接到 Kettu 账号服务，请检查网络后重试。"
    } else {
        "Could not reach Kettu right now. Check your network and try again."
    }
    SignInFailure.DEVICE_LIMIT -> if (KettuStrings.isChinese()) {
        "账号已达到套餐设备上限，请前往 kettu.sh 下线闲置设备后再试。"
    } else {
        "All device slots on your plan are in use. Sign out an old device on kettu.sh and try again."
    }
    SignInFailure.DISABLED -> if (KettuStrings.isChinese()) {
        "此 Kettu 账号已被停用。"
    } else {
        "This Kettu account has been disabled."
    }
    SignInFailure.SERVICE -> if (KettuStrings.isChinese()) {
        "账号服务暂时返回异常，请稍后再试。"
    } else {
        "The Kettu account service returned an error. Please try again."
    }
    SignInFailure.LOCAL -> if (KettuStrings.isChinese()) {
        "未能启动系统浏览器完成登录，请稍后重试。"
    } else {
        "Could not open the browser sign-in flow on this device."
    }
}

/** 映射账号自动登出原因说明。 */
internal fun SignedOutReason.localizedNotice(): String = if (KettuStrings.isChinese()) {
    when (this) {
        SignedOutReason.ACCOUNT_PAGE -> "这台设备已在账号网页端被下线。"
        SignedOutReason.ADMIN -> "管理员已结束这台设备的登录状态。"
        SignedOutReason.DISABLED -> "该账号当前已被停用。"
        SignedOutReason.REUSED -> "检测到刷新令牌异常，为保护安全已自动退出，请重新登录。"
        SignedOutReason.EXPIRED -> "登录已过期，请重新登录。"
        SignedOutReason.INVALID -> "登录态已失效，请重新登录。"
    }
} else {
    when (this) {
        SignedOutReason.ACCOUNT_PAGE -> "This device was signed out from kettu.sh."
        SignedOutReason.ADMIN -> "This session was ended by an administrator."
        SignedOutReason.DISABLED -> "This account has been disabled."
        SignedOutReason.REUSED -> "Signed out automatically to protect your account. Please sign in again."
        SignedOutReason.EXPIRED -> "Your sign-in expired. Please sign in again."
        SignedOutReason.INVALID -> "Your sign-in is no longer valid. Please sign in again."
    }
}

// ============================================================================
// 共享设置表单基础组件（1:1 对齐 iOS Form 卡片语言）
// ============================================================================

/** 设置二级页统一顶栏：圆形返回按钮 + 居中标题/副标题 + 右侧可选动作按钮。 */
@Composable
internal fun SettingsTopBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = Palette.colors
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
                    text = title,
                    style = KettuType.navTitle,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = KettuType.tag,
                        color = colors.ink3,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                trailing()
            } else {
                Spacer(Modifier.size(38.dp))
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.lineSubtle)
    }
}

/** 分组表单容器：支持标题行（含右侧附加控件）、白色圆角发丝描边卡片与底部脚注。 */
@Composable
internal fun SettingsGroupSection(
    header: String? = null,
    headerTrailing: (@Composable () -> Unit)? = null,
    footer: String? = null,
    footerColor: Color = Palette.colors.ink3,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = Palette.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        if (!header.isNullOrBlank() || headerTrailing != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!header.isNullOrBlank()) {
                    Text(
                        text = header,
                        style = KettuType.section,
                        color = colors.ink3,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                headerTrailing?.invoke()
            }
        }
        KettuCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 15.dp,
            padding = contentPadding,
            content = content,
        )
        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                style = KettuType.facts,
                color = footerColor,
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 7.dp),
            )
        }
    }
}

/** 设置分组内部缩进发丝分割线。 */
@Composable
internal fun SettingsRowDivider(startIndent: Dp = 48.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(start = startIndent),
        thickness = 0.5.dp,
        color = Palette.colors.lineSubtle,
    )
}

/** 标准设置行（左侧图标或自定义徽章 + 单/双行标题 + 右侧值/徽章 + 箭头或外链图标）。 */
@Composable
internal fun SettingsItemRow(
    title: String,
    subtitle: String? = null,
    icon: KettuIcon? = null,
    iconTint: Color = Palette.colors.iconInk,
    leading: (@Composable () -> Unit)? = null,
    value: String? = null,
    valueColor: Color = Palette.colors.ink2,
    trailing: (@Composable () -> Unit)? = null,
    showChevron: Boolean = false,
    showExternal: Boolean = false,
    titleColor: Color = Palette.colors.ink,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val colors = Palette.colors
    val rowInteraction = remember { MutableInteractionSource() }
    val clickableEnabled = onClick != null && enabled
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .kettuPressScale(rowInteraction, enabled = clickableEnabled, pressedScale = 0.985f)
            .alpha(if (enabled) 1f else 0.45f)
            .then(
                if (clickableEnabled) {
                    Modifier.clickable(
                        interactionSource = rowInteraction,
                        indication = LocalIndication.current,
                        onClick = onClick!!,
                    )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (leading != null) {
            Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                leading()
            }
        } else if (icon != null) {
            Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                KettuIconView(icon = icon, size = 20.dp, tint = iconTint)
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = KettuType.rowTitle,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = KettuType.facts,
                    color = colors.ink3,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            trailing()
        } else if (!value.isNullOrBlank()) {
            Text(
                text = value,
                style = KettuType.facts.copy(fontSize = 14.sp),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showExternal) {
            KettuIconView(icon = KettuIcon.External, size = 15.dp, tint = colors.faint)
        } else if (showChevron) {
            KettuIconView(icon = KettuIcon.ChevronRight, size = 16.dp, tint = colors.faint)
        }
    }
}

/** 带 Kettu 蓝色方形开关的设置行（支持点击整行切换）。 */
@Composable
internal fun SettingsToggleRow(
    title: String,
    subtitle: String? = null,
    icon: KettuIcon? = null,
    iconTint: Color = Palette.colors.iconInk,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = Palette.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                KettuIconView(icon = icon, size = 20.dp, tint = iconTint)
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = KettuType.rowTitle,
                color = colors.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = KettuType.facts,
                    color = colors.ink3,
                )
            }
        }
        KettuSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

/** 圆形用户头像（有头像 URL 则使用 Coil 加载，否则回退首字母徽章）。 */
@Composable
internal fun AccountAvatarView(
    name: String,
    avatarUrl: String?,
    size: Dp,
) {
    val colors = Palette.colors
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "K"
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.primaryBg)
            .border(0.5.dp, colors.line, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = initial,
                fontSize = (size.value * 0.40f).sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.primaryInk,
            )
        }
    }
}

/** 账号套餐配额条（设备数 / 云存储），1:1 复刻 iOS AccountLimitBar。 */
@Composable
internal fun AccountLimitBarView(
    title: String,
    value: String,
    fraction: Float,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    val colors = Palette.colors
    val clamped = fraction.coerceIn(0f, 1f)
    val barColor = when {
        clamped >= 1f -> colors.limitBad
        clamped >= 0.9f -> colors.limitWarn
        else -> colors.limitOk
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = if (large) KettuType.facts.copy(fontSize = 14.sp) else KettuType.tag.copy(fontSize = 12.5.sp),
                color = if (large) colors.ink else colors.ink3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = value,
                style = if (large) {
                    KettuType.facts.copy(fontSize = 14.sp)
                } else {
                    KettuType.tag.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                },
                color = if (large) colors.ink2 else colors.ink,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(colors.ringTrack),
        ) {
            if (clamped > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(clamped.coerceAtLeast(0.03f))
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(barColor),
                )
            }
        }
    }
}

/** 品牌应用图标圆角缩略预览（暗黑模式自动描边，确保 Ink 图标边界清晰）。 */
@Composable
internal fun AppIconPreviewBadge(
    icon: KettuAppIcon,
    size: Dp = 22.dp,
    cornerRadius: Dp = 6.dp,
) {
    val colors = Palette.colors
    val shape = RoundedCornerShape(cornerRadius)
    val borderColor = if (colors.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.10f)
    Image(
        painter = painterResource(id = icon.previewDrawableRes()),
        contentDescription = icon.localizedLabel(),
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(size)
            .clip(shape)
            .border(0.5.dp, borderColor, shape),
    )
}

// ============================================================================
// 1. YouScreen：个人头像主设置页（1:1 复刻 iOS YouView.swift）
// ============================================================================

@Composable
fun YouScreen(
    app: AppModel,
    activity: AppCompatActivity,
    onBack: () -> Unit,
    onNavigate: (AppRoute) -> Unit,
) {
    val langVersion = LocalLanguageVersion.current
    val _recompose = langVersion
    val ui by app.state.collectAsState()
    val accountStatus by app.account.status.collectAsState()
    val lockEnabled by app.lock.lockApp.collectAsState()
    val colors = Palette.colors
    val scope = rememberCoroutineScope()

    val hostPairs: List<Pair<HostModel, HostUiState>> = ui.hosts.map { it to it.state.collectAsState().value }
    val onlineKey = remember(hostPairs) { hostPairs.filter { it.second.linkVisual == HostLinkVisual.Online }.map { it.first.id } }

    var signInFailure by remember { mutableStateOf<SignInFailure?>(null) }
    var confirmingSignOut by remember { mutableStateOf(false) }
    var pendingExternalUrl by remember { mutableStateOf<String?>(null) }
    var editingDeviceName by remember { mutableStateOf(false) }
    var starThanked by remember { mutableStateOf(false) }

    var activeRoutinesCount by remember { mutableStateOf<Int?>(null) }
    var totalStorageBytes by remember { mutableStateOf<Long?>(null) }
    val relaySnapshot by app.regionSnapshot.collectAsState()
    var notificationsAllowed by remember {
        mutableStateOf(app.notifications.hasPermission() && app.notifications.enabled)
    }

    // 切回页面时刷新系统通知权限和本地开关状态
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsAllowed = app.notifications.hasPermission() && app.notifications.enabled
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Refresh account profile and cache totals on launch.
    LaunchedEffect(Unit) {
        launch { app.account.check() }
        launch {
            totalStorageBytes = withContext(Dispatchers.IO) {
                app.cacheSizeBytes("sessions") + app.cacheSizeBytes("artifacts") + app.cacheSizeBytes("favicons")
            }
        }
    }

    // 在线主机变化时汇总各主机已开启的定时任务数量
    LaunchedEffect(onlineKey) {
        var total = 0
        var anyRead = false
        for ((host, st) in hostPairs) {
            if (st.linkVisual != HostLinkVisual.Online) continue
            runCatching { host.client.routines() }.onSuccess { list ->
                anyRead = true
                total += list.routines.count { it.state is Routine.State.On }
            }
        }
        activeRoutinesCount = if (anyRead) total else null
    }

    // 快捷跳转的目标主机：优先顶栏筛选主机，其次首台在线主机，再次首台主机
    val targetHostPair = remember(hostPairs, ui.hostFilter) {
        ui.hostFilter?.let { id -> hostPairs.firstOrNull { it.first.id == id } }
            ?: hostPairs.firstOrNull { it.second.linkVisual == HostLinkVisual.Online }
            ?: hostPairs.firstOrNull()
    }

    // 统计全部主机中最满的套餐限额窗口（用于 Usage 行尾预览）
    val fullestLimit = remember(hostPairs) { pickFullestPlanLimit(hostPairs) }

    val signedInAccount = accountStatus.accountOrNull
    val isSigningIn = accountStatus is AccountStatus.SigningIn
    val availableUpdate by app.updater.availableRelease.collectAsState()
    val updateState by app.updater.state.collectAsState()

    val relayUse = remember(ui.localMode, ui.relayEnabled, signedInAccount, hostPairs, app.regions.main) {
        RelayUse.summarize(
            isSignedIn = signedInAccount != null,
            kettuRelayOn = ui.relayEnabled && !ui.localMode,
            hosts = hostPairs.map { (host, st) ->
                RelayHostSnapshot(
                    state = if (st.linkVisual == HostLinkVisual.Online) {
                        sh.kettu.kit.remote.ConnectionState.Online
                    } else {
                        sh.kettu.kit.remote.ConnectionState.Offline()
                    },
                    reach = st.reach ?: host.remote?.reachState?.value,
                    ownRelay = st.ownRelay ?: host.ownRelayEndpoint?.url,
                    usesKettuRelay = st.usesKettuRelay,
                )
            },
            main = app.regions.main,
        )
    }

    // Connection row trailing summary using dual-relay aware RelayUse and localized RelayDisplay names.
    val relaySummaryText = remember(relayUse, relaySnapshot, langVersion, app.regions.main) {
        when (val s = relayUse.summary) {
            RelayUse.Summary.SignedOut -> KettuStrings.t("Needs an account")
            RelayUse.Summary.Off -> KettuStrings.t("Off")
            is RelayUse.Summary.Kettu -> {
                val origin = s.origins.firstOrNull()
                if (origin == null) {
                    KettuStrings.t("Connected")
                } else {
                    val regionName = RelayDisplay.resolveOfficialRelayRegionName(origin, relaySnapshot, app.regions.main)
                    val rtt = relaySnapshot.roundTripFor(origin)
                    if (rtt != null) "$regionName · $rtt ms" else regionName
                }
            }
            is RelayUse.Summary.Own -> {
                val origin = s.origins.firstOrNull()
                if (origin == null) {
                    KettuStrings.t("Connected")
                } else {
                    val name = OwnRelay.name(origin)
                    val rtt = relaySnapshot.ownRoundTripFor(origin)
                    when {
                        s.origins.size > 1 -> "$name +${s.origins.size - 1}"
                        rtt != null -> "$name · $rtt ms"
                        else -> name
                    }
                }
            }
            is RelayUse.Summary.Both -> {
                val kOrigin = s.kettu.firstOrNull()
                val oOrigin = s.own.firstOrNull()
                if (kOrigin != null && oOrigin != null) {
                    "${RelayDisplay.resolveOfficialRelayRegionName(kOrigin, relaySnapshot, app.regions.main)} + ${OwnRelay.name(oOrigin)}"
                } else {
                    KettuStrings.t("Connected")
                }
            }
            RelayUse.Summary.Unreachable -> KettuStrings.t("Can't reach")
            RelayUse.Summary.Standby -> KettuStrings.t("Not in use")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.desk)
            .navigationBarsPadding(),
    ) {
        SettingsTopBar(
            title = KettuStrings.t("You"),
            onBack = onBack,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // 1. 顶部账号卡片 + 温和 GitHub Star 卡片
            item(key = "you_account_and_star") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (signedInAccount != null) {
                        YouSignedInAccountCard(
                            account = signedInAccount,
                            onClick = { onNavigate(AppRoute.YouPage(YouSubPage.Account)) },
                        )
                    } else {
                        YouSignInPromptCard(
                            localMode = ui.localMode,
                            signingIn = isSigningIn,
                            signedOutReason = (accountStatus as? AccountStatus.SignedOut)?.reason,
                            onSignIn = {
                                scope.launch {
                                    val result = app.signInWithBrowser(activity)
                                    val failed = (result as? AccountStatus.SignedOut)?.failure
                                    if (failed != null) signInFailure = failed
                                }
                            },
                            onCancelSignIn = {
                                app.cancelPendingOAuth()
                                scope.launch { app.account.cancelSignIn() }
                            },
                        )
                    }

                    AnimatedVisibility(
                        visible = !ui.starDismissed,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        YouGitHubStarCard(
                            thanked = starThanked,
                            onStarClick = { pendingExternalUrl = KETTU_GITHUB_URL },
                            onDismiss = { app.dismissStar() },
                        )
                    }
                }
            }

            // 2. Computers 电脑分区
            item(key = "you_computers") {
                val otherFootnote = if (ui.otherAccountHostCount > 0) {
                    if (KettuStrings.isChinese()) {
                        "另有 ${ui.otherAccountHostCount} 台其他账号下的电脑已隐藏。"
                    } else {
                        "${ui.otherAccountHostCount} computer(s) under another account are hidden."
                    }
                } else {
                    null
                }
                SettingsGroupSection(
                    header = KettuStrings.t("Computers"),
                    footer = otherFootnote,
                ) {
                    hostPairs.forEachIndexed { idx, (host, hostUi) ->
                        if (idx > 0) SettingsRowDivider()
                        val visualLink = hostUi.effectiveLinkVisual()
                        val badge = hostUi.updateBadge()
                        SettingsItemRow(
                            title = hostUi.name,
                            leading = {
                                HostSystemIcon(
                                    system = hostUi.effectiveSystem,
                                    modifier = Modifier.alpha(if (visualLink == HostLinkVisual.Offline) 0.45f else 1f),
                                    size = 20.dp,
                                    tint = if (visualLink == HostLinkVisual.Offline) colors.ink3 else colors.ink,
                                )
                            },
                            trailing = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (badge != null) {
                                        val isFox = badge.tone == sh.kettu.android.app.HostUpdateBadge.Tone.Fox
                                        KettuTag(
                                            text = badge.label,
                                            color = if (isFox) colors.att else colors.primaryInk,
                                            background = if (isFox) colors.attTint else colors.primaryBg,
                                        )
                                    }
                                    ConnectionStatusDot(state = visualLink, size = 7.dp)
                                    Text(
                                        text = formatHostReachShort(hostUi, relaySnapshot, app.regions.main),
                                        style = KettuType.facts,
                                        color = colors.ink2,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            },
                            showChevron = true,
                            onClick = { onNavigate(AppRoute.Host(host.id)) },
                        )
                    }
                    if (hostPairs.isNotEmpty()) {
                        SettingsRowDivider()
                        SettingsItemRow(
                            title = KettuStrings.t("All computers"),
                            icon = KettuIcon.Computer,
                            value = hostPairs.size.toString(),
                            showChevron = true,
                            onClick = { onNavigate(AppRoute.Hosts) },
                        )
                        SettingsRowDivider()
                    }
                    SettingsItemRow(
                        title = KettuStrings.t("Add a computer…"),
                        icon = KettuIcon.Plus,
                        iconTint = colors.control,
                        titleColor = colors.control,
                        showChevron = true,
                        onClick = { onNavigate(AppRoute.AddComputer) },
                    )
                }
            }

            // 3. On your computer(s) shortcuts
            if (targetHostPair != null) {
                val (targetHost, targetHostUi) = targetHostPair
                item(key = "you_on_computers") {
                    val totalBots = remember(hostPairs) { hostPairs.sumOf { it.second.bots.size } }
                    val totalBotWaiting = remember(hostPairs) {
                        hostPairs.sumOf { pair -> pair.second.bots.sumOf { it.needsYouCount } }
                    }
                    SettingsGroupSection(
                        header = if (hostPairs.size == 1) {
                            if (KettuStrings.isChinese()) "在你的电脑上" else "On your computer"
                        } else {
                            KettuStrings.t("On your computers")
                        },
                    ) {
                        SettingsItemRow(
                            title = KettuStrings.t("Bots"),
                            subtitle = if (totalBotWaiting > 0) {
                                KettuStrings.tf("%lld waiting for approval", totalBotWaiting)
                            } else {
                                null
                            },
                            icon = KettuIcon.Bot,
                            value = if (totalBots > 0) totalBots.toString() else null,
                            valueColor = if (totalBotWaiting > 0) colors.att else colors.ink2,
                            showChevron = true,
                            onClick = { onNavigate(AppRoute.Bots) },
                        )
                        SettingsRowDivider()
                        SettingsItemRow(
                            title = KettuStrings.t("Marketplace"),
                            icon = KettuIcon.Marketplace,
                            showChevron = true,
                            onClick = { onNavigate(AppRoute.Marketplace(targetHost.id)) },
                        )
                        SettingsRowDivider()
                        SettingsItemRow(
                            title = KettuStrings.t("Routines"),
                            icon = KettuIcon.Routines,
                            value = activeRoutinesCount?.let { count ->
                                if (KettuStrings.isChinese()) "$count 个开启" else "$count on"
                            },
                            showChevron = true,
                            onClick = { onNavigate(AppRoute.Routines(null)) },
                        )
                        SettingsRowDivider()
                        SettingsItemRow(
                            title = KettuStrings.t("Usage"),
                            icon = KettuIcon.Usage,
                            trailing = fullestLimit?.let { info ->
                                {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        ConcentricLimitRings(
                                            ratios = listOf(info.ratio),
                                            size = 16.dp,
                                            strokeWidth = 2.4.dp,
                                        )
                                        Text(
                                            text = info.label,
                                            style = KettuType.facts,
                                            color = colors.ink2,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            },
                            showChevron = true,
                            onClick = { onNavigate(AppRoute.Usage(null)) },
                        )
                        SettingsRowDivider()
                        SettingsItemRow(
                            title = if (KettuStrings.isChinese()) "电脑设置" else "Host settings",
                            icon = KettuIcon.Settings,
                            value = targetHostUi.name,
                            showChevron = true,
                            onClick = { onNavigate(AppRoute.HostSettings(targetHost.id)) },
                        )
                    }
                }
            }

            // 4. This device（这台设备）
            item(key = "you_this_device") {
                SettingsGroupSection(
                    header = if (KettuStrings.isChinese()) "这台设备" else "This device",
                ) {
                    SettingsItemRow(
                        title = KettuStrings.t("Name"),
                        icon = KettuIcon.Phone,
                        value = effectiveDeviceName(ui.chosenDeviceName),
                        showChevron = true,
                        onClick = { editingDeviceName = true },
                    )
                    SettingsRowDivider()
                    SettingsItemRow(
                        title = KettuStrings.t("Notifications"),
                        icon = KettuIcon.Bell,
                        value = if (notificationsAllowed) KettuStrings.t("On") else KettuStrings.t("Off"),
                        showChevron = true,
                        onClick = { onNavigate(AppRoute.YouPage(YouSubPage.Notifications)) },
                    )
                    SettingsRowDivider()
                    SettingsItemRow(
                        title = KettuStrings.t("Appearance"),
                        icon = KettuIcon.Appearance,
                        value = if (ui.colorTheme == KettuColorTheme.Default) {
                            ui.appearance.localizedName()
                        } else {
                            "${ui.colorTheme.localizedName()} · ${ui.appearance.localizedName()}"
                        },
                        showChevron = true,
                        onClick = { onNavigate(AppRoute.YouPage(YouSubPage.Appearance)) },
                    )
                    SettingsRowDivider()
                    SettingsItemRow(
                        title = KettuStrings.t("App icon"),
                        icon = KettuIcon.Apps,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                AppIconPreviewBadge(icon = ui.appIcon, size = 22.dp, cornerRadius = 6.dp)
                                Text(
                                    text = ui.appIcon.localizedLabel(),
                                    style = KettuType.facts.copy(fontSize = 14.sp),
                                    color = colors.ink2,
                                )
                            }
                        },
                        showChevron = true,
                        onClick = { onNavigate(AppRoute.YouPage(YouSubPage.AppIcon)) },
                    )
                    SettingsRowDivider()
                    SettingsItemRow(
                        title = KettuStrings.t("Language"),
                        icon = KettuIcon.Language,
                        value = shownLanguageLabel(ui.language),
                        showChevron = true,
                        onClick = { onNavigate(AppRoute.Language) },
                    )
                    SettingsRowDivider()
                    SettingsItemRow(
                        title = if (KettuStrings.isChinese()) "安全与生物锁" else "Security",
                        icon = KettuIcon.Lock,
                        value = if (lockEnabled) KettuStrings.t("On") else KettuStrings.t("Off"),
                        showChevron = true,
                        onClick = { onNavigate(AppRoute.YouPage(YouSubPage.Security)) },
                    )
                    SettingsRowDivider()
                    SettingsItemRow(
                        title = KettuStrings.t("Storage"),
                        icon = KettuIcon.Database,
                        value = totalStorageBytes?.let { formatByteSize(it) } ?: "…",
                        showChevron = true,
                        onClick = { onNavigate(AppRoute.YouPage(YouSubPage.Storage)) },
                    )
                }
            }

            // 5. Connection relay & routing
            item(key = "you_connection") {
                val deviceWord = if (KettuStrings.isChinese()) "设备" else "device"
                val connFooter = if (signedInAccount == null) {
                    if (relayUse.hasOwnRelay) {
                        KettuStrings.tf(
                            "Without an account this %@ uses your computers' own relays or your own network, and gets no notifications.",
                            deviceWord,
                        )
                    } else {
                        KettuStrings.tf(
                            "Without an account this %@ reaches your computers on your own network or VPN only, and gets no notifications.",
                            deviceWord,
                        )
                    }
                } else {
                    null
                }
                SettingsGroupSection(
                    header = KettuStrings.t("Connection"),
                    footer = connFooter,
                ) {
                    SettingsItemRow(
                        title = KettuStrings.t("Relay"),
                        icon = KettuIcon.Relay,
                        value = relaySummaryText,
                        showChevron = true,
                        onClick = { onNavigate(AppRoute.YouPage(YouSubPage.Connection)) },
                    )
                }
            }

            // 6. Experimental（实验性入口 → 二级设置页）
            item(key = "you_experimental") {
                val isZh = KettuStrings.isChinese()
                val enabledCount = (if (ui.hapticsEnabled) 1 else 0) +
                    (if (ui.predictiveBackEnabled) 1 else 0) +
                    (if (ui.motionStyle == MotionStyle.Aurora) 1 else 0)
                val summaryValue = when {
                    enabledCount == 0 -> if (isZh) "已关闭" else "Off"
                    isZh -> "${enabledCount} 项已开启"
                    else -> "$enabledCount on"
                }
                SettingsGroupSection {
                    SettingsItemRow(
                        title = if (isZh) "实验性" else "Experimental",
                        icon = KettuIcon.Flask,
                        value = summaryValue,
                        showChevron = true,
                        onClick = { onNavigate(AppRoute.YouPage(YouSubPage.Experimental)) },
                    )
                }
            }

            // 7. About & Support 关于与支持
            item(key = "you_about_support") {
                SettingsGroupSection(
                    header = if (KettuStrings.isChinese()) "支持与关于" else "About & Support",
                ) {
                    SettingsItemRow(
                        title = KettuStrings.t("Report a problem"),
                        icon = KettuIcon.Bug,
                        showChevron = true,
                        onClick = { onNavigate(AppRoute.PhoneReport(includeCrash = false)) },
                    )
                    SettingsRowDivider()
                    SettingsItemRow(
                        title = KettuStrings.t("Help"),
                        icon = KettuIcon.Help,
                        showChevron = true,
                        onClick = { onNavigate(AppRoute.YouPage(YouSubPage.Help)) },
                    )
                    SettingsRowDivider()
                    SettingsItemRow(
                        title = KettuStrings.t("What's new"),
                        icon = KettuIcon.Sparkles,
                        showChevron = true,
                        onClick = { onNavigate(AppRoute.YouPage(YouSubPage.WhatsNew)) },
                    )
                    SettingsRowDivider()
                    SettingsItemRow(
                        title = if (KettuStrings.isChinese()) "检查更新" else "Check for updates",
                        subtitle = when (val st = updateState) {
                            is sh.kettu.android.system.AppUpdateState.Checking ->
                                if (KettuStrings.isChinese()) "正在检查新版本…" else "Checking…"
                            is sh.kettu.android.system.AppUpdateState.Failed -> st.message
                            is sh.kettu.android.system.AppUpdateState.UpToDate ->
                                if (KettuStrings.isChinese()) "已是最新版本" else "Up to date"
                            else -> if (availableUpdate != null) {
                                if (KettuStrings.isChinese()) {
                                    "发现新版本 v${availableUpdate!!.version}"
                                } else {
                                    "v${availableUpdate!!.version} is ready"
                                }
                            } else null
                        },
                        icon = KettuIcon.Download,
                        iconTint = if (availableUpdate != null) colors.primaryInk else colors.iconInk,
                        trailing = if (availableUpdate != null) {
                            {
                                KettuTag(
                                    text = "v${availableUpdate!!.version}",
                                    color = colors.primaryInk,
                                    background = colors.primaryBg,
                                )
                            }
                        } else null,
                        showChevron = true,
                        onClick = {
                            if (availableUpdate != null) {
                                app.updater.openDialog()
                            } else {
                                app.updater.checkForUpdates(manual = true)
                            }
                        },
                    )
                    SettingsRowDivider()
                    SettingsItemRow(
                        title = KettuStrings.t("About Kettu"),
                        icon = KettuIcon.Info,
                        value = BuildConfig.VERSION_NAME,
                        showChevron = true,
                        onClick = { onNavigate(AppRoute.YouPage(YouSubPage.About)) },
                    )
                }
            }

            // 7. 底部退出登录（已登录时展示）
            if (signedInAccount != null) {
                item(key = "you_sign_out") {
                    SettingsGroupSection {
                        SettingsItemRow(
                            title = KettuStrings.t("Sign out"),
                            icon = KettuIcon.Logout,
                            iconTint = colors.dangerStrong,
                            titleColor = colors.dangerStrong,
                            onClick = { confirmingSignOut = true },
                        )
                    }
                }
            }
        }
    }

    // 修改本机名称对话框
    if (editingDeviceName) {
        EditDeviceNameDialog(
            currentName = effectiveDeviceName(ui.chosenDeviceName),
            defaultName = Build.MODEL ?: "Android",
            onConfirm = { next ->
                app.setChosenDeviceName(if (next == (Build.MODEL ?: "Android")) null else next)
                editingDeviceName = false
                app.showToast(if (KettuStrings.isChinese()) "设备名称已更新" else "Device name updated")
            },
            onDismiss = { editingDeviceName = false },
        )
    }

    // 退出登录二次确认弹窗
    if (confirmingSignOut) {
        SignOutConfirmDialog(
            onConfirm = {
                confirmingSignOut = false
                scope.launch {
                    app.account.signOut()
                    app.showToast(if (KettuStrings.isChinese()) "已退出登录" else "Signed out")
                }
            },
            onDismiss = { confirmingSignOut = false },
        )
    }

    // 登录失败提示弹窗
    signInFailure?.let { failure ->
        AlertDialog(
            onDismissRequest = { signInFailure = null },
            containerColor = colors.card,
            title = {
                Text(
                    text = KettuStrings.t("Couldn't sign in"),
                    style = KettuType.navTitle,
                    color = colors.ink,
                )
            },
            text = {
                Text(
                    text = failure.localizedNotice(),
                    style = KettuType.body,
                    color = colors.ink2,
                )
            },
            confirmButton = {
                TextButton(onClick = { signInFailure = null }) {
                    Text(KettuStrings.t("OK"), color = colors.control)
                }
            },
            dismissButton = if (failure == SignInFailure.DEVICE_LIMIT) {
                {
                    TextButton(
                        onClick = {
                            signInFailure = null
                            pendingExternalUrl = app.account.page("/account/devices/")
                        },
                    ) {
                        Text(KettuStrings.t("Manage devices on kettu.sh"), color = colors.control)
                    }
                }
            } else {
                null
            },
        )
    }

    // 外链安全确认弹窗（SEC-6）
    pendingExternalUrl?.let { url ->
        LinkConfirmationDialog(
            url = url,
            onConfirm = {
                pendingExternalUrl = null
                if (url == KETTU_GITHUB_URL) starThanked = true
                openExternalUrl(activity, url)
            },
            onDismiss = { pendingExternalUrl = null },
        )
    }
}

/** 已登录状态下的顶部账号卡片（头像、名称、套餐胶囊、邮箱与设备/云存储进度条）。 */
@Composable
private fun YouSignedInAccountCard(
    account: SignedInAccount,
    onClick: () -> Unit,
) {
    val colors = Palette.colors
    KettuCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        cornerRadius = 16.dp,
        padding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AccountAvatarView(
                name = account.profile.displayName,
                avatarUrl = account.profile.avatarUrl,
                size = 54.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = account.profile.displayName,
                        style = KettuType.navTitle.copy(fontSize = 18.sp),
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    account.plan?.let { plan ->
                        KettuTag(
                            text = plan.name,
                            color = colors.primaryInk,
                            background = colors.primaryBg,
                        )
                    }
                }
                if (account.profile.name != null) {
                    Text(
                        text = account.profile.email,
                        style = KettuType.facts.copy(fontSize = 14.sp),
                        color = colors.ink3,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            KettuIconView(icon = KettuIcon.ChevronRight, size = 16.dp, tint = colors.faint)
        }

        val plan = account.plan
        val usage = account.usage
        if (plan != null && usage != null) {
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val devicesValue = if (KettuStrings.isChinese()) {
                    "${usage.devices} / ${plan.maxDevices}"
                } else {
                    "${usage.devices} of ${plan.maxDevices}"
                }
                AccountLimitBarView(
                    title = KettuStrings.t("Devices"),
                    value = devicesValue,
                    fraction = usage.devices.toFloat() / plan.maxDevices.coerceAtLeast(1).toFloat(),
                    modifier = Modifier.weight(1f),
                )
                AccountLimitBarView(
                    title = KettuStrings.t("Cloud storage"),
                    value = formatPlanStorage(usage.storageBytes, plan.storageBytes),
                    fraction = usage.storageBytes.toFloat() / plan.storageBytes.coerceAtLeast(1L).toFloat(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 未登录或本地模式下的顶部登录卡片。 */
@Composable
private fun YouSignInPromptCard(
    localMode: Boolean,
    signingIn: Boolean,
    signedOutReason: SignedOutReason?,
    onSignIn: () -> Unit,
    onCancelSignIn: () -> Unit,
) {
    val colors = Palette.colors
    KettuCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        padding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            KettuBrandIcon(size = 48.dp, elevated = false)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = KettuStrings.t("Sign in to Kettu"),
                        style = KettuType.navTitle.copy(fontSize = 18.sp),
                        color = colors.ink,
                    )
                    if (localMode) {
                        KettuTag(
                            text = if (KettuStrings.isChinese()) "本地模式" else "Local",
                            color = colors.info,
                            background = colors.infoTint,
                        )
                    }
                }
                Text(
                    text = if (KettuStrings.isChinese()) {
                        "在任何网络下都能连回你的电脑，并在智能体等你时收到通知。"
                    } else {
                        "Reach your computers from any network, and hear from them when an agent needs you."
                    },
                    style = KettuType.facts.copy(fontSize = 13.5.sp),
                    color = colors.ink3,
                )
            }
        }

        if (signedOutReason != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = signedOutReason.localizedNotice(),
                style = KettuType.facts,
                color = colors.att,
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KettuButton(
                text = if (signingIn) {
                    if (KettuStrings.isChinese()) "正在浏览器中登录…" else "Signing in…"
                } else {
                    if (KettuStrings.isChinese()) "使用 Kettu 账号登录" else "Sign in with Kettu"
                },
                icon = if (signingIn) null else KettuIcon.User,
                enabled = !signingIn,
                onClick = onSignIn,
                modifier = Modifier.weight(1f),
            )
            if (signingIn) {
                KettuButton(
                    text = KettuStrings.t("Cancel"),
                    style = KettuButtonStyle.Subtle,
                    onClick = onCancelSignIn,
                )
            }
        }
    }
}

/** 温和 GitHub Star 卡片（带柔和狐狸橙底部径向辉光、关闭按钮与外链确认）。 */
@Composable
private fun YouGitHubStarCard(
    thanked: Boolean,
    onStarClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Palette.colors
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        colors.fox.copy(alpha = if (thanked) 0.22f else 0.14f),
                        Color.Transparent,
                    ),
                    center = Offset(500f, 360f),
                    radius = 520f,
                ),
            )
            .border(0.5.dp, colors.line, shape)
            .padding(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KettuIconView(icon = KettuIcon.Github, size = 18.dp, tint = colors.ink)
                Text(
                    text = "KettuAI/Kettu",
                    style = KettuType.buttonSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.ink,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(colors.subtle)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    KettuIconView(icon = KettuIcon.Close, size = 13.dp, tint = colors.ink3)
                }
            }

            if (thanked) {
                Text(
                    text = KettuStrings.t("Thanks for the star!"),
                    style = KettuType.body.copy(fontWeight = FontWeight.Medium),
                    color = colors.fox,
                )
            } else {
                Text(
                    text = buildAnnotatedString {
                        if (KettuStrings.isChinese()) {
                            append("如果你喜欢 Kettu，欢迎在 GitHub 上 ")
                            withStyle(SpanStyle(color = colors.fox, fontWeight = FontWeight.Medium)) {
                                append("点一颗 Star。")
                            }
                        } else {
                            append("If you like Kettu, ")
                            withStyle(SpanStyle(color = colors.fox, fontWeight = FontWeight.Medium)) {
                                append("give it a star.")
                            }
                        }
                    },
                    style = KettuType.body,
                    color = colors.ink,
                )
            }

            KettuButton(
                text = if (thanked) KettuStrings.t("Starred") else KettuStrings.t("Star Kettu on GitHub"),
                icon = if (thanked) KettuIcon.StarFill else KettuIcon.Star,
                style = if (thanked) KettuButtonStyle.Subtle else KettuButtonStyle.Primary,
                onClick = onStarClick,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private data class FullestLimitInfo(val ratio: Float, val label: String)

private fun pickFullestPlanLimit(hostPairs: List<Pair<HostModel, HostUiState>>): FullestLimitInfo? {
    var best: Pair<String, PlanLimit>? = null
    for ((_, st) in hostPairs) {
        for (agent in st.agents) {
            for (limit in agent.limits) {
                val pct = if (limit.state == PlanLimit.State.REACHED) 100.0 else (limit.usedPercent ?: 0.0)
                val curBest = best?.second?.let {
                    if (it.state == PlanLimit.State.REACHED) 100.0 else (it.usedPercent ?: 0.0)
                } ?: -1.0
                if (pct > curBest) {
                    val label = agent.account?.tier?.takeIf { it.isNotBlank() } ?: agent.name
                    best = label to limit
                }
            }
        }
    }
    val (name, limit) = best ?: return null
    val pct = (if (limit.state == PlanLimit.State.REACHED) 100.0 else (limit.usedPercent ?: 0.0)).coerceIn(0.0, 100.0)
    return FullestLimitInfo(
        ratio = (pct / 100.0).toFloat(),
        label = "${pct.roundToInt()}% · $name",
    )
}

private fun formatHostReachShort(
    hostUi: HostUiState,
    snapshot: RelayRegionService.Snapshot,
    main: String = Relay.MAIN,
): String = hostUi.displayConnectionShort(snapshot, main)

// ============================================================================
// 2. YouSubPageScreen：全部 10 个设置子页面总分发入口
// ============================================================================

@Composable
fun YouSubPageScreen(
    app: AppModel,
    activity: AppCompatActivity,
    page: YouSubPage,
    onBack: () -> Unit,
    onNavigate: (AppRoute) -> Unit,
) {
    val langVersion = LocalLanguageVersion.current
    val _recompose = langVersion

    when (page) {
        YouSubPage.Account -> AccountSettingsSubScreen(app = app, activity = activity, onBack = onBack)
        YouSubPage.Connection -> ConnectionSettingsSubScreen(app = app, onBack = onBack, onNavigate = onNavigate)
        YouSubPage.Experimental -> ExperimentalSettingsSubScreen(app = app, onBack = onBack)
        YouSubPage.Notifications -> NotificationsSettingsSubScreen(
            app = app,
            activity = activity,
            onBack = onBack,
            onNavigate = onNavigate,
        )
        YouSubPage.Appearance -> AppearanceSettingsSubScreen(app = app, onBack = onBack, onNavigate = onNavigate)
        YouSubPage.AppIcon -> AppIconSettingsSubScreen(app = app, onBack = onBack)
        YouSubPage.Security -> SecuritySettingsSubScreen(app = app, activity = activity, onBack = onBack)
        YouSubPage.Storage -> StorageSettingsSubScreen(app = app, onBack = onBack)
        YouSubPage.Help -> HelpSettingsSubScreen(app = app, activity = activity, onBack = onBack, onNavigate = onNavigate)
        YouSubPage.WhatsNew -> WhatsNewSettingsSubScreen(app = app, activity = activity, onBack = onBack)
        YouSubPage.About -> AboutSettingsSubScreen(app = app, activity = activity, onBack = onBack)
    }
}

// ============================================================================
// Experimental Settings Sub-Screen (Android interaction enhancements)
// ============================================================================

@Composable
private fun ExperimentalSettingsSubScreen(
    app: AppModel,
    onBack: () -> Unit,
) {
    val _lang = LocalLanguageVersion.current
    val ui by app.state.collectAsState()
    val colors = Palette.colors
    val isZh = KettuStrings.isChinese()
    val previewHaptics = rememberKettuHaptics(enabled = true)
    val toggleHaptics: (Boolean) -> Unit = { enabled ->
        app.setHapticsEnabled(enabled)
        if (enabled) {
            previewHaptics.perform(KettuHaptic.SwitchOn)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.desk)
            .navigationBarsPadding(),
    ) {
        SettingsTopBar(
            title = if (isZh) "实验性" else "Experimental",
            onBack = onBack,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item(key = "exp_haptics") {
                SettingsGroupSection(
                    header = if (isZh) "触感反馈" else "Haptics",
                    footer = if (isZh) {
                        "在液态玻璃底栏拖拽、开关切换、主题选择与审批操作时播放线性马达微振波形，同时遵循系统触摸反馈设置。"
                    } else {
                        "Play linear-motor tactile waveforms on Liquid Glass dock drags, toggles, theme switches, and approvals. Follows system touch feedback settings."
                    },
                ) {
                    SettingsItemRow(
                        title = if (isZh) "触感振动反馈" else "Haptic feedback",
                        icon = KettuIcon.Activity,
                        trailing = {
                            KettuSwitch(
                                checked = ui.hapticsEnabled,
                                onCheckedChange = toggleHaptics,
                            )
                        },
                        onClick = { toggleHaptics(!ui.hapticsEnabled) },
                    )
                }
            }

            item(key = "exp_motion_style") {
                SettingsGroupSection(
                    header = if (isZh) "极光非线性动效" else "Fluid Motion Engine",
                    footer = when (ui.motionStyle) {
                        MotionStyle.Aurora -> if (isZh) {
                            "极光灵动模式启用并行可打断弹簧转场、进出场动态屏幕圆角、容器原地生长形变（+ / 搜索）、锚点弹窗与列表越界弹性回弹。"
                        } else {
                            "Aurora enables parallel interruptible spring transitions, dynamic screen corner morphing, shared container transforms (+ / Search), anchor-pivot popups, and rubber-band list overscroll."
                        }
                        MotionStyle.Standard -> if (isZh) {
                            "标准克制模式采用无过冲临界阻尼过渡与系统原生越界拉伸效果。"
                        } else {
                            "Standard uses critically damped transitions with zero overshoot and system stretch overscroll."
                        }
                    },
                    contentPadding = PaddingValues(12.dp),
                ) {
                    KettuSegmentedControl(
                        options = listOf(
                            MotionStyle.Aurora to if (isZh) "极光灵动" else "Aurora",
                            MotionStyle.Standard to if (isZh) "标准克制" else "Standard",
                        ),
                        selected = ui.motionStyle,
                        onSelect = { app.setMotionStyle(it) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(key = "exp_predictive_back") {
                SettingsGroupSection(
                    header = if (isZh) "手势与动效" else "Gestures & Motion",
                    footer = if (isZh) {
                        "边缘侧滑返回时实时呈现页面跟手缩放与圆角预览；关闭后仍保留常规返回行为，不显示跟手预览动画。"
                    } else {
                        "Preview the previous screen with finger-following scale and corner morphing during edge-swipe back. Turning off keeps standard back navigation."
                    },
                ) {
                    SettingsItemRow(
                        title = if (isZh) "预测性返回动画" else "Predictive back animations",
                        icon = KettuIcon.Back,
                        trailing = {
                            KettuSwitch(
                                checked = ui.predictiveBackEnabled,
                                onCheckedChange = { app.setPredictiveBackEnabled(it) },
                            )
                        },
                        onClick = { app.setPredictiveBackEnabled(!ui.predictiveBackEnabled) },
                    )
                }
            }
        }
    }
}

// ============================================================================
// 子页 1：Account（账号档案、设备管理、修改本机名、切换/退出、删除账号）
// ============================================================================

@Composable
private fun AccountSettingsSubScreen(
    app: AppModel,
    activity: AppCompatActivity,
    onBack: () -> Unit,
) {
    val _lang = LocalLanguageVersion.current
    val ui by app.state.collectAsState()
    val accountStatus by app.account.status.collectAsState()
    val colors = Palette.colors
    val scope = rememberCoroutineScope()

    val signedIn = accountStatus.accountOrNull
    var clients by remember { mutableStateOf<List<AccountClient>?>(null) }
    var loadingClients by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var signingOutClientId by remember { mutableStateOf<String?>(null) }
    var confirmKickClient by remember { mutableStateOf<AccountClient?>(null) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var confirmSwitchAccount by remember { mutableStateOf(false) }
    var editingDeviceName by remember { mutableStateOf(false) }
    var pendingExternalUrl by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }

    fun reloadClients() {
        if (app.account.status.value !is AccountStatus.SignedIn) return
        loadingClients = true
        loadError = null
        scope.launch {
            runCatching {
                app.account.check()
                app.account.clients()
            }.onSuccess { list ->
                clients = list
            }.onFailure { err ->
                loadError = err.message ?: KettuStrings.t("Couldn't load the devices.")
            }
            loadingClients = false
        }
    }

    LaunchedEffect(signedIn?.profile?.id) {
        if (signedIn != null) reloadClients() else clients = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.desk)
            .navigationBarsPadding(),
    ) {
        SettingsTopBar(
            title = KettuStrings.t("Account"),
            onBack = onBack,
            trailing = if (signedIn != null) {
                {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(colors.card)
                            .border(0.5.dp, colors.line, CircleShape)
                            .clickable(enabled = !loadingClients) { reloadClients() },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (loadingClients) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colors.control,
                            )
                        } else {
                            KettuIconView(icon = KettuIcon.Refresh, size = 17.dp, tint = colors.ink)
                        }
                    }
                }
            } else {
                null
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (signedIn == null) {
                item(key = "acct_signed_out") {
                    YouSignInPromptCard(
                        localMode = ui.localMode,
                        signingIn = accountStatus is AccountStatus.SigningIn,
                        signedOutReason = (accountStatus as? AccountStatus.SignedOut)?.reason,
                        onSignIn = {
                            scope.launch {
                                val res = app.signInWithBrowser(activity)
                                val failed = (res as? AccountStatus.SignedOut)?.failure
                                if (failed != null) actionError = failed.localizedNotice()
                            }
                        },
                        onCancelSignIn = {
                            app.cancelPendingOAuth()
                            scope.launch { app.account.cancelSignIn() }
                        },
                    )
                }
            } else {
                // 账号档案 Hero
                item(key = "acct_hero") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AccountAvatarView(
                            name = signedIn.profile.displayName,
                            avatarUrl = signedIn.profile.avatarUrl,
                            size = 76.dp,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = signedIn.profile.displayName,
                            style = KettuType.pageTitle.copy(fontSize = 21.sp),
                            color = colors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (signedIn.profile.name != null) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = signedIn.profile.email,
                                style = KettuType.facts.copy(fontSize = 14.5.sp),
                                color = colors.ink3,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        KettuButton(
                            text = KettuStrings.t("Change on kettu.sh"),
                            icon = KettuIcon.External,
                            style = KettuButtonStyle.Subtle,
                            compact = true,
                            onClick = { pendingExternalUrl = app.account.page("/account/") },
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = KettuStrings.t("Your name, photo and email are changed on kettu.sh."),
                            style = KettuType.facts,
                            color = colors.ink3,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                // 套餐配额卡片
                val plan = signedIn.plan
                val usage = signedIn.usage
                if (plan != null) {
                    item(key = "acct_plan") {
                        SettingsGroupSection(
                            header = if (KettuStrings.isChinese()) "订阅方案" else "Plan",
                            headerTrailing = {
                                KettuTag(
                                    text = plan.name,
                                    color = colors.primaryInk,
                                    background = colors.primaryBg,
                                )
                            },
                            footer = KettuStrings.t("Every app signed in to your account counts as a device, your computers included."),
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            if (usage != null) {
                                val devicesValue = if (KettuStrings.isChinese()) {
                                    "${usage.devices} / ${plan.maxDevices}"
                                } else {
                                    "${usage.devices} of ${plan.maxDevices}"
                                }
                                AccountLimitBarView(
                                    title = KettuStrings.t("Devices"),
                                    value = devicesValue,
                                    fraction = usage.devices.toFloat() / plan.maxDevices.coerceAtLeast(1).toFloat(),
                                    large = true,
                                )
                                Spacer(Modifier.height(14.dp))
                                AccountLimitBarView(
                                    title = KettuStrings.t("Cloud storage"),
                                    value = formatPlanStorage(usage.storageBytes, plan.storageBytes),
                                    fraction = usage.storageBytes.toFloat() / plan.storageBytes.coerceAtLeast(1L).toFloat(),
                                    large = true,
                                )
                            } else {
                                Text(
                                    text = plan.name,
                                    style = KettuType.rowTitle,
                                    color = colors.ink,
                                )
                            }
                        }
                    }
                }
            }

            // 本机设备名称设置
            item(key = "acct_device_name") {
                SettingsGroupSection(
                    header = if (KettuStrings.isChinese()) "本机设备名称" else "This device name",
                    footer = if (KettuStrings.isChinese()) {
                        "新配对的电脑将显示该设备名称；已配对电脑上的名称可在对应电脑页修改。"
                    } else {
                        "Computers you pair with from now on show this name. To change it on an already paired computer, open that computer's page."
                    },
                ) {
                    SettingsItemRow(
                        title = effectiveDeviceName(ui.chosenDeviceName),
                        subtitle = if (KettuStrings.isChinese()) "点击修改设备显示名称" else "Tap to rename this device",
                        icon = KettuIcon.Phone,
                        trailing = {
                            Text(
                                text = KettuStrings.t("Edit"),
                                style = KettuType.buttonSmall,
                                color = colors.control,
                            )
                        },
                        onClick = { editingDeviceName = true },
                    )
                }
            }

            // 已登录的客户端设备列表
            if (signedIn != null) {
                item(key = "acct_clients") {
                    SettingsGroupSection(
                        header = KettuStrings.t("Signed in on"),
                        footer = if (KettuStrings.isChinese()) {
                            "可将其他设备从此账号下线。下线后的电脑仍保留配对，可在同一局域网内直连。"
                        } else {
                            "Sign out any other device below. A computer you sign out stays paired and still works on your own network."
                        },
                    ) {
                        when {
                            loadingClients && clients == null -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.control,
                                    )
                                    Text(
                                        text = if (KettuStrings.isChinese()) "正在读取设备列表…" else "Loading devices…",
                                        style = KettuType.facts,
                                        color = colors.ink3,
                                    )
                                }
                            }
                            loadError != null && clients == null -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    SelectionContainer(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = loadError ?: KettuStrings.t("Couldn't load the devices."),
                                            style = KettuType.facts,
                                            color = colors.ink3,
                                        )
                                    }
                                    KettuButton(
                                        text = KettuStrings.t("Try again"),
                                        style = KettuButtonStyle.Subtle,
                                        compact = true,
                                        onClick = { reloadClients() },
                                    )
                                }
                            }
                            clients.isNullOrEmpty() -> {
                                Text(
                                    text = if (KettuStrings.isChinese()) "暂无设备记录" else "No signed-in devices found",
                                    style = KettuType.facts,
                                    color = colors.ink3,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                            else -> {
                                val list = clients.orEmpty()
                                list.forEachIndexed { idx, client ->
                                    if (idx > 0) SettingsRowDivider()
                                    AccountClientRow(
                                        client = client,
                                        busy = signingOutClientId == client.id,
                                        onRequestSignOut = { confirmKickClient = client },
                                    )
                                }
                            }
                        }
                    }
                }

                // 切换账号与退出登录
                item(key = "acct_switch_signout") {
                    SettingsGroupSection {
                        SettingsItemRow(
                            title = if (KettuStrings.isChinese()) "切换账号" else "Switch account",
                            icon = KettuIcon.Swap,
                            iconTint = colors.control,
                            titleColor = colors.control,
                            onClick = { confirmSwitchAccount = true },
                        )
                        SettingsRowDivider()
                        SettingsItemRow(
                            title = KettuStrings.t("Sign out"),
                            icon = KettuIcon.Logout,
                            iconTint = colors.dangerStrong,
                            titleColor = colors.dangerStrong,
                            onClick = { confirmSignOut = true },
                        )
                    }
                }

                // 删除账号外链确认
                item(key = "acct_delete") {
                    SettingsGroupSection(
                        footer = KettuStrings.t("Opens kettu.sh, where you export your data or delete the account."),
                    ) {
                        SettingsItemRow(
                            title = KettuStrings.t("Delete account…"),
                            icon = KettuIcon.Trash,
                            iconTint = colors.dangerStrong,
                            titleColor = colors.dangerStrong,
                            showExternal = true,
                            onClick = { pendingExternalUrl = app.account.page("/account/") },
                        )
                    }
                }
            }
        }
    }

    // 编辑本机设备名称对话框
    if (editingDeviceName) {
        EditDeviceNameDialog(
            currentName = effectiveDeviceName(ui.chosenDeviceName),
            defaultName = Build.MODEL ?: "Android",
            onConfirm = { next ->
                app.setChosenDeviceName(if (next == (Build.MODEL ?: "Android")) null else next)
                editingDeviceName = false
                app.showToast(if (KettuStrings.isChinese()) "设备名称已更新" else "Device name updated")
            },
            onDismiss = { editingDeviceName = false },
        )
    }

    // 单台设备确认下线弹窗
    confirmKickClient?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmKickClient = null },
            containerColor = colors.card,
            title = {
                Text(
                    text = if (KettuStrings.isChinese()) "下线「${target.name}」？" else "Sign out ${target.name}?",
                    style = KettuType.navTitle,
                    color = colors.ink,
                )
            },
            text = {
                Text(
                    text = if (KettuStrings.isChinese()) {
                        "该设备将退出你的 Kettu 账号，不再通过中继连接；若它是电脑，局域网内配对连接不受影响。"
                    } else {
                        "This device will be signed out of your Kettu account. If it is a computer, it stays paired on your own network."
                    },
                    style = KettuType.body,
                    color = colors.ink2,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = target.id
                        confirmKickClient = null
                        signingOutClientId = id
                        scope.launch {
                            runCatching {
                                app.account.signOutClient(id)
                            }.onSuccess {
                                clients = clients?.filterNot { it.id == id }
                                app.account.check()
                                app.showToast(
                                    if (KettuStrings.isChinese()) "已下线 ${target.name}" else "Signed out ${target.name}",
                                )
                            }.onFailure { err ->
                                actionError = err.message ?: KettuStrings.t("Couldn't sign out the device")
                            }
                            signingOutClientId = null
                        }
                    },
                ) {
                    Text(KettuStrings.t("Sign out"), color = colors.dangerStrong)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmKickClient = null }) {
                    Text(KettuStrings.t("Cancel"), color = colors.ink2)
                }
            },
        )
    }

    // 切换账号确认
    if (confirmSwitchAccount) {
        AlertDialog(
            onDismissRequest = { confirmSwitchAccount = false },
            containerColor = colors.card,
            title = {
                Text(
                    text = if (KettuStrings.isChinese()) "切换 Kettu 账号？" else "Switch Kettu account?",
                    style = KettuType.navTitle,
                    color = colors.ink,
                )
            },
            text = {
                Text(
                    text = if (KettuStrings.isChinese()) {
                        "将先退出当前账号并打开浏览器登录其他账号。原账号下的电脑会在本地暂时收起，切回该账号时自动恢复。"
                    } else {
                        "You will sign out of the current account and open kettu.sh to sign in to another account."
                    },
                    style = KettuType.body,
                    color = colors.ink2,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmSwitchAccount = false
                        scope.launch {
                            app.account.signOut()
                            val res = app.signInWithBrowser(activity)
                            val failed = (res as? AccountStatus.SignedOut)?.failure
                            if (failed != null) actionError = failed.localizedNotice()
                        }
                    },
                ) {
                    Text(if (KettuStrings.isChinese()) "继续切换" else "Continue", color = colors.control)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmSwitchAccount = false }) {
                    Text(KettuStrings.t("Cancel"), color = colors.ink2)
                }
            },
        )
    }

    // 退出登录确认
    if (confirmSignOut) {
        SignOutConfirmDialog(
            onConfirm = {
                confirmSignOut = false
                scope.launch {
                    app.account.signOut()
                    app.showToast(if (KettuStrings.isChinese()) "已退出登录" else "Signed out")
                }
            },
            onDismiss = { confirmSignOut = false },
        )
    }

    actionError?.let { msg ->
        AlertDialog(
            onDismissRequest = { actionError = null },
            containerColor = colors.card,
            title = { Text(KettuStrings.t("Couldn't sign out the device"), style = KettuType.navTitle, color = colors.ink) },
            text = { Text(msg, style = KettuType.body, color = colors.ink2) },
            confirmButton = {
                TextButton(onClick = { actionError = null }) {
                    Text(KettuStrings.t("OK"), color = colors.control)
                }
            },
        )
    }

    pendingExternalUrl?.let { url ->
        LinkConfirmationDialog(
            url = url,
            onConfirm = {
                pendingExternalUrl = null
                openExternalUrl(activity, url)
            },
            onDismiss = { pendingExternalUrl = null },
        )
    }
}

@Composable
private fun AccountClientRow(
    client: AccountClient,
    busy: Boolean,
    onRequestSignOut: () -> Unit,
) {
    val langVersion = LocalLanguageVersion.current
    val colors = Palette.colors
    val kettuLine = remember(client, langVersion) {
        val appPart = when {
            client.kind == AccountClient.Kind.DAEMON && !client.version.isNullOrBlank() ->
                KettuStrings.tf("Kettu daemon %@", client.version)
            client.kind == AccountClient.Kind.WEB -> KettuStrings.t("Kettu on the web")
            !client.version.isNullOrBlank() -> "Kettu ${client.version}"
            else -> "Kettu"
        }
        val base = if (client.os.isNotBlank()) "$appPart · ${client.os}" else appPart
        val seen = if (!client.current) formatClientLastSeen(client.lastUsedAtMs) else null
        if (seen != null) "$base · $seen" else base
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
            if (client.isComputer) {
                HostSystemIcon(system = client.os, size = 20.dp, tint = colors.ink)
            } else {
                val icon = when (client.kind) {
                    AccountClient.Kind.WEB -> KettuIcon.Globe
                    else -> if (client.os.contains("iPad", ignoreCase = true) || client.name.contains("Tab", ignoreCase = true)) {
                        KettuIcon.Tablet
                    } else {
                        KettuIcon.Phone
                    }
                }
                KettuIconView(icon = icon, size = 20.dp, tint = colors.iconInk)
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = client.name,
                style = KettuType.rowTitle,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = kettuLine,
                style = KettuType.facts,
                color = colors.ink3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (client.current) {
            KettuTag(
                text = if (KettuStrings.isChinese()) "这台设备" else "This device",
                color = colors.primaryInk,
                background = colors.primaryBg,
            )
        } else if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = colors.dangerStrong,
            )
        } else {
            KettuButton(
                text = KettuStrings.t("Sign out"),
                style = KettuButtonStyle.Danger,
                compact = true,
                onClick = onRequestSignOut,
            )
        }
    }
}

@Composable
private fun EditDeviceNameDialog(
    currentName: String,
    defaultName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Palette.colors
    var draft by remember(currentName) { mutableStateOf(currentName) }
    val cleaned = draft.trim()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = {
            Text(
                text = if (KettuStrings.isChinese()) "修改设备名称" else "Device name",
                style = KettuType.navTitle,
                color = colors.ink,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (KettuStrings.isChinese()) {
                        "新配对的电脑将在设备列表中显示此名称。"
                    } else {
                        "Computers you pair with from now on will display this name."
                    },
                    style = KettuType.facts,
                    color = colors.ink3,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.subtle)
                        .border(0.5.dp, colors.line, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    if (draft.isEmpty()) {
                        Text(text = defaultName, style = KettuType.body, color = colors.faint)
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = { if (it.length <= 64) draft = it },
                        singleLine = true,
                        textStyle = KettuType.body.copy(color = colors.ink),
                        cursorBrush = SolidColor(colors.control),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = cleaned.isNotEmpty(),
                onClick = { onConfirm(cleaned) },
            ) {
                Text(KettuStrings.t("Save"), color = if (cleaned.isNotEmpty()) colors.control else colors.disabled)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(KettuStrings.t("Cancel"), color = colors.ink2)
            }
        },
    )
}

@Composable
private fun SignOutConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Palette.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = {
            Text(
                text = KettuStrings.t("Sign out of Kettu?"),
                style = KettuType.navTitle,
                color = colors.ink,
            )
        },
        text = {
            Text(
                text = if (KettuStrings.isChinese()) {
                    "通过中继连接的电脑仍会留在这台设备上，重新登录后会自动恢复连接。"
                } else {
                    "Hosts reached through the relay stay on this device and connect again once you sign in."
                },
                style = KettuType.body,
                color = colors.ink2,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(KettuStrings.t("Sign out"), color = colors.dangerStrong)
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
// 子页 2：Connection（本地优先、中继开关、实时中继测速表、端到端隐私对照表）
// ============================================================================

/** Pure-official relay region radio row used inside the Official relay region picker sheet. */
@Composable
private fun OfficialRegionPickerRow(
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    inUse: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = Palette.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(if (selected) colors.control else Color.Transparent)
                .then(
                    if (selected) Modifier else Modifier.border(1.5.dp, colors.ink3.copy(alpha = 0.6f), CircleShape),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                KettuIconView(icon = KettuIcon.Check, size = 13.dp, tint = colors.card)
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = KettuType.rowTitle,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (inUse) {
                    ConnectionStatusDot(state = HostLinkVisual.Online, size = 7.dp)
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = KettuType.facts,
                    color = colors.ink3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
    }
}

/**
 * Pure-official Kettu relay region picker sheet (Frame 7).
 * Strictly lists Automatic (Recommended) plus verified localized official Kettu regions —
 * owner-hosted relays and raw official hostnames/IPs never appear here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OfficialRelayRegionPickerSheet(
    preference: RelayPreference,
    regionRows: List<RelayDisplay.ConnectionRegionRow>,
    measuring: Boolean,
    onTestSpeeds: () -> Unit,
    onSelect: (RelayPreference) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Palette.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val normalizedPref = RelayDisplay.normalizeGlobalOfficialPreference(preference)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.desk,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = KettuStrings.t("Official relay regions"),
                    style = KettuType.navTitle,
                    color = colors.ink,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !measuring, onClick = onTestSpeeds)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (measuring) {
                            DotMatrix(size = 13.dp, color = colors.control)
                        } else {
                            KettuIconView(icon = KettuIcon.Refresh, size = 14.dp, tint = colors.control)
                        }
                        Text(
                            text = if (measuring) KettuStrings.t("Testing…") else KettuStrings.t("Test speeds"),
                            style = KettuType.buttonSmall.copy(fontSize = 13.sp),
                            color = colors.control,
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = KettuStrings.t("Done"),
                            style = KettuType.buttonSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.control,
                        )
                    }
                }
            }

            KettuCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 15.dp,
                padding = PaddingValues(0.dp),
            ) {
                OfficialRegionPickerRow(
                    title = KettuStrings.t("Automatic"),
                    subtitle = KettuStrings.t("Picks the fastest official region"),
                    selected = normalizedPref == RelayPreference.Automatic,
                    trailing = {
                        KettuTag(
                            text = KettuStrings.t("Recommended"),
                            color = colors.primaryInk,
                            background = colors.primaryBg,
                        )
                    },
                    onClick = { onSelect(RelayPreference.Automatic) },
                )

                regionRows.forEach { row ->
                    SettingsRowDivider()
                    val selected = normalizedPref == RelayPreference.Official(row.regionId)
                    OfficialRegionPickerRow(
                        title = row.name,
                        subtitle = if (row.inUse) KettuStrings.t("In use") else null,
                        selected = selected,
                        inUse = row.inUse,
                        trailing = {
                            val rtt = row.rtt
                            if (rtt != null) {
                                KettuTag(
                                    text = "$rtt ms",
                                    color = if (rtt < 80) colors.success else colors.ink2,
                                    background = if (rtt < 80) colors.successTint else colors.subtle,
                                )
                            } else if (row.inUse) {
                                KettuTag(
                                    text = KettuStrings.t("In use"),
                                    color = colors.success,
                                    background = colors.successTint,
                                )
                            }
                        },
                        onClick = { onSelect(RelayPreference.Official(row.regionId)) },
                    )
                }
            }

            Text(
                text = KettuStrings.t("Only localized official Kettu regions are shown here. Owner-hosted relays are configured per computer."),
                style = KettuType.facts,
                color = colors.ink3,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun ConnectionSettingsSubScreen(
    app: AppModel,
    onBack: () -> Unit,
    onNavigate: (AppRoute) -> Unit,
) {
    val langVersion = LocalLanguageVersion.current
    val ui by app.state.collectAsState()
    val accountStatus by app.account.status.collectAsState()
    val colors = Palette.colors
    val scope = rememberCoroutineScope()

    val signedIn = accountStatus is AccountStatus.SignedIn
    val hostPairs = ui.hosts.map { it to it.state.collectAsState().value }
    val deviceWord = if (KettuStrings.isChinese()) "设备" else "device"

    val snapshot by app.regionSnapshot.collectAsState()
    var measuring by remember { mutableStateOf(false) }
    var showRegionPicker by remember { mutableStateOf(false) }

    // Normalize any legacy global Own relay preference back to Automatic on entry.
    LaunchedEffect(ui.preferredRelay) {
        if (ui.preferredRelay is RelayPreference.Own) {
            app.setPreferredRelay(RelayPreference.Automatic)
        }
    }

    LaunchedEffect(signedIn, ui.localMode, ui.relayEnabled, hostPairs) {
        app.syncOwnRelays()
        app.regions.setActive(signedIn && !ui.localMode && ui.relayEnabled)
        app.regions.setForeground(true)
    }

    val relayUse = remember(signedIn, ui.localMode, ui.relayEnabled, hostPairs, app.regions.main) {
        RelayUse.summarize(
            isSignedIn = signedIn,
            kettuRelayOn = ui.relayEnabled && !ui.localMode,
            hosts = hostPairs.map { (host, st) ->
                RelayHostSnapshot(
                    state = if (st.linkVisual == HostLinkVisual.Online) {
                        sh.kettu.kit.remote.ConnectionState.Online
                    } else {
                        sh.kettu.kit.remote.ConnectionState.Offline()
                    },
                    reach = st.reach ?: host.remote?.reachState?.value,
                    ownRelay = st.ownRelay ?: host.ownRelayEndpoint?.url,
                    usesKettuRelay = st.usesKettuRelay,
                )
            },
            main = app.regions.main,
        )
    }

    val officialInUseOrigins = remember(hostPairs, snapshot, app.regions.main) {
        RelayDisplay.activeOfficialRelayOrigins(
            hosts = hostPairs.map { (host, st) ->
                RelayDisplay.HostConnectionEntry(
                    linkVisual = st.linkVisual,
                    reach = st.reach ?: host.remote?.reachState?.value,
                    ownRelay = st.ownRelay,
                    isOwnRelay = host.isOwnRelay,
                    usesKettuRelay = st.usesKettuRelay,
                )
            },
            snapshot = snapshot,
            main = app.regions.main,
        )
    }

    val officialOn = ui.relayEnabled && !ui.localMode
    val preference = RelayDisplay.normalizeGlobalOfficialPreference(ui.preferredRelay)

    // Sorted pure-official region rows: active in-use official regions first, then by lowest RTT.
    val regionRows = remember(snapshot, officialInUseOrigins, langVersion, app.regions.main) {
        RelayDisplay.buildConnectionRegionRows(
            snapshot = snapshot,
            inUseOrigins = officialInUseOrigins,
            main = app.regions.main,
        )
    }

    val officialPreferenceSummary = remember(preference, snapshot, officialInUseOrigins, langVersion, app.regions.main) {
        RelayDisplay.formatOfficialPreferenceSummary(
            preference = preference,
            snapshot = snapshot,
            inUseOrigins = officialInUseOrigins,
            main = app.regions.main,
        )
    }

    fun triggerPingRefresh() {
        if (measuring) return
        measuring = true
        scope.launch {
            runCatching {
                app.refreshRelaySpeeds()
            }
            measuring = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.desk)
            .navigationBarsPadding(),
    ) {
        SettingsTopBar(title = KettuStrings.t("Connection"), onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // 1. Official Kettu relay toggle + collapsed pure-official region summary row
            item(key = "conn_official_relay") {
                val footerText = when {
                    !signedIn -> if (relayUse.hasOwnRelay) {
                        KettuStrings.t("The official Kettu relay needs a Kettu account. Computers on your own relay still connect without one.")
                    } else {
                        KettuStrings.tf(
                            "The official Kettu relay needs a Kettu account. Without one this %@ reaches your computers on your local network or VPN only.",
                            deviceWord,
                        )
                    }
                    officialOn && relayUse.kettuUnreachable && relayUse.kettuOrigins.isEmpty() ->
                        KettuStrings.t("Kettu keeps trying. On your local network, computers are still reached directly.")
                    else -> null
                }
                SettingsGroupSection(
                    header = KettuStrings.t("Official Kettu relay"),
                    footer = footerText,
                ) {
                    if (signedIn) {
                        val toggleSubtitle = when {
                            officialOn -> KettuStrings.t("Reach computers without your own relay and enable one-tap discovery")
                            relayUse.hasOwnRelay -> KettuStrings.t("Off: only local network, VPN, or your own relay")
                            else -> KettuStrings.t("Off: only local network or VPN")
                        }
                        SettingsToggleRow(
                            title = KettuStrings.t("Use official Kettu relay"),
                            subtitle = toggleSubtitle,
                            icon = KettuIcon.Relay,
                            checked = officialOn,
                            onCheckedChange = { on ->
                                if (on && ui.localMode) {
                                    app.setLocalMode(false)
                                }
                                app.setRelayEnabled(on)
                            },
                        )
                        SettingsRowDivider()
                        SettingsItemRow(
                            title = KettuStrings.t("Official relay region"),
                            subtitle = officialPreferenceSummary,
                            icon = KettuIcon.Globe,
                            value = KettuStrings.t("Choose"),
                            valueColor = if (officialOn) colors.control else colors.ink3,
                            showChevron = true,
                            enabled = officialOn,
                            onClick = { showRegionPicker = true },
                        )
                    } else {
                        SettingsItemRow(
                            title = KettuStrings.t("Official Kettu relay"),
                            subtitle = KettuStrings.t("Used when not on your local network"),
                            icon = KettuIcon.Relay,
                            value = KettuStrings.t("Needs an account"),
                        )
                    }
                }
            }

            // 2. Isolation callout when official Kettu relay is switched off
            if (signedIn && !officialOn) {
                item(key = "conn_official_off_callout") {
                    val ownHostNames = hostPairs.filter { it.second.ownRelay != null }.map { it.second.name }
                    val calloutTitle = if (ownHostNames.isNotEmpty()) {
                        KettuStrings.t("Own relay stays connected")
                    } else {
                        KettuStrings.t("Local network & VPN unaffected")
                    }
                    val calloutBody = if (ownHostNames.isNotEmpty()) {
                        KettuStrings.tf(
                            "Turning off the official Kettu relay only stops Kettu-operated servers. Computers using your own relay (%@) and local network / VPN connections remain unaffected.",
                            ownHostNames.joinToString(", "),
                        )
                    } else {
                        KettuStrings.t("Turning off the official Kettu relay only stops Kettu-operated servers. Direct LAN, VPN, and owner-hosted relays remain active and unaffected.")
                    }
                    HostBanner(
                        title = calloutTitle,
                        text = calloutBody,
                        icon = KettuIcon.ShieldCheck,
                        tone = "info",
                    )
                }
            }

            // 3. Connected computers route status summary list (tapping navigates to computer detail)
            if (hostPairs.isNotEmpty()) {
                item(key = "conn_hosts_now") {
                    SettingsGroupSection(
                        header = KettuStrings.t("Each computer now"),
                        footer = KettuStrings.t("Owner-hosted relays are configured per computer. Open any computer's page to adjust its relay route preference."),
                    ) {
                        hostPairs.forEachIndexed { idx, (host, hostUi) ->
                            if (idx > 0) SettingsRowDivider()
                            val routeSummary = RelayDisplay.formatConnectionHostRoute(
                                hostUi = hostUi,
                                officialRelayOn = officialOn,
                                signedIn = signedIn,
                                snapshot = snapshot,
                                main = app.regions.main,
                            )
                            val (pillColor, pillBg) = routePillColors(routeSummary.pill.tone)
                            val dimmed = hostUi.linkVisual != HostLinkVisual.Online &&
                                signedIn && !officialOn && hostUi.usesKettuRelay && hostUi.ownRelay == null
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigate(AppRoute.Host(host.id)) }
                                    .alpha(if (dimmed) 0.65f else 1f)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                                    HostSystemIcon(
                                        system = hostUi.effectiveSystem,
                                        size = 19.dp,
                                        tint = if (hostUi.linkVisual == HostLinkVisual.Online) colors.ink else colors.ink3,
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = hostUi.name,
                                        style = KettuType.rowTitle,
                                        color = colors.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = routeSummary.detail,
                                        style = KettuType.facts,
                                        color = colors.ink3,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                KettuTag(
                                    text = routeSummary.pill.label,
                                    color = pillColor,
                                    background = pillBg,
                                )
                                KettuIconView(icon = KettuIcon.ChevronRight, size = 15.dp, tint = colors.faint)
                            }
                        }
                    }
                }
            }

            // 4. What Kettu relay can / cannot see 端到端加密隐私对照表卡片
            item(key = "conn_privacy_table") {
                val seesItems = if (KettuStrings.isChinese()) {
                    listOf("你的账号", "连接哪台电脑", "连接时间", "流量大小")
                } else {
                    listOf("Your account", "Which computer", "When you connect", "How much data")
                }
                val neverSeesItems = if (KettuStrings.isChinese()) {
                    listOf("会话与提示词", "代码与文件", "登录态与密钥", "任何你发送的内容")
                } else {
                    listOf("Sessions and prompts", "Code and files", "Sign-ins and keys", "Anything you send")
                }
                SettingsGroupSection(
                    header = if (KettuStrings.isChinese()) "端到端加密与中继可见性" else "End-to-end privacy",
                    footer = if (KettuStrings.isChinese()) {
                        "右侧内容在这台设备与每台电脑之间采用 Noise 协议全程端到端加密，中继服务器仅透传密文。"
                    } else {
                        "Those are end-to-end encrypted with Noise between this device and each computer."
                    },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 13.dp),
                    ) {
                        PrivacyComparisonColumn(
                            title = KettuStrings.t("The relay sees"),
                            icon = KettuIcon.Eye,
                            iconTint = colors.ink2,
                            items = seesItems,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .width(0.5.dp)
                                .height(126.dp)
                                .background(colors.line),
                        )
                        PrivacyComparisonColumn(
                            title = KettuStrings.t("It never sees"),
                            icon = KettuIcon.EyeOff,
                            iconTint = colors.ok,
                            items = neverSeesItems,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    if (showRegionPicker && signedIn && officialOn) {
        OfficialRelayRegionPickerSheet(
            preference = preference,
            regionRows = regionRows,
            measuring = measuring,
            onTestSpeeds = ::triggerPingRefresh,
            onSelect = { next ->
                app.setPreferredRelay(next)
            },
            onDismiss = { showRegionPicker = false },
        )
    }
}

@Composable
private fun PrivacyComparisonColumn(
    title: String,
    icon: KettuIcon,
    iconTint: Color,
    items: List<String>,
    modifier: Modifier = Modifier,
) {
    val colors = Palette.colors
    Column(
        modifier = modifier.padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(bottom = 3.dp),
        ) {
            KettuIconView(icon = icon, size = 15.dp, tint = iconTint)
            Text(
                text = title,
                style = KettuType.buttonSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        items.forEach { text ->
            Text(
                text = text,
                style = KettuType.facts,
                color = colors.ink2,
            )
        }
    }
}

// ============================================================================
// 子页 3：Notifications（系统权限检查、总开关、按电脑入口、Live Updates、锁屏隐私）
// ============================================================================

@Composable
private fun NotificationsSettingsSubScreen(
    app: AppModel,
    activity: AppCompatActivity,
    onBack: () -> Unit,
    onNavigate: (AppRoute) -> Unit,
) {
    val _lang = LocalLanguageVersion.current
    val ui by app.state.collectAsState()
    val fcm by app.fcmPush.state.collectAsState()
    val colors = Palette.colors
    val hostPairs = ui.hosts.map { it to it.state.collectAsState().value }

    var systemGranted by remember { mutableStateOf(app.notifications.hasPermission()) }
    var promotedGranted by remember { mutableStateOf(app.notifications.canPostPromotedNotifications()) }
    var batteryUnrestricted by remember {
        mutableStateOf(
            activity.getSystemService(PowerManager::class.java)
                ?.isIgnoringBatteryOptimizations(activity.packageName) == true,
        )
    }
    var showFcmDebugKeys by remember { mutableStateOf(false) }
    val supportsPromoted = remember { app.notifications.supportsPromotedLiveUpdates() }
    var masterEnabled by remember { mutableStateOf(app.notifications.enabled) }
    var liveUpdates by remember { mutableStateOf(app.notifications.liveUpdatesEnabled) }
    var keepAliveInBackground by remember { mutableStateOf(app.notifications.keepAliveInBackgroundEnabled) }
    // 锁屏隐私开关：开启表示隐藏敏感会话与命令内容（对应 showLockScreenDetails == false）
    var hideLockScreenContent by remember { mutableStateOf(!app.notifications.showLockScreenDetails) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        systemGranted = granted || app.notifications.hasPermission()
        promotedGranted = app.notifications.canPostPromotedNotifications()
        if (systemGranted) {
            app.notifications.ensureChannels()
            app.syncWidgetsAndLiveNotifications()
        }
    }

    // Re-sync system notification, battery, and API 36+ promoted live update permissions on resume.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryUnrestricted = activity.getSystemService(PowerManager::class.java)
                    ?.isIgnoringBatteryOptimizations(activity.packageName) == true
                val nextSystem = app.notifications.hasPermission()
                val nextPromoted = app.notifications.canPostPromotedNotifications()
                val changed = nextSystem != systemGranted || nextPromoted != promotedGranted
                systemGranted = nextSystem
                promotedGranted = nextPromoted
                if (changed) {
                    if (nextSystem) app.notifications.ensureChannels()
                    app.syncWidgetsAndLiveNotifications()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val controlsActive = systemGranted && masterEnabled

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.desk)
            .navigationBarsPadding(),
    ) {
        SettingsTopBar(title = KettuStrings.t("Notifications"), onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // 1. 系统通知未授权时的顶部醒目提示横幅
            if (!systemGranted) {
                item(key = "notif_denied_banner") {
                    KettuCard(
                        modifier = Modifier.fillMaxWidth(),
                        backgroundColor = colors.attTint,
                        borderColor = colors.attRing,
                        cornerRadius = 15.dp,
                        padding = PaddingValues(14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.fox.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                KettuIconView(icon = KettuIcon.BellOff, size = 18.dp, tint = colors.fox)
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                SelectionContainer {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = KettuStrings.t("Notifications are off for Kettu"),
                                            style = KettuType.rowTitle.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.ink,
                                        )
                                        Text(
                                            text = if (KettuStrings.isChinese()) {
                                                "系统当前未授予通知权限，电脑无法在智能体等待你批准或完成任务时提醒这台设备。"
                                            } else {
                                                "Your computers can't alert this device when an agent needs your approval. Allow notifications in Android settings."
                                            },
                                            style = KettuType.facts,
                                            color = colors.ink2,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        KettuButton(
                                            text = if (KettuStrings.isChinese()) "请求通知权限" else "Allow notifications",
                                            compact = true,
                                            onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                        )
                                    }
                                    KettuButton(
                                        text = if (KettuStrings.isChinese()) "前往系统设置" else "Open settings",
                                        icon = KettuIcon.External,
                                        style = KettuButtonStyle.Subtle,
                                        compact = true,
                                        onClick = { openAppNotificationSettings(activity) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. 总开关与系统通知渠道入口
            item(key = "notif_master") {
                val isZh = KettuStrings.isChinese()
                val fcmReady = fcm.availability == FcmAvailability.READY
                val localFooter = if (ui.localMode) {
                    if (fcmReady) {
                        if (isZh) {
                            "本地模式下已启用 FCM 端到端加密离线推送，无需登录 Kettu 账号。"
                        } else {
                            "In Local mode, offline push notifications stay active via end-to-end encrypted FCM without signing in."
                        }
                    } else if (isZh) {
                        "当前处于本地模式，电脑无法通过 Kettu 推送服务发送通知；在「你 › 账号」登录即可开启远程推送。"
                    } else {
                        "In Local mode, your computers can't send push notifications. Sign in under You › Account to receive them."
                    }
                } else {
                    null
                }
                SettingsGroupSection(
                    header = if (isZh) "通知总控" else "General",
                    footer = localFooter,
                ) {
                    SettingsToggleRow(
                        title = if (isZh) "允许 Kettu 通知" else "Allow notifications",
                        subtitle = if (fcmReady) {
                            if (isZh) {
                                "后台或关闭应用时也可接收待审批、任务完成与报错提醒"
                            } else {
                                "Requests, finished turns and errors, even when Kettu is closed"
                            }
                        } else {
                            KettuStrings.t("Requests, finished turns and errors while Kettu is open")
                        },
                        icon = KettuIcon.Bell,
                        checked = masterEnabled && systemGranted,
                        onCheckedChange = { wantOn ->
                            if (wantOn && !systemGranted) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    openAppNotificationSettings(activity)
                                }
                            }
                            masterEnabled = wantOn
                            app.notifications.enabled = wantOn
                            if (wantOn) {
                                app.notifications.ensureChannels()
                            }
                            app.fcmPush.syncAllHosts()
                            app.syncWidgetsAndLiveNotifications()
                        },
                    )
                    SettingsRowDivider()
                    SettingsItemRow(
                        title = if (KettuStrings.isChinese()) "系统通知横幅与铃声" else "Channels, banners and sounds",
                        icon = KettuIcon.Settings,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ConnectionStatusDot(
                                    state = if (systemGranted) HostLinkVisual.Online else HostLinkVisual.Failed,
                                    size = 7.dp,
                                )
                                Text(
                                    text = if (systemGranted) {
                                        if (KettuStrings.isChinese()) "已允许" else "Allowed"
                                    } else {
                                        KettuStrings.t("Off")
                                    },
                                    style = KettuType.facts,
                                    color = if (systemGranted) colors.ink2 else colors.danger,
                                )
                            }
                        },
                        showExternal = true,
                        onClick = { openAppNotificationSettings(activity) },
                    )
                }
            }

            // 3. 按电脑独立通知设置
            if (hostPairs.isNotEmpty()) {
                item(key = "notif_hosts") {
                    SettingsGroupSection(
                        header = KettuStrings.t("From your computers"),
                        footer = if (!systemGranted) {
                            KettuStrings.t("Your choices are kept. They apply once Android lets Kettu notify you.")
                        } else {
                            KettuStrings.t("Each computer sends only the kinds you turn on for it.")
                        },
                    ) {
                        hostPairs.forEachIndexed { idx, (host, hostUi) ->
                            if (idx > 0) SettingsRowDivider()
                            SettingsItemRow(
                                title = hostUi.name,
                                subtitle = if (hostUi.linkVisual == HostLinkVisual.Online) {
                                    if (KettuStrings.isChinese()) "点击管理这台电脑的通知类型" else "Choose which events notify this device"
                                } else {
                                    KettuStrings.t("Offline")
                                },
                                leading = { HostSystemIcon(system = hostUi.effectiveSystem, size = 20.dp, tint = colors.ink) },
                                trailing = if (hostUi.linkVisual != HostLinkVisual.Online) {
                                    {
                                        ConnectionStatusDot(state = hostUi.linkVisual, size = 7.dp)
                                    }
                                } else {
                                    null
                                },
                                showChevron = true,
                                onClick = { onNavigate(AppRoute.HostNotifications(host.id)) },
                            )
                        }
                    }
                }
            }

            // 3.5. 远程离线推送（FCM）状态与诊断
            item(key = "notif_fcm_push") {
                val isZh = KettuStrings.isChinese()
                val fcmVisual = when (fcm.availability) {
                    FcmAvailability.READY -> HostLinkVisual.Online
                    FcmAvailability.FETCHING_TOKEN -> HostLinkVisual.Reconnecting
                    FcmAvailability.NOT_CONFIGURED -> HostLinkVisual.Offline
                    FcmAvailability.UNAVAILABLE, FcmAvailability.ERROR -> HostLinkVisual.Failed
                }
                val fcmStatusLabel = when (fcm.availability) {
                    FcmAvailability.READY -> if (isZh) "已就绪" else "Ready"
                    FcmAvailability.FETCHING_TOKEN -> if (isZh) "获取中…" else "Fetching…"
                    FcmAvailability.NOT_CONFIGURED -> if (isZh) "构建未配置" else "Not configured"
                    FcmAvailability.UNAVAILABLE -> if (isZh) "服务不可用" else "Unavailable"
                    FcmAvailability.ERROR -> if (isZh) "获取失败" else "Error"
                }
                val visibleHostIds = hostPairs.mapTo(HashSet()) { it.first.id }
                val registeredCount = fcm.hostStatuses.values.count {
                    it.hostId in visibleHostIds && it.state == HostPushSyncStatus.State.REGISTERED
                }
                val lastPushLabel = fcm.lastPushKind?.takeIf { it.isNotBlank() }?.let { kind ->
                    val localized = formatFcmPushKind(kind, isZh)
                    val clock = formatFcmPushClock(fcm.lastPushAtMs)
                    if (clock != null) "$localized ($clock)" else localized
                }
                val fcmSubtitle = when (fcm.availability) {
                    FcmAvailability.NOT_CONFIGURED -> if (isZh) {
                        "此安装包未内嵌 google-services.json；已缓存 ${fcm.cachedPushHostCount} 台主机验签密钥"
                    } else {
                        "Built without google-services.json; ${fcm.cachedPushHostCount} host signing keys cached"
                    }
                    FcmAvailability.READY -> {
                        val base = if (isZh) {
                            "已注册 $registeredCount/${hostPairs.size} 台电脑 · 验签密钥 ${fcm.cachedPushHostCount} 台"
                        } else {
                            "$registeredCount/${hostPairs.size} registered · ${fcm.cachedPushHostCount} host keys cached"
                        }
                        if (lastPushLabel != null) {
                            if (isZh) "$base · 最近：$lastPushLabel" else "$base · Last: $lastPushLabel"
                        } else {
                            base
                        }
                    }
                    else -> fcm.lastError ?: if (isZh) "检查 Google Play 服务或网络代理" else "Check Google Play services or network"
                }
                val fcmFooter = when (fcm.availability) {
                    FcmAvailability.NOT_CONFIGURED -> if (isZh) {
                        "放入 app/google-services.json 并重新编译即可启用 FCM 离线推送；无此文件时仍可正常编译并通过保活通道接收通知。"
                    } else {
                        "Add app/google-services.json and rebuild to enable offline FCM push. Builds without it still compile and use foreground links."
                    }
                    else -> if (isZh) {
                        "端到端加密：FCM 仅透传密文信封，由本机 X25519 私钥与主机 Ed25519 公钥在本地解密验签。"
                    } else {
                        "End-to-end encrypted: FCM carries only sealed envelopes decrypted and verified locally on this device."
                    }
                }
                fun copyPushValue(label: String, value: String) {
                    val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText(label, value))
                    app.showToast(KettuStrings.t("Copied"))
                }
                fun compactSecret(raw: String): String =
                    if (raw.length <= 24) raw else "${raw.take(12)}…${raw.takeLast(8)}"

                SettingsGroupSection(
                    header = if (isZh) "远程推送 (FCM)" else "Remote push (FCM)",
                    footer = fcmFooter,
                ) {
                    SettingsItemRow(
                        title = if (isZh) "FCM 推送通道" else "FCM push channel",
                        subtitle = fcmSubtitle,
                        icon = KettuIcon.Cloud,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ConnectionStatusDot(state = fcmVisual, size = 7.dp)
                                Text(
                                    text = fcmStatusLabel,
                                    style = KettuType.facts,
                                    color = when (fcm.availability) {
                                        FcmAvailability.READY -> colors.ok
                                        FcmAvailability.UNAVAILABLE, FcmAvailability.ERROR -> colors.danger
                                        else -> colors.ink2
                                    },
                                )
                            }
                        },
                    )
                    hostPairs.forEach { (host, hostUi) ->
                        SettingsRowDivider()
                        val st = fcm.hostStatuses[host.id]
                        val effectiveState = st?.state ?: if (hostUi.linkVisual == HostLinkVisual.Online) {
                            HostPushSyncStatus.State.PENDING
                        } else {
                            HostPushSyncStatus.State.OFFLINE
                        }
                        val hasKey = st?.hasSigningKey == true || host.id in fcm.cachedPushHostIds
                        val stText = when (effectiveState) {
                            HostPushSyncStatus.State.REGISTERED -> if (isZh) "已注册" else "Registered"
                            HostPushSyncStatus.State.DISABLED -> if (isZh) "已停用" else "Paused"
                            HostPushSyncStatus.State.HOST_UNSUPPORTED -> if (isZh) "桌面端暂未支持" else "Host update needed"
                            HostPushSyncStatus.State.OFFLINE -> KettuStrings.t("Offline")
                            HostPushSyncStatus.State.PENDING -> if (isZh) "待同步" else "Pending"
                            HostPushSyncStatus.State.ERROR -> if (isZh) "同步失败" else "Error"
                        }
                        val keySub = if (hasKey) {
                            if (isZh) "已缓存 Ed25519 验签公钥" else "Ed25519 signing key cached"
                        } else {
                            if (isZh) "尚未获取验签公钥（上线后自动同步）" else "Signing key not cached yet"
                        }
                        SettingsItemRow(
                            title = hostUi.name,
                            subtitle = keySub,
                            icon = if (effectiveState == HostPushSyncStatus.State.REGISTERED) KettuIcon.ShieldCheck else KettuIcon.Shield,
                            value = stText,
                            valueColor = when (effectiveState) {
                                HostPushSyncStatus.State.REGISTERED -> colors.ok
                                HostPushSyncStatus.State.ERROR -> colors.danger
                                else -> colors.ink3
                            },
                        )
                    }
                    if (fcm.availability == FcmAvailability.READY) {
                        SettingsRowDivider()
                        SettingsItemRow(
                            title = if (isZh) "后台唤醒与耗电权限" else "Background wake & battery",
                            subtitle = if (isZh) {
                                "一加/OPPO/小米/vivo 请在「耗电管理」开启允许自启动、关联启动与完全后台行为，避免杀后台后收不到推送"
                            } else {
                                "Allow auto-start, associated launch, and unrestricted background activity on OEM ROMs so FCM can wake Kettu"
                            },
                            icon = KettuIcon.Settings,
                            value = if (batteryUnrestricted) {
                                if (isZh) "已放行优化" else "Unrestricted"
                            } else {
                                if (isZh) "前往检查" else "Check"
                            },
                            valueColor = if (batteryUnrestricted) colors.ok else colors.ink2,
                            showExternal = true,
                            onClick = { openAppDetailsSettings(activity) },
                        )
                    }
                    SettingsRowDivider()
                    SettingsItemRow(
                        title = if (isZh) "刷新令牌并同步主机密钥" else "Refresh token & sync host keys",
                        subtitle = if (isZh) {
                            "重新拉取 FCM 令牌并同步已在线电脑的 Ed25519 验签公钥"
                        } else {
                            "Re-fetch FCM token and sync Ed25519 signing keys from online computers"
                        },
                        icon = KettuIcon.Refresh,
                        onClick = {
                            app.fcmPush.refreshAndSync()
                            app.showToast(if (isZh) "正在同步推送配置…" else "Syncing push settings…")
                        },
                    )
                    if (!fcm.token.isNullOrBlank() || !fcm.devicePublicKeyB64.isNullOrBlank()) {
                        SettingsRowDivider()
                        SettingsItemRow(
                            title = if (isZh) "开发与调试密钥" else "Diagnostic keys",
                            subtitle = if (isZh) {
                                "复制 FCM 令牌或设备 X25519 公钥用于手动测试"
                            } else {
                                "Copy FCM token or device X25519 key for CLI testing"
                            },
                            icon = KettuIcon.Key,
                            value = if (showFcmDebugKeys) {
                                if (isZh) "收起" else "Hide"
                            } else {
                                if (isZh) "展开" else "Show"
                            },
                            onClick = { showFcmDebugKeys = !showFcmDebugKeys },
                        )
                        AnimatedVisibility(
                            visible = showFcmDebugKeys,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            Column {
                                if (!fcm.token.isNullOrBlank()) {
                                    SettingsRowDivider()
                                    SettingsItemRow(
                                        title = if (isZh) "复制 FCM 令牌" else "Copy FCM token",
                                        subtitle = compactSecret(fcm.token!!),
                                        icon = KettuIcon.Copy,
                                        onClick = { copyPushValue("Kettu FCM Token", fcm.token!!) },
                                    )
                                }
                                if (!fcm.devicePublicKeyB64.isNullOrBlank()) {
                                    SettingsRowDivider()
                                    SettingsItemRow(
                                        title = if (isZh) "复制设备加密公钥" else "Copy device push key",
                                        subtitle = compactSecret(fcm.devicePublicKeyB64!!),
                                        icon = KettuIcon.Key,
                                        onClick = { copyPushValue("Kettu Device Push Key", fcm.devicePublicKeyB64!!) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Live Updates 与锁屏隐私开关
            item(key = "notif_device_behavior") {
                SettingsGroupSection(
                    header = if (KettuStrings.isChinese()) "这台设备上的展示方式" else "On this device",
                ) {
                    SettingsToggleRow(
                        title = KettuStrings.t("Live updates"),
                        subtitle = KettuStrings.t("Show active sessions and pending requests in the status bar and on the Lock Screen"),
                        icon = KettuIcon.Activity,
                        checked = liveUpdates,
                        enabled = controlsActive,
                        onCheckedChange = { on ->
                            liveUpdates = on
                            app.notifications.liveUpdatesEnabled = on
                            app.syncWidgetsAndLiveNotifications()
                        },
                    )
                    if (supportsPromoted) {
                        SettingsRowDivider()
                        SettingsItemRow(
                            title = KettuStrings.t("System live updates permission"),
                            subtitle = KettuStrings.t("Allow Android to show active Kettu sessions in the status bar and on the Lock Screen"),
                            icon = KettuIcon.Settings,
                            trailing = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    ConnectionStatusDot(
                                        state = if (promotedGranted) HostLinkVisual.Online else HostLinkVisual.Failed,
                                        size = 7.dp,
                                    )
                                    Text(
                                        text = if (promotedGranted) {
                                            KettuStrings.t("Allowed")
                                        } else {
                                            KettuStrings.t("Off")
                                        },
                                        style = KettuType.facts,
                                        color = if (promotedGranted) colors.ink2 else colors.danger,
                                    )
                                }
                            },
                            showExternal = true,
                            onClick = { openPromotedNotificationSettings(activity) },
                        )
                    }
                    SettingsRowDivider()
                    SettingsToggleRow(
                        title = if (KettuStrings.isChinese()) "后台运行会话时保持连接" else "Keep connection active in background",
                        subtitle = if (KettuStrings.isChinese()) {
                            "仅当有运行中会话或待审批请求且应用退入后台时短暂保活，空闲后自动停止"
                        } else {
                            "Briefly keep links alive only while turns run or requests wait in the background, stopping once idle"
                        },
                        icon = KettuIcon.Network,
                        checked = keepAliveInBackground,
                        enabled = true,
                        onCheckedChange = { on ->
                            keepAliveInBackground = on
                            app.notifications.keepAliveInBackgroundEnabled = on
                            app.syncWidgetsAndLiveNotifications()
                        },
                    )
                    SettingsRowDivider()
                    SettingsToggleRow(
                        title = if (KettuStrings.isChinese()) "锁屏隐藏敏感内容" else "Hide sensitive content on Lock Screen",
                        subtitle = if (KettuStrings.isChinese()) {
                            "开启后在锁屏隐藏会话标题与命令详情，仅显示哪台电脑有新请求"
                        } else {
                            "On: hide session titles and command text on the Lock Screen, showing only that a computer needs you"
                        },
                        icon = KettuIcon.EyeOff,
                        checked = hideLockScreenContent,
                        enabled = controlsActive,
                        onCheckedChange = { hide ->
                            hideLockScreenContent = hide
                            app.notifications.showLockScreenDetails = !hide
                            app.syncWidgetsAndLiveNotifications()
                        },
                    )
                }
            }

            // 锁屏通知预览示例
            item(key = "notif_lockscreen_preview") {
                KettuCard(
                    modifier = Modifier.fillMaxWidth(),
                    backgroundColor = colors.card,
                    cornerRadius = 15.dp,
                    padding = PaddingValues(14.dp),
                ) {
                    Text(
                        text = if (KettuStrings.isChinese()) "锁屏提醒预览" else "Lock Screen preview",
                        style = KettuType.tag,
                        color = colors.ink3,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.subtle)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AppIconPreviewBadge(icon = ui.appIcon, size = 32.dp, cornerRadius = 8.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (hideLockScreenContent) {
                                    "MacBook Pro"
                                } else if (KettuStrings.isChinese()) {
                                    "修复登录回调 · MacBook Pro"
                                } else {
                                    "Fix OAuth callback · MacBook Pro"
                                },
                                style = KettuType.buttonSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (hideLockScreenContent) {
                                    KettuStrings.t("Waiting for your answer")
                                } else if (KettuStrings.isChinese()) {
                                    "Claude Code 请求运行 ./gradlew test"
                                } else {
                                    "Claude Code wants to run ./gradlew test"
                                },
                                style = KettuType.facts,
                                color = colors.ink2,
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

// ============================================================================
// 子页 4：Appearance（3 张迷你主题预览卡片 + 7 档实时字号滑块与预览气泡）
// ============================================================================

@Composable
private fun AppearanceSettingsSubScreen(
    app: AppModel,
    onBack: () -> Unit,
    onNavigate: (AppRoute) -> Unit,
) {
    val _lang = LocalLanguageVersion.current
    val ui by app.state.collectAsState()
    val colors = Palette.colors
    val haptics = LocalKettuHaptics.current

    // 7 档文字大小滑块位置（未手调时默认显示标准档 Large = index 3）
    val effectiveStepIndex = ui.textSizeStep?.index ?: TextSizeStep.Large.index
    var sliderPos by remember(effectiveStepIndex) { mutableFloatStateOf(effectiveStepIndex.toFloat()) }
    val previewStep = remember(sliderPos) {
        TextSizeStep.fromIndex(sliderPos.roundToInt().coerceIn(0, TextSizeStep.entries.lastIndex)) ?: TextSizeStep.Large
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.desk)
            .navigationBarsPadding(),
    ) {
        SettingsTopBar(title = KettuStrings.t("Appearance"), onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // 1. 3 张可视化迷你手机外观预览卡片
            item(key = "app_color_mode") {
                SettingsGroupSection(
                    header = KettuStrings.t("Color mode"),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppearanceMode.entries.forEach { mode ->
                            AppearancePreviewCard(
                                mode = mode,
                                colorTheme = ui.colorTheme,
                                selected = ui.appearance == mode,
                                onClick = {
                                    if (ui.appearance != mode) haptics.perform(KettuHaptic.Tick)
                                    app.setAppearance(mode)
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // 1.25. 主题配色（Android 12+ Material You 动态取色 + 默认 + KettuAI/themes 7 套官方双极性主题）
            item(key = "app_color_theme") {
                val isZh = KettuStrings.isChinese()
                val previewDark = colors.isDark
                val dynamicSupported = KettuColorTheme.Dynamic.isSupported()
                SettingsGroupSection(
                    header = if (isZh) "主题配色" else "Color theme",
                    headerTrailing = {
                        Text(
                            text = ui.colorTheme.localizedName(isZh),
                            style = KettuType.facts,
                            color = colors.ink3,
                        )
                    },
                    footer = if (dynamicSupported) {
                        if (isZh) {
                            "动态取色基于 Material 3 实时提取系统壁纸与对比度色板（同步适配桌面小组件）；每套静态配色均含成对浅/深色方案。"
                        } else {
                            "Dynamic color uses Material 3 wallpaper and contrast-aware tonal palettes (including home widgets); every curated theme pairs light and dark modes."
                        }
                    } else {
                        if (isZh) {
                            "每套配色均包含成对的浅色与深色方案，会随上方颜色模式自动切换。"
                        } else {
                            "Every theme ships paired light and dark palettes that follow your color mode above."
                        }
                    },
                    contentPadding = PaddingValues(12.dp),
                ) {
                    val rows = remember { KettuColorTheme.staticThemes.chunked(2) }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (dynamicSupported) {
                            DynamicColorThemeCard(
                                previewDark = previewDark,
                                selected = ui.colorTheme == KettuColorTheme.Dynamic,
                                isZh = isZh,
                                onClick = {
                                    if (ui.colorTheme != KettuColorTheme.Dynamic) haptics.perform(KettuHaptic.Tick)
                                    app.setColorTheme(KettuColorTheme.Dynamic)
                                },
                            )
                        }
                        CustomColorThemeCard(
                            previewDark = previewDark,
                            selected = ui.colorTheme == KettuColorTheme.Custom,
                            themeOptions = ui.themeOptions,
                            isZh = isZh,
                            onSelect = {
                                if (ui.colorTheme != KettuColorTheme.Custom) haptics.perform(KettuHaptic.Tick)
                                app.setColorTheme(KettuColorTheme.Custom)
                            },
                            onPickColor = { argb ->
                                app.updateThemeOptions { it.copy(customAccentArgb = argb) }
                            },
                        )
                        rows.forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                pair.forEach { theme ->
                                    ColorThemePreviewCard(
                                        theme = theme,
                                        previewDark = previewDark,
                                        selected = ui.colorTheme == theme,
                                        isZh = isZh,
                                        onClick = {
                                            if (ui.colorTheme != theme) haptics.perform(KettuHaptic.Tick)
                                            app.setColorTheme(theme)
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // 1.35. 高级主题设置（纯黑 OLED / 表面着色 / 对比度增强 / 强调色覆盖）
            item(key = "app_theme_advanced") {
                AdvancedThemeSettingsSection(
                    colorTheme = ui.colorTheme,
                    themeOptions = ui.themeOptions,
                    isZh = KettuStrings.isChinese(),
                    app = app,
                )
            }

            // 1.5. 悬浮表面材质（液态玻璃 / 背景模糊 / 半透明 / 经典，带实时渲染预览）
            item(key = "surface_material") {
                val context = LocalContext.current
                val isZh = KettuStrings.isChinese()
                val effectiveMaterial = LocalEffectiveSurfaceMaterial.current
                val powerSaveActive = remember(context, effectiveMaterial) {
                    context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
                }
                val badgeText = when {
                    powerSaveActive && (ui.surfaceMaterial == SurfaceMaterial.LiquidGlass || ui.surfaceMaterial == SurfaceMaterial.BackdropBlur) ->
                        if (isZh) "省电降级" else "Battery Saver"
                    !ui.surfaceMaterial.isNativelySupported(Build.VERSION.SDK_INT) ->
                        if (isZh) "自动回退 · ${effectiveMaterial.localizedLabel(true)}" else "Fallback · ${effectiveMaterial.localizedLabel(false)}"
                    ui.surfaceMaterial == SurfaceMaterial.LiquidGlass -> "Android 13+"
                    ui.surfaceMaterial == SurfaceMaterial.BackdropBlur -> "Android 12+"
                    else -> null
                }
                SettingsGroupSection(
                    header = if (isZh) "材质风格" else "Surface material",
                    headerTrailing = badgeText?.let { text ->
                        {
                            Text(
                                text = text,
                                style = KettuType.facts,
                                color = colors.ink3,
                            )
                        }
                    },
                    footer = ui.surfaceMaterial.localizedDescription(
                        sdkInt = Build.VERSION.SDK_INT,
                        isPowerSaveMode = powerSaveActive,
                        isZh = isZh,
                    ),
                    contentPadding = PaddingValues(12.dp),
                ) {
                    SurfaceMaterialPreviewStage(
                        effectiveMaterial = effectiveMaterial,
                    )
                    Spacer(Modifier.height(12.dp))
                    KettuSegmentedControl(
                        options = listOf(
                            SurfaceMaterial.LiquidGlass to if (isZh) "液态玻璃" else "Liquid",
                            SurfaceMaterial.BackdropBlur to if (isZh) "背景模糊" else "Blur",
                            SurfaceMaterial.Translucent to if (isZh) "半透明" else "Frosted",
                            SurfaceMaterial.Solid to if (isZh) "经典" else "Classic",
                        ),
                        selected = ui.surfaceMaterial,
                        onSelect = { app.setSurfaceMaterial(it) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // 1.75. 全局应用字体切换与本地 .ttf / .otf 字体导入
            item(key = "app_font") {
                FontSettingsSection(
                    fontConfig = ui.fontConfig,
                    isZh = KettuStrings.isChinese(),
                    app = app,
                )
            }

            // 2. 7 档实时文字大小滑块与实时预览气泡
            item(key = "app_text_size") {
                SettingsGroupSection(
                    header = KettuStrings.t("Text size"),
                    headerTrailing = {
                        if (ui.textSizeStep == null) {
                            Text(
                                text = if (KettuStrings.isChinese()) "跟随系统" else "Follows system",
                                style = KettuType.facts,
                                color = colors.ink3,
                            )
                        } else {
                            Text(
                                text = if (KettuStrings.isChinese()) "恢复系统默认" else "Use system size",
                                style = KettuType.buttonSmall.copy(fontSize = 13.sp),
                                color = colors.control,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        app.setTextSizeStep(null)
                                        sliderPos = TextSizeStep.Large.index.toFloat()
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                    },
                    footer = if (KettuStrings.isChinese()) {
                        "拖动滑块即可立即按 7 档缩放回复、列表和菜单字号，也可随时恢复跟随系统默认。"
                    } else {
                        "Follows your system text size until you move the slider. Replies, lists and menus scale together."
                    },
                    contentPadding = PaddingValues(12.dp),
                ) {
                    // 实时预览气泡卡片（直观呈现当前滑块档位字号）
                    TextSizePreviewBubble(step = previewStep)

                    Spacer(Modifier.height(14.dp))

                    // 7 档滑块 + 刻度与当前档位标签
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "A",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.ink3,
                        )
                        Slider(
                            value = sliderPos,
                            onValueChange = { next ->
                                sliderPos = next
                                val snapped = TextSizeStep.fromIndex(next.roundToInt().coerceIn(0, 6))
                                if (snapped != null && snapped != ui.textSizeStep) {
                                    haptics.perform(KettuHaptic.GlassDetent)
                                    app.setTextSizeStep(snapped)
                                }
                            },
                            valueRange = 0f..6f,
                            steps = 5,
                            colors = SliderDefaults.colors(
                                thumbColor = colors.control,
                                activeTrackColor = colors.control,
                                inactiveTrackColor = colors.track,
                                activeTickColor = Color.White.copy(alpha = 0.7f),
                                inactiveTickColor = colors.ink3.copy(alpha = 0.4f),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "A",
                            fontSize = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.ink3,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = previewStep.localizedName(),
                            style = KettuType.facts.copy(fontWeight = FontWeight.Medium),
                            color = colors.ink,
                        )
                        Text(
                            text = "${(previewStep.scale * 100).roundToInt()}%",
                            style = KettuType.mono.copy(fontSize = 12.5.sp),
                            color = colors.ink3,
                        )
                    }
                }
            }

            // 3. 刷新率策略（自动自适应高刷 / 跟随系统）
            item(key = "display_frame_rate") {
                val context = LocalContext.current
                val isZh = KettuStrings.isChinese()
                val peakHzBadge = remember(context) { DisplayFrameRateController.formatPeakHzBadge(context) }
                SettingsGroupSection(
                    header = if (isZh) "刷新率" else "Refresh rate",
                    headerTrailing = {
                        Text(
                            text = if (isZh) "屏幕最高 $peakHzBadge" else "Up to $peakHzBadge",
                            style = KettuType.facts,
                            color = colors.ink3,
                        )
                    },
                    footer = when (ui.frameRateMode) {
                        FrameRateMode.Auto -> if (isZh) {
                            "自动模式会在滑动、手势和页面切换时请求屏幕高刷新率，静置或开启省电模式时自动回落，不强锁帧率。"
                        } else {
                            "Auto boosts refresh rate during scrolling, gestures and transitions, then relaxes when idle or in Battery Saver."
                        }
                        FrameRateMode.System -> if (isZh) {
                            "跟随系统模式完全交由系统与手机刷新率设置调度，应用不进行额外帧率请求。"
                        } else {
                            "Follow system defers all refresh-rate scheduling to Android and your device display settings."
                        }
                    },
                    contentPadding = PaddingValues(12.dp),
                ) {
                    KettuSegmentedControl(
                        options = listOf(
                            FrameRateMode.Auto to if (isZh) "自动" else "Auto",
                            FrameRateMode.System to if (isZh) "跟随系统" else "Follow system",
                        ),
                        selected = ui.frameRateMode,
                        onSelect = { app.setFrameRateMode(it) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // 4. 底部导航栏标签开关（默认纯图标，对齐 iOS）
            item(key = "tab_bar_labels") {
                SettingsGroupSection(
                    header = if (KettuStrings.isChinese()) "导航栏" else "Navigation",
                    footer = if (KettuStrings.isChinese()) {
                        "默认在底部导航栏图标下方显示文字名称；关闭后仅显示图标，界面更紧凑。"
                    } else {
                        "Shown below tab icons by default. Turn off for a compact icons-only bar."
                    },
                ) {
                    SettingsItemRow(
                        title = if (KettuStrings.isChinese()) "底部导航栏显示文字" else "Show tab bar labels",
                        icon = KettuIcon.Layers,
                        trailing = {
                            KettuSwitch(
                                checked = ui.showTabBarLabels,
                                onCheckedChange = { app.setShowTabBarLabels(it) },
                            )
                        },
                        onClick = { app.setShowTabBarLabels(!ui.showTabBarLabels) },
                    )
                }
            }

            // 4. 快捷入口：App Icon & Language
            item(key = "app_shortcuts") {
                SettingsGroupSection {
                    SettingsItemRow(
                        title = KettuStrings.t("App icon"),
                        icon = KettuIcon.Apps,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                AppIconPreviewBadge(icon = ui.appIcon, size = 22.dp, cornerRadius = 6.dp)
                                Text(
                                    text = ui.appIcon.localizedLabel(),
                                    style = KettuType.facts.copy(fontSize = 14.sp),
                                    color = colors.ink2,
                                )
                            }
                        },
                        showChevron = true,
                        onClick = { onNavigate(AppRoute.YouPage(YouSubPage.AppIcon)) },
                    )
                    SettingsRowDivider()
                    SettingsItemRow(
                        title = KettuStrings.t("Language"),
                        icon = KettuIcon.Language,
                        value = shownLanguageLabel(ui.language),
                        showChevron = true,
                        onClick = { onNavigate(AppRoute.Language) },
                    )
                }
            }
        }
    }
}

/** Android 12+ Material You 壁纸动态取色横幅卡片：实时展示当前壁纸提取的 Primary/Secondary/Tertiary 色板。 */
@Composable
private fun DynamicColorThemeCard(
    previewDark: Boolean,
    selected: Boolean,
    isZh: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeColors = Palette.colors
    val preview = KettuColorTheme.Dynamic.rememberResolvedColors(isDark = previewDark)
    val outerShape = RoundedCornerShape(13.dp)
    val swatchShape = RoundedCornerShape(10.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(outerShape)
            .background(if (selected) activeColors.controlTint else activeColors.subtle.copy(alpha = 0.55f))
            .border(
                width = if (selected) 1.5.dp else 0.5.dp,
                color = if (selected) activeColors.control else activeColors.line,
                shape = outerShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 2x2 Material You tonal palette badge sampled live from system wallpaper
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(swatchShape)
                .background(preview.desk)
                .border(0.5.dp, preview.lineStrong, swatchShape)
                .padding(5.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(preview.control))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(preview.primaryBg))
                }
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(preview.info))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(preview.merged))
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = KettuColorTheme.Dynamic.localizedName(isZh),
                style = KettuType.rowTitle.copy(
                    fontSize = 15.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (selected) activeColors.ink else activeColors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (isZh) "Material You · 跟随壁纸与系统对比度" else "Material You · Follows wallpaper & contrast",
                style = KettuType.facts.copy(fontSize = 12.sp),
                color = activeColors.ink3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (selected) {
            KettuIconView(icon = KettuIcon.Check, size = 16.dp, tint = activeColors.control)
        } else {
            Text(
                text = "M3",
                style = KettuType.tag,
                color = activeColors.ink3,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(activeColors.subtle)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

/** 主题配色预览卡片：以当前明暗极性实时预览每套 KettuAI/themes 色板的底色、卡片与语义强调色。 */
@Composable
private fun ColorThemePreviewCard(
    theme: KettuColorTheme,
    previewDark: Boolean,
    selected: Boolean,
    isZh: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeColors = Palette.colors
    val preview = remember(theme, previewDark) { theme.colors(isDark = previewDark) }
    val outerShape = RoundedCornerShape(13.dp)
    val swatchShape = RoundedCornerShape(9.dp)

    Column(
        modifier = modifier
            .clip(outerShape)
            .background(if (selected) activeColors.controlTint else activeColors.subtle.copy(alpha = 0.55f))
            .border(
                width = if (selected) 1.5.dp else 0.5.dp,
                color = if (selected) activeColors.control else activeColors.line,
                shape = outerShape,
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        // Mini themed UI card swatch
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(swatchShape)
                .background(preview.desk)
                .border(0.5.dp, preview.lineStrong, swatchShape)
                .padding(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(6.dp))
                    .background(preview.card)
                    .border(0.5.dp, preview.line, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(preview.fox),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.78f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(preview.ink.copy(alpha = 0.85f)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.54f)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(preview.ink3.copy(alpha = 0.65f)),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(preview.control))
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(preview.ok))
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(preview.merged))
                }
            }
        }

        // Theme title + active check indicator
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = theme.localizedName(isZh),
                style = KettuType.facts.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (selected) activeColors.ink else activeColors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                KettuIconView(icon = KettuIcon.Check, size = 14.dp, tint = activeColors.control)
            }
        }
    }
}

/** 迷你外观预览卡片：System 对角斜切浅色与深色，Light 纯浅色，Dark 纯深色，实时映射所选配色主题。 */
@Composable
private fun AppearancePreviewCard(
    mode: AppearanceMode,
    colorTheme: KettuColorTheme,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Palette.colors
    val lightPreview = colorTheme.rememberResolvedColors(isDark = false)
    val darkPreview = colorTheme.rememberResolvedColors(isDark = true)
    val cardShape = RoundedCornerShape(14.dp)
    val diagonalBottomRight = remember {
        GenericShape { size, _ ->
            moveTo(size.width, 0f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(134.dp)
                .then(
                    if (selected) {
                        Modifier
                            .border(2.dp, colors.control, cardShape)
                            .padding(3.dp)
                    } else {
                        Modifier
                    },
                )
                .clip(RoundedCornerShape(if (selected) 11.dp else 14.dp))
                .border(0.5.dp, colors.lineStrong, RoundedCornerShape(if (selected) 11.dp else 14.dp)),
        ) {
            when (mode) {
                AppearanceMode.System -> {
                    MiniPhoneSkeleton(palette = lightPreview)
                    Box(modifier = Modifier.fillMaxSize().clip(diagonalBottomRight)) {
                        MiniPhoneSkeleton(palette = darkPreview)
                    }
                }
                AppearanceMode.Light -> MiniPhoneSkeleton(palette = lightPreview)
                AppearanceMode.Dark -> MiniPhoneSkeleton(palette = darkPreview)
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.height(20.dp),
        ) {
            if (selected) {
                KettuIconView(icon = KettuIcon.Check, size = 14.dp, tint = colors.control)
            }
            Text(
                text = mode.localizedName(),
                style = KettuType.buttonSmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (selected) colors.ink else colors.ink2,
                maxLines = 1,
            )
        }
    }
}

/** 绘制迷你版 Kettu 首页轮廓（顶栏、问候条、3 条会话行含狐狸橙状态点、悬浮底栏与新建圆钮）。 */
@Composable
private fun MiniPhoneSkeleton(palette: KettuColors) {
    val bg = palette.app
    val ink = palette.ink.copy(alpha = 0.85f)
    val line = palette.ink2.copy(alpha = 0.28f)
    val sub = palette.subtle
    val bar = palette.card.copy(alpha = 0.94f)
    val edge = palette.lineStrong
    val fox = palette.fox

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 9.dp, vertical = 10.dp),
        ) {
            // 迷你顶栏：头像 + 电脑胶囊
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(ink.copy(alpha = 0.8f)))
                Box(modifier = Modifier.width(30.dp).height(10.dp).clip(CircleShape).background(sub))
            }
            Spacer(Modifier.height(9.dp))
            // 迷你问候标题横条
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.64f)
                    .height(5.5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(ink),
            )
            Spacer(Modifier.height(4.dp))
            // 3 行会话列表轮廓
            repeat(3) { idx ->
                Spacer(Modifier.height(7.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (idx == 0) fox else sub),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(if (idx == 2) 0.62f else 0.92f)
                                .height(3.5.dp)
                                .clip(CircleShape)
                                .background(line),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(if (idx == 1) 0.50f else 0.72f)
                                .height(2.5.dp)
                                .clip(CircleShape)
                                .background(sub),
                        )
                    }
                }
            }
        }
        // 底部迷你悬浮胶囊底栏 + 新建圆钮
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(13.dp)
                    .clip(CircleShape)
                    .background(bar)
                    .border(0.5.dp, edge, CircleShape),
            )
            Box(
                modifier = Modifier
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(ink),
            )
        }
    }
}

/** 实时文字大小预览对话气泡卡片。 */
@Composable
private fun TextSizePreviewBubble(step: TextSizeStep) {
    val colors = Palette.colors
    // 按 16sp 基准并直接以当前字体缩放渲染（KettuTheme 也会随 ui.textSizeStep 同步刷新 LocalDensity）
    val sampleBodySize = 15.5.sp
    val sampleCodeSize = 14.sp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.subtle)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Text(
                text = buildAnnotatedString {
                    if (KettuStrings.isChinese()) {
                        append("给报告命令加上 ")
                        withStyle(
                            SpanStyle(
                                fontFamily = KettuMonoFont,
                                fontSize = sampleCodeSize,
                                color = colors.codeInline,
                                background = colors.codeInlineBg,
                            ),
                        ) { append(" --json ") }
                        append(" 参数。")
                    } else {
                        append("Add a ")
                        withStyle(
                            SpanStyle(
                                fontFamily = KettuMonoFont,
                                fontSize = sampleCodeSize,
                                color = colors.codeInline,
                                background = colors.codeInlineBg,
                            ),
                        ) { append(" --json ") }
                        append(" flag to the report.")
                    }
                },
                style = KettuType.body.copy(fontSize = sampleBodySize),
                color = colors.ink,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.card)
                    .border(0.5.dp, colors.line, RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
        Text(
            text = buildAnnotatedString {
                if (KettuStrings.isChinese()) {
                    append("报告命令现在支持 ")
                    withStyle(
                        SpanStyle(
                            fontFamily = KettuMonoFont,
                            fontSize = sampleCodeSize,
                            color = colors.codeInline,
                            background = colors.codeInlineBg,
                        ),
                    ) { append(" --json ") }
                    append("，输出与表格中一致的数据行。")
                } else {
                    append("The report command now takes ")
                    withStyle(
                        SpanStyle(
                            fontFamily = KettuMonoFont,
                            fontSize = sampleCodeSize,
                            color = colors.codeInline,
                            background = colors.codeInlineBg,
                        ),
                    ) { append(" --json ") }
                    append(". It prints the same rows the table shows.")
                }
            },
            style = KettuType.body.copy(fontSize = sampleBodySize),
            color = colors.prose,
        )
    }
}

// ============================================================================
// 子页 5：AppIcon（6 格品牌图标网格，读取真实 app_icon_preview_* 资源）
// ============================================================================

@Composable
private fun AppIconSettingsSubScreen(
    app: AppModel,
    onBack: () -> Unit,
) {
    val _lang = LocalLanguageVersion.current
    val ui by app.state.collectAsState()
    val colors = Palette.colors
    val haptics = LocalKettuHaptics.current
    val icons = KettuAppIcon.entries

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.desk)
            .navigationBarsPadding(),
    ) {
        SettingsTopBar(title = KettuStrings.t("App icon"), onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item(key = "icon_grid") {
                SettingsGroupSection(
                    header = if (KettuStrings.isChinese()) "选择桌面图标" else "Choose an icon",
                    footer = if (KettuStrings.isChinese()) {
                        "选中后会立即切换主屏幕与应用切换器中的 Kettu 图标。部分启动器可能需要几秒刷新桌面缓存。"
                    } else {
                        "Changes the icon on your Home Screen and App Switcher right away. Some launchers may take a few seconds to refresh."
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 18.dp),
                ) {
                    val rows = icons.chunked(3)
                    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        rows.forEach { rowIcons ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowIcons.forEach { icon ->
                                    val chosen = ui.appIcon == icon
                                    AppIconGridCell(
                                        icon = icon,
                                        selected = chosen,
                                        onClick = {
                                            if (!chosen) {
                                                haptics.perform(KettuHaptic.Confirm)
                                                app.setAppIcon(icon)
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIconGridCell(
    icon: KettuAppIcon,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Palette.colors
    val outerShape = RoundedCornerShape(22.dp)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .then(
                    if (selected) {
                        Modifier
                            .border(2.dp, colors.control, outerShape)
                            .padding(4.dp)
                    } else {
                        Modifier.padding(4.dp)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            AppIconPreviewBadge(icon = icon, size = 72.dp, cornerRadius = 17.dp)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.height(18.dp),
        ) {
            if (selected) {
                KettuIconView(icon = KettuIcon.Check, size = 14.dp, tint = colors.control)
            }
            Text(
                text = icon.localizedLabel(),
                style = KettuType.facts.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = if (selected) colors.ink else colors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ============================================================================
// 子页 6：Security（生物识别锁、验证后切换、锁定延迟、隐私防截屏、终端 5 分钟锁）
// ============================================================================

@Composable
private fun SecuritySettingsSubScreen(
    app: AppModel,
    activity: AppCompatActivity,
    onBack: () -> Unit,
) {
    val _lang = LocalLanguageVersion.current
    val lockApp by app.lock.lockApp.collectAsState()
    val lockDelay by app.lock.lockDelaySeconds.collectAsState()
    val confirmApprovals by app.lock.confirmApprovals.collectAsState()
    val confirmFullAccess by app.lock.confirmFullAccess.collectAsState()
    val colors = Palette.colors

    var biometricReady by remember { mutableStateOf(BiometricHelper.isAvailable(activity)) }
    var secureRecents by remember { mutableStateOf(readSecureScreenEnabled(activity)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                biometricReady = BiometricHelper.isAvailable(activity)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    /** 在修改敏感安全开关前强制通过系统生物识别/设备凭据核验。 */
    fun verifyAndRun(title: String, action: () -> Unit) {
        if (!biometricReady) {
            app.showToast(
                if (KettuStrings.isChinese()) "请先在系统设置中录入指纹、人脸或锁屏密码"
                else "Set up biometrics or a screen lock in Android settings first",
            )
            return
        }
        BiometricHelper.authenticate(
            activity = activity,
            title = title,
            subtitle = if (KettuStrings.isChinese()) "验证身份以更改安全设置" else "Verify your identity to change security settings",
        ) { verified ->
            if (verified) {
                action()
            } else {
                app.showToast(if (KettuStrings.isChinese()) "身份验证未通过" else "Verification cancelled")
            }
        }
    }

    val delayChoices = listOf(
        0 to KettuStrings.t("Immediately"),
        60 to KettuStrings.t("1 minute"),
        300 to KettuStrings.t("5 minutes"),
        900 to if (KettuStrings.isChinese()) "15 分钟" else "15 minutes",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.desk)
            .navigationBarsPadding(),
    ) {
        SettingsTopBar(
            title = if (KettuStrings.isChinese()) "安全与生物锁" else "Security",
            onBack = onBack,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // 生物识别硬件不可用时的提示横幅
            if (!biometricReady) {
                item(key = "sec_no_biometric") {
                    KettuCard(
                        modifier = Modifier.fillMaxWidth(),
                        backgroundColor = colors.warningTint,
                        borderColor = colors.warning.copy(alpha = 0.25f),
                        cornerRadius = 15.dp,
                        padding = PaddingValues(14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            KettuIconView(icon = KettuIcon.Alert, size = 20.dp, tint = colors.warning)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SelectionContainer {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = if (KettuStrings.isChinese()) "尚未设置系统生物识别或锁屏密码" else "No biometric or screen lock set up",
                                            style = KettuType.rowTitle,
                                            color = colors.ink,
                                        )
                                        Text(
                                            text = if (KettuStrings.isChinese()) {
                                                "前往 Android 系统安全设置录入指纹、人脸或锁屏密码后，即可启用 Kettu 应用锁。"
                                            } else {
                                                "Enroll fingerprint, face unlock, or a device PIN in Android settings to enable Kettu app lock."
                                            },
                                            style = KettuType.facts,
                                            color = colors.ink2,
                                        )
                                    }
                                }
                                KettuButton(
                                    text = if (KettuStrings.isChinese()) "打开系统安全设置" else "Open security settings",
                                    icon = KettuIcon.External,
                                    style = KettuButtonStyle.Subtle,
                                    compact = true,
                                    onClick = {
                                        runCatching {
                                            activity.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // 1. 总 App 生物识别锁开关
            item(key = "sec_app_lock") {
                SettingsGroupSection(
                    header = if (KettuStrings.isChinese()) "应用锁定" else "App lock",
                    footer = if (KettuStrings.isChinese()) {
                        "锁定时，Kettu 会隐藏会话、回复与产物，切换至后台和多任务界面时也会自动覆盖隐私模糊遮罩。电脑上的会话继续运行。"
                    } else {
                        "While locked, Kettu hides your sessions, replies and artifacts, including in the recent apps switcher. Sessions keep running on your computers."
                    },
                ) {
                    SettingsToggleRow(
                        title = if (KettuStrings.isChinese()) "打开 Kettu 时需要生物识别验证" else "Require biometrics to open Kettu",
                        subtitle = if (KettuStrings.isChinese()) {
                            "开启或关闭均需先验证指纹、人脸或设备锁屏密码"
                        } else {
                            "Verifies your identity before enabling or turning off"
                        },
                        icon = KettuIcon.Fingerprint,
                        checked = lockApp,
                        enabled = biometricReady,
                        onCheckedChange = { next ->
                            val promptTitle = if (next) {
                                if (KettuStrings.isChinese()) "启用 Kettu 应用锁" else "Enable Kettu app lock"
                            } else {
                                if (KettuStrings.isChinese()) "关闭 Kettu 应用锁" else "Turn off Kettu app lock"
                            }
                            verifyAndRun(promptTitle) {
                                app.lock.setLockApp(next)
                            }
                        },
                    )
                }
            }

            // 2. 锁定延迟选项（开启应用锁后展示）
            if (lockApp) {
                item(key = "sec_delay") {
                    SettingsGroupSection(
                        header = KettuStrings.t("Lock after"),
                        footer = KettuStrings.t("How long Kettu may be out of sight before it asks again."),
                    ) {
                        delayChoices.forEachIndexed { idx, (sec, label) ->
                            if (idx > 0) SettingsRowDivider(startIndent = 16.dp)
                            val chosen = lockDelay == sec
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { app.lock.setLockDelaySeconds(sec) }
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = label,
                                    style = KettuType.body,
                                    color = colors.ink,
                                    modifier = Modifier.weight(1f),
                                )
                                if (chosen) {
                                    KettuIconView(icon = KettuIcon.Check, size = 18.dp, tint = colors.control)
                                }
                            }
                        }
                    }
                }
            }

            // 3. 敏感操作二次验证开关
            item(key = "sec_sensitive_actions") {
                SettingsGroupSection(
                    header = if (KettuStrings.isChinese()) "敏感授权确认" else "Sensitive actions",
                    footer = KettuStrings.t(
                        "Allowing asks for biometric verification each time, and notifications offer only Deny: to allow, open Kettu. Denying never asks.",
                    ),
                ) {
                    SettingsToggleRow(
                        title = if (KettuStrings.isChinese()) "允许权限请求前需要验证" else "Require verification to allow a request",
                        icon = KettuIcon.ShieldCheck,
                        checked = confirmApprovals,
                        enabled = biometricReady,
                        onCheckedChange = { next ->
                            verifyAndRun(
                                if (KettuStrings.isChinese()) "确认安全设置变更" else "Confirm security change",
                            ) {
                                app.lock.setConfirmApprovals(next)
                            }
                        },
                    )
                    SettingsRowDivider()
                    SettingsToggleRow(
                        title = if (KettuStrings.isChinese()) "切换至「完全访问」前需要验证" else "Require verification for Full access",
                        icon = KettuIcon.Shield,
                        checked = confirmFullAccess,
                        enabled = biometricReady,
                        onCheckedChange = { next ->
                            verifyAndRun(
                                if (KettuStrings.isChinese()) "确认安全设置变更" else "Confirm security change",
                            ) {
                                app.lock.setConfirmFullAccess(next)
                            }
                        },
                    )
                }
            }

            // 4. 后台隐私遮罩 / FLAG_SECURE 与 终端 5 分钟独立解锁说明
            item(key = "sec_privacy_and_terminal") {
                SettingsGroupSection(
                    header = if (KettuStrings.isChinese()) "隐私遮罩与终端保护" else "Privacy & terminal lock",
                ) {
                    SettingsToggleRow(
                        title = if (KettuStrings.isChinese()) "后台任务视图防截屏保护" else "Hide content in recent apps",
                        subtitle = if (KettuStrings.isChinese()) {
                            "开启应用锁时切后台自动模糊；启用此项还将阻止系统在多任务预览与截屏中记录画面"
                        } else {
                            "App lock blurs when backgrounded; turning this on also blocks system screenshots and recent-apps previews"
                        },
                        icon = KettuIcon.EyeOff,
                        checked = secureRecents,
                        onCheckedChange = { on ->
                            secureRecents = on
                            saveSecureScreen(activity, on)
                        },
                    )
                    SettingsRowDivider()
                    SettingsItemRow(
                        title = if (KettuStrings.isChinese()) "终端 5 分钟独立解锁" else "Terminal 5-minute lock",
                        subtitle = if (KettuStrings.isChinese()) {
                            "离开远程终端页面超过 5 分钟再返回时，无论是否开启应用锁都会要求重新生物识别解锁，防止他人误操作主机 Shell。"
                        } else {
                            "After leaving a remote terminal for more than 5 minutes, Kettu requires biometric verification again before resuming shell input."
                        },
                        icon = KettuIcon.Terminal,
                        trailing = {
                            KettuTag(
                                text = if (KettuStrings.isChinese()) "始终保护" else "Active",
                                color = colors.success,
                                background = colors.successTint,
                            )
                        },
                    )
                }
            }
        }
    }
}

// ============================================================================
// 子页 7：Storage（顶部彩色分段占用比例条 + 三类缓存体积与单项清理）
// ============================================================================

private data class StorageBucket(
    val kind: String,
    val title: String,
    val subtitle: String,
    val color: Color,
)

@Composable
private fun StorageSettingsSubScreen(
    app: AppModel,
    onBack: () -> Unit,
) {
    val langVersion = LocalLanguageVersion.current
    val colors = Palette.colors
    val scope = rememberCoroutineScope()

    val buckets = remember(colors.isDark, langVersion) {
        listOf(
            StorageBucket(
                kind = "sessions",
                title = KettuStrings.t("Session cache"),
                subtitle = KettuStrings.t("Lists and recent threads"),
                color = colors.series[0],
            ),
            StorageBucket(
                kind = "artifacts",
                title = if (KettuStrings.isChinese()) "产物缓存" else "Artifacts cache",
                subtitle = if (KettuStrings.isChinese()) "已缓存的页面、文档与列表" else "Cached pages, documents and lists",
                color = colors.series[2],
            ),
            StorageBucket(
                kind = "favicons",
                title = if (KettuStrings.isChinese()) "图片与图标缓存" else "Images & icons",
                subtitle = if (KettuStrings.isChinese()) "会话中的图片缩略图与网站图标" else "Inline images and link favicons",
                color = colors.series[3],
            ),
        )
    }

    val sizes = remember { mutableStateMapOf<String, Long>() }
    var measured by remember { mutableStateOf(false) }
    var clearingKind by remember { mutableStateOf<String?>(null) }

    suspend fun refreshSizes() {
        val result = withContext(Dispatchers.IO) {
            mapOf(
                "sessions" to app.cacheSizeBytes("sessions"),
                "artifacts" to app.cacheSizeBytes("artifacts"),
                "favicons" to app.cacheSizeBytes("favicons"),
            )
        }
        sizes.putAll(result)
        measured = true
    }

    LaunchedEffect(Unit) { refreshSizes() }

    val totalBytes = buckets.sumOf { sizes[it.kind] ?: 0L }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.desk)
            .navigationBarsPadding(),
    ) {
        SettingsTopBar(title = KettuStrings.t("Storage"), onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // 1. 顶部彩色分段占用比例条卡片
            item(key = "storage_bar") {
                SettingsGroupSection(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (measured) formatByteSize(totalBytes) else "…",
                            style = KettuType.pageTitle.copy(fontSize = 24.sp),
                            color = colors.ink,
                        )
                        Text(
                            text = if (KettuStrings.isChinese()) "保存在这台设备上" else "kept on this device",
                            style = KettuType.facts.copy(fontSize = 14.sp),
                            color = colors.ink3,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    // 彩色分段比例条
                    val nonZeroBuckets = buckets.filter { (sizes[it.kind] ?: 0L) > 0L }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(colors.ringTrack),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        nonZeroBuckets.forEach { bucket ->
                            val bytes = sizes[bucket.kind] ?: 0L
                            val weight = (bytes.toFloat() / totalBytes.coerceAtLeast(1L).toFloat()).coerceAtLeast(0.04f)
                            Box(
                                modifier = Modifier
                                    .weight(weight)
                                    .fillMaxHeight()
                                    .background(bucket.color),
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // 三色图例
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        buckets.forEach { bucket ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(RoundedCornerShape(2.5.dp))
                                        .background(bucket.color),
                                )
                                Text(
                                    text = bucket.title,
                                    style = KettuType.tag.copy(fontSize = 12.sp),
                                    color = colors.ink3,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // 2. 分项体积与单项清理按钮
            item(key = "storage_items") {
                SettingsGroupSection(
                    header = if (KettuStrings.isChinese()) "缓存明细" else "Cached data",
                    footer = if (KettuStrings.isChinese()) {
                        "清理本机缓存只会删除这台设备上的临时副本，绝不会影响电脑上的真实会话、文件和设置。"
                    } else {
                        "Clearing removes only this device's local copy. Everything on your computers stays untouched."
                    },
                ) {
                    buckets.forEachIndexed { idx, bucket ->
                        if (idx > 0) SettingsRowDivider()
                        val bytes = sizes[bucket.kind] ?: 0L
                        val isClearing = clearingKind == bucket.kind
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier.width(20.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(RoundedCornerShape(2.5.dp))
                                        .background(bucket.color),
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = bucket.title,
                                    style = KettuType.rowTitle,
                                    color = colors.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = bucket.subtitle,
                                    style = KettuType.facts,
                                    color = colors.ink3,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = if (measured) formatByteSize(bytes) else "…",
                                style = KettuType.mono.copy(fontSize = 13.5.sp),
                                color = colors.ink2,
                            )
                            KettuButton(
                                text = if (isClearing) "…" else KettuStrings.t("Clear"),
                                style = KettuButtonStyle.Subtle,
                                compact = true,
                                enabled = measured && clearingKind == null && bytes > 0L,
                                onClick = {
                                    clearingKind = bucket.kind
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            app.clearCache(bucket.kind)
                                        }
                                        refreshSizes()
                                        clearingKind = null
                                    }
                                },
                            )
                        }
                    }
                }
            }

            // 3. 全部清理快捷按钮
            if (measured && totalBytes > 0L) {
                item(key = "storage_clear_all") {
                    KettuButton(
                        text = if (KettuStrings.isChinese()) "清理全部本机缓存" else "Clear all cached data",
                        icon = KettuIcon.Trash,
                        style = KettuButtonStyle.Subtle,
                        enabled = clearingKind == null,
                        onClick = {
                            clearingKind = "all"
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    app.clearCache("sessions")
                                    app.clearCache("artifacts")
                                    app.clearCache("favicons")
                                }
                                refreshSizes()
                                clearingKind = null
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
