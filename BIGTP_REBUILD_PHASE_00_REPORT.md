# BigTP — Fase 0: Congelamento e inventário das duas bases (READ-ONLY)

**Fase autorizada:** Fase 0 — Congelamento e inventário das duas bases (READ-ONLY)  
**Data/hora da inspeção:** 2026-11-18 (horário local da máquina, conforme timestamps de coleta)  
**Estado dos caminhos citados:** instantâneo de 2026-11-18. JARs `*-patched.jar`, `*-bigtp-1.1.2.jar` e as cópias do NPCDBC com prefixo `aaa_` aqui listados foram depois substituídos pelos `*-bigtp-rebuild.jar` ou removidos (as cópias com prefixo `aaa_` saíram em 2026-12-03). Para os JARs atuais, ver `BIGTP_RELEASE_READINESS_REPORT.md`.

**Escopo executado:** somente leitura, inventário, cálculo/consulta de hashes e metadados, inspeção de manifests/entradas ZIP e leitura de artefatos existentes. **Nenhum** JAR, script, configuração, mundo, código-fonte, instalação ou ambiente de teste foi modificado, movido, renomeado, apagado, patcheado, compilado, instalado ou executado como jogo/servidor.

---

## 1. Branch, commit, working tree e ambiente

| Item | Valor | Evidência / observação |
|---|---|---|
| Diretório de trabalho | `C:\Users\Fernando\Desktop\NanatsuCore` | workspace inspecionado |
| Repositório git | sim | `git rev-parse`/`git status` |
| Branch | `master` | `git rev-parse --abbrev-ref HEAD` |
| HEAD | `10b7a05a1f24a72db19e855aec0a4c9c5dd6b8f0` | `git rev-parse HEAD` |
| Commit | `chore: snapshot completo (BigTP 1.1.2, auditoria, ajustes NPCDBC mixins e estado de teste)` | `git log -1 --oneline --decorate` |
| Remote | `origin https://github.com/VulgoFerd/NanatsuCore.git` (fetch/push) | `git remote -v` |
| Working tree (raiz) | **1 arquivo não rastreado:** `?? BIGTP_REIMPLEMENTACAO_INDEPENDENTE_PLANO_MESTRE.md` (pré-existente ao início desta fase, preservado) | `git status --short` |
| `AUDITORIA_DBC/` | sem `.git` próprio; não há alterações rastreadas sob `AUDITORIA_DBC/bigtp` reportadas pelo git da raiz além do contexto do repo | inspeção `AUDITORIA_DBC/.git` ausente; `git status --short -- 'AUDITORIA_DBC/bigtp'` vazio |
| Submódulos | nenhum listado | `git submodule status` |
| Java (runtime no PATH) | `java version "1.8.0_503"` (Java HotSpot 64-Bit Server VM, build 25.503-b01) | `java -version`, `where java` |
| JDKs/Javac detectados | `javac` em `C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot\bin\javac.exe`; `java` também presente em Adoptium JDK 17.0.20.101 (além do Java 8 no java8path) | `where java/javac` |
| Gradle | não encontrado no PATH | `where gradle` |
| `BIGTP_REBUILD_PHASE_00_REPORT.md` (antes) | **inexistente** | busca/listagem |
| `BIGTP_PLANO_MESTRE_E_PROTOCOLO_DE_IA.md` (antigo) | **não encontrado** no repositório | busca recursiva por nome; plano anterior não localizado como arquivo presente |
| `AUDITORIA_DBC/bigtp-rebuild/` | **não existe** | `Test-Path` / busca por diretório |

**Matriz-alvo congelada (referência do plano):** MC 1.7.10 / Forge 10.13.4.1614 / Java 8; JRMCore 1.3.51; Dragon Block C 1.4.85; NPCDBC 1.2.1 hotfix1; CustomNPCs/CustomNPC+ a identificar. Evidências de ambiente observadas: Forge Mod Loader 7.99.40.1614 para MC 1.7.10 e Java 1.8.0_503 em `AUDITORIA_DBC/BigTP_Test_Server/logs/fml-server-latest.log` (linhas iniciais); servidor de teste dedicado presente em `AUDITORIA_DBC/BigTP_Test_Server/`.

---

## 2. Áreas e preservação (estado observado)

