# Graph Report - NanatsuCore  (2026-11-24)

## Corpus Check
- 280 files · ~15,932,667 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 7949 file(s) not represented in the graph (top: .vertex 6384, .gz 317, .cfg 277)

## Summary
- 2030 nodes · 5166 edges · 122 communities (42 shown, 80 thin omitted)
- Extraction: 97% EXTRACTED · 3% INFERRED · 0% AMBIGUOUS · INFERRED: 157 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `10b7a05a`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- org.objectweb.asm.tree.AbstractInsnNode
- validate-coverage-ledger.cjs
- validate-findings.cjs
- evaluation.py
- org.objectweb.asm.tree.MethodNode
- TpPatch
- TpPatch
- generate_review.py
- PatchBig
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
- TpAccess.java
- aggregate_benchmark.py
- asm
- cli.json
- AUDITORIA_DBC/VerifyClasses.java
- TpPatch
- FakeTag
- VerifyJar
- org.objectweb.asm.tree.AbstractInsnNode
- instalar.ps1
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
- InspectPStats2
- validate-findings.test.cjs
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
- NBTTagCompound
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
- collectUnitErrors
- org.objectweb.asm.tree.ClassNode
- validate-coverage-ledger.test.cjs
- FakeTag
- tree
- util
- NBTTagCompound
- TpUtil
- .checkFieldInsn
- nbt_dump.py
- TpClientState
- improve_description.py
- RemapToSrg
- preflightJsonText
- JRMCore/TpUtil.java
- Sites
- MakeSrgJar
- Member
- PatchJRMCoreEH
- VerifyJar
- TpNbt
- artifacts/InspectTpSites.java
- .tryCompute
- HierarchyClassWriter
- DumpM
- HierarchyClassWriter
- VerifyBytecode
- TpShapes
- NBTTagLong
- ScanSites
- EntityPlayer
- TpReport
- Sites
- AuditCurTp.java
- TestRunner
- DebugMethodFull
- FindField.java
- AuditPatched
- JarHierarchy
- .deleteDir
- build.sh

## God Nodes (most connected - your core abstractions)
1. `NBTTagCompound` - 80 edges
2. `TpPatch` - 66 edges
3. `TpPatch` - 66 edges
4. `TpPatcher` - 65 edges
5. `EntityPlayer` - 61 edges
6. `TpPatch` - 44 edges
7. `VerifyJar` - 44 edges
8. `TpUtil` - 36 edges
9. `NBTTagCompound` - 34 edges
10. `TpAccess` - 30 edges

## Surprising Connections (you probably didn't know these)
- `HierarchyClassWriter` --inherits--> `ClassWriter`  [EXTRACTED]
  tools/TpPatch.java → AUDITORIA_DBC/FrameCheck.java
- `Entity` --references--> `NBTTagCompound`  [EXTRACTED]
  BIGTP_REBUILD/src/stubs/java/net/minecraft/entity/Entity.java → AUDITORIA_DBC/bigtp/stubs/net/minecraft/nbt/NBTTagCompound.java
- `test_database_initializes_all_tables()` --uses--> `Database`  [INFERRED]
  tests/test_database.py → src/db/database.py
- `SafeClassWriter` --inherits--> `ClassWriter`  [EXTRACTED]
  artifacts/PatchBig.java → AUDITORIA_DBC/FrameCheck.java
- `EntityPlayer` --inherits--> `Entity`  [EXTRACTED]
  BIGTP_REBUILD/src/stubs/java/net/minecraft/entity/player/EntityPlayer.java → AUDITORIA_DBC/bigtp/stubs/net/minecraft/entity/Entity.java

## Import Cycles
- None detected.

## Communities (122 total, 80 thin omitted)

### Community 0 - "org.objectweb.asm.tree.AbstractInsnNode"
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

### Community 9 - "run_loop.py"
Cohesion: 0.16
Nodes (5): generate_html(), main(), main(), run_loop(), split_eval_set()

### Community 10 - "PatchBig"
Cohesion: 0.09
Nodes (7): SafeClassWriter, FrameCheck, ClassWriter, PatchBig, PatchBig, SafeClassWriter, SafeClassWriter

### Community 12 - "task.py"
Cohesion: 0.18
Nodes (3): Task, TaskModel, TaskStatus

### Community 15 - "run_eval.py"
Cohesion: 0.15
Nodes (6): libs(), _kill_port(), find_project_root(), main(), run_eval(), run_single_query()

### Community 16 - "package_skill.py"
Cohesion: 0.20
Nodes (4): main(), package_skill(), should_exclude(), validate_skill()

### Community 19 - "TpAccess.java"
Cohesion: 0.09
Nodes (4): JRMCoreH, AttributeCost, JRMCoreH, JRMCoreH

### Community 20 - "aggregate_benchmark.py"
Cohesion: 0.20
Nodes (6): aggregate_results(), calculate_stats(), generate_benchmark(), generate_markdown(), load_run_results(), main()

### Community 22 - "cli.json"
Cohesion: 0.18
Nodes (10): animations, diffs, wrap, $schema, session, scrollbar, sidebar, thinking (+2 more)

### Community 24 - "TpPatch"
Cohesion: 0.08
Nodes (6): AdapterExec, Config, RetargetAdapter, Site, SkipAdapter, TpPatch

### Community 25 - "FakeTag"
Cohesion: 0.10
Nodes (4): Tag, TpStore, FakeTag, TpStoreTests

