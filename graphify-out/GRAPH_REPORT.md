# Graph Report - NanatsuCore  (2026-12-05)

## Corpus Check
- 50 files · ~160,828 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 6 file(s) not represented in the graph (top: .jar 5, (none) 1)

## Summary
- 813 nodes · 2181 edges · 30 communities (12 shown, 18 thin omitted)
- Extraction: 91% EXTRACTED · 9% INFERRED · 0% AMBIGUOUS · INFERRED: 191 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `0ad7417c`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- TpPatcher.java
- validate-coverage-ledger.cjs
- validate-findings.cjs
- Protocol
- .flagForSync
- TpVerifier
- Config
- .read
- JRMCoreH
- ProtocolTests.java
- RoundCrashFixTest
- RoundBytecodeTest
- TestRunner
- TpAccess
- FakeTag
- MethodCollector
- PlayerdataMigration
- BigTpLog
- TpPatcher
- .gainCompat
- Fixture
- server.mjs
- NBTTagCompound
- check_mods_duplicados.sh
- build.sh

## God Nodes (most connected - your core abstractions)
1. `TpPatcher` - 74 edges
2. `TpAccess` - 45 edges
3. `NBTTagCompound` - 45 edges
4. `FakeTag` - 43 edges
5. `EntityPlayer` - 28 edges
6. `TpVerifier` - 24 edges
7. `Tag` - 22 edges
8. `TpStore` - 22 edges
9. `TpStoreTests` - 21 edges
10. `MethodCollector` - 20 edges

## Surprising Connections (you probably didn't know these)
- `unit()` --calls--> `canonicalCoverageId()`  [EXTRACTED]
  .agents/skills/security-audit/validate-coverage-ledger.test.cjs → .agents/skills/security-audit/validate-coverage-ledger.cjs
- `errorsFor()` --calls--> `validateDocument()`  [EXTRACTED]
  .agents/skills/security-audit/validate-coverage-ledger.test.cjs → .agents/skills/security-audit/validate-coverage-ledger.cjs
- `McTag` --implements--> `Tag`  [EXTRACTED]
  BIGTP_REBUILD/src/main/java/bigtp/core/McTag.java → BIGTP_REBUILD/src/main/java/bigtp/core/Tag.java
- `CompoundTag` --implements--> `Tag`  [EXTRACTED]
  BIGTP_REBUILD/tools/src/bigtp/migrate/PlayerdataMigration.java → BIGTP_REBUILD/src/main/java/bigtp/core/Tag.java
- `EntityPlayer` --inherits--> `Entity`  [EXTRACTED]
  BIGTP_REBUILD/src/stubs/java/net/minecraft/entity/player/EntityPlayer.java → BIGTP_REBUILD/src/stubs/java/net/minecraft/entity/Entity.java

## Import Cycles
- None detected.

## Communities (30 total, 18 thin omitted)

### Community 1 - "validate-coverage-ledger.cjs"
Cohesion: 0.06
Nodes (65): ATTEMPT_FIELDS, ATTEMPT_STATUSES, canonicalCoverageId(), collectUnitErrors(), createErrorList(), encodeCanonicalRef(), escapeUnsafeDiagnosticCharacters(), fs (+57 more)

### Community 2 - "validate-findings.cjs"
Cohesion: 0.06
Nodes (54): canonicalKey(), append(), encode(), codePointLength(), collect(), collectDataLimitErrors(), collectFindingSemanticErrors(), collectSchemaErrors() (+46 more)

### Community 3 - "Protocol"
Cohesion: 0.08
Nodes (16): Protocol, Status, MISSING_HEADER, OK, TOO_NEW, TOO_OLD, TRUNCATED, ProtocolTests (+8 more)

### Community 6 - "Config"
Cohesion: 0.15
Nodes (4): AttributeCost, Config, AttributeCostTests, Config

### Community 25 - "FakeTag"
Cohesion: 0.08
Nodes (9): Tag, Diagnostics, TpStore, FakeTag, TpMigrationTests, TpStore.Diagnostics, TpStore.Diagnostics, TpStore.Diagnostics (+1 more)

### Community 61 - "MethodCollector"
Cohesion: 0.13
Nodes (5): OpcodeNames, Insn, MethodCollector, SiteCollector, TpSiteScanner

### Community 62 - "PlayerdataMigration"
Cohesion: 0.19
Nodes (3): CompoundTag, Node, PlayerdataMigration

### Community 63 - "BigTpLog"
Cohesion: 0.16
Nodes (3): BigTpLog, BigTpLogTests, DisabledLogTest

### Community 65 - "TpPatcher"
Cohesion: 0.06
Nodes (5): AsmSpec, RoundTrip, ClassWriter, TpPatcher, MessageRewriteTest

### Community 67 - ".gainCompat"
Cohesion: 0.14
Nodes (5): TpIngress, Verdict, ACCEPT, CAPPED, NOT_POSITIVE

### Community 79 - "server.mjs"
Cohesion: 0.31
Nodes (8): fail(), handle(), pong(), reply(), rl, send(), STARTED_AT, TOOLS

### Community 108 - "NBTTagCompound"
Cohesion: 0.08
Nodes (4): McTag, Entity, NBTBase, NBTTagCompound

## Knowledge Gaps
- **8 isolated node(s):** `OK`, `TRUNCATED`, `MISSING_HEADER`, `TOO_OLD`, `TOO_NEW` (+3 more)
  These have ≤1 connection - possible missing edges. (Counts symbols only; 144 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **18 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `TpPatcher` connect `TpPatcher` to `TpPatcher.java`, `TpVerifier`?**
  _High betweenness centrality (0.088) - this node is a cross-community bridge._
- **Are the 30 inferred relationships involving `FakeTag` (e.g. with `.assertLegacyLong()` and `.authorityWinsOverLegacyLong()`) actually correct?**
  _`FakeTag` has 30 INFERRED edges - model-reasoned connections that need verification._
- **What connects `OK`, `TRUNCATED`, `MISSING_HEADER` to the rest of the system?**
  _8 weakly-connected nodes found - possible missing edges._
- **Should `TpPatcher.java` be split into smaller, more focused modules?**
  _Cohesion score 0.11083743842364532 - nodes in this community are weakly interconnected._
- **Why does `NBTTagCompound` connect `NBTTagCompound` to `.gainCompat`, `.read`, `JRMCoreH`, `map`, `TpAccess`?**
  _High betweenness centrality (0.060) - this node is a cross-community bridge._
- **Should `validate-coverage-ledger.cjs` be split into smaller, more focused modules?**
  _Cohesion score 0.05844155844155844 - nodes in this community are weakly interconnected._
- **Why does `TpAccess` connect `TpAccess` to `.gainCompat`, `.flagForSync`, `Config`, `.read`, `JRMCoreH`, `NBTTagCompound`?**
  _High betweenness centrality (0.048) - this node is a cross-community bridge._