| Área lógica | Estado observado | Ação desta fase |
|---|---|---|
| **Referência funcional (BigTP atual)** | Presente em `AUDITORIA_DBC/bigtp/` (dist 1.1.1/1.1.2, tools, src, stubs, build, logs, audit, scripts), artefatos em `AUDITORIA_DBC/BigTP_Test_Server/mods/`, cópias em `nntdarkmp_testD/mods` (1.1.2) e `_backup_1.1.1/`, raízes `artifacts/`, `mixins.npcdbc*.json`, etc. | **Preservada; nenhuma alteração.** |
| **Candidatos a base original** | Presentes em `AUDITORIA_DBC/` (raiz), `artifacts/`, `nntdarkmp_copy/mods/`, `nntdarkmp_testD/mods_backup/`, `nntdarkmp_copy/mods_backup_tp_20261103/` (inventariados abaixo) | **Não modificados; procedência/autenticidade não confirmada por fonte oficial nesta inspeção.** |
| **Nova implementação (`bigtp-rebuild`)** | Ausente | **Não criada.** Nenhum design/código/teste/ferramenta nova produzido. |

Nenhum arquivo de mundo/configuração/instalação foi aberto para escrita; nenhum cliente/servidor/jogo foi iniciado; nenhum build/patch/instalação executado.

---

## 3. Candidatos a JARs originais (entrada potencial para reimplementação futura) — inventário e hashes

> **Regra aplicada:** nenhum JAR foi presumido original pelo nome. **Autenticidade por hash oficial/confiável externo: NÃO VERIFICADA** nesta fase (não há referência oficial independente consultada/comprovada no repositório para estes hashes). Classificação usada: **provável original/cópia candidata** quando metadados/estrutura condizem com distribuição base conhecida e nome/versão/tamanho são coerentes; **origem não verificada** permanece aplicável a todos quanto à prova formal de origem. JARs com indicativo de modificação (manifest BigTP, sufixos de patch/bigtp/bignum/tp-long/maxTP, mixins/configs de experimento) **não** devem ser usados como base limpa.

| Componente alvo | Caminho | Tamanho (bytes) | Última modificação | SHA-256 | mcmod.info / modid (observado) | Manifest (resumo) | Origem/proveniência declarada no repositório | Classificação |
|---|---:|---:|---|---|---|---|---|---|
| JRMCore 1.3.51 | `AUDITORIA_DBC/JRMCore-v1.3.51-original.jar` | 2.560.555 | 2024-03-13 22:52:21 | `0614265D665B6E60456D460255C1488377CAD1200AD6BD9444128D835FC28946` | **ausente** (`mcmod.info` não encontrado na raiz do JAR; entradas observadas incluem `assets/jinryuumodscore/...`, classes JinRyuu) | `Manifest-Version 1.0`; `Created-By: 1.8.0_221 (Oracle Corporation)` | Arquivo nomeado “-original” em `AUDITORIA_DBC/`; cópia idêntica em `artifacts/JRMCore-v1.3.51-original.jar` | **Candidato provável a original (não verificado por fonte oficial). NÃO USAR para build até verificação formal de autenticidade conforme Fase 0/critério do plano.** |
| JRMCore 1.3.51 | `artifacts/JRMCore-v1.3.51-original.jar` | 2.560.555 | 2024-03-13 22:52:21 | `0614265D665B6E60456D460255C1488377CAD1200AD6BD9444128D835FC28946` | ausente (mesmo artefato por hash) | igual | Cópia em `artifacts/` | **Candidato provável (idêntico ao acima) — origem não verificada formalmente.** |
| Dragon Block C 1.4.85 | `AUDITORIA_DBC/DragonBlockC-v1.4.85.jar` | 15.187.123 | 2024-03-13 22:52:22 | `BE8C849AB107B1126018BC5B0D0D254D751129F70F3349261F1469F0C220DC9D` | **ausente** (nenhuma entrada `*mcmod*` localizada) | `Manifest-Version 1.0`; `Created-By: 1.8.0_221 (Oracle Corporation)` | Arquivo em `AUDITORIA_DBC/` (sem sufixo de patch no nome); cópias idênticas em `nntdarkmp_copy/mods/DragonBlockC-v1.4.85.jar` e `nntdarkmp_testD/mods_backup/DragonBlockC-v1.4.85.jar` | **Candidato provável a original (não verificado por fonte oficial).** Metadado modid não extraído via `mcmod.info`. |
| NPCDBC 1.2.1 hotfix1 | `AUDITORIA_DBC/npcdbc-1.2.1-hotfix1.jar` | 5.143.019 | 2026-11-17 16:14:57 | `1711C81FB2258EB9A66E3301AB46F85C90F2248CC2733B1ED5103CADFDB5A60E` | `mcmod.info`: `modid=npcdbc`, nome `CustomNPC+ DBC Addon`, `version=1.2.1-hotfix1`, `mcversion=1.7.10`, autores Kam/Goatee/Hussar/Vidal | `MixinConfigs: mixins.npcdbc.json`; `FMLCorePluginContainsFMLMod: true`; `FMLAT: npcdbc_at.cfg ... customnpcs_at.cfg`; `TweakClass: org.spongepowered.asm.launch.MixinTweaker`; `ForceLoadAsMod: true` | Arquivo em `AUDITORIA_DBC/` | **Candidato provável à distribuição base de NPCDBC 1.2.1-hotfix1 conforme metadados internos; origem não verificada por fonte oficial.** Contém infraestrutura Mixin/AT esperada do addon (não é “JAR sem hooks”). |