### Community 34 - "interface"
Cohesion: 0.33
Nodes (5): interface, display_name, short_description, policy, allow_implicit_invocation

### Community 35 - "interface"
Cohesion: 0.33
Nodes (5): interface, display_name, short_description, policy, allow_implicit_invocation

### Community 43 - "validate-findings.test.cjs"
Cohesion: 0.12
Nodes (14): assert, confirmed(), evidence(), fs, needsValidation(), os, path, producerShapedFindings() (+6 more)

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

### Community 63 - "NBTTagCompound"
Cohesion: 0.07
Nodes (9): Entity, NBTBase, Entity, EntityPlayer, NBTBase, NBTTagCompound, Entity, EntityPlayer (+1 more)

### Community 64 - "SiteRewriter"
Cohesion: 0.11
Nodes (12): Semantica, READ, STATE_LOCAL_READ, STATE_LOCAL_WRITE, STATE_NETWORK_READ, UNKNOWN, WRITE_ABS, WRITE_COMPLEX (+4 more)

### Community 65 - "TpPatcher"
Cohesion: 0.15
Nodes (3): RoundTrip, ClassWriter, TpPatcher

### Community 66 - "Result"
Cohesion: 0.12
Nodes (9): Result, Status, INSUFFICIENT, NEGATIVE_AMOUNT, NEGATIVE_VALUE, OK, OVERFLOW, TpLogic (+1 more)

### Community 70 - "InjectedCallVerifier"
Cohesion: 0.18
Nodes (3): InjectedCall, InjectedCallVerifier, TargetMethod

### Community 72 - "JRMCorePTpSync"
Cohesion: 0.15
Nodes (4): JRMCorePTpSync, JRMCorePTpSyncHandler, IMessage, ByteBuf

### Community 74 - "Harness"
Cohesion: 0.13
Nodes (5): Harness, TestRunner, TpLogicTest, TpUtilTest, NBTTagString

### Community 75 - "ReadResult"
Cohesion: 0.10
Nodes (12): ReadResult, Status, ABSENT, INT_KEY_LONG, INT_LEGACY, INVALID_TYPE, LONG, LONG_KEY_INT (+4 more)

### Community 77 - "collectUnitErrors"
Cohesion: 0.25
Nodes (20): canonicalCoverageId(), collectUnitErrors(), encodeCanonicalRef(), escapeUnsafeDiagnosticCharacters(), isCanonicalRef(), isObject(), isOwnedArtifactPath(), isSafeAgentId() (+12 more)

### Community 79 - "validate-coverage-ledger.test.cjs"
Cohesion: 0.12
Nodes (12): LIMITS, archivedAttempt(), assert, fs, localCheck(), os, path, sourceCheck() (+4 more)

### Community 81 - "tree"
Cohesion: 0.15
Nodes (5): FindStats2Refs, InspectChain, FindStats2Refs, InspectChain, ExtractMethod

### Community 83 - "NBTTagCompound"
Cohesion: 0.09
Nodes (3): NBTTagCompound, McTag, TpUtil

### Community 86 - "nbt_dump.py"
Cohesion: 0.33
Nodes (11): f4(), f8(), find(), i1(), i2(), i4(), i8(), payload() (+3 more)

### Community 88 - "improve_description.py"
Cohesion: 0.20
Nodes (4): _call_claude(), improve_description(), main(), parse_skill_md()

### Community 90 - "preflightJsonText"
Cohesion: 0.40
Nodes (11): JsonStructureError, preflightJsonText(), beginContainer(), beginString(), beginValue(), closeContainer(), countValue(), currentContainer() (+3 more)

### Community 108 - "EntityPlayer"
Cohesion: 0.17
Nodes (3): EntityPlayer, TpAccess, TpAccessTests

## Knowledge Gaps
- **21 isolated node(s):** `OK`, `NEGATIVE_VALUE`, `NEGATIVE_AMOUNT`, `INSUFFICIENT`, `OVERFLOW` (+16 more)
  These have ≤1 connection - possible missing edges. (Counts symbols only; 404 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **80 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `NBTTagCompound` connect `NBTTagCompound` to `org.objectweb.asm.tree.AbstractInsnNode`, `TpNbt`, `Result`, `TpUtil`, `ReadResult`, `EntityPlayer`, `TpAccess.java`, `TpUtil`, `FakeTag`, `JRMCore/TpUtil.java`, `NBTTagCompound`?**
  _High betweenness centrality (0.113) - this node is a cross-community bridge._
- **What connects `OK`, `NEGATIVE_VALUE`, `NEGATIVE_AMOUNT` to the rest of the system?**
  _21 weakly-connected nodes found - possible missing edges._
- **Should `org.objectweb.asm.tree.AbstractInsnNode` be split into smaller, more focused modules?**
  _Cohesion score 0.07069876688197299 - nodes in this community are weakly interconnected._
- **Why does `TpPatch` connect `TpPatch` to `org.objectweb.asm.tree.AbstractInsnNode`?**
  _High betweenness centrality (0.068) - this node is a cross-community bridge._
- **Should `validate-coverage-ledger.cjs` be split into smaller, more focused modules?**
  _Cohesion score 0.12318840579710146 - nodes in this community are weakly interconnected._
- **Why does `TpPatch` connect `TpPatch` to `asm`?**
  _High betweenness centrality (0.055) - this node is a cross-community bridge._
- **Should `validate-findings.cjs` be split into smaller, more focused modules?**
  _Cohesion score 0.09513742071881606 - nodes in this community are weakly interconnected._