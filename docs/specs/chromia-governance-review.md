# Spec: `chromia_governance_review` MCP Tool

- **Status:** Draft — pending Koray Kaya governance review (`orperelman123/chromia-mcp`)
- **Owner / Request:** Or Perelman & Marley (build item 2026-12-27, `cf44e0e1-4979-4d92-a895-0eb09c187b7b`)
- **Designated Governance Reviewer:** Koray Kaya

## Problem

Or's `chromia-mcp` fork (deployed on Render at `https://chromia-mcp.onrender.com`) exposes Rell compilation (`rell_check`), static security scanning (`rell_security_check`), deployment preflight (`deployment_preflight`), and explorer/docs tools, but has **no governance tool**: a Claude Code session working mid-task cannot query the canonical Chromia/Rell governance checklist, review gates, or directory-chain/FT4/Postchain rules with rule-ID citations.

## Spec Line

Add a stateless, read-only MCP tool `chromia_governance_review` (available in both `full` and `compact` modes and in the hosted `public` Render profile, `touchesLocalMachine = false`) that:

1. Exposes the canonical Chromia/Rell governance checklist and review rules across 7 domains (`review_gate`, `rell_security`, `ft4`, `postchain`, `directory_chain`, `deployment`, `breaking_changes`), each carrying a stable citable rule ID (`GOV-*`), severity, rule text, verification MCP tools, and canonical source reference.
2. Accepts optional `question` (string), `domain` (enum), and `ruleId` (string) arguments:
   - Given `ruleId`, returns that exact rule and cites its ID (or returns a structured error listing valid IDs).
   - Given `question`, ranks matching rules, returns a direct `answer` citing every applied `[GOV-*]` rule ID, returns `citedRuleIds`, and returns `matchedRules` plus the relevant checklist.
   - Given `{}` or only `domain`, returns the full canonical checklist for that domain with `citedRuleIds` and `reviewGate` metadata (naming Koray Kaya as fork governance reviewer and specifying the required `approve` / `changes-required` / `blocked` verdict format).
3. Stays strictly within `McpTools.MAX_DESCRIPTION_BYTES`, `COMPACT_TOOLS_BYTES`, and `FULL_TOOLS_BYTES` context budgets.

## Non-Author Review & Live Proof Plan

- Unit & contract test suite (`ChromiaGovernanceToolTest`, `ToolProfilesTest`, `ContextBudgetTest`, `ToolExecutorTest`, `ArgumentVocabularyTest`) passing via `./gradlew :app:test`.
- Non-author code review on the branch diff before merge.
- Live Claude Code session proof against the running `chromia-mcp` SSE server showing `chromia_governance_review` listed, answering a governance question, and citing the applied `[GOV-*]` rule IDs.
- Render production deployment gated on Koray Kaya's governance review and merge to `main`.