**Comparações de cópias (hash):** `AUDITORIA_DBC/JRMCore-v1.3.51-original.jar` == `artifacts/JRMCore-v1.3.51-original.jar` (**igual**). `AUDITORIA_DBC/DragonBlockC-v1.4.85.jar` == `nntdarkmp_copy/mods/DragonBlockC-v1.4.85.jar` == `nntdarkmp_testD/mods_backup/DragonBlockC-v1.4.85.jar` (**iguais**). `AUDITORIA_DBC/npcdbc-1.2.1-hotfix1.jar` **diferente** de `nntdarkmp_copy/mods/npcdbc-1.2.1-hotfix1.jar` e de `nntdarkmp_copy/mods_backup_tp_20261103/npcdbc-1.2.1-hotfix1.jar` (ver tabela de outras cópias). `nntdarkmp_copy/mods/JRMCore-v1.3.51.jar` **diferente** do candidato `-original` de `AUDITORIA_DBC`.

### 3.1 Outras cópias relacionadas aos mods-alvo em ambientes/artefatos (procedência não confirmada como “original limpa”)

| Caminho | Tamanho | Modificação | SHA-256 | Observação (evidência) | Classificação |
|---|---:|---:|---|---|---|
| `nntdarkmp_copy/mods/JRMCore-v1.3.51.jar` | 2.564.327 | 2026-11-03 22:43:40 | `8699548FE9D5ED59E3B01634262F6E9B9922A9AA1C8EB4BD2FD8FA29E90D05B3` | Manifest `Created-By 1.8.0_221`, sem `mcmod.info`; hash **diferente** do candidato original `0614...` | **Modificado ou variante — procedência não verificada; não tratar como original limpo.** |
| `nntdarkmp_copy/mods_backup_tp_20261103/JRMCore-v1.3.51.jar` | 2.562.684 | 2026-11-03 01:33:57 | `602868F43D65B1FC2A1E6F414F93992041303D15060A2A0902E6892AB21BA900` | Backup nomeado por data; hash diferente do candidato original | **Modificado/variante — procedência não verificada.** |
| `artifacts/npcdbc-1.2.1-hotfix1-tp-long.jar` | 5.144.577 | 2026-11-03 14:51:28 | `94E45FA992C560A65C16FDA32EFFE8782751C9EEB1A4690BE539A3B47AF66D95` | Nome indica experimento TP-long; `mcmod.info`/mixins presentes (npcdbc 1.2.1-hotfix1) | **Modificado (experimental) — procedência não original.** |
| `artifacts/JRMCore-v1.3.51-bignum.jar` | 2.563.004 | 2026-11-07 17:33:35 | `A61FE7C27833B7F9B593EF1D6456EC584467E60395BF2140016E9AA5906A985B` | Nome indica bignum | **Modificado/variante — procedência não verificada como original.** |
| `nntdarkmp_testD/mods_backup/JRMCore-v1.3.51-bignum.jar` | 2.562.554 | 2026-10-31 20:26:10 | `E83CF701F608BB10D3C9CA6AB4A1F4D085D9F005F62D61EC0860E641D1E14DA3` | Variante bignum (hash diferente do artifact acima) | **Modificado/variante.** |
| `nntdarkmp_copy/mods/npcdbc-1.2.1-hotfix1.jar` | 5.144.606 | 2026-11-03 15:00:33 | `EBE951FA3231B694EBD370A8059806847D403D6AEDA59E919A62053CD584FAFE` | mcmod/mixins/manifest similares ao base; hash **diferente** de `AUDITORIA_DBC/npcdbc-1.2.1-hotfix1.jar` (`1711...`) | **Variante/modificado em relação ao candidato em `AUDITORIA_DBC/` — procedência não verificada.** |
| `nntdarkmp_copy/mods_backup_tp_20261103/npcdbc-1.2.1-hotfix1.jar` | 5.142.917 | 2026-10-31 21:57:57 | `2584F4A4B46BD2B03E37F17BDC91B913AFBAD9221AFD3B7327D19C0C7095AA36` | Backup TP; hash diferente | **Modificado/variante — procedência não verificada.** |
| `artifacts/JRMCore-v1.3.51-*-tp-long*.jar`, `maxTP*`, `6class*` etc. | (vários) | 2026-10..11 | (hashes coletados em `artifacts/`) | Nomes explicitamente experimentais/patch | **Modificados/experimentais — não originais.** |
| `JRMCore-v1.3.51-bignum.jar` (raiz do repo) | 2.563.004 | 2026-11-02 11:20:28 | `A61FE7C27833B7F9B593EF1D6456EC584467E60395BF2140016E9AA5906A985B` | Fora de `AUDITORIA_DBC/bigtp/`; mesmo hash que `artifacts/JRMCore-v1.3.51-bignum.jar` | **Modificado/variante — não original.** |

