# Graph Report - NanatsuCore  (2026-12-04)

## Corpus Check
- 46 files · ~148,016 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 6 file(s) not represented in the graph (top: .jar 5, (none) 1)

## Summary
- 744 nodes · 2018 edges · 25 communities (17 shown, 8 thin omitted)
- Extraction: 91% EXTRACTED · 9% INFERRED · 0% AMBIGUOUS · INFERRED: 190 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `4f604452`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- TpPatcher.java
- validate-coverage-ledger.cjs
- validate-findings.cjs
- Protocol
- .flagForSync
- JRMCoreH
- TpAccess
- FakeTag
- TpAccess.java
- validate-findings.test.cjs
- collectUnitErrors
- validate-coverage-ledger.test.cjs
- MethodCollector
- PlayerdataMigration
- BigTpLog
- TpPatcher
- .gainCompat
- Fixture
- preflightJsonText
- server.mjs
- TestRunner
- NBTTagCompound
- check_mods_duplicados.sh
- build.sh

## God Nodes (most connected - your core abstractions)
1. `TpPatcher` - 71 edges
2. `TpAccess` - 45 edges
3. `NBTTagCompound` - 45 edges
4. `FakeTag` - 43 edges
5. `EntityPlayer` - 28 edges
6. `Tag` - 22 edges
7. `TpStore` - 22 edges
8. `TpVerifier` - 22 edges
9. `TpStoreTests` - 21 edges
10. `MethodCollector` - 20 edges

## Surprising Connections (you probably didn't know these)
- `unit()` --calls--> `canonicalCoverageId()`  [EXTRACTED]
  .agents/skills/security-audit/validate-coverage-ledger.test.cjs → .agents/skills/security-audit/validate-coverage-ledger.cjs
- `errorsFor()` --calls--> `validateDocument()`  [EXTRACTED]
  .agents/skills/security-audit/validate-coverage-ledger.test.cjs → .agents/skills/security-audit/validate-coverage-ledger.cjs
- `errorsFor()` --calls--> `validateDocument()`  [EXTRACTED]
  .agents/skills/security-audit/validate-findings.test.cjs → .agents/skills/security-audit/validate-findings.cjs
- `McTag` --implements--> `Tag`  [EXTRACTED]
  BIGTP_REBUILD/src/main/java/bigtp/core/McTag.java → BIGTP_REBUILD/src/main/java/bigtp/core/Tag.java
- `CompoundTag` --implements--> `Tag`  [EXTRACTED]
  BIGTP_REBUILD/tools/src/bigtp/migrate/PlayerdataMigration.java → BIGTP_REBUILD/src/main/java/bigtp/core/Tag.java

## Import Cycles
- None detected.

## Communities (25 total, 8 thin omitted)

### Community 1 - "validate-coverage-ledger.cjs"
Cohesion: 0.12
Nodes (22): ATTEMPT_FIELDS, ATTEMPT_STATUSES, createErrorList(), fs, hasOwn(), hasValidSemanticFields(), hasValidUnicodeScalarValues(), hasVisibleProse() (+14 more)

### Community 2 - "validate-findings.cjs"
Cohesion: 0.11
Nodes (37): canonicalKey(), append(), encode(), codePointLength(), collect(), collectDataLimitErrors(), collectFindingSemanticErrors(), collectSchemaErrors() (+29 more)

### Community 3 - "Protocol"
Cohesion: 0.10
Nodes (13): Protocol, Status, MISSING_HEADER, OK, TOO_NEW, TOO_OLD, TRUNCATED, ProtocolTests (+5 more)

### Community 8 - "JRMCoreH"
Cohesion: 0.12
Nodes (3): AttributeCost, JRMCoreH, Entity

### Community 19 - "TpAccess"
Cohesion: 0.20
Nodes (3): State, TpAccess, EntityPlayer

### Community 25 - "FakeTag"
Cohesion: 0.08
Nodes (9): Tag, Diagnostics, TpStore, FakeTag, TpMigrationTests, TpStore.Diagnostics, TpStore.Diagnostics, TpStore.Diagnostics (+1 more)

