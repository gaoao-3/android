package sh.kettu.android.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import sh.kettu.android.app.KettuStrings
import sh.kettu.android.theme.AgentMark
import sh.kettu.android.theme.KettuIcon
import sh.kettu.android.theme.KettuIconView
import sh.kettu.android.theme.KettuType
import sh.kettu.android.theme.Palette
import sh.kettu.android.ui.common.KettuTag
import sh.kettu.android.ui.common.ModalBottomSheet
import sh.kettu.android.ui.composer.localizedEffortStopLabel
import sh.kettu.kit.model.AgentOptions
import sh.kettu.kit.model.AgentStatus
import sh.kettu.kit.model.ConfigOption
import sh.kettu.kit.model.StepPick
import sh.kettu.kit.model.menuAgents
import java.util.Locale

/**
 * Resolves the installed, ready-to-start agents that should be offered in workflow step pickers.
 * Avoids showing dozens of uninstalled registry harnesses.
 */
internal fun readyWorkflowAgents(agents: List<AgentStatus>): List<AgentStatus> =
    agents.menuAgents()

/**
 * Formats a pinned [StepPick] into a compact human-readable label (e.g.
 * `"Google Antigravity · Gemini 4 Neon · 高"`).
 */
internal fun formatStepPickSummary(
    pick: StepPick?,
    agents: List<AgentStatus>,
    agentOptions: List<AgentOptions>,
    isZh: Boolean = KettuStrings.isChinese(),
): String {
    if (pick == null) return KettuStrings.t("Auto pick")
    val agentName = agents.firstOrNull { it.id == pick.agentId }?.name ?: pick.agentId
    val options = agentOptions.firstOrNull { it.agentId == pick.agentId }?.config.orEmpty()
    val modelLabel = pick.model?.takeIf { it.isNotBlank() }?.let { rawModel ->
        val modelChoices = options.firstOrNull { it.category == ConfigOption.Category.MODEL && !it.isBoolean }?.choices
        modelChoices?.firstOrNull { it.value == rawModel }?.name ?: rawModel
    }
    val effortLabel = pick.effort?.takeIf { it.isNotBlank() }?.let { rawEffort ->
        val effortChoices = options.firstOrNull { it.category == ConfigOption.Category.THOUGHT_LEVEL && !it.isBoolean }?.choices
        val display = effortChoices?.firstOrNull { it.value == rawEffort }?.name ?: rawEffort
        localizedEffortStopLabel(display, isZh)
    }
    return listOfNotNull(agentName, modelLabel, effortLabel).joinToString(" · ")
}

