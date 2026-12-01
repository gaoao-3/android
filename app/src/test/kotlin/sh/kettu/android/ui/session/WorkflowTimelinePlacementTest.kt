package sh.kettu.android.ui.session

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import sh.kettu.android.ui.common.MdBlock
import sh.kettu.android.ui.common.parseMarkdownBlocks
import sh.kettu.kit.model.AgentEntry
import sh.kettu.kit.model.StopReason
import sh.kettu.kit.model.ThreadEntry
import sh.kettu.kit.model.ToolContent
import sh.kettu.kit.model.ToolEntry
import sh.kettu.kit.model.TurnEndEntry
import sh.kettu.kit.model.UserContent
import sh.kettu.kit.model.UserEntry
import sh.kettu.kit.model.Workflow
import sh.kettu.kit.model.WorkflowSuggestion

class WorkflowTimelinePlacementTest {

    private fun suggestion(
        id: String,
        name: String,
        createdAt: Double,
        answer: WorkflowSuggestion.Answer = WorkflowSuggestion.Answer.Saved("wf-$id"),
    ): WorkflowSuggestion = WorkflowSuggestion(
        id = id,
        sessionId = "s1",
        workflow = Workflow(name = name),
        answer = answer,
        createdAt = createdAt,
    )

    @Test
    fun anchorsWorkflowCardsToTheirOriginatingTurnsInsteadOfPilingAtBottom() {
        val entries = listOf<ThreadEntry>(
            // Turn 1: creates wfs-aaaaaaaaaaaa
            ThreadEntry.User(UserEntry(id = "u1", content = listOf(UserContent.Text("create workflow v1")), at = 1000.0)),
            ThreadEntry.Tool(
                ToolEntry(
                    id = "t1",
                    title = "create_workflow",
                    content = listOf(ToolContent.Markdown("The user sees card wfs-aaaaaaaaaaaa to save it.")),
                ),
            ),
            ThreadEntry.Agent(AgentEntry(id = "a1", markdown = "Created v1", at = 1500.0)),
            ThreadEntry.TurnEnd(TurnEndEntry(id = "e1", stopReason = StopReason.END_TURN, durationMs = 500.0)),

            // Turn 2: creates wfs-bbbbbbbbbbbb via structured suggestion.id even when content is empty
            ThreadEntry.User(UserEntry(id = "u2", content = listOf(UserContent.Text("refine workflow")), at = 2000.0)),
            ThreadEntry.Tool(
                ToolEntry(
                    id = "t2",
                    title = "create_workflow",
                    structured = kotlinx.serialization.json.buildJsonObject {
                        put(
                            "suggestion",
                            kotlinx.serialization.json.buildJsonObject {
                                put("id", kotlinx.serialization.json.JsonPrimitive("wfs-bbbbbbbbbbbb"))
                            },
                        )
                    },
                ),
            ),
            ThreadEntry.Agent(AgentEntry(id = "a2", markdown = "Refined v2", at = 2600.0)),
            ThreadEntry.TurnEnd(TurnEndEntry(id = "e2", stopReason = StopReason.END_TURN, durationMs = 600.0)),

            // Turn 3: normal conversation turn with no workflow suggestion
            ThreadEntry.User(UserEntry(id = "u3", content = listOf(UserContent.Text("fix ui bug")), at = 5000.0)),
            ThreadEntry.Agent(AgentEntry(id = "a3", markdown = "Fixed UI bug", at = 5800.0)),
            ThreadEntry.TurnEnd(TurnEndEntry(id = "e3", stopReason = StopReason.END_TURN, durationMs = 800.0)),
        )
        val s1 = suggestion(id = "wfs-aaaaaaaaaaaa", name = "Workflow v1", createdAt = 1200.0)
        val s2 = suggestion(id = "wfs-bbbbbbbbbbbb", name = "Workflow v2", createdAt = 2400.0)

        val direct = groupSessionTimeline(entries, listOf(s1, s2))
        val incremental = IncrementalTimelineGrouper().group(entries, listOf(s1, s2)).items
        assertEquals(direct, incremental)

        val idxU2 = direct.indexOfFirst { it is SessionTimelineItem.Entry && it.entry.id == "u2" }
        val idxU3 = direct.indexOfFirst { it is SessionTimelineItem.Entry && it.entry.id == "u3" }
        val idxA3 = direct.indexOfFirst { it is SessionTimelineItem.Entry && it.entry.id == "a3" }
        val idxS1 = direct.indexOfFirst { it is SessionTimelineItem.WorkflowCard && it.suggestion.id == s1.id }
        val idxS2 = direct.indexOfFirst { it is SessionTimelineItem.WorkflowCard && it.suggestion.id == s2.id }

        assertTrue(idxS1 in 1 until idxU2, "s1 should stay inside turn 1 before u2 (idxS1=$idxS1, idxU2=$idxU2)")
        assertTrue(idxS2 in (idxU2 + 1) until idxU3, "s2 should stay inside turn 2 before u3 (idxS2=$idxS2, idxU3=$idxU3)")
        assertTrue(idxA3 > idxS2, "turn 3 reply must not have old workflow cards piled after it")
        assertTrue(direct.last() is SessionTimelineItem.TurnFooter, "timeline should end with turn 3 footer")
    }

    @Test
    fun markdownOrderedListPreservesExplicitNumbersAcrossSubBullets() {
        val md = """
            1. 第一项
               - 子项 A
            2. 第二项
               - 子项 B
            3. 测试与验证
               - 新增单元测试
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        val ordered = blocks.filterIsInstance<MdBlock.BulletList>().filter { it.ordered }
        assertEquals(3, ordered.size)
        assertEquals(listOf(1), ordered[0].numbers)
        assertEquals(listOf(2), ordered[1].numbers)
        assertEquals(listOf(3), ordered[2].numbers)
    }
}
