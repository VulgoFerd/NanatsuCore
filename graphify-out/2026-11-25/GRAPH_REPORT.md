# Graph Report - NanatsuCore  (2026-11-25)

## Corpus Check
- 284 files · ~15,308,089 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 7867 file(s) not represented in the graph (top: .vertex 6384, .gz 323, .cfg 277)

## Summary
- 2064 nodes · 5277 edges · 114 communities (37 shown, 77 thin omitted)
- Extraction: 97% EXTRACTED · 3% INFERRED · 0% AMBIGUOUS · INFERRED: 157 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `10b7a05a`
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
- tree
- cli.json
- AUDITORIA_DBC/VerifyClasses.java
- TpPatch
- FakeTag
- VerifyJar
- org.objectweb.asm.tree.AbstractInsnNode
- instalar.ps1
- zip
- ScanTP
- interface
- interface
- InspectMethods.java
- ClassDiff
- ClassDiff
- DumpMethod
- DiffDescriptors.java
- artifacts/DumpMethod.java
- InspectPStats2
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
- TpReport
- JRMCore/TpUtil.java
- SiteRewriter
- TpPatcher
- Result
- TpUtil
- Fixture
- VerifyJar
- InjectedCallVerifier
- TpShapes
- JRMCorePTpSync
- VerifyBytecode
- Harness
- ReadResult
- NBTTagInt
- Sites
- org.objectweb.asm.tree.ClassNode
- artifacts/FindStats2Refs.java
- FakeTag
- TpNetwork
- io
- TpUtil
- NBTTagCompound
- VerifyJar
- nbt_dump.py
- TpClientState
- improve_description.py
- RemapToSrg
- AUDITORIA_DBC/FindStats2Refs.java
- Sites
- MakeSrgJar
- .tryCompute
- PatchJRMCoreEH
- NBTTagLong
- Member
- PatchBig
- HierarchyClassWriter
- DumpM
- HierarchyClassWriter
- VerifyBytecode
- TpShapes
- ScanSites
- NBTTagCompound
- TestRunner
- DebugMethodFull
- AuditPatched
- JarHierarchy
- .deleteDir
- build.sh

## God Nodes (most connected - your core abstractions)
1. `NBTTagCompound` - 82 edges
2. `TpPatcher` - 71 edges
3. `TpPatch` - 66 edges
4. `TpPatch` - 66 edges
5. `EntityPlayer` - 64 edges
6. `TpPatch` - 44 edges
7. `VerifyJar` - 44 edges
8. `TpAccess` - 37 edges
9. `TpUtil` - 36 edges
10. `NBTTagCompound` - 34 edges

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

## Communities (114 total, 77 thin omitted)

### Community 0 - "classreader"
Cohesion: 0.07
Nodes (9): DumpRefs, MemberRefs, Assert, AnalyzeClass, DumpRefs, InspectClass, MemberRefs, ScanLdc (+1 more)

### Community 1 - "validate-coverage-ledger.cjs"
Cohesion: 0.06
Nodes (65): ATTEMPT_FIELDS, ATTEMPT_STATUSES, canonicalCoverageId(), collectUnitErrors(), createErrorList(), encodeCanonicalRef(), escapeUnsafeDiagnosticCharacters(), fs (+57 more)

### Community 2 - "validate-findings.cjs"
Cohesion: 0.06
Nodes (54): canonicalKey(), append(), encode(), codePointLength(), collect(), collectDataLimitErrors(), collectFindingSemanticErrors(), collectSchemaErrors() (+46 more)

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

### Community 9 - "run_loop.py"
Cohesion: 0.16
Nodes (5): generate_html(), main(), main(), run_loop(), split_eval_set()

### Community 12 - "task.py"
Cohesion: 0.18
Nodes (3): Task, TaskModel, TaskStatus

### Community 15 - "run_eval.py"
Cohesion: 0.15
Nodes (6): libs(), _kill_port(), find_project_root(), main(), run_eval(), run_single_query()

### Community 16 - "package_skill.py"
Cohesion: 0.20
Nodes (4): main(), package_skill(), should_exclude(), validate_skill()

### Community 20 - "aggregate_benchmark.py"
Cohesion: 0.20
Nodes (6): aggregate_results(), calculate_stats(), generate_benchmark(), generate_markdown(), load_run_results(), main()

### Community 21 - "tree"
Cohesion: 0.13
Nodes (4): InspectChain, ScanJrmcTpint, InspectChain, ExtractMethod

### Community 22 - "cli.json"
Cohesion: 0.18
Nodes (10): animations, diffs, wrap, $schema, session, scrollbar, sidebar, thinking (+2 more)

### Community 24 - "TpPatch"
Cohesion: 0.08
Nodes (6): AdapterExec, Config, RetargetAdapter, Site, SkipAdapter, TpPatch

