package org.chromia

import io.modelcontextprotocol.kotlin.sdk.types.Tool
import io.modelcontextprotocol.kotlin.sdk.types.ToolAnnotations
import org.chromia.tools.McpTools
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The audited 71-tool safety table, independent of the production labels. A new
 * tool must be classified here explicitly; it cannot inherit a fallback class.
 * Temporary compiler files and the server's own test database are not caller
 * state. Rendering a scaffold or deployment config is not writing either one.
 */
class ToolAnnotationsTest {

    private val tools = McpTools.allTools(compact = false)
    private val byName = tools.associateBy { it.name }

    private val gatewayNames = setOf("chromia_help", "describe_tool", "get_prompts")
    private val helpNames = setOf(
        "chr_build_help", "chr_repl_help", "chr_tools_help", "chr_seeder_help",
        "blockchain_properties_help", "chr_eif_help", "chromia_yml_definitions_help",
        "chr_completion_help", "chromia_project_structure_help", "chr_multi_signature_help",
        "chr_deploy_help", "chr_node_help", "chr_query_help", "vault_lease_help",
        "chr_generate_client_help", "chromia_docs_yml_help", "chromia_cookbook_help", "chr_key_id_help",
        "chromia_language_clients_help", "chromia_rell_language_help", "chromia_rell_types_help",
        "chromia_rell_expressions_help", "chromia_rell_statements_help", "chromia_rell_database_help",
        "chromia_rell_systemlib_help", "chromia_rell_practices_help", "chromia_ft4_queries_help",
        "chromia_integrations_help", "chromia_vector_search_help", "chr_library_help",
        "chr_create_rell_dapp_help"
    )
    private val inProcessNames = setOf(
        "rell_check", "rell_security_check", "validate_chromia_yml", "check_ft4_imports",
        "check_dapp_project", "run_rell_tests", "verify_guards", "scaffold_dapp",
        "write_deployment_config", "ft4_module_args", "translate_error", "onboarding_next_step"
    )
    private val networkNames = setOf(
        "verify_deployment", "deployment_preflight", "fetch_docs", "fetch", "search",
        "chromia_dapp_query", "get_all_assets", "get_total_rewards_paid", "get_asset_top_holders",
        "get_asset_distribution", "get_blockchain_analytics", "filter_blockchains",
        "get_blockchain_details", "get_monthly_active_accounts_per_chain", "get_all_transactions",
        "get_all_operations", "filter_assets", "get_chr_aggregates", "get_asset_blockchains",
        "get_signer_blockchains", "get_account_blockchains"
    )
    private val destructiveNames = setOf(
        "deploy_testnet_chain", "claim_testnet_tchr", "provision_testnet_container", "local_chain_up"
    )
    private val inProcessReadOnlyNames = gatewayNames + helpNames + inProcessNames
    private val openWorldNames = networkNames + (destructiveNames - "local_chain_up")

    private val classification: Map<String, ToolAnnotations> =
        inProcessReadOnlyNames.associateWith {
            ToolAnnotations(
                readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false
            )
        } + networkNames.associateWith {
            ToolAnnotations(
                readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = true
            )
        } + mapOf(
            "deploy_testnet_chain" to ToolAnnotations(
                readOnlyHint = false, destructiveHint = true, idempotentHint = false, openWorldHint = true
            ),
            "claim_testnet_tchr" to ToolAnnotations(
                readOnlyHint = false, destructiveHint = true, idempotentHint = false, openWorldHint = true
            ),
            "provision_testnet_container" to ToolAnnotations(
                readOnlyHint = false, destructiveHint = true, idempotentHint = false, openWorldHint = true
            ),
            "local_chain_up" to ToolAnnotations(
                readOnlyHint = false, destructiveHint = true, idempotentHint = false, openWorldHint = false
            )
        )

    private fun annotations(tool: Tool): ToolAnnotations {
        assertNotNull(tool.annotations, "${tool.name} annotations are null")
        return tool.annotations!!
    }

    private fun assertClass(names: Set<String>) {
        names.forEach { name ->
            val expected = classification.getValue(name)
            val actual = annotations(byName.getValue(name))
            assertEquals(expected.readOnlyHint, actual.readOnlyHint, "$name readOnlyHint")
            assertEquals(expected.destructiveHint, actual.destructiveHint, "$name destructiveHint")
            assertEquals(expected.idempotentHint, actual.idempotentHint, "$name idempotentHint")
            assertEquals(expected.openWorldHint, actual.openWorldHint, "$name openWorldHint")
        }
    }