---

## 4. Referência funcional atual (BigTP) — artefatos e evidências

### 4.1 Distribuições em `AUDITORIA_DBC/bigtp/dist/`

| Versão/dir | Conteúdo relevante | Evidências (hash/tamanho/data) | Observações |
|---|---|---|---|
| `dist/1.1.2/` | `jars/`: `JRMCore-patched.jar`, `DBC-patched.jar`, `NPCDBC-patched.jar`, `MANIFEST.txt`, `SHA256SUMS.txt` (a cópia duplicada do NPCDBC com prefixo `aaa_`, então presente, foi removida em 2026-12-03); `RELEASE.txt`, `MANIFEST.txt`, `SHA256SUMS.txt` (raiz 1.1.2) | JARs 1.1.2: `CE28E2311632D5D35FBBA10317C17B08505119760E5E73BFB3038C006F58D677` (JRMCore, 2.577.021), `FC4604527B49DA17C0C43003B3028A2DD4B9FF89E209AE1673DD1AC63C6AA7DB` (DBC, 15.237.004), `ADD22C86BEFB35A0AF4C821E26248E6AC66531391C82A0CEB0BAF5824F08303F` (NPCDBC, 5.129.632; havia uma cópia idêntica com prefixo `aaa_`, removida em 2026-12-03). `SHA256SUMS.txt` em `jars/` lista esses hashes (coerente). | **Referência funcional mais recente identificada nesta árvore (1.1.2).** Manifest dos JARs BigTP indica `Created-By: BigTP 1.1.1 Patcher`, `Build-Date 2026-11-17 23:56:* -0300`, `Specification/Implementation-Version 1.1.1` (metadado de versão no manifest difere do rótulo do diretório 1.1.2 — **divergência a registrar, sem correção**). |
| `dist/1.1.1/` | `jars/`: `JRMCore-patched.jar`, `DBC-patched.jar`, `NPCDBC-patched.jar`, `MANIFEST.txt`, `SHA256SUMS.txt`, `_verify-classpath.txt` | `C6D4B895C06AB1A34D3E7DDE9CAE36E914EC95A13F3DAE91A2A898FF18CFCDEE` (JRMCore), `1FF522F43D464F2D0D8E12A39F15D316F0DBD2D1A2A1440AFD6D66A7FE9ADFEF` (DBC), `C553F531D12881BF12B90132381006480FED120B331EFAB6649B6371BD7B9C6D` (NPCDBC). `SHA256SUMS.txt` interno do diretório difere dos hashes calculados atuais para os três JARs (arquivo contém outros valores) — **divergência factual observada.** | Versão anterior preservada. |
| `dist/1.0.7-candidate/` | `jars/SHA256SUMS.txt` | presente | Conteúdo não revalidado integralmente aqui além da presença. |
| `dist/_audit/`, `dist/_check/` | artefatos de auditoria/verificação | presentes | Inventário por listagem; não alterados. |

### 4.2 Paridade entre artefatos 1.1.2 e ambientes de teste (hash)

| Comparação | Resultado |
|---|---|
| `dist/1.1.2` JRMCore/DBC/NPCDBC vs `AUDITORIA_DBC/BigTP_Test_Server/mods/` **como estava em 2026-11-18** (JRMCore-patched, DragonBlockC-v1.4.85-patched e NPCDBC com prefixo `aaa_`) | **Idênticos (hash igual)** naquela data; esses nomes foram depois substituídos pelos `*-bigtp-rebuild.jar`. |
| `dist/1.1.2` JRMCore/DBC/NPCDBC vs `nntdarkmp_testD/mods/` (nomes `*-bigtp-1.1.2.jar`) | **Diferentes (hash diferente).** `nntdarkmp_testD` contém outra build rotulada 1.1.2 (manifest observado em JRMCore 1.1.2 testD: `Build-Date 2026-11-13 02:22:28 -0300`, versão 1.1.1). |
| `nntdarkmp_testD/mods/_backup_1.1.1/` vs hashes listados em `dist/1.1.1/jars/SHA256SUMS.txt` | **Coincidem com os valores do arquivo `SHA256SUMS.txt` de 1.1.1** (ex.: `CD7138BB...`, `6860AB89...`, `16D8A750...`), mas **diferem** dos JARs atualmente presentes em `dist/1.1.1/jars/` — indica múltiplos estados/artefatos rotulados 1.1.1 no histórico. |

### 4.3 Ferramentas, fontes, scripts, stubs, classes, relatórios e logs (inventário factual)

