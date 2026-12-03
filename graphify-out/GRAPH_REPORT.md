# Graph Report - NanatsuCore  (2026-12-03)

## Corpus Check
- 299 files · ~15,404,470 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 7910 file(s) not represented in the graph (top: .vertex 6384, .gz 332, .cfg 275)

## Summary
- 2226 nodes · 5687 edges · 119 communities (44 shown, 75 thin omitted)
- Extraction: 97% EXTRACTED · 3% INFERRED · 0% AMBIGUOUS · INFERRED: 187 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `fed724b0`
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
- loadtest_stage.py
- package_skill.py
- MessageModel
- ProjectModel
- EntityPlayer
- aggregate_benchmark.py
- tree
- cli.json
- AUDITORIA_DBC/VerifyClasses.java
- TpPatch
- FakeTag
- VerifyJar
- org.objectweb.asm.tree.AbstractInsnNode
- instalar.ps1
- NBTTagCompound
- validate-findings.test.cjs
- ScanTP
- interface
- interface
- InspectMethods.java
- ClassDiff
- ClassDiff
- collectUnitErrors
- DiffDescriptors.java
- artifacts/DumpMethod.java
- validate-coverage-ledger.test.cjs
- McTag
- artifacts/VerifyClasses.java
- .checkFieldInsn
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
- BigTpLog
- SiteRewriter
- TpPatcher
- TpNbt
- NBTTagCompound
- Fixture
- VerifyJar
- InjectedCallVerifier
- preflightJsonText
- JRMCorePTpSync
- VerifyBytecode
- Harness
- ReadResult
- .write
- TpUtilTest.java
- org.objectweb.asm.tree.ClassNode
- server.mjs
- FakeTag
- io
- NBTTagCompound
- NBTTagCompound
- VerifyJar
- tools/nbt_dump.py
- TpClientState
- Sites
- RemapToSrg
- ping
- artifacts/InspectTpSites.java
- MakeSrgJar
- .tryCompute
- PatchJRMCoreEH
- Member
- TpUtil
- PatchBig
- HierarchyClassWriter
- DumpM
- HierarchyClassWriter
- VerifyBytecode
- TpReport
- ScanSites
- NBTTagCompound
- Sites
- TpShapes
- .writeChecked
- DebugMethodFull
- TpShapes
- AuditPatched
- check_mods_duplicados.sh
- JarHierarchy
- .deleteDir
- artifacts/InspectPStats2.java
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
9. `TpAccess` - 42 edges
10. `TpUtil` - 36 edges

## Surprising Connections (you probably didn't know these)
- `HierarchyClassWriter` --inherits--> `ClassWriter`  [EXTRACTED]
  tools/TpPatch.java → AUDITORIA_DBC/FrameCheck.java
- `McTag` --references--> `NBTTagCompound`  [EXTRACTED]
  BIGTP_REBUILD/src/main/java/bigtp/core/McTag.java → AUDITORIA_DBC/bigtp/stubs/net/minecraft/nbt/NBTTagCompound.java
- `Entity` --references--> `NBTTagCompound`  [EXTRACTED]
  BIGTP_REBUILD/src/stubs/java/net/minecraft/entity/Entity.java → AUDITORIA_DBC/bigtp/stubs/net/minecraft/nbt/NBTTagCompound.java
- `test_database_initializes_all_tables()` --uses--> `Database`  [INFERRED]
  tests/test_database.py → src/db/database.py
- `SafeClassWriter` --inherits--> `ClassWriter`  [EXTRACTED]
  artifacts/PatchBig.java → AUDITORIA_DBC/FrameCheck.java

## Import Cycles
- None detected.

## Communities (119 total, 75 thin omitted)

### Community 0 - "classreader"
Cohesion: 0.06
Nodes (11): DumpRefs, FixMaxTP, MemberRefs, Assert, AnalyzeClass, DumpMethod, DumpRefs, InspectClass (+3 more)

### Community 1 - "validate-coverage-ledger.cjs"
Cohesion: 0.12
Nodes (22): ATTEMPT_FIELDS, ATTEMPT_STATUSES, createErrorList(), fs, hasOwn(), hasValidSemanticFields(), hasValidUnicodeScalarValues(), hasVisibleProse() (+14 more)

### Community 2 - "validate-findings.cjs"
Cohesion: 0.10
Nodes (40): canonicalKey(), append(), encode(), codePointLength(), collect(), collectDataLimitErrors(), collectFindingSemanticErrors(), collectSchemaErrors() (+32 more)

