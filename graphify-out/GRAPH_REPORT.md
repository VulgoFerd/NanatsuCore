# Graph Report - NanatsuCore  (2026-12-06)

## Corpus Check
- 55 files · ~170,980 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 6 file(s) not represented in the graph (top: .jar 5, (none) 1)

## Summary
- 862 nodes · 2348 edges · 33 communities (14 shown, 19 thin omitted)
- Extraction: 92% EXTRACTED · 8% INFERRED · 0% AMBIGUOUS · INFERRED: 195 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `4f850e77`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- validate-coverage-ledger.cjs
- validate-findings.cjs
- Protocol
- .flagForSync
- TpVerifier
- Config
- .read
- MessageRewriteTest
- org.objectweb.asm.tree.AbstractInsnNode
- RoundCrashFixTest
- RoundBytecodeTest
- TestRunner
- org.objectweb.asm.tree.MethodNode
- JRMCoreH
- TpAccess
- MessageRewriteTest.java
- TpAccess.java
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
1. `TpPatcher` - 80 edges
2. `TpAccess` - 49 edges
3. `NBTTagCompound` - 48 edges
4. `FakeTag` - 44 edges
5. `EntityPlayer` - 28 edges
6. `TpVerifier` - 24 edges
7. `TpStore` - 23 edges
8. `Tag` - 22 edges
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

## Communities (33 total, 19 thin omitted)

### Community 1 - "validate-coverage-ledger.cjs"
Cohesion: 0.06
Nodes (65): ATTEMPT_FIELDS, ATTEMPT_STATUSES, canonicalCoverageId(), collectUnitErrors(), createErrorList(), encodeCanonicalRef(), escapeUnsafeDiagnosticCharacters(), fs (+57 more)

### Community 2 - "validate-findings.cjs"
Cohesion: 0.06
Nodes (54): canonicalKey(), append(), encode(), codePointLength(), collect(), collectDataLimitErrors(), collectFindingSemanticErrors(), collectSchemaErrors() (+46 more)

### Community 3 - "Protocol"
Cohesion: 0.09
Nodes (16): Protocol, Status, MISSING_HEADER, OK, TOO_NEW, TOO_OLD, TRUNCATED, ProtocolTests (+8 more)

### Community 6 - "Config"
Cohesion: 0.10
Nodes (6): AttributeCost, Config, AttributeCostTests, Config, Config, GuiChargeParityTest

### Community 19 - "TpAccess"
Cohesion: 0.20
Nodes (3): State, TpAccess, EntityPlayer

### Community 22 - "TpAccess.java"
Cohesion: 0.13
Nodes (5): warn(), ICommandSender, ChatComponentText, IChatComponent, net.minecraft.command.ICommandSender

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
Cohesion: 0.10
Nodes (4): BigTpLog, ProtocolException, BigTpLogTests, DisabledLogTest

### Community 65 - "TpPatcher"
Cohesion: 0.11
Nodes (3): RoundTrip, ClassWriter, TpPatcher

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
  These have ≤1 connection - possible missing edges. (Counts symbols only; 147 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **19 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `TpPatcher` connect `TpPatcher` to `TpPatcher.java`, `Fixture`, `TpVerifier`, `.previousReal`, `MessageRewriteTest`, `org.objectweb.asm.tree.AbstractInsnNode`, `org.objectweb.asm.tree.MethodNode`, `MessageRewriteTest.java`?**
  _High betweenness centrality (0.083) - this node is a cross-community bridge._
- **Are the 31 inferred relationships involving `FakeTag` (e.g. with `.assertParity()` and `.assertLegacyLong()`) actually correct?**
  _`FakeTag` has 31 INFERRED edges - model-reasoned connections that need verification._
- **What connects `OK`, `TRUNCATED`, `MISSING_HEADER` to the rest of the system?**
  _8 weakly-connected nodes found - possible missing edges._
- **Should `validate-coverage-ledger.cjs` be split into smaller, more focused modules?**
  _Cohesion score 0.05844155844155844 - nodes in this community are weakly interconnected._
- **Why does `NBTTagCompound` connect `NBTTagCompound` to `.read`, `PlayerdataMigration.java`, `TpAccess`, `MessageRewriteTest.java`, `TpAccess.java`?**
  _High betweenness centrality (0.071) - this node is a cross-community bridge._
- **Should `validate-findings.cjs` be split into smaller, more focused modules?**
  _Cohesion score 0.06349206349206349 - nodes in this community are weakly interconnected._
- **Why does `TpAccess` connect `TpAccess` to `.gainCompat`, `.flagForSync`, `Config`, `.read`, `NBTTagCompound`, `JRMCoreH`, `MessageRewriteTest.java`, `TpAccess.java`?**
  _High betweenness centrality (0.071) - this node is a cross-community bridge._