| Categoria | Localização | Conteúdo observado (amostra/resumo) |
|---|---|---|
| Patcher/transformação (referência) | `AUDITORIA_DBC/bigtp/tools/` | `TpPatch.java` (86.487 bytes, 2026-11-17), `.class` de `TpPatch` presentes (2026-11-12), `FullTpAudit.java`, `VerifyJar.java`, `SiteRewriter.java`, `InjectedCallVerifier.java`, utilitários de remap/inspeção/diagnóstico, `Hierarchy*`, etc.; `tools/lib/` com ASM 9.7.1 (`asm`, `asm-analysis`, `asm-commons`, `asm-tree`, `asm-util`). |
| Código-fonte injetado/auxiliar (referência) | `AUDITORIA_DBC/bigtp/src/main/java/JinRyuu/JRMCore/` | `TpUtil.java`, `TpLogic.java`, `TpNbt.java`, `TpNbtCore.java`, `TpClientState.java`, `TpNetwork.java`, `TpTagView.java`, `p/JRMCorePTpSync.java`, `p/JRMCorePTpSyncHandler.java` (datas/hashes inventariados). |
| Stubs | `AUDITORIA_DBC/bigtp/stubs/` | Stubs MC/Forge/Netty/JRM (`JRMCoreH.java`, `PD.java`, NBT/Entity/ByteBuf/IMessage etc.). |
| Classes compiladas/build | `AUDITORIA_DBC/bigtp/build/prod-classes/`, `build/classes*`, `build/stub-classes`, `build/test-classes`, `build/checks*`, `build/_desc`, `build/_jrmch`, `temp-verify*` | Múltiplas cópias/estágios de classes (`TpUtil`, `TpLogic`, `JRMCoreH`, pacotes de sync, testes) e diretórios temporários de verificação. |
| Scripts de build/execução | `AUDITORIA_DBC/bigtp/*.bat` | `compile_fulltp.bat`, `compile_packet_test.bat`, `compile_stubs.bat`, `compile_tppatch.bat`, `compile_verifier.bat`, `run_fulltp.bat`, `run_InjectedCallVerifier.bat`, `run_TpPatch*.bat` etc. |
| Dados de mapeamento/deobf | `AUDITORIA_DBC/bigtp/deobfuscation_data-1.7.10.lzma`, `fml.srg` | Presentes. |
| Auditoria/relatórios | `AUDITORIA_DBC/bigtp/build/fulltp-audit.csv` (112.296 bytes, 2026-11-12 23:33:53, 414 linhas de dados conforme inspeção prévia; cabeçalho+amostra coletados), `AUDITORIA_DBC/bigtp/build/logs/verify-*.log`, `AUDITORIA_DBC/bigtp/AUDIT_REPORT.md`, `README.md`, `SHA256SUMS.txt` (raiz bigtp) | Logs de verificação e relatórios preservados; não reexecutados. |
| Relatórios/documentos em `AUDITORIA_DBC/` (raiz) | `AUDITORIA_COMPLETA.md`, `AUDITORIA_PRE_IMPLEMENTACAO_1.0.6.md`, `AUDIT_REPORT.md`, `BYTECODE_VALIDATION_1.0.2.md`, `CHANGELOG.md`, `GPT_CONTEXT_PACKAGE.md`, `PLANO_*.md`, `RELATORIO_*.md`, etc. + diversos `.java`/`.bat` soltos | Inventário por listagem; conteúdo não alterado. |
| Mixins/refmap NPCDBC (raiz do repo) | `mixins.npcdbc.json`, `mixins.npcdbc.late.json`, `mixins.npcdbc.refmap.json` | Presentes e com hashes/timestamps registrados; modificações históricas possíveis em relação a estados anteriores **não inferidas** além dos metadados atuais. |

---

## 5. Ambientes de teste e instalações — estado observado