### Community 25 - "FakeTag"
Cohesion: 0.08
Nodes (7): MigrationAudit, NumericAudit, Tag, TpStore, FakeTag, TpAccessTests, TpStoreTests

### Community 32 - "zip"
Cohesion: 0.14
Nodes (3): InspectTpSites, VerifyASM, DumpIdx

### Community 34 - "interface"
Cohesion: 0.33
Nodes (5): interface, display_name, short_description, policy, allow_implicit_invocation

### Community 35 - "interface"
Cohesion: 0.33
Nodes (5): interface, display_name, short_description, policy, allow_implicit_invocation

### Community 46 - "evaluation.py"
Cohesion: 0.16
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

### Community 64 - "SiteRewriter"
Cohesion: 0.11
Nodes (12): Semantica, READ, STATE_LOCAL_READ, STATE_LOCAL_WRITE, STATE_NETWORK_READ, UNKNOWN, WRITE_ABS, WRITE_COMPLEX (+4 more)

### Community 65 - "TpPatcher"
Cohesion: 0.11
Nodes (3): RoundTrip, ClassWriter, TpPatcher

### Community 66 - "Result"
Cohesion: 0.21
Nodes (8): Result, Status, INSUFFICIENT, NEGATIVE_AMOUNT, NEGATIVE_VALUE, OK, OVERFLOW, TpLogic

### Community 70 - "InjectedCallVerifier"
Cohesion: 0.18
Nodes (3): InjectedCall, InjectedCallVerifier, TargetMethod

### Community 72 - "JRMCorePTpSync"
Cohesion: 0.15
Nodes (4): JRMCorePTpSync, JRMCorePTpSyncHandler, IMessage, ByteBuf

### Community 74 - "Harness"
Cohesion: 0.12
Nodes (6): Harness, TestRunner, TpLogicTest, TpNbtTest, TpUtilTest, NBTTagString

### Community 75 - "ReadResult"
Cohesion: 0.08
Nodes (12): TpNbt, ReadResult, Status, ABSENT, INT_KEY_LONG, INT_LEGACY, INVALID_TYPE, LONG (+4 more)

### Community 82 - "io"
Cohesion: 0.12
Nodes (4): AuditCurTp, BuildMinimalHierarchy, FindField, TestHierarchy

### Community 86 - "nbt_dump.py"
Cohesion: 0.17
Nodes (22): f4(), f8(), i1(), i2(), i4(), i8(), payload(), s() (+14 more)

### Community 88 - "improve_description.py"
Cohesion: 0.20
Nodes (4): _call_claude(), improve_description(), main(), parse_skill_md()

### Community 99 - "PatchBig"
Cohesion: 0.09
Nodes (7): SafeClassWriter, FrameCheck, ClassWriter, PatchBig, PatchBig, SafeClassWriter, SafeClassWriter

### Community 108 - "NBTTagCompound"
Cohesion: 0.05
Nodes (12): JRMCoreH, Entity, NBTBase, NBTTagCompound, Entity, EntityPlayer, NBTBase, NBTTagCompound (+4 more)

## Knowledge Gaps
- **21 isolated node(s):** `OK`, `NEGATIVE_VALUE`, `NEGATIVE_AMOUNT`, `INSUFFICIENT`, `OVERFLOW` (+16 more)
  These have ≤1 connection - possible missing edges. (Counts symbols only; 404 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **77 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `NBTTagCompound` connect `NBTTagCompound` to `classreader`, `TpUtil`, `JRMCoreH`, `ReadResult`, `McTag`, `EntityPlayer`, `NBTTagCompound`, `TpUtil`, `FakeTag`, `JRMCore/TpUtil.java`?**
  _High betweenness centrality (0.111) - this node is a cross-community bridge._
- **What connects `OK`, `NEGATIVE_VALUE`, `NEGATIVE_AMOUNT` to the rest of the system?**
  _21 weakly-connected nodes found - possible missing edges._
- **Should `classreader` be split into smaller, more focused modules?**
  _Cohesion score 0.06569343065693431 - nodes in this community are weakly interconnected._
- **Why does `TpTagView` connect `ReadResult` to `classreader`, `Harness`, `FakeTag`, `NBTTagCompound`?**
  _High betweenness centrality (0.061) - this node is a cross-community bridge._
- **Should `validate-coverage-ledger.cjs` be split into smaller, more focused modules?**
  _Cohesion score 0.06354642313546423 - nodes in this community are weakly interconnected._
- **Why does `TpPatch` connect `TpPatch` to `classreader`?**
  _High betweenness centrality (0.060) - this node is a cross-community bridge._
- **Should `validate-findings.cjs` be split into smaller, more focused modules?**
  _Cohesion score 0.05789235639981909 - nodes in this community are weakly interconnected._