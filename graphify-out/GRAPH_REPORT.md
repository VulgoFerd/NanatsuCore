# Graph Report - NanatsuCore  (2026-12-03)

## Corpus Check
- 294 files · ~15,396,659 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 7885 file(s) not represented in the graph (top: .vertex 6384, .gz 327, .cfg 275)

## Summary
- 2163 nodes · 5527 edges · 127 communities (44 shown, 83 thin omitted)
- Extraction: 97% EXTRACTED · 3% INFERRED · 0% AMBIGUOUS · INFERRED: 183 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `faef33ef`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- classreader
- validate-coverage-ledger.cjs
- validate-findings.cjs
- evaluation.py
- org.objectweb.asm.tree.MethodNode
- TpPatch
- TpPatch
- generate_review.py
- JRMCoreH
- run_loop.py
- PatchBig
- Database
- task.py
- ConversationModel
- TPAlgoTest
- run_eval.py
- package_skill.py
- MessageModel
- ProjectModel
- EntityPlayer
- aggregate_benchmark.py
- io
- cli.json
- AUDITORIA_DBC/VerifyClasses.java
- TpPatch
- FakeTag
- VerifyJar
- org.objectweb.asm.tree.AbstractInsnNode
- instalar.ps1
- validate-findings.test.cjs
- DiagFlow.java
- ScanTP
- interface
- interface
- InspectMethods.java
- ClassDiff
- ClassDiff
- DumpMethod
- DiffDescriptors.java
- artifacts/DumpMethod.java
- collectUnitErrors
- McTag
- artifacts/VerifyClasses.java
- FixMaxTP
- evaluation.py
- AUDITORIA_DBC/InspectPStats2.java
- AUDITORIA_DBC/InspectTpSites.java
- interface
- DebugMethod
- FixMaxTP
- exportar.ps1
- CurTPContext
- VarUse
- FullTpAudit
- org.objectweb.asm.Type
- OffsetMethodVisitor
- MethodCollector
- PlayerdataMigration
- JRMCore/TpUtil.java
- SiteRewriter
- TpPatcher
- TpNbt
- TpUtil
- Fixture
- VerifyJar
- InjectedCallVerifier
- tree
- JRMCorePTpSync
- VerifyBytecode
- Harness
- ReadResult
- NBTTagInt
- nbt_dump.py
- org.objectweb.asm.tree.ClassNode
- server.mjs
- FakeTag
- util
- NBTTagCompound
- NBTTagCompound
- VerifyJar
- tools/nbt_dump.py
- TpClientState
- nbt_edit.py
- RemapToSrg
- ping
- validate-coverage-ledger.test.cjs
- artifacts/InspectTpSites.java
- MakeSrgJar
- .tryCompute
- PatchJRMCoreEH
- NBTTagLong
- Member
- TpUtil
- PatchBig
- HierarchyClassWriter
- DumpM
- HierarchyClassWriter
- VerifyBytecode
- preflightJsonText
- TpReport
- ScanSites
- NBTTagCompound
- Sites
- TpShapes
- .checkFieldInsn
- TestRunner
- DebugMethodFull
- TpShapes
- AuditPatched
- check_mods_duplicados.sh
- JarHierarchy
- TpReport
- .deleteDir
- artifacts/InspectPStats2.java
- AuditCurTp.java
- FindField.java
- build.sh

## God Nodes (most connected - your core abstractions)
1. `NBTTagCompound` - 82 edges
2. `TpPatcher` - 71 edges
3. `TpPatch` - 66 edges
4. `TpPatch` - 66 edges
5. `EntityPlayer` - 64 edges
6. `TpPatch` - 44 edges
7. `VerifyJar` - 44 edges
8. `FakeTag` - 44 edges
9. `TpAccess` - 37 edges
10. `TpUtil` - 36 edges

## Surprising Connections (you probably didn't know these)
- `HierarchyClassWriter` --inherits--> `ClassWriter`  [EXTRACTED]
  tools/TpPatch.java → AUDITORIA_DBC/FrameCheck.java
- `McTag` --references--> `NBTTagCompound`  [EXTRACTED]
  BIGTP_REBUILD/src/main/java/bigtp/core/McTag.java → AUDITORIA_DBC/bigtp/stubs/net/minecraft/nbt/NBTTagCompound.java
- `test_database_initializes_all_tables()` --uses--> `Database`  [INFERRED]
  tests/test_database.py → src/db/database.py
- `SafeClassWriter` --inherits--> `ClassWriter`  [EXTRACTED]
  artifacts/PatchBig.java → AUDITORIA_DBC/FrameCheck.java
- `EntityPlayer` --inherits--> `Entity`  [EXTRACTED]
  BIGTP_REBUILD/src/stubs/java/net/minecraft/entity/player/EntityPlayer.java → AUDITORIA_DBC/bigtp/stubs/net/minecraft/entity/Entity.java

## Import Cycles
- None detected.

## Communities (127 total, 83 thin omitted)