| Ambiente | Mods-alvo (JRMCore/DBC/NPCDBC/CustomNPCs) | Outros componentes notáveis | Duplicidades / observações | Logs/evidências |
|---|---|---|---|---|
| `AUDITORIA_DBC/BigTP_Test_Server/mods/` | `JRMCore-v1.3.51-patched.jar` (2577021, hash `CE28...` = dist 1.1.2), `DragonBlockC-v1.4.85-patched.jar` (15237004, `FC46...` = dist 1.1.2), a cópia do NPCDBC com prefixo `aaa_` (5129632, `ADD2...` = dist 1.1.2, removida em 2026-12-03), `CustomNPCs-1.11.1.jar` (23639526, `C661...`) | `scala-compiler-2.11.1.jar`, `scala-library-2.11.1.jar`, `scala-reflect-2.11.1.jar` | **1 JAR por mod-alvo observado** (NPCDBC presente com prefixo `aaa_`, removido em 2026-12-03). Sem duplicidade de arquivo para JRMCore/DBC/NPCDBC/CustomNPCs. | `logs/fml-server-latest.log` mostra Forge 7.99.40.1614 MC 1.7.10, Java 1.8.0_503; histórico de logs com erros Scala/CustomNPCs em contexto conhecido (bloqueio reportado). Mundo `world/` existe (não inspecionado em conteúdo). |
| `nntdarkmp_testD/mods/` | `JRMCore-v1.3.51-bigtp-1.1.2.jar`, `DragonBlockC-v1.4.85-bigtp-1.1.2.jar`, `NPCDBC-v1.2.1-hotfix1-bigtp-1.1.2.jar`, `CustomNPCs-1.11.1.jar` | Muitos outros mods; `mods/1.7.10/CodeChickenLib-1.7.10-1.1.3.140-universal.jar`; UniMixins etc. | Contagem por nome: **DBC=2 entradas** (`DragonBlockC-...` e `NPCDBC-...`) por heurística textual; **modids reais distintos esperados (Dragon Block C vs npcdbc)** — não confirmar duplicidade de mod ID sem inspeção de todos os `mcmod.info`. JRMCore=1, CustomNPCs=1. | `logs/latest.log`, `CustomNPCs-latest.log` presentes (últimos 2026-11-18). Saves em `saves/NEI` (diretório). |
| `nntdarkmp_testD/mods_backup/` | `DragonBlockC-v1.4.85.jar` (hash igual ao candidato `AUDITORIA_DBC/DragonBlockC-v1.4.85.jar`), `JRMCore-v1.3.51-bignum.jar` (variante), `nntdark-CustomNPC-Plus-1.11.1.jar` | conjunto amplo de mods de backup | Mistura de base aparente e variantes; **não é conjunto “somente originais limpos”**. | — |
| `nntdarkmp_testD/mods/_backup_1.1.1/` | JRMCore/DBC/NPCDBC bigtp 1.1.1 (hashes `CD71.../6860.../16D8...`) | — | Backup de build 1.1.1 (diferente dos JARs atuais em `dist/1.1.1`). | — |
| `nntdarkmp_copy/mods/` | `JRMCore-v1.3.51.jar` (hash diferente do candidato original), `DragonBlockC-v1.4.85.jar` (igual ao candidato), `npcdbc-1.2.1-hotfix1.jar` (hash diferente do candidato `AUDITORIA_DBC`), `nntdark-CustomNPC-Plus-1.11.1.jar` | conjunto amplo de mods | **Risco de ambiguidade:** JRMCore/NPCDBC aqui não coincidem com candidatos em `AUDITORIA_DBC/` por hash. DBC=2 por nome (DragonBlockC + npcdbc). | — |
| `nntdarkmp_copy/mods_backup_tp_20261103/` | `JRMCore-v1.3.51.jar`, `npcdbc-1.2.1-hotfix1.jar` | — | Hashes diferentes dos candidatos em `AUDITORIA_DBC/`; backup datado. | — |

**CustomNPCs/CustomNPC+:** `mcmod.info` inspecionado em `AUDITORIA_DBC/BigTP_Test_Server/mods/CustomNPCs-1.11.1.jar` indica **`modid=customnpcs`, nome `CustomNPC+`, versão `1.11.1`, mcversion `1.7.10`** (autores/créditos conforme metadado). Cópias com mesmo hash em `nntdarkmp_testD/mods/`, `nntdarkmp_copy/mods/nntdark-CustomNPC-Plus-1.11.1.jar`, `nntdarkmp_testD/mods_backup/nntdark-CustomNPC-Plus-1.11.1.jar`. Distribuição/fork exato além do metadado interno: **não verificado externamente**.

---

## 6. Caminhos inspecionados e evidências coletadas (principais)

- **Documentos/plano:** leitura de `BIGTP_REIMPLEMENTACAO_INDEPENDENTE_PLANO_MESTRE.md`, `AGENTS.md`.
- **Git/ambiente:** `git rev-parse`, `git status`, `git log -1`, `git remote -v`, `git submodule status`, `java -version`, `where java/javac/gradle`.
- **Descoberta de arquivos:** listagens recursivas/filtradas em raiz, `AUDITORIA_DBC/`, `AUDITORIA_DBC/bigtp/` (tools/src/stubs/build/dist), `artifacts/`, `nntdarkmp_testD/`, `nntdarkmp_copy/`, `AUDITORIA_DBC/BigTP_Test_Server/`; buscas por `BIGTP_REBUILD_PHASE_00_REPORT.md`, `BIGTP_PLANO_MESTRE_E_PROTOCOLO_DE_IA.md`, `bigtp-rebuild`.
- **Hashes:** `Get-FileHash -Algorithm SHA256` para JARs candidatos/originais, variantes, dist 1.1.1/1.1.2, ambientes de teste, backups, mixins/refmap, fontes/chaves (`TpPatch.java`, `JRMCorePTpSync*`, `TpUtil`, `JRMCoreH` stub, `fulltp-audit.csv`, etc.).
- **Metadados de JAR:** inspeção de entradas `mcmod.info`, `META-INF/MANIFEST.MF`, `mixins.npcdbc*.json` (e verificação de ausência) via leitura de ZIP em: candidatos `AUDITORIA_DBC/*`, `artifacts/*` selecionados, `nntdarkmp_copy` selecionados, `BigTP_Test_Server/mods` relevantes, `dist/1.1.1/1.1.2` selecionados, `nntdarkmp_testD` 1.1.2.
- **Logs/ambiente de teste:** cabeçalhos de `fml-server-latest.log` (Forge/MC/Java), listagem de logs em servidor de teste e `nntdarkmp_testD`, presença de `world/`/`saves/`.
- **Conteúdo textual lido (amostras):** `dist/1.1.2/{RELEASE,MANIFEST,jars/SHA256SUMS}.txt`, `dist/1.1.1/jars/SHA256SUMS.txt`, início de `fulltp-audit.csv`.

