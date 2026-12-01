package sh.kettu.android.ui.tasks

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import sh.kettu.kit.model.AgentOptions
import sh.kettu.kit.model.AgentStatus
import sh.kettu.kit.model.ConfigOption
import sh.kettu.kit.model.ConfigValue
import sh.kettu.kit.model.StepPick
import sh.kettu.kit.model.TaskEnd
import sh.kettu.kit.model.Workflow
import sh.kettu.kit.model.WorkflowLocale
import sh.kettu.kit.model.WorkflowOutcome
import sh.kettu.kit.model.WorkflowStep

class WorkflowStepPickSheetTest {

    private fun fakeAgent(
        id: String,
        name: String,
        state: String = "ready",
        installed: Boolean = true,
        disabled: Boolean? = null,
        hidden: Boolean? = null,
    ): AgentStatus = AgentStatus(
        id = id,
        name = name,
        state = state,
        disabled = disabled,
        hidden = hidden,
        pkg = AgentStatus.Package(installed = installed, name = id),
    )

    @Test
    fun readyWorkflowAgentsFiltersOutUninstalledDisabledAndHiddenHarnesses() {
        val all = listOf(
            fakeAgent(id = "antigravity", name = "Google Antigravity", state = "ready", installed = true),
            fakeAgent(id = "claude-code", name = "Claude Code", state = "not-installed", installed = false),
            fakeAgent(id = "codex", name = "Codex", state = "not-installed", installed = false),
            fakeAgent(id = "pi", name = "Pi", state = "ready", installed = true),
            fakeAgent(id = "disabled-one", name = "Disabled", state = "ready", installed = true, disabled = true),
            fakeAgent(id = "hidden-one", name = "Hidden", state = "ready", installed = true, hidden = true),
        )

        val ready = readyWorkflowAgents(all)
        assertEquals(listOf("antigravity", "pi"), ready.map { it.id })
    }

    @Test
    fun formatStepPickSummaryShowsAgentModelAndLocalizedEffort() {
        val agents = listOf(fakeAgent(id = "antigravity", name = "Google Antigravity"))
        val options = listOf(
            AgentOptions(
                agentId = "antigravity",
                config = listOf(
                    ConfigOption(
                        id = "model",
                        name = "Model",
                        category = ConfigOption.Category.MODEL,
                        type = "select",
                        value = ConfigValue.string("gemini-4-neon"),
                        choices = listOf(
                            ConfigOption.Choice(value = "gemini-4-neon", name = "Gemini 4 Neon"),
                        ),
                    ),
                    ConfigOption(
                        id = "effort",
                        name = "Effort",
                        category = ConfigOption.Category.THOUGHT_LEVEL,
                        type = "select",
                        value = ConfigValue.string("high"),
                        choices = listOf(
                            ConfigOption.Choice(value = "high", name = "High"),
                        ),
                    ),
                ),
            ),
        )

        val full = formatStepPickSummary(
            pick = StepPick(agentId = "antigravity", model = "gemini-4-neon", effort = "high"),
            agents = agents,
            agentOptions = options,
            isZh = true,
        )
        assertEquals("Google Antigravity · Gemini 4 Neon · 高", full)

        val agentOnly = formatStepPickSummary(
            pick = StepPick(agentId = "antigravity", model = null, effort = null),
            agents = agents,
            agentOptions = options,
            isZh = true,
        )
        assertEquals("Google Antigravity", agentOnly)
    }

    @Test
    fun workflowFlowchartLocalizesStepNamesAndOutcomes() {
        val wf = Workflow(
            name = "Sample",
            locales = mapOf(
                "zh-CN" to WorkflowLocale(
                    name = "示例流程",
                    steps = mapOf("check" to "检查"),
                    outcomes = mapOf("check" to mapOf("Passed" to "通过")),
                ),
            ),
            steps = listOf(
                WorkflowStep(
                    id = "check",
                    name = "Check",
                    outcomes = listOf(WorkflowOutcome(name = "Passed", end = TaskEnd.DONE)),
                ),
            ),
        )

        assertEquals("示例流程", wf.text("zh-CN").first)
        assertEquals("示例流程", wf.text("zh").first)
        assertEquals("通过", wf.outcomeName("check", "Passed", "zh-CN"))
        val chart = wf.toFlowchart(locale = "zh-CN")
        assertEquals("检查", chart.nodes.single().name)
        assertEquals("通过", chart.edges.single().outcome)
    }
}