### Community 0 - "classreader"
Cohesion: 0.07
Nodes (9): DumpRefs, MemberRefs, Assert, AnalyzeClass, DumpRefs, InspectClass, MemberRefs, ScanLdc (+1 more)

### Community 1 - "validate-coverage-ledger.cjs"
Cohesion: 0.12
Nodes (22): ATTEMPT_FIELDS, ATTEMPT_STATUSES, createErrorList(), fs, hasOwn(), hasValidSemanticFields(), hasValidUnicodeScalarValues(), hasVisibleProse() (+14 more)

### Community 2 - "validate-findings.cjs"
Cohesion: 0.10
Nodes (40): canonicalKey(), append(), encode(), codePointLength(), collect(), collectDataLimitErrors(), collectFindingSemanticErrors(), collectSchemaErrors() (+32 more)

### Community 3 - "evaluation.py"
Cohesion: 0.08
Nodes (5): create_connection(), MCPConnection, MCPConnectionHTTP, MCPConnectionSSE, MCPConnectionStdio

### Community 5 - "TpPatch"
Cohesion: 0.08
Nodes (3): HierarchyClassWriter, Replacement, TpPatch

### Community 6 - "TpPatch"
Cohesion: 0.08
Nodes (3): HierarchyClassWriter, Replacement, TpPatch

### Community 7 - "generate_review.py"
Cohesion: 0.12
Nodes (9): build_run(), embed_file(), find_runs(), _find_runs_recursive(), generate_html(), get_mime_type(), load_previous_iteration(), main() (+1 more)

### Community 8 - "JRMCoreH"
Cohesion: 0.11
Nodes (3): JRMCoreH, AttributeCost, JRMCoreH

### Community 9 - "run_loop.py"
Cohesion: 0.10
Nodes (10): libs(), generate_html(), main(), _call_claude(), improve_description(), main(), main(), run_loop() (+2 more)

### Community 12 - "task.py"
Cohesion: 0.18
Nodes (3): Task, TaskModel, TaskStatus

### Community 15 - "run_eval.py"
Cohesion: 0.18
Nodes (5): _kill_port(), find_project_root(), main(), run_eval(), run_single_query()

### Community 16 - "package_skill.py"
Cohesion: 0.17
Nodes (4): main(), package_skill(), should_exclude(), validate_skill()

### Community 19 - "EntityPlayer"
Cohesion: 0.12
Nodes (4): EntityPlayer, TpAccess, warn(), TpAccessTests

### Community 20 - "aggregate_benchmark.py"
Cohesion: 0.20
Nodes (6): aggregate_results(), calculate_stats(), generate_benchmark(), generate_markdown(), load_run_results(), main()

### Community 21 - "io"
Cohesion: 0.15
Nodes (5): FindStats2Refs, InspectChain, FindStats2Refs, InspectChain, ExtractMethod

### Community 22 - "cli.json"
Cohesion: 0.18
Nodes (10): animations, diffs, wrap, $schema, session, scrollbar, sidebar, thinking (+2 more)

### Community 24 - "TpPatch"
Cohesion: 0.08
Nodes (6): AdapterExec, Config, RetargetAdapter, Site, SkipAdapter, TpPatch

### Community 25 - "FakeTag"
Cohesion: 0.06
Nodes (11): MigrationAudit, NumericAudit, Tag, Diagnostics, TpStore, FakeTag, TpMigrationTests, TpStore.Diagnostics (+3 more)

### Community 31 - "validate-findings.test.cjs"
Cohesion: 0.12
Nodes (14): assert, confirmed(), evidence(), fs, needsValidation(), os, path, producerShapedFindings() (+6 more)

### Community 34 - "interface"
Cohesion: 0.33
Nodes (5): interface, display_name, short_description, policy, allow_implicit_invocation

### Community 35 - "interface"
Cohesion: 0.33
Nodes (5): interface, display_name, short_description, policy, allow_implicit_invocation

### Community 42 - "collectUnitErrors"
Cohesion: 0.25
Nodes (20): canonicalCoverageId(), collectUnitErrors(), encodeCanonicalRef(), escapeUnsafeDiagnosticCharacters(), isCanonicalRef(), isObject(), isOwnedArtifactPath(), isSafeAgentId() (+12 more)

### Community 46 - "evaluation.py"
Cohesion: 0.15
Nodes (8): agent_loop(), evaluate_single_task(), extract_xml_content(), main(), parse_env_vars(), parse_evaluation_file(), parse_headers(), run_evaluation()

### Community 49 - "interface"
Cohesion: 0.50
Nodes (3): interface, display_name, short_description

### Community 58 - "FullTpAudit"
Cohesion: 0.09
Nodes (6): FullTpAudit, Comparator<Row>, Row, Row, TpSiteScan, Comparator<Row>

### Community 59 - "org.objectweb.asm.Type"
Cohesion: 0.10
Nodes (3): DiagFlow, DiagVerifier, ResolverVerifier

### Community 60 - "OffsetMethodVisitor"
Cohesion: 0.10
Nodes (3): ConvertOffsetsAll, OffsetCalculator, OffsetMethodVisitor