### Community 3 - "evaluation.py"
Cohesion: 0.07
Nodes (4): MCPConnection, MCPConnectionHTTP, MCPConnectionSSE, MCPConnectionStdio

### Community 5 - "TpPatch"
Cohesion: 0.08
Nodes (3): HierarchyClassWriter, Replacement, TpPatch

### Community 6 - "TpPatch"
Cohesion: 0.08
Nodes (3): HierarchyClassWriter, Replacement, TpPatch

### Community 7 - "generate_review.py"
Cohesion: 0.11
Nodes (10): build_run(), embed_file(), find_runs(), _find_runs_recursive(), generate_html(), get_mime_type(), _kill_port(), load_previous_iteration() (+2 more)

### Community 9 - "run_loop.py"
Cohesion: 0.08
Nodes (13): generate_html(), main(), _call_claude(), improve_description(), main(), find_project_root(), main(), run_eval() (+5 more)

### Community 12 - "task.py"
Cohesion: 0.18
Nodes (3): Task, TaskModel, TaskStatus

### Community 15 - "loadtest_stage.py"
Cohesion: 0.13
Nodes (10): gc_window(), main(), _num(), parse_tps(), players_online(), PROCESS_MEMORY_COUNTERS, rss_mb(), server_pid() (+2 more)

### Community 16 - "package_skill.py"
Cohesion: 0.17
Nodes (4): main(), package_skill(), should_exclude(), validate_skill()

### Community 19 - "EntityPlayer"
Cohesion: 0.11
Nodes (4): EntityPlayer, State, TpAccess, TpAccessTests

### Community 20 - "aggregate_benchmark.py"
Cohesion: 0.16
Nodes (7): libs(), aggregate_results(), calculate_stats(), generate_benchmark(), generate_markdown(), load_run_results(), main()

### Community 21 - "tree"
Cohesion: 0.10
Nodes (7): FindStats2Refs, InspectChain, DumpIdx, ScanJrmcTpint, FindStats2Refs, InspectChain, ExtractMethod

### Community 22 - "cli.json"
Cohesion: 0.18
Nodes (10): animations, diffs, wrap, $schema, session, scrollbar, sidebar, thinking (+2 more)

### Community 24 - "TpPatch"
Cohesion: 0.08
Nodes (6): AdapterExec, Config, RetargetAdapter, Site, SkipAdapter, TpPatch

### Community 25 - "FakeTag"
Cohesion: 0.06
Nodes (11): MigrationAudit, NumericAudit, Tag, Diagnostics, TpStore, FakeTag, TpMigrationTests, TpStore.Diagnostics (+3 more)

### Community 31 - "NBTTagCompound"
Cohesion: 0.08
Nodes (9): JRMCoreH, Entity, warn(), Entity, EntityPlayer, JRMCoreH, Entity, EntityPlayer (+1 more)

### Community 32 - "validate-findings.test.cjs"
Cohesion: 0.12
Nodes (14): assert, confirmed(), evidence(), fs, needsValidation(), os, path, producerShapedFindings() (+6 more)

### Community 34 - "interface"
Cohesion: 0.33
Nodes (5): interface, display_name, short_description, policy, allow_implicit_invocation

### Community 35 - "interface"
Cohesion: 0.33
Nodes (5): interface, display_name, short_description, policy, allow_implicit_invocation

### Community 39 - "collectUnitErrors"
Cohesion: 0.25
Nodes (20): canonicalCoverageId(), collectUnitErrors(), encodeCanonicalRef(), escapeUnsafeDiagnosticCharacters(), isCanonicalRef(), isObject(), isOwnedArtifactPath(), isSafeAgentId() (+12 more)

### Community 42 - "validate-coverage-ledger.test.cjs"
Cohesion: 0.12
Nodes (12): LIMITS, archivedAttempt(), assert, fs, localCheck(), os, path, sourceCheck() (+4 more)

### Community 46 - "evaluation.py"
Cohesion: 0.14
Nodes (9): create_connection(), agent_loop(), evaluate_single_task(), extract_xml_content(), main(), parse_env_vars(), parse_evaluation_file(), parse_headers() (+1 more)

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
Cohesion: 0.18
Nodes (3): CompoundTag, Node, PlayerdataMigration