**Limitação de método:** inspeção de metadados interna aos JARs foi amostral (entradas-chave) e não uma análise exaustiva de todas as classes/recursos. `nntdarkmp_copy/mods/DragonBlockC-v1.4.85.jar` não teve `mcmod.info/MANIFEST` relido nesta coleta além do hash idêntico ao candidato `AUDITORIA_DBC/DragonBlockC-v1.4.85.jar`.

---

## 7. Classificação consolidada de arquivos/JARs relevantes

| Classificação | Itens (resumo) |
|---|---|
| **Candidatos prováveis a original (procedência NÃO verificada formalmente; não sobrescritos)** | `AUDITORIA_DBC/JRMCore-v1.3.51-original.jar` (`0614...`), `artifacts/JRMCore-v1.3.51-original.jar` (`0614...`), `AUDITORIA_DBC/DragonBlockC-v1.4.85.jar` (`BE8C...`) e cópias idênticas (`nntdarkmp_copy/mods/DragonBlockC-v1.4.85.jar`, `nntdarkmp_testD/mods_backup/DragonBlockC-v1.4.85.jar`), `AUDITORIA_DBC/npcdbc-1.2.1-hotfix1.jar` (`1711...`). |
| **Modificados / referência funcional / builds BigTP** | `AUDITORIA_DBC/bigtp/dist/1.1.2/jars/*-patched.jar`, `dist/1.1.1/jars/*-patched.jar`, `AUDITORIA_DBC/BigTP_Test_Server/mods/*-patched*.jar`, `nntdarkmp_testD/mods/*-bigtp-1.1.2.jar`, `nntdarkmp_testD/mods/_backup_1.1.1/*`, artefatos `*-tp-long*`, `*-bignum*`, `*-maxTP*`, `*-6class*` em `artifacts/` e demais locais, `JRMCore-v1.3.51-bignum.jar` na raiz. |
| **Procedência/estado não verificado ou variante (não assumir original limpo)** | `nntdarkmp_copy/mods/JRMCore-v1.3.51.jar`, `nntdarkmp_copy/mods/npcdbc-1.2.1-hotfix1.jar`, `nntdarkmp_copy/mods_backup_tp_20261103/*`, `nntdarkmp_testD/mods_backup/JRMCore-v1.3.51-bignum.jar`, cópias de NPCDBC com hash diferente do candidato `AUDITORIA_DBC` — requerem verificação antes de qualquer uso como base. |
| **Ferramentas/código/logs/relatórios da referência (não copiar para nova implementação)** | `AUDITORIA_DBC/bigtp/tools/`, `src/`, `stubs/`, `build/`, `dist/`, scripts `.bat`, `fulltp-audit.csv`, `verify-*.log`, relatórios `.md/.txt`, mixins/refmap na raiz conforme estado atual. |

---

## 8. Critérios da Fase 0 — resultado

| Critério (Fase 0) | Resultado | Justificativa resumida |
|---|---|---|
| Referência funcional identificada e preservada | **PASS** | Dist 1.1.1/1.1.2, ambientes e artefatos inventariados; nenhuma modificação realizada. |
| Candidatos a JARs originais identificados com caminho, tamanho, versão, origem e SHA-256 | **PASS (com ressalvas)** | Três candidatos principais em `AUDITORIA_DBC/` (+ cópias idênticas) inventariados com metadados/hashes; versões/nomes inferidos de arquivo/metadados internos quando disponíveis. |
| Autenticidade de cada JAR classificada como confirmada, provável ou não verificada | **PASS (classificação registrada; confirmação oficial ausente)** | **Nenhum confirmado por hash oficial externo.** Candidatos principais classificados como **prováveis, origem não verificada formalmente**. Variantes/patches classificados como modificados ou procedência não verificada. |
| Nenhum JAR original ou funcional sobrescrito | **PASS** | Operações somente de leitura/hash/listagem/inspeção. |
| Nenhuma instalação, mundo, configuração ou código alterado | **PASS** | Nenhuma escrita fora da criação deste relatório; sem execução de build/patch/servidor/cliente. |
| Lacunas de evidência listadas com clareza | **PASS** | Ver seção 9. |

