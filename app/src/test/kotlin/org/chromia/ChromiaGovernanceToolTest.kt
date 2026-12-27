package org.chromia

import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.chromia.tools.ChromiaGovernance
import org.chromia.tools.ChromiaGovernanceReviewStrategy
import org.chromia.tools.McpTools
import org.chromia.tools.ToolProfiles
import org.chromia.tools.callToolRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ChromiaGovernanceToolTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun invoke(args: Map<String, String> = emptyMap()) = runBlocking {
        val strategy = ChromiaGovernanceReviewStrategy()
        val req = callToolRequest(
            name = "chromia_governance_review",
            arguments = JsonObject(args.mapValues { JsonPrimitive(it.value) })
        )
        val repo = java.lang.reflect.Proxy.newProxyInstance(
            org.chromia.domain.ChromiaRepository::class.java.classLoader,
            arrayOf(org.chromia.domain.ChromiaRepository::class.java)
        ) { _, method, _ -> error("Unexpected repository call: ${method.name}") } as org.chromia.domain.ChromiaRepository
        strategy.execute(req, repo)
    }

    @Test
    fun toolIsRegisteredInFullCompactAndPublicProfiles() {
        val fullNames = McpTools.allTools(compact = false).map { it.name }
        val compactNames = McpTools.allTools(compact = true).map { it.name }
        assertTrue("chromia_governance_review" in fullNames, "missing from full tool list")
        assertTrue("chromia_governance_review" in compactNames, "missing from compact tool list")
        assertFalse(
            "chromia_governance_review" in ToolProfiles.PUBLIC_DISABLED,
            "chromia_governance_review is read-only and must stay enabled in hosted public profile"
        )
    }

    @Test
    fun emptyCallReturnsFullDraftChecklistWithCompleteRecordsAndKorayGate() {
        val result = invoke()
        assertFalse(result.isError == true)
        val payload = json.parseToJsonElement((result.content.first() as TextContent).text.orEmpty()).jsonObject
        assertEquals("true", payload["ok"]?.jsonPrimitive?.content)
        assertEquals("checklist", payload["mode"]?.jsonPrimitive?.content)
        assertEquals("false", payload["noMatch"]?.jsonPrimitive?.content)
        assertEquals(ChromiaGovernance.RULES.size, payload["checklistCount"]?.jsonPrimitive?.content?.toInt())

        val checklist = payload["checklist"]!!.jsonArray
        assertEquals(ChromiaGovernance.RULES.size, checklist.size)
        val first = checklist.first().jsonObject
        assertTrue(first.containsKey("rule") && first.containsKey("verificationTools") && first.containsKey("source"))

        val gate = payload["reviewGate"]!!.jsonObject
        assertEquals("Koray Kaya", gate["governanceReviewer"]?.jsonPrimitive?.content)
        assertEquals("draft_pending_koray_review", gate["catalogStatus"]?.jsonPrimitive?.content)
    }

    @Test
    fun questionAboutBannedFt4ModulesCitesGovFt401() {
        val result = invoke(mapOf("question" to "Can we ship ras_open or lib.ft4.admin in production?"))
        assertFalse(result.isError == true)
        val payload = json.parseToJsonElement((result.content.first() as TextContent).text.orEmpty()).jsonObject
        val cited = payload["citedRuleIds"]!!.jsonArray.map { it.jsonPrimitive.content }
        val answer = payload["answer"]!!.jsonPrimitive.content
        assertTrue("GOV-FT4-01" in cited, "Expected GOV-FT4-01 in citedRuleIds, got $cited")
        assertTrue("[GOV-FT4-01]" in answer, "Expected answer to cite [GOV-FT4-01]: $answer")
    }

    @Test
    fun questionAboutMerkleHashVersionCitesGovPc01() {
        val result = invoke(mapOf("question" to "What merkle_hash_version is required for Postchain?"))
        assertFalse(result.isError == true)
        val payload = json.parseToJsonElement((result.content.first() as TextContent).text.orEmpty()).jsonObject
        val cited = payload["citedRuleIds"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertTrue("GOV-PC-01" in cited, "Expected GOV-PC-01 in citedRuleIds, got $cited")
    }

    @Test
    fun questionAboutDirectoryChainBridCitesGovDc01() {
        val result = invoke(mapOf("question" to "How should Directory Chain BRID and api_version be handled?"))
        assertFalse(result.isError == true)
        val payload = json.parseToJsonElement((result.content.first() as TextContent).text.orEmpty()).jsonObject
        val cited = payload["citedRuleIds"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertTrue("GOV-DC-01" in cited, "Expected GOV-DC-01 in citedRuleIds, got $cited")
    }

    @Test
    fun wordBoundaryPreventsFalsePositiveAndScopedNoMatchReturnsExplicitNoMatch() {
        // "surprise" contains substring "pr" but must NOT match GOV-GATE-04 ("pr")
        val surpriseRes = invoke(mapOf("question" to "surprise banana flamingo"))
        assertFalse(surpriseRes.isError == true)
        val surprisePayload = json.parseToJsonElement((surpriseRes.content.first() as TextContent).text.orEmpty()).jsonObject
        assertEquals("question_no_match", surprisePayload["mode"]?.jsonPrimitive?.content)
        assertEquals("true", surprisePayload["noMatch"]?.jsonPrimitive?.content)
        assertTrue(surprisePayload["citedRuleIds"]!!.jsonArray.isEmpty())

        // Scoped no-match in ft4 returns explicit noMatch=true, empty citedRuleIds, full ft4 checklist
        val scopedRes = invoke(mapOf("domain" to "ft4", "question" to "unicorn rainbow"))
        assertFalse(scopedRes.isError == true)
        val scopedPayload = json.parseToJsonElement((scopedRes.content.first() as TextContent).text.orEmpty()).jsonObject
        assertEquals("question_no_match", scopedPayload["mode"]?.jsonPrimitive?.content)
        assertEquals("true", scopedPayload["noMatch"]?.jsonPrimitive?.content)
        assertTrue(scopedPayload["citedRuleIds"]!!.jsonArray.isEmpty())
        assertTrue(scopedPayload["checklist"]!!.jsonArray.isNotEmpty())
    }

    @Test
    fun exactRuleIdLookupUnknownRuleIdAndOversizedInputsHandledSafely() {
        val okRes = invoke(mapOf("ruleId" to "gov-gate-02"))
        assertFalse(okRes.isError == true)
        val okPayload = json.parseToJsonElement((okRes.content.first() as TextContent).text.orEmpty()).jsonObject
        assertEquals("rule_lookup", okPayload["mode"]?.jsonPrimitive?.content)
        assertTrue("[GOV-GATE-02]" in okPayload["answer"]!!.jsonPrimitive.content)

        val errRes = invoke(mapOf("ruleId" to "GOV-DOES-NOT-EXIST"))
        assertTrue(errRes.isError == true)

        val tooLongQuestion = invoke(mapOf("question" to "a".repeat(ChromiaGovernance.MAX_QUESTION_CHARS + 1)))
        assertTrue(tooLongQuestion.isError == true)

        val tooLongDomain = invoke(mapOf("domain" to "d".repeat(ChromiaGovernance.MAX_DOMAIN_CHARS + 1)))
        assertTrue(tooLongDomain.isError == true)
    }

    @Test
    fun domainFilterAndInvalidDomainError() {
        val ft4Res = invoke(mapOf("domain" to "ft4"))
        assertFalse(ft4Res.isError == true)
        val ft4Payload = json.parseToJsonElement((ft4Res.content.first() as TextContent).text.orEmpty()).jsonObject
        val cited = ft4Payload["citedRuleIds"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertTrue(cited.all { it.startsWith("GOV-FT4-") })

        val badRes = invoke(mapOf("domain" to "nonexistent"))
        assertTrue(badRes.isError == true)
    }
}
