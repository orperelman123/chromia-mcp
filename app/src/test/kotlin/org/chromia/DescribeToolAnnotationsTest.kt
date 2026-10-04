package org.chromia

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.chromia.tools.McpTools
import org.chromia.tools.PromptManager
import org.chromia.tools.ToolDocs
import org.chromia.tools.ToolExecutor
import org.chromia.tools.callToolRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Introspection must expose safety without executing the tool being described. */
class DescribeToolAnnotationsTest {

    private val executor = ToolExecutor(McpTestSupport.offlineRepository(), PromptManager())
    private val tools = McpTools.allTools(compact = false)

    private fun call(arguments: JsonObject? = null): JsonObject {
        val result = runBlocking {
            executor.executeTool(callToolRequest(name = "describe_tool", arguments = arguments))
        }
        assertTrue(result.isError != true, "describe_tool $arguments returned an error: ${result.content}")
        return checkNotNull(result.structuredContent) { "describe_tool returned no structured content" }
    }

    private fun describe(name: String, includeSchema: Boolean? = null): JsonObject =
        call(buildJsonObject {
            put("tool", name)
            includeSchema?.let { put("includeSchema", it) }
        })

    private fun assertAnnotations(name: String, readOnly: Boolean, openWorld: Boolean) {
        val response = describe(name)
        assertNotNull(response["annotations"], "$name must expose annotations")
        val expected = buildJsonObject {
            tools.single { it.name == name }.annotations?.title?.let { put("title", it) }
            put("readOnlyHint", readOnly)
            put("destructiveHint", !readOnly)
            put("idempotentHint", readOnly)
            put("openWorldHint", openWorld)
        }
        assertEquals(expected, response.getValue("annotations"), "$name safety annotations")
        println("$name annotations: ${response.getValue("annotations")}")
    }

    @Test
    fun readOnlyToolReportsAllFourHints() {
        assertAnnotations("rell_check", readOnly = true, openWorld = false)
    }

    @Test
    fun destructiveToolReportsAllFourHintsWithoutExecutingIt() {
        assertAnnotations("deploy_testnet_chain", readOnly = false, openWorld = true)
    }

    @Test
    fun annotationsArePresentWithAndWithoutSchemas() {
        listOf("rell_check", "deploy_testnet_chain").forEach { name ->
            val withSchema = describe(name, includeSchema = true)
            val withoutSchema = describe(name, includeSchema = false)
            assertNotNull(withoutSchema["annotations"], "$name annotations must not depend on includeSchema")
            assertEquals(withSchema.getValue("annotations"), withoutSchema.getValue("annotations"), name)
            assertTrue(withSchema.containsKey("inputSchema"), "$name input schema")
            assertTrue(withSchema.containsKey("outputSchema"), "$name output schema")
            assertFalse(withoutSchema.containsKey("inputSchema"), "$name omitted input schema")
            assertFalse(withoutSchema.containsKey("outputSchema"), "$name omitted output schema")
        }
    }

    @Test
    fun existingFieldsAndEnabledStatusAreUnchangedForEveryTool() {
        tools.forEach { tool ->
            val expected = buildJsonObject {
                put("tool", tool.name)
                tool.title?.let { put("title", it) }
                put("description", McpTools.fullDescription(tool.name).orEmpty())
                put("movedFromToolsList", tool.name in ToolDocs.LONG)
                put("enabled", true)
                put("inputSchema", McpTools.schemaJson(tool.inputSchema))
                tool.outputSchema?.let { put("outputSchema", McpTools.schemaJson(it)) }
            }
            assertEquals(
                expected, JsonObject(describe(tool.name).filterKeys { it != "annotations" }),
                "${tool.name} existing fields"
            )
            val disabled = McpTools.describeToolJson(tool.name, disabled = setOf(tool.name))
            assertEquals(JsonPrimitive(false), disabled["enabled"], "${tool.name} disabled status")
            assertEquals(
                JsonObject(expected + ("enabled" to JsonPrimitive(false))),
                JsonObject(disabled.filterKeys { it != "annotations" }),
                "${tool.name} disabled fields"
            )
        }
    }

    @Test
    fun indexAndUnknownToolResponsesStayUnchanged() {
        val names = JsonArray(tools.map { JsonPrimitive(it.name) })
        val guidance = "Pass one of these names as `tool` for its full description and input schema."
        val index = buildJsonObject {
            put("tools", names)
            put("notes", guidance)
        }
        assertEquals(index, call(), "no arguments")
        assertEquals(index, call(buildJsonObject {}), "empty arguments")
        assertEquals(index, describe("  "), "blank tool")
        assertEquals(
            buildJsonObject {
                put("tools", names)
                put("notes", "Unknown tool 'no_such_tool'. $guidance")
            },
            describe("no_such_tool", includeSchema = false),
            "unknown tool must still return only the index and notes"
        )
    }
}