### Community 61 - "MethodCollector"
Cohesion: 0.12
Nodes (5): OpcodeNames, Insn, MethodCollector, SiteCollector, TpSiteScanner

### Community 62 - "PlayerdataMigration"
Cohesion: 0.16
Nodes (3): CompoundTag, Node, PlayerdataMigration

### Community 64 - "SiteRewriter"
Cohesion: 0.11
Nodes (12): Semantica, READ, STATE_LOCAL_READ, STATE_LOCAL_WRITE, STATE_NETWORK_READ, UNKNOWN, WRITE_ABS, WRITE_COMPLEX (+4 more)

### Community 65 - "TpPatcher"
Cohesion: 0.13
Nodes (3): RoundTrip, ClassWriter, TpPatcher

### Community 70 - "InjectedCallVerifier"
Cohesion: 0.18
Nodes (3): InjectedCall, InjectedCallVerifier, TargetMethod

### Community 72 - "JRMCorePTpSync"
Cohesion: 0.15
Nodes (4): JRMCorePTpSync, JRMCorePTpSyncHandler, IMessage, ByteBuf

### Community 74 - "Harness"
Cohesion: 0.18
Nodes (5): Harness, TestRunner, TpLogicTest, TpNbtTest, TpUtilTest

### Community 75 - "ReadResult"
Cohesion: 0.08
Nodes (12): ReadResult, Status, ABSENT, INT_KEY_LONG, INT_LEGACY, INVALID_TYPE, LONG, LONG_KEY_INT (+4 more)

### Community 77 - "nbt_dump.py"
Cohesion: 0.42
Nodes (11): f4(), f8(), find(), i1(), i2(), i4(), i8(), payload() (+3 more)

### Community 79 - "server.mjs"
Cohesion: 0.31
Nodes (8): fail(), handle(), pong(), reply(), rl, send(), STARTED_AT, TOOLS

### Community 84 - "NBTTagCompound"
Cohesion: 0.12
Nodes (9): Result, Status, INSUFFICIENT, NEGATIVE_AMOUNT, NEGATIVE_VALUE, OK, OVERFLOW, TpLogic (+1 more)

### Community 86 - "tools/nbt_dump.py"
Cohesion: 0.37
Nodes (11): f4(), f8(), i1(), i2(), i4(), i8(), payload(), s() (+3 more)

### Community 88 - "nbt_edit.py"
Cohesion: 0.40
Nodes (4): main(), Node, read_payload(), write_payload()

### Community 91 - "validate-coverage-ledger.test.cjs"
Cohesion: 0.12
Nodes (12): LIMITS, archivedAttempt(), assert, fs, localCheck(), os, path, sourceCheck() (+4 more)

### Community 99 - "PatchBig"
Cohesion: 0.09
Nodes (7): SafeClassWriter, FrameCheck, ClassWriter, PatchBig, PatchBig, SafeClassWriter, SafeClassWriter

### Community 104 - "preflightJsonText"
Cohesion: 0.40
Nodes (11): JsonStructureError, preflightJsonText(), beginContainer(), beginString(), beginValue(), closeContainer(), countValue(), currentContainer() (+3 more)

### Community 108 - "NBTTagCompound"
Cohesion: 0.05
Nodes (11): Entity, NBTBase, NBTTagCompound, Entity, EntityPlayer, NBTBase, NBTTagCompound, JRMCoreH (+3 more)

## Knowledge Gaps
- **21 isolated node(s):** `OK`, `NEGATIVE_VALUE`, `NEGATIVE_AMOUNT`, `INSUFFICIENT`, `OVERFLOW` (+16 more)
  These have ≤1 connection - possible missing edges. (Counts symbols only; 423 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **83 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `NBTTagCompound` connect `NBTTagCompound` to `classreader`, `TpNbt`, `TpUtil`, `TpUtil`, `McTag`, `EntityPlayer`, `NBTTagCompound`, `NBTTagCompound`?**
  _High betweenness centrality (0.119) - this node is a cross-community bridge._
- **What connects `OK`, `NEGATIVE_VALUE`, `NEGATIVE_AMOUNT` to the rest of the system?**
  _21 weakly-connected nodes found - possible missing edges._
- **Should `classreader` be split into smaller, more focused modules?**
  _Cohesion score 0.06699346405228758 - nodes in this community are weakly interconnected._
- **Why does `VerifyJar` connect `VerifyJar` to `classreader`, `Member`, `org.objectweb.asm.Type`, `.checkFieldInsn`?**
  _High betweenness centrality (0.074) - this node is a cross-community bridge._
- **Should `validate-coverage-ledger.cjs` be split into smaller, more focused modules?**
  _Cohesion score 0.12318840579710146 - nodes in this community are weakly interconnected._
- **Why does `TpPatch` connect `TpPatch` to `classreader`?**
  _High betweenness centrality (0.060) - this node is a cross-community bridge._
- **Should `validate-findings.cjs` be split into smaller, more focused modules?**
  _Cohesion score 0.09513742071881606 - nodes in this community are weakly interconnected._