---

## 9. Lacunas, limitações e itens bloqueados/não testados

| Item | Estado | Detalhe |
|---|---|---|
| Autenticidade oficial dos candidatos “originais” (JRMCore/DBC/NPCDBC) | **NOT TESTED / BLOQUEADO (evidência externa)** | Sem verificação contra hash/distribuição oficial confiável nesta coleta; não declarar “original confirmado”. |
| `mcmod.info`/modid interno de JRMCore e DBC candidatos | **NOT TESTED (parcial)** | Entradas `mcmod.info` não localizadas nos JARs candidatos inspecionados; identificação baseada em nome/estrutura/manifest genérico. |
| Inspeção exaustiva de conteúdo de todos os JARs/mods do ambiente | **NOT TESTED** | Metadados coletados de forma amostral (entradas-chave) em subconjunto relevante. |
| Estado funcional em jogo de TP/`/jrmctp` (LONG) e join pós-ajustes | **BLOCKED / NOT TESTED** | Ambiente histórico com Java 8u503 e issue de compilador Scala do CustomNPCs (`object scala in compiler mirror not found`); requer Java 8u292 ou ambiente compatível. Nenhum teste de jogo executado nesta fase. |
| Validação de inicialização/handshake/login real atual | **NOT TESTED** | Servidor/cliente não iniciados nesta fase. |
| Conteúdo de saves/mundos/configs de jogo (integridade de dados) | **NOT TESTED** | Apenas presença de diretórios/arquivos observada; sem leitura/escrita de dados de mundo. |
| Divergências internas de versionamento BigTP (ex.: manifest 1.1.1 em artefatos 1.1.2; `SHA256SUMS` de 1.1.1 vs JARs atuais no diretório 1.1.1) | **COMPROVADO (observado)** | Registrado; causa histórica não determinada nesta fase. |
| Documento antigo `BIGTP_PLANO_MESTRE_E_PROTOCOLO_DE_IA.md` | **NÃO ENCONTRADO** | Ausente no repositório no momento da inspeção. |
| `AUDITORIA_DBC/bigtp-rebuild/` | **AUSENTE (esperado)** | Não criado; nenhuma ação de Fase 4+. |

---

## 10. Riscos e dependências para a próxima fase

- **Risco de base ambígua:** múltiplas cópias de JRMCore/NPCDBC com hashes diferentes entre `AUDITORIA_DBC/`, `artifacts/`, `nntdarkmp_copy/` e backups; selecionar entrada errada compromete independência/reprodutibilidade. **Dependência:** confirmar autenticidade/origem dos JARs candidatos antes de qualquer build futuro.
- **Risco de divergência de artefatos rotulados:** `dist/1.1.2` (server) difere de `nntdarkmp_testD/*-bigtp-1.1.2.jar`; `dist/1.1.1` atual difere de `_backup_1.1.1` e do `SHA256SUMS.txt` local. **Dependência:** tratar a referência funcional como conjunto de evidências com múltiplos estados, não como artefato único implícito.
- **Ambiente de execução:** Java 8u503 e dependências Scala/CustomNPCs no servidor de teste podem bloquear validação in-game; **dependência** de ambiente compatível (ex.: Java 8u292) para fases que exigirem testes reais.
- **Duplicidades potenciais por mod em instalações de teste:** manter atenção a 1 JAR por mod ID em cenários futuros (não remover/alterar agora).

---

## 11. Arquivos criados/modificados nesta fase (lista exata)

| Ação | Caminho | Motivo |
|---|---|---|
| **Criado** | `BIGTP_REBUILD_PHASE_00_REPORT.md` (raiz do repositório) | Entrega obrigatória da Fase 0 (inventário/congelamento das duas bases, evidências, hashes, limitações e parada para revisão). |

**Nenhum outro arquivo foi criado, modificado, movido, renomeado ou removido.** `BIGTP_REIMPLEMENTACAO_INDEPENDENTE_PLANO_MESTRE.md` permanece não rastreado como antes da fase (não alterado).

---

## 12. Próxima fase recomendada (não executada)

**Fase 1 — Extração do conhecimento adquirido (READ-ONLY)**, somente após revisão e autorização explícita do usuário, utilizando os candidatos a originais e a referência funcional inventariados neste relatório, com estrita separação entre conhecimento documentado e implementação. **Nenhuma atividade da Fase 1 foi iniciada.**
