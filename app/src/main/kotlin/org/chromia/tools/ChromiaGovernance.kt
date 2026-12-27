package org.chromia.tools

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Chromia / Rell governance checklist and review-rule engine backing the
 * `chromia_governance_review` MCP tool.
 *
 * Rules are sourced from traceable project documents (`AGENTS.md`, `CLAUDE.md`,
 * and `orperelman123/chromiastablecoin/.claude/agents/cusd-chromia-governor.md`)
 * and explicitly marked `draft_pending_koray_review` until Koray Kaya (the
 * fork's designated governance reviewer) signs off.
 *
 * Strictly read-only: performs no filesystem, network, key, or chain actions.
 */
object ChromiaGovernance {

    const val REVIEWER: String = "Koray Kaya"
    const val CATALOG_STATUS: String = "draft_pending_koray_review"
    const val CATALOG_VERSION: String = "2026-12-27-draft-for-koray-review"

    const val MAX_QUESTION_CHARS: Int = 2000
    const val MAX_DOMAIN_CHARS: Int = 64
    const val MAX_RULE_ID_CHARS: Int = 64

    val DOMAINS: List<String> = listOf(
        "all",
        "review_gate",
        "rell_security",
        "ft4",
        "postchain",
        "directory_chain",
        "deployment",
        "breaking_changes"
    )

    data class Rule(
        val id: String,
        val domain: String,
        val severity: String, // "MANDATORY" | "HIGH" | "STANDARD"
        val title: String,
        val rule: String,
        val verificationTools: List<String>,
        val source: String,
        val keywords: List<String>
    ) {
        fun toJson(): JsonObject = buildJsonObject {
            put("id", id)
            put("domain", domain)
            put("severity", severity)
            put("title", title)
            put("rule", rule)
            put("verificationTools", JsonArray(verificationTools.map { JsonPrimitive(it) }))
            put("source", source)
        }
    }

    val RULES: List<Rule> = listOf(
        Rule(
            id = "GOV-GATE-01",
            domain = "review_gate",
            severity = "MANDATORY",
            title = "Compiler-backed MCP evidence is mandatory",
            rule = "Pattern reading is not a Rell review. Every change touching Rell or chromia.yml must run and quote live MCP verification output (rell_check, rell_security_check, verify_guards, validate_chromia_yml). An unreachable MCP server is a blocked finding, never a pass.",
            verificationTools = listOf("rell_check", "rell_security_check", "verify_guards", "validate_chromia_yml"),
            source = "AGENTS.md + orperelman123/chromiastablecoin/.claude/agents/cusd-chromia-governor.md (Compiler-backed evidence)",
            keywords = listOf("compiler", "evidence", "mcp", "unreachable", "pattern", "review", "rell_check", "blocked", "mandatory")
        ),
        Rule(
            id = "GOV-GATE-02",
            domain = "review_gate",
            severity = "MANDATORY",
            title = "Spec line, non-author review, and live proof required",
            rule = "Nothing ships vibe-coded: every fork or Chromia/Rell change must carry a spec line, a non-author review (Koray Kaya is the designated governance reviewer for the chromia-mcp fork), and a live proof before merge or deploy.",
            verificationTools = listOf("check_dapp_project", "run_rell_tests"),
            source = "docs/specs/chromia-governance-review.md (Or / Koray standing gate)",
            keywords = listOf("spec", "non-author", "review", "koray", "live", "proof", "vibe-coded", "gate", "ship", "merge")
        ),
        Rule(
            id = "GOV-GATE-03",
            domain = "review_gate",
            severity = "MANDATORY",
            title = "Governance approval is diff-scoped, never a blanket release approval",
            rule = "A governance verdict (approve, changes-required, or blocked) covers only the exact diff or state reviewed and is never a release approval. Pre-existing findings must be listed separately with file:line and never silently folded into the diff under review.",
            verificationTools = listOf("rell_security_check", "verify_guards"),
            source = "orperelman123/chromiastablecoin/.claude/agents/cusd-chromia-governor.md (Required output)",
            keywords = listOf("approval", "verdict", "diff", "release", "pre-existing", "scope", "approve", "changes-required", "blocked")
        ),
        Rule(
            id = "GOV-GATE-04",
            domain = "review_gate",
            severity = "MANDATORY",
            title = "PR/MR-only changes; never push directly to main or auto-merge",
            rule = "All production and fork changes land through Pull Requests or Merge Requests (Draft PR/MR when automated) with CI green and human sign-off. Never push directly to main or auto-merge without explicit human approval.",
            verificationTools = listOf("deployment_preflight"),
            source = "docs/specs/chromia-governance-review.md (PR-only standing rule)",
            keywords = listOf("pr", "mr", "pull_request", "merge_request", "draft", "main", "auto-merge", "push", "production", "human", "sign-off", "branch")
        ),
        Rule(
            id = "GOV-SEC-01",
            domain = "rell_security",
            severity = "MANDATORY",
            title = "Four-step Rell security review (AuthN, AuthZ, Validate, Invariants)",
            rule = "Every state-mutating Rell operation must: (1) AUTHENTICATE via ft4.auth or explicit signer checks, (2) AUTHORIZE that the caller may touch the named row (key writes off the authenticated id; never trust a caller-supplied account id), (3) VALIDATE inputs with require(...), and (4) PROVE INVARIANTS via run_rell_tests (value conservation, no negative balances, non-owner-must-fail, quorum/timelock for governance actions, withdrawal path for every pot of funds).",
            verificationTools = listOf("rell_security_check", "verify_guards", "run_rell_tests"),
            source = "AGENTS.md (Security review)",
            keywords = listOf("authenticate", "authorize", "auth", "ft4.auth", "require", "invariant", "quorum", "timelock", "conservation", "owner", "signer", "security", "mutation", "operation")
        ),
        Rule(
            id = "GOV-SEC-02",
            domain = "rell_security",
            severity = "MANDATORY",
            title = "No hardcoded key material or credentials",
            rule = "Never hardcode private keys, mnemonic seeds, admin secrets, or API tokens in Rell source files, chromia.yml, or tests. Key generation is a human chr keygen step; deploy keys are passed via environment variables.",
            verificationTools = listOf("rell_security_check", "validate_chromia_yml"),
            source = "AGENTS.md + OnboardingNextStep.kt (key policy)",
            keywords = listOf("key", "private", "secret", "hardcoded", "pubkey", "privkey", "credential", "token", "seed", "keygen")
        ),
        Rule(
            id = "GOV-SEC-03",
            domain = "rell_security",
            severity = "HIGH",
            title = "Rell decimal, JSONB, and rowid storage semantics",
            rule = "Rell decimal is fixed-scale NUMERIC(20) (not floating point; never use float for financial accounting). Rell json maps to PostgreSQL JSONB. Entity rowid values are allocated from a counter table, not PostgreSQL SERIAL/IDENTITY defaults.",
            verificationTools = listOf("rell_check", "chromia_help"),
            source = "CLAUDE.md (Rell semantics)",
            keywords = listOf("decimal", "numeric", "float", "json", "jsonb", "rowid", "serial", "identity", "postgres", "storage", "financial")
        ),
        Rule(
            id = "GOV-FT4-01",
            domain = "ft4",
            severity = "MANDATORY",
            title = "Banned production FT4 admin and open-registration modules",
            rule = "Never ship lib.ft4.admin, admin.crosschain, ras_open, or ras_transfer_open in production Chromia dApps. Use explicit, auditable registration and authorization strategies instead.",
            verificationTools = listOf("rell_security_check", "check_ft4_imports", "deployment_preflight"),
            source = "CLAUDE.md (FT4) + AGENTS.md (Security review)",
            keywords = listOf("ft4", "admin", "lib.ft4.admin", "admin.crosschain", "ras_open", "ras_transfer_open", "banned", "production", "registration")
        ),
        Rule(
            id = "GOV-FT4-02",
            domain = "ft4",
            severity = "MANDATORY",
            title = "require_mandatory_flags belongs only on the main auth descriptor",
            rule = "Set require_mandatory_flags only on the main FT4 auth descriptor, never on nested auth descriptors.",
            verificationTools = listOf("check_ft4_imports", "ft4_module_args"),
            source = "CLAUDE.md (FT4)",
            keywords = listOf("require_mandatory_flags", "auth", "descriptor", "nested", "main", "ft4", "flags")
        ),
        Rule(
            id = "GOV-FT4-03",
            domain = "ft4",
            severity = "STANDARD",
            title = "FT4 v1.1.0r (API 1) compatibility pin",
            rule = "Pin FT4 imports and queries to v1.1.0r (API 1) unless an explicit upgrade is reviewed and verified with check_ft4_imports and run_rell_tests.",
            verificationTools = listOf("check_ft4_imports", "ft4_module_args", "run_rell_tests"),
            source = "CLAUDE.md (FT4)",
            keywords = listOf("ft4", "version", "v1.1.0r", "api", "pin", "import", "imports")
        ),
        Rule(
            id = "GOV-PC-01",
            domain = "postchain",
            severity = "MANDATORY",
            title = "merkle_hash_version must be 2",
            rule = "Postchain merkle_hash_version must be set to 2. Do not ship, generate, or recommend merkle_hash_version 1 configurations.",
            verificationTools = listOf("validate_chromia_yml", "deployment_preflight"),
            source = "CLAUDE.md (Postchain)",
            keywords = listOf("merkle", "merkle_hash_version", "hash", "version", "postchain", "chromia.yml", "config")
        ),
        Rule(
            id = "GOV-PC-02",
            domain = "postchain",
            severity = "HIGH",
            title = "Postchain JDBC driver, block transaction model, and REST submit path",
            rule = "Use only org.postgresql.Driver (no other JDBC drivers). Postchain executes one JDBC write transaction per block with a SAVEPOINT per GTX transaction. Submit transactions over REST via POST /tx (never /transactions or GraphQL).",
            verificationTools = listOf("validate_chromia_yml", "verify_deployment"),
            source = "CLAUDE.md (Postchain)",
            keywords = listOf("postchain", "jdbc", "postgresql", "savepoint", "gtx", "rest", "/tx", "transactions", "graphql", "driver")
        ),
        Rule(
            id = "GOV-DC-01",
            domain = "directory_chain",
            severity = "MANDATORY",
            title = "Directory Chain api_version 110 and verified full BRIDs",
            rule = "Directory Chain uses api_version 110 (Mainnet BRID prefix 7E5BE539..., Testnet BRID prefix 6F1B061C...). Always resolve and expand the full 64-character hex BRID from Directory / Explorer / filter_blockchains before querying; never invent or guess hex digits.",
            verificationTools = listOf("filter_blockchains", "get_blockchain_details", "verify_deployment"),
            source = "CLAUDE.md (Directory Chain)",
            keywords = listOf("directory", "directory_chain", "brid", "rid", "api_version", "110", "mainnet", "testnet", "7e5be539", "6f1b061c")
        ),
        Rule(
            id = "GOV-DEP-01",
            domain = "deployment",
            severity = "HIGH",
            title = "Chromia CLI 0.33.x and post-0.30 deployments.<net>.chains layout",
            rule = "Use chr 0.33.x unless the project pins another tag. Since chr 0.30.0, chr deployment create writes deployments.<net>.chains into chromia.yml; never generate pre-0.30 deployment layouts. Verify with deployment_preflight and validate_chromia_yml before deploying.",
            verificationTools = listOf("deployment_preflight", "validate_chromia_yml"),
            source = "CLAUDE.md (Chromia CLI)",
            keywords = listOf("chr", "cli", "0.33", "0.30", "deployment", "deployments", "chains", "chromia.yml", "preflight")
        ),
        Rule(
            id = "GOV-DEP-02",
            domain = "deployment",
            severity = "MANDATORY",
            title = "Container deploy key hygiene and funded mainnet prerequisites",
            rule = "chr deployment create/update is signed by the container deploy key (POSTCHAIN_CLIENT_PUBKEY / POSTCHAIN_CLIENT_PRIVKEY), which holds no funds. Mainnet deployments require a Vault deposit (>= 10 CHR) and container lease first; never expose private keys in logs or MCP tool outputs.",
            verificationTools = listOf("onboarding_next_step", "deployment_preflight", "verify_deployment"),
            source = "OnboardingNextStep.kt + CLAUDE.md (Deployment)",
            keywords = listOf("container", "deploy", "key", "vault", "lease", "mainnet", "testnet", "chr", "postchain_client_privkey")
        ),
        Rule(
            id = "GOV-BRK-01",
            domain = "breaking_changes",
            severity = "MANDATORY",
            title = "Map operation/query signature changes across all consumers",
            rule = "Before changing or removing any Rell operation or query definition, map every consumer (client SDK calls, adapters, UI, and tests). A removed or altered definition with live consumers is BREAKING and must be flagged as changes-required unless a coordinated migration is included.",
            verificationTools = listOf("check_dapp_project", "rell_check", "run_rell_tests"),
            source = "orperelman123/chromiastablecoin/.claude/agents/cusd-chromia-governor.md (Breaking changes)",
            keywords = listOf("breaking", "operation", "query", "signature", "consumer", "client", "adapter", "migration", "remove", "rename")
        )
    )

    private val STOP_WORDS: Set<String> = setOf(
        "a", "an", "the", "is", "are", "was", "were", "be", "been", "to", "of", "in", "on", "for",
        "with", "and", "or", "we", "our", "can", "should", "what", "how", "do", "does", "it", "this",
        "that", "about", "from", "at", "by", "as", "if", "into", "any", "all", "use", "using"
    )

    private fun errorJson(message: String, extras: Map<String, JsonArray> = emptyMap()): JsonObject =
        buildJsonObject {
            put("ok", false)
            put("error", message)
            extras.forEach { (k, v) -> put(k, v) }
        }

    fun review(
        question: String? = null,
        domain: String? = null,
        ruleId: String? = null
    ): JsonObject {
        if (question != null && question.length > MAX_QUESTION_CHARS) {
            return errorJson("Argument 'question' exceeds maximum length of $MAX_QUESTION_CHARS characters.")
        }
        if (domain != null && domain.length > MAX_DOMAIN_CHARS) {
            return errorJson("Argument 'domain' exceeds maximum length of $MAX_DOMAIN_CHARS characters.")
        }
        if (ruleId != null && ruleId.length > MAX_RULE_ID_CHARS) {
            return errorJson("Argument 'ruleId' exceeds maximum length of $MAX_RULE_ID_CHARS characters.")
        }

        val normalizedDomain = domain?.trim()?.lowercase()?.ifEmpty { "all" } ?: "all"
        if (normalizedDomain !in DOMAINS) {
            return errorJson(
                "Unknown governance domain. Valid domains: ${DOMAINS.joinToString(", ")}",
                mapOf("validDomains" to JsonArray(DOMAINS.map { JsonPrimitive(it) }))
            )
        }

        val normalizedRuleId = ruleId?.trim()?.uppercase()?.ifEmpty { null }
        if (normalizedRuleId != null) {
            val exact = RULES.firstOrNull { it.id.equals(normalizedRuleId, ignoreCase = true) }
            if (exact == null) {
                return errorJson(
                    "Unknown governance ruleId. Inspect validRuleIds for supported entries.",
                    mapOf("validRuleIds" to JsonArray(RULES.map { JsonPrimitive(it.id) }))
                )
            }
            return buildResult(
                mode = "rule_lookup",
                domain = exact.domain,
                noMatch = false,
                answer = "Per [${exact.id}] (${exact.title}, ${exact.severity}): ${exact.rule}",
                matched = listOf(exact),
                checklist = listOf(exact)
            )
        }

        val scopedRules = if (normalizedDomain == "all") RULES else RULES.filter { it.domain == normalizedDomain }
        val trimmedQuestion = question?.trim()?.ifEmpty { null }

        if (trimmedQuestion == null) {
            return buildResult(
                mode = "checklist",
                domain = normalizedDomain,
                noMatch = false,
                answer = "Draft Chromia/Rell governance checklist ($CATALOG_STATUS) for domain '$normalizedDomain' (${scopedRules.size} rules). Cite [GOV-*] rule IDs during review; $REVIEWER is the designated governance reviewer for the fork.",
                matched = scopedRules,
                checklist = scopedRules
            )
        }

        val scored = scoreRules(trimmedQuestion, scopedRules)
        if (scored.isEmpty()) {
            return buildResult(
                mode = "question_no_match",
                domain = normalizedDomain,
                noMatch = true,
                answer = "No governance rule in domain '$normalizedDomain' matched the question. Call chromia_governance_review with domain='$normalizedDomain' and no question to inspect all ${scopedRules.size} rules in scope.",
                matched = emptyList(),
                checklist = scopedRules
            )
        }

        val matched = scored.take(5).map { it.first }
        val citedSummary = matched.joinToString(" ") { r ->
            "Per [${r.id}] (${r.title}): ${r.rule}"
        }

        return buildResult(
            mode = "question_answer",
            domain = normalizedDomain,
            noMatch = false,
            answer = citedSummary,
            matched = matched,
            checklist = scopedRules
        )
    }

    private fun tokenize(text: String): Set<String> =
        text.lowercase()
            .replace(Regex("[^a-z0-9_./-]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .toSet()

    private fun containsWordBoundary(haystack: String, needle: String): Boolean {
        val pattern = Regex("(?<![a-z0-9_])${Regex.escape(needle)}(?![a-z0-9_])")
        return pattern.containsMatchIn(haystack)
    }

    private fun scoreRules(question: String, candidates: List<Rule>): List<Pair<Rule, Int>> {
        val qLower = question.lowercase()
        val qTokens = tokenize(question)
        return candidates.mapNotNull { rule ->
            var score = 0
            if (containsWordBoundary(qLower, rule.id.lowercase())) score += 20
            if (containsWordBoundary(qLower, rule.domain.replace("_", " "))) score += 6
            for (kw in rule.keywords) {
                val kwLower = kw.lowercase()
                if (kwLower in qTokens || containsWordBoundary(qLower, kwLower)) {
                    score += if (kwLower.length >= 6) 6 else 4
                }
            }
            val ruleTokens = tokenize("${rule.title} ${rule.rule}")
            score += qTokens.intersect(ruleTokens).size * 2
            if (score > 0) rule to score else null
        }.sortedWith(compareByDescending<Pair<Rule, Int>> { it.second }.thenBy { it.first.id })
    }

    private fun buildResult(
        mode: String,
        domain: String,
        noMatch: Boolean,
        answer: String,
        matched: List<Rule>,
        checklist: List<Rule>
    ): JsonObject = buildJsonObject {
        put("ok", true)
        put("mode", mode)
        put("domain", domain)
        put("noMatch", noMatch)
        put("answer", answer)
        put("citedRuleIds", JsonArray(matched.map { JsonPrimitive(it.id) }))
        put("matchedRules", JsonArray(matched.map { it.toJson() }))
        put("checklistCount", checklist.size)
        put("checklist", buildJsonArray {
            checklist.forEach { r -> add(r.toJson()) }
        })
        put("reviewGate", buildJsonObject {
            put("catalogStatus", CATALOG_STATUS)
            put("catalogVersion", CATALOG_VERSION)
            put("governanceReviewer", REVIEWER)
            put("verdictValues", JsonArray(listOf("approve", "changes-required", "blocked").map { JsonPrimitive(it) }))
            put("requiredProof", "spec line + non-author review + live MCP/test proof (GOV-GATE-01, GOV-GATE-02)")
        })
    }
}