    @Test
    fun everyToolCarriesAnnotations() {
        val missing = tools.filter { it.annotations == null }.map { it.name }
        assertTrue(
            missing.isEmpty(),
            "${missing.size} tools with null annotations: ${missing.joinToString(", ")}"
        )
    }

    @Test
    fun everyHintIsSetDeliberatelyAndEveryTitleIsNonBlank() {
        tools.forEach { tool ->
            assertTrue(!tool.title.isNullOrBlank(), "${tool.name} title is blank")
            val hints = annotations(tool)
            assertNotNull(hints.readOnlyHint, "${tool.name} readOnlyHint is null")
            assertNotNull(hints.destructiveHint, "${tool.name} destructiveHint is null")
            assertNotNull(hints.idempotentHint, "${tool.name} idempotentHint is null")
            assertNotNull(hints.openWorldHint, "${tool.name} openWorldHint is null")
        }
    }

    @Test
    fun stateChangersAreExactlyTheNamedDestructiveSet() {
        assertClass(destructiveNames)
        assertEquals(
            destructiveNames,
            tools.filter { it.annotations?.destructiveHint == true }.map { it.name }.toSet(),
            "the destructive population must be exactly the four audited state-changers"
        )
    }

    @Test
    fun noStateChangerClaimsReadOnly() {
        destructiveNames.forEach { name ->
            assertFalse(
                annotations(byName.getValue(name)).readOnlyHint == true,
                "$name is in the destructive deny-list and must never claim readOnlyHint=true"
            )
        }
    }

    @Test
    fun noToolIsBothReadOnlyAndDestructive() {
        tools.forEach { tool ->
            val hints = annotations(tool)
            assertFalse(
                hints.readOnlyHint == true && hints.destructiveHint == true,
                "${tool.name} must not be both readOnlyHint=true and destructiveHint=true"
            )
        }
    }

    @Test
    fun gatewayAndHelpToolsAreReadOnlyAndNotOpenWorld() {
        assertEquals(3, gatewayNames.size)
        assertEquals(31, helpNames.size)
        assertEquals(helpNames, McpTools.HELP_TOOL_NAMES, "the audited help population changed")
        assertClass(gatewayNames + helpNames)
    }

    @Test
    fun networkToolsAreReadOnlyAndOpenWorld() {
        assertEquals(21, networkNames.size)
        assertClass(networkNames)
    }

    @Test
    fun inProcessToolsAreReadOnlyAndNotOpenWorld() {
        assertEquals(12, inProcessNames.size)
        assertEquals(46, inProcessReadOnlyNames.size)
        assertClass(inProcessNames)
    }

    @Test
    fun openWorldPopulationIsPinned() {
        val open = tools.filter { it.annotations?.openWorldHint == true }.map { it.name }.toSet()
        val closed = tools.filter { it.annotations?.openWorldHint == false }.map { it.name }.toSet()
        println("annotation population: openWorld=true ${open.size}, openWorld=false ${closed.size}")
        assertEquals(24, open.size, "exactly 24 tools must report openWorldHint=true")
        assertEquals(47, closed.size, "exactly 47 tools must report openWorldHint=false")
        assertEquals(openWorldNames, open, "open-world tools are Class N plus the three remote state-changers")
        assertEquals(classification.keys - openWorldNames, closed, "local_chain_up must stay local-only")
    }

    @Test
    fun textRenderersAreReadOnlyAndDescribeTheirLimits() {
        val renderers = setOf("scaffold_dapp", "write_deployment_config")
        assertClass(renderers)
        renderers.forEach { name ->
            val description = byName.getValue(name).description.orEmpty()
            assertTrue(description.startsWith("Return "), "$name must describe a text return")
            assertTrue(
                description.contains("Does not send signed transactions and does not run chr."),
                "$name must state that it neither signs transactions nor runs chr"
            )
            assertTrue(description.contains("Writes no file."), "$name must state that it writes no file")
        }
    }

    @Test
    fun classificationCoversEveryToolWithoutFallback() {
        assertEquals(71, tools.size, "the catalog must hold exactly 71 tools")
        assertEquals(71, byName.size, "tool names must be unique")
        assertEquals(71, classification.size, "the audited table must hold exactly 71 tools")
        assertEquals(classification.keys, byName.keys, "every tool needs an explicit audited classification")
        assertClass(classification.keys)
    }
}