### Community 32 - "validate-findings.test.cjs"
Cohesion: 0.10
Nodes (17): LIMITS, assert, confirmed(), errorsFor(), evidence(), fs, needsValidation(), os (+9 more)

### Community 39 - "collectUnitErrors"
Cohesion: 0.31
Nodes (17): collectUnitErrors(), escapeUnsafeDiagnosticCharacters(), isCanonicalRef(), isObject(), isOwnedArtifactPath(), isSafeAgentId(), isSafeRelativePath(), isVisibleText() (+9 more)

### Community 42 - "validate-coverage-ledger.test.cjs"
Cohesion: 0.13
Nodes (15): canonicalCoverageId(), encodeCanonicalRef(), LIMITS, archivedAttempt(), assert, fs, localCheck(), os (+7 more)

### Community 61 - "MethodCollector"
Cohesion: 0.13
Nodes (5): OpcodeNames, Insn, MethodCollector, SiteCollector, TpSiteScanner

### Community 62 - "PlayerdataMigration"
Cohesion: 0.19
Nodes (3): CompoundTag, Node, PlayerdataMigration

### Community 63 - "BigTpLog"
Cohesion: 0.10
Nodes (4): BigTpLog, ProtocolException, BigTpLogTests, DisabledLogTest

### Community 65 - "TpPatcher"
Cohesion: 0.05
Nodes (6): AsmSpec, RoundTrip, ClassWriter, TpPatcher, TpVerifier, MessageRewriteTest

### Community 67 - ".gainCompat"
Cohesion: 0.13
Nodes (6): TpIngress, Verdict, ACCEPT, CAPPED, NOT_POSITIVE, TpIngressTests

### Community 71 - "preflightJsonText"
Cohesion: 0.40
Nodes (11): JsonStructureError, preflightJsonText(), beginContainer(), beginString(), beginValue(), closeContainer(), countValue(), currentContainer() (+3 more)

### Community 79 - "server.mjs"
Cohesion: 0.31
Nodes (8): fail(), handle(), pong(), reply(), rl, send(), STARTED_AT, TOOLS

### Community 108 - "NBTTagCompound"
Cohesion: 0.09
Nodes (3): McTag, NBTBase, NBTTagCompound

## Knowledge Gaps
- **8 isolated node(s):** `OK`, `TRUNCATED`, `MISSING_HEADER`, `TOO_OLD`, `TOO_NEW` (+3 more)
  These have ≤1 connection - possible missing edges. (Counts symbols only; 128 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **8 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `TpPatcher` connect `TpPatcher` to `TpPatcher.java`?**
  _High betweenness centrality (0.092) - this node is a cross-community bridge._
- **Are the 30 inferred relationships involving `FakeTag` (e.g. with `.assertLegacyLong()` and `.authorityWinsOverLegacyLong()`) actually correct?**
  _`FakeTag` has 30 INFERRED edges - model-reasoned connections that need verification._
- **What connects `OK`, `TRUNCATED`, `MISSING_HEADER` to the rest of the system?**
  _8 weakly-connected nodes found - possible missing edges._
- **Should `TpPatcher.java` be split into smaller, more focused modules?**
  _Cohesion score 0.05505952380952381 - nodes in this community are weakly interconnected._
- **Why does `NBTTagCompound` connect `NBTTagCompound` to `TpPatcher.java`, `.gainCompat`, `JRMCoreH`, `TpAccess`, `TpAccess.java`?**
  _High betweenness centrality (0.065) - this node is a cross-community bridge._
- **Should `validate-coverage-ledger.cjs` be split into smaller, more focused modules?**
  _Cohesion score 0.12318840579710146 - nodes in this community are weakly interconnected._
- **Why does `Tag` connect `FakeTag` to `TpPatcher.java`, `NBTTagCompound`, `PlayerdataMigration`?**
  _High betweenness centrality (0.044) - this node is a cross-community bridge._