/**
 * Unified workflow step agent / model / effort picker sheet.
 *
 * Used across Workflow Detail (`MarketplaceScreen`), active Task view (`TaskScreen`), and
 * New Session workflow setup (`NewSessionScreen`). Features:
 * - Installed & ready harnesses only (`menuAgents()`), with fallback display if an older pin
 *   points to an uninstalled harness.
 * - Single flat `LazyColumn` (no nested scrolling) inside a height-capped `ModalBottomSheet`
 *   so headers never collide with the status bar and scrolling stays 120Hz-smooth.
 * - Expandable model list (untruncated, with instant search when > 8 models) and localized
 *   thinking effort selector.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkflowStepPickSheet(
    title: String,
    stepName: String? = null,
    stepHint: String? = null,
    reviewOfNames: List<String> = emptyList(),
    currentPin: StepPick?,
    agents: List<AgentStatus>,
    agentOptions: List<AgentOptions>,
    onDismiss: () -> Unit,
    onSelect: (StepPick?) -> Unit,
) {
    val colors = Palette.colors
    val isZh = KettuStrings.isChinese()
    val haptics = LocalHapticFeedback.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val maxSheetHeight = remember(screenHeightDp) { (screenHeightDp * 0.80f).dp.coerceIn(360.dp, 680.dp) }

    val readyAgents = remember(agents) { readyWorkflowAgents(agents) }
    val missingPinnedAgent = remember(agents, readyAgents, currentPin?.agentId) {
        val pinnedId = currentPin?.agentId ?: return@remember null
        if (readyAgents.any { it.id == pinnedId }) null
        else agents.firstOrNull { it.id == pinnedId }
    }
    val optionsByAgent = remember(agentOptions) { agentOptions.associateBy { it.agentId } }

    var expandedAgentId by remember(currentPin?.agentId) {
        mutableStateOf(
            currentPin?.agentId?.takeIf { id ->
                val cfg = optionsByAgent[id]?.config.orEmpty()
                cfg.any { (it.category == ConfigOption.Category.MODEL || it.category == ConfigOption.Category.THOUGHT_LEVEL) && !it.isBoolean && !it.choices.isNullOrEmpty() }
            },
        )
    }
    var modelSearchQuery by remember(expandedAgentId) { mutableStateOf("") }
    var draftEffortByAgent by remember(currentPin) {
        val initialEffort = currentPin?.effort?.takeIf { it.isNotBlank() }
        val initialMap: Map<String, String> = if (currentPin != null && initialEffort != null) {
            mapOf(currentPin.agentId to initialEffort)
        } else {
            emptyMap()
        }
        mutableStateOf(initialMap)
    }

    fun commitPick(pick: StepPick?) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onSelect(pick)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.card,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // Fixed header (never scrolls away or collides with status bar)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 14.dp, top = 2.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = title,
                            style = KettuType.navTitle,
                            color = colors.ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!stepName.isNullOrBlank()) {
                            Text(
                                text = stepName,
                                style = KettuType.facts,
                                color = colors.ink3,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(colors.subtle)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        KettuIconView(icon = KettuIcon.Close, size = 15.dp, tint = colors.ink2)
                    }
                }

                if (reviewOfNames.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.violetTint)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        KettuIconView(icon = KettuIcon.Sparkles, size = 13.dp, tint = colors.violet)
                        Text(
                            text = if (isZh) {
                                "独立审查步骤 · 建议避开「${reviewOfNames.joinToString("、")}」所用智能体"
                            } else {
                                "Independent review · avoid agent used by ${reviewOfNames.joinToString(", ")}"
                            },
                            style = KettuType.tag,
                            color = colors.violet,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (!stepHint.isNullOrBlank()) {
                    Text(
                        text = stepHint,
                        style = KettuType.facts,
                        color = colors.ink3,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = colors.lineSubtle)

            // Single flat LazyColumn for jank-free 120Hz scrolling with ModalBottomSheet
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // 1. Auto pick option
                item(key = "__auto__") {
                    val isAuto = currentPin == null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isAuto) colors.violetTint else colors.subtle)
                            .border(
                                width = if (isAuto) 1.dp else 0.5.dp,
                                color = if (isAuto) colors.violet else colors.lineSubtle,
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable { commitPick(null) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isAuto) colors.violet.copy(alpha = 0.16f) else colors.card),
                            contentAlignment = Alignment.Center,
                        ) {
                            KettuIconView(icon = KettuIcon.Sparkles, size = 17.dp, tint = colors.violet)
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = KettuStrings.t("Auto pick (recommended)"),
                                style = KettuType.rowTitle,
                                color = colors.ink,
                            )
                            Text(
                                text = KettuStrings.t("Let Kettu pick the best agent for this step"),
                                style = KettuType.facts,
                                color = colors.ink3,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isAuto) {
                            KettuIconView(icon = KettuIcon.Check, size = 18.dp, tint = colors.violet)
                        }
                    }
                }

                // 2. Installed & ready harnesses section header
                item(key = "__ready_header__") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (isZh) "已安装可用的智能体" else "Installed harnesses",
                            style = KettuType.section,
                            color = colors.ink3,
                        )
                        Text(
                            text = "${readyAgents.size}",
                            style = KettuType.tag,
                            color = colors.ink3,
                        )
                    }
                }

                if (readyAgents.isEmpty()) {
                    item(key = "__empty_agents__") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.subtle)
                                .padding(horizontal = 14.dp, vertical = 18.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = KettuStrings.t("No agents installed on this computer"),
                                style = KettuType.facts,
                                color = colors.ink3,
                            )
                        }
                    }
                }

                // 3. Each ready harness + inline flat expanded model & effort items
                readyAgents.forEach { agent ->
                    val isPickedAgent = currentPin?.agentId == agent.id
                    val config = optionsByAgent[agent.id]?.config.orEmpty()
                    val modelChoices = config
                        .firstOrNull { it.category == ConfigOption.Category.MODEL && !it.isBoolean }
                        ?.choices.orEmpty()
                    val effortOption = config
                        .firstOrNull { it.category == ConfigOption.Category.THOUGHT_LEVEL && !it.isBoolean }
                    val effortChoices = effortOption?.choices.orEmpty()
                    val hasDetails = modelChoices.isNotEmpty() || effortChoices.isNotEmpty()
                    val isExpanded = expandedAgentId == agent.id && hasDetails
                    val activeEffort = draftEffortByAgent[agent.id]

                    item(key = "agent:${agent.id}") {
                        val subtitle = when {
                            isPickedAgent -> {
                                val summaryParts = buildList {
                                    currentPin?.model?.takeIf { it.isNotBlank() }?.let { raw ->
                                        add(modelChoices.firstOrNull { it.value == raw }?.name ?: raw)
                                    } ?: add(if (isZh) "默认模型" else "Default model")
                                    currentPin?.effort?.takeIf { it.isNotBlank() }?.let { raw ->
                                        val name = effortChoices.firstOrNull { it.value == raw }?.name ?: raw
                                        add(localizedEffortStopLabel(name, isZh))
                                    }
                                }
                                summaryParts.joinToString(" · ")
                            }
                            else -> {
                                val metaParts = buildList {
                                    agent.account?.label?.takeIf { it.isNotBlank() }?.let { add(it) }
                                    if (modelChoices.isNotEmpty()) {
                                        add(if (isZh) "${modelChoices.size} 个模型" else "${modelChoices.size} models")
                                    } else {
                                        agent.version?.takeIf { it.isNotBlank() }?.let { add("v$it") }
                                    }
                                }
                                metaParts.joinToString(" · ").takeIf { it.isNotBlank() }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isPickedAgent) colors.controlTint else colors.subtle)
                                .border(
                                    width = if (isPickedAgent || isExpanded) 1.dp else 0.5.dp,
                                    color = when {
                                        isPickedAgent -> colors.control
                                        isExpanded -> colors.lineStrong
                                        else -> colors.lineSubtle
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                )
                                .clickable {
                                    if (!hasDetails) {
                                        commitPick(StepPick(agentId = agent.id))
                                    } else {
                                        expandedAgentId = if (isExpanded) null else agent.id
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.card),
                                contentAlignment = Alignment.Center,
                            ) {
                                AgentMark(agentId = agent.id, size = 21.dp)
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = agent.name,
                                        style = KettuType.rowTitle,
                                        color = colors.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (agent.isDefault == true) {
                                        KettuTag(
                                            text = if (isZh) "默认" else "Default",
                                            color = colors.ink2,
                                            background = colors.card,
                                        )
                                    }
                                }
                                if (!subtitle.isNullOrBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = KettuType.facts,
                                        color = if (isPickedAgent) colors.control else colors.ink3,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (isPickedAgent) {
                                KettuIconView(icon = KettuIcon.Check, size = 18.dp, tint = colors.control)
                            }
                            if (hasDetails) {
                                KettuIconView(
                                    icon = if (isExpanded) KettuIcon.ChevronUp else KettuIcon.ChevronDown,
                                    size = 16.dp,
                                    tint = colors.ink3,
                                )
                            }
                        }
                    }

                    if (isExpanded) {
                        // Quick "use default model" row
                        item(key = "agent:${agent.id}:default") {
                            val isDefaultPicked = isPickedAgent && currentPin?.model == null &&
                                (currentPin?.effort ?: "") == (activeEffort ?: "")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(if (isDefaultPicked) colors.controlTint else colors.desk)
                                    .border(
                                        0.5.dp,
                                        if (isDefaultPicked) colors.control else colors.lineSubtle,
                                        RoundedCornerShape(11.dp),
                                    )
                                    .clickable {
                                        commitPick(
                                            StepPick(
                                                agentId = agent.id,
                                                model = null,
                                                effort = activeEffort,
                                            ),
                                        )
                                    }
                                    .padding(horizontal = 13.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = KettuStrings.t("Default model"),
                                        style = KettuType.rowTitle.copy(fontWeight = FontWeight.Medium),
                                        color = colors.ink,
                                    )
                                    Text(
                                        text = if (isZh) "使用 ${agent.name} 的默认模型配置" else "Use ${agent.name}'s default model",
                                        style = KettuType.tag,
                                        color = colors.ink3,
                                    )
                                }
                                if (isDefaultPicked) {
                                    KettuIconView(icon = KettuIcon.Check, size = 16.dp, tint = colors.control)
                                }
                            }
                        }

                        // Thinking effort row (if supported by this harness)
                        if (effortChoices.isNotEmpty()) {
                            item(key = "agent:${agent.id}:effort") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, top = 2.dp, bottom = 2.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = if (isZh) "思考力度" else "Thinking effort",
                                            style = KettuType.tag.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.ink3,
                                        )
                                        if (isPickedAgent && (currentPin?.effort ?: "") != (activeEffort ?: "")) {
                                            Text(
                                                text = if (isZh) "应用力度" else "Apply",
                                                style = KettuType.tag.copy(fontWeight = FontWeight.SemiBold),
                                                color = colors.control,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(colors.controlTint)
                                                    .clickable {
                                                        commitPick(
                                                            StepPick(
                                                                agentId = agent.id,
                                                                model = currentPin?.model,
                                                                effort = activeEffort,
                                                            ),
                                                        )
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        item(key = "effort:default") {
                                            val selected = activeEffort.isNullOrBlank()
                                            EffortChip(
                                                label = if (isZh) "默认" else "Default",
                                                selected = selected,
                                                onClick = {
                                                    draftEffortByAgent = draftEffortByAgent - agent.id
                                                },
                                            )
                                        }
                                        items(effortChoices, key = { "effort:${it.value}" }) { choice ->
                                            val selected = activeEffort == choice.value
                                            EffortChip(
                                                label = localizedEffortStopLabel(choice.name, isZh),
                                                selected = selected,
                                                onClick = {
                                                    draftEffortByAgent = draftEffortByAgent + (agent.id to choice.value)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Model search box when there are many models (> 8)
                        if (modelChoices.size > 8) {
                            item(key = "agent:${agent.id}:search") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.desk)
                                        .border(0.5.dp, colors.line, RoundedCornerShape(10.dp))
                                        .padding(horizontal = 11.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    KettuIconView(icon = KettuIcon.Search, size = 15.dp, tint = colors.ink3)
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (modelSearchQuery.isEmpty()) {
                                            Text(
                                                text = if (isZh) "筛选模型 (${modelChoices.size})…" else "Filter ${modelChoices.size} models…",
                                                style = KettuType.facts,
                                                color = colors.ink3,
                                            )
                                        }
                                        BasicTextField(
                                            value = modelSearchQuery,
                                            onValueChange = { modelSearchQuery = it },
                                            singleLine = true,
                                            textStyle = KettuType.facts.copy(color = colors.ink),
                                            cursorBrush = SolidColor(colors.control),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    if (modelSearchQuery.isNotEmpty()) {
                                        KettuIconView(
                                            icon = KettuIcon.Close,
                                            size = 14.dp,
                                            tint = colors.ink3,
                                            modifier = Modifier.clickable { modelSearchQuery = "" },
                                        )
                                    }
                                }
                            }
                        }

                        // All matching model items rendered directly in LazyColumn (never truncated)
                        val query = modelSearchQuery.trim().lowercase(Locale.ROOT)
                        val filteredModels = if (query.isEmpty()) {
                            modelChoices
                        } else {
                            modelChoices.filter { c ->
                                c.name.lowercase(Locale.ROOT).contains(query) ||
                                    c.value.lowercase(Locale.ROOT).contains(query) ||
                                    c.group?.lowercase(Locale.ROOT)?.contains(query) == true
                            }
                        }

                        if (filteredModels.isEmpty() && modelChoices.isNotEmpty()) {
                            item(key = "agent:${agent.id}:no_match") {
                                Text(
                                    text = if (isZh) "没有匹配的模型" else "No matching models",
                                    style = KettuType.facts,
                                    color = colors.ink3,
                                    modifier = Modifier.padding(start = 20.dp, top = 4.dp, bottom = 4.dp),
                                )
                            }
                        } else {
                            items(filteredModels, key = { "agent:${agent.id}:model:${it.value}" }) { choice ->
                                val isModelPicked = isPickedAgent && currentPin?.model == choice.value
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isModelPicked) colors.controlTint else colors.desk)
                                        .border(
                                            0.5.dp,
                                            if (isModelPicked) colors.control else colors.lineSubtle,
                                            RoundedCornerShape(10.dp),
                                        )
                                        .clickable {
                                            commitPick(
                                                StepPick(
                                                    agentId = agent.id,
                                                    model = choice.value,
                                                    effort = activeEffort,
                                                ),
                                            )
                                        }
                                        .padding(horizontal = 13.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(
                                            text = choice.name,
                                            style = KettuType.facts.copy(
                                                fontWeight = if (isModelPicked) FontWeight.SemiBold else FontWeight.Normal,
                                            ),
                                            color = if (isModelPicked) colors.control else colors.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val secondary = choice.description?.takeIf { it.isNotBlank() }
                                            ?: choice.group?.takeIf { it.isNotBlank() }
                                            ?: choice.value.takeIf { !it.equals(choice.name, ignoreCase = true) }
                                        if (!secondary.isNullOrBlank()) {
                                            Text(
                                                text = secondary,
                                                style = KettuType.tag,
                                                color = colors.ink3,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (isModelPicked) {
                                        KettuIconView(icon = KettuIcon.Check, size = 15.dp, tint = colors.control)
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Fallback row if an existing pin points to an uninstalled/hidden harness
                if (missingPinnedAgent != null || (currentPin != null && readyAgents.none { it.id == currentPin.agentId })) {
                    item(key = "__missing_pinned__") {
                        val pinnedId = currentPin?.agentId.orEmpty()
                        val displayName = missingPinnedAgent?.name ?: pinnedId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.warningTint)
                                .border(0.5.dp, colors.warning, RoundedCornerShape(12.dp))
                                .padding(horizontal = 13.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AgentMark(agentId = pinnedId, size = 18.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = displayName, style = KettuType.rowTitle, color = colors.ink)
                                Text(
                                    text = if (isZh) "当前已固定，但此电脑尚未安装或已禁用，请在上方重新选择" else "Currently pinned, but unavailable on this computer",
                                    style = KettuType.tag,
                                    color = colors.warning,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EffortChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = Palette.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) colors.controlTint else colors.desk)
            .border(
                width = if (selected) 1.dp else 0.5.dp,
                color = if (selected) colors.control else colors.line,
                shape = RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = KettuType.pill,
            color = if (selected) colors.control else colors.ink2,
        )
    }
}