### Community 64 - "SiteRewriter"
Cohesion: 0.11
Nodes (12): Semantica, READ, STATE_LOCAL_READ, STATE_LOCAL_WRITE, STATE_NETWORK_READ, UNKNOWN, WRITE_ABS, WRITE_COMPLEX (+4 more)

### Community 65 - "TpPatcher"
Cohesion: 0.11
Nodes (3): RoundTrip, ClassWriter, TpPatcher

### Community 70 - "InjectedCallVerifier"
Cohesion: 0.18
Nodes (3): InjectedCall, InjectedCallVerifier, TargetMethod

### Community 71 - "preflightJsonText"
Cohesion: 0.40
Nodes (11): JsonStructureError, preflightJsonText(), beginContainer(), beginString(), beginValue(), closeContainer(), countValue(), currentContainer() (+3 more)

### Community 72 - "JRMCorePTpSync"
Cohesion: 0.11
Nodes (6): JRMCorePTpSync, JRMCorePTpSyncHandler, IMessage, ByteBuf, PD, EntityPlayerMP

### Community 74 - "Harness"
Cohesion: 0.19
Nodes (5): Harness, TestRunner, TpLogicTest, TpNbtTest, TpUtilTest

### Community 75 - "ReadResult"
Cohesion: 0.12
Nodes (10): ReadResult, Status, ABSENT, INT_KEY_LONG, INT_LEGACY, INVALID_TYPE, LONG, LONG_KEY_INT (+2 more)

### Community 79 - "server.mjs"
Cohesion: 0.31
Nodes (8): fail(), handle(), pong(), reply(), rl, send(), STARTED_AT, TOOLS

### Community 82 - "io"
Cohesion: 0.09
Nodes (5): VerifyASM, AuditCurTp, BuildMinimalHierarchy, FindField, TestHierarchy

### Community 84 - "NBTTagCompound"
Cohesion: 0.20
Nodes (8): Result, Status, INSUFFICIENT, NEGATIVE_AMOUNT, NEGATIVE_VALUE, OK, OVERFLOW, TpLogic

### Community 86 - "tools/nbt_dump.py"
Cohesion: 0.14
Nodes (26): f4(), f8(), i1(), i2(), i4(), i8(), payload(), s() (+18 more)

### Community 99 - "PatchBig"
Cohesion: 0.09
Nodes (7): SafeClassWriter, FrameCheck, ClassWriter, PatchBig, PatchBig, SafeClassWriter, SafeClassWriter

### Community 103 - "VerifyBytecode"
Cohesion: 0.21
Nodes (4): Case, TestRunner, VerifyBytecode, ClassWriter

### Community 108 - "NBTTagCompound"
Cohesion: 0.06
Nodes (5): NBTBase, NBTTagInt, NBTTagLong, NBTBase, NBTTagCompound

## Knowledge Gaps
- **21 isolated node(s):** `OK`, `NEGATIVE_VALUE`, `NEGATIVE_AMOUNT`, `INSUFFICIENT`, `OVERFLOW` (+16 more)
  These have ≤1 connection - possible missing edges. (Counts symbols only; 436 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **75 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `NBTTagCompound` connect `NBTTagCompound` to `classreader`, `TpNbt`, `TpUtil`, `JRMCorePTpSync`, `JRMCoreH`, `ReadResult`, `NBTTagCompound`, `McTag`, `.writeChecked`, `EntityPlayer`, `NBTTagCompound`, `NBTTagCompound`?**
  _High betweenness centrality (0.118) - this node is a cross-community bridge._
- **What connects `OK`, `NEGATIVE_VALUE`, `NEGATIVE_AMOUNT` to the rest of the system?**
  _21 weakly-connected nodes found - possible missing edges._
- **Should `classreader` be split into smaller, more focused modules?**
  _Cohesion score 0.061361174037230376 - nodes in this community are weakly interconnected._
- **Why does `VerifyJar` connect `VerifyJar` to `classreader`, `Member`, `org.objectweb.asm.Type`, `.checkFieldInsn`?**
  _High betweenness centrality (0.077) - this node is a cross-community bridge._
- **Should `validate-coverage-ledger.cjs` be split into smaller, more focused modules?**
  _Cohesion score 0.12318840579710146 - nodes in this community are weakly interconnected._
- **Why does `TpPatch` connect `TpPatch` to `classreader`?**
  _High betweenness centrality (0.053) - this node is a cross-community bridge._
- **Should `validate-findings.cjs` be split into smaller, more focused modules?**
  _Cohesion score 0.09513742071881606 - nodes in this community are weakly interconnected._