# NanatsuCore — Auditoria final de produção (BigTP)

**Data:** 2026-12-04 (rodada 3 — homologação)
**Escopo:** `BIGTP_REBUILD/` — runtime `bigtp.core`, patcher, verificador, testes, JARs de `dist/`
**Commit de partida:** `8cd70c8`
**Natureza:** análise estática de bytecode + suíte offline + verificação pela JVM + migração em
**cópia** de playerdata real. **Sem** teste de carga e **sem** teste in-game nesta rodada. Nenhum JAR
de produção foi substituído; nenhum save original foi tocado.

---

## 1. Veredito

# ⚠️ APROVADO COM RESSALVAS — para homologação

> **Atualização 2026-12-05 (rodada 4).** Esta seção é o histórico da rodada 3. O parecer vigente
> está em `FINAL_RELEASE_REPORT.md`. Resumo do que mudou: (a) a fórmula de custo de atributo foi
> reconstruída a partir do bytecode original e validada por teste comparativo — a implementação
> anterior estava errada; (b) `JRMCoreH.round` agora é reescrito no bytecode **distribuído**, com
> prova extraída do JAR gerado, e a causa raiz do crash foi corrigida (divisão por zero → `Infinity`,
> não notação científica); (c) o AM2 foi confirmado como o **mesmo arquivo** nos dois lados, o que
> elimina a hipótese de artefato assimétrico; (d) continua sem validação in-game.

O que está comprovado nesta rodada: persistência de 64 bits com o INT apenas como espelho, migração
executada sobre cópia de playerdata real (5 arquivos, 1 com saldo acima de 32 bits), versionamento e
validação do protocolo de rede **incluindo frame truncado depois do cabeçalho**, origem
servidor-side do valor de recompensa de TP, build determinístico e JARs verificáveis. Suíte de
**78/78** casos e **62** checagens do verificador nos três JARs.

O que **não** está comprovado e impede o carimbo "APROVADO para produção":

1. o **formato novo do pacote nunca rodou em jogo** (nesta rodada o frame mínimo foi ampliado);
2. a **incompatibilidade do Ars Magica 2** continua **NÃO VERIFICADA** — o mecanismo está provado, a
   simetria entre os dois lados não (§5);
3. HUD, telas, `handleTech`/`handleQuad`/`/jrmc accept`/atributos não foram exercitados em jogo com
   este build;
4. capacidade multiplayer não foi medida (fora do escopo por instrução — e não deve ser inferida).

Não é **REPROVADO**: não há falha crítica conhecida no código do BigTP. É **APROVADO COM RESSALVAS**
porque tudo o que o ambiente permite provar está provado e documentado.

---

## 2. O que mudou nesta rodada

| # | Problema | Causa raiz | Correção | Evidência |
|---|---|---|---|---|
| C6 | Frame que passa no cabeçalho mas termina antes do primeiro campo caía em `IndexOutOfBoundsException` do Netty, sem indicar o lado errado | `checkMinimumSize` validava só os 8 bytes do cabeçalho; o tamanho do corpo depende de `PlyrAttrbts.length`, conhecido só em runtime | `Protocol.checkFrameSize(readableBytes, attrs)` valida o tamanho **total** antes de `readLong`, com sobrecarga para o array (null-safe), emitido pelo patcher | `javap` do JAR: `readableBytes; getfield PlyrAttrbts; checkFrameSize(I[I)V` antes de `readInt; checkMagic`; 1 teste novo; checagem nova no verificador |
| C7 | Ganho de TP aceito não deixava rastro no log | `gainCompat` só logava recusa/limite | linha `INGRESS ACCEPT delta=... balance=...` (só no caminho de ganho vindo do pacote, raro) | 1 teste novo |
| C8 | Cobertura de repetição/valor excessivo/escrita fora de ordem | testes anteriores cobriam recusa e teto | 3 testes novos: replay por evento, escrita legada saturada como no-op, log do ganho aceito | `PASSED: 78` |

Nenhuma refatoração cosmética. Nenhum sistema que já funcionava foi reescrito: patch set de 64 bits,
espelho, HUD e comando permanecem os mesmos.

---

## 3. O que foi verificado diretamente no código

| Afirmação | Verificação | Resultado |
|---|---|---|
| Autoridade em `jrmcTpL` (TAG_Long), espelho em `jrmcTpint` | `TpStore.read`/`write`/`migrate` | **confirmado** |
| Precedência `jrmcTpL → jrmcTplong → jrmcTpint → jrmcTp → 0` | `TpStore.migrate` | **confirmado** |
| Tipo NBT validado antes do uso | `Tag.type` + comparações | **confirmado** |
| Espelho saturado e incapaz de sobrescrever o LONG | `TpStore.mirror`, testes | **confirmado** |
| Negativo normalizado para 0 | `clamp`/`write`/`migrate` | **confirmado** |
| Pacote com cabeçalho e validação de tamanho total antes dos campos | `javap` do JAR + 4 checagens do verificador | **confirmado** |
| Nenhuma classe do JRMCore escreve TP fora do patch set | varredura das 7 classes com `jrmcTpint` × `TP_METHODS` | **confirmado** |
| Valor da recompensa de TP nasce no **servidor** (`JRMCoreConfig.ssc` + contador + validação remota) | `javap` de `handleData` (offsets 587–993) | **confirmado** — corrige a premissa anterior |
| Nenhum JAR do projeto toca `S1DPacketEntityEffect` | varredura das `.class` dos três JARs | **confirmado** (0 referências) |
| Migração de playerdata real funciona | `PlayerdataMigration --apply` em cópia de 5 arquivos | **confirmado** (§6) |

---

## 4. Protocolo BTP2 versão 2 — auditoria

| Item | Estado |
|---|---|
| Cabeçalho e identificação | `int magic 0x42545032` + `int version 2`, escritos antes do payload |
| Validação da versão | `MIN_SUPPORTED = MAX_SUPPORTED = 2`; fora da faixa → `ProtocolException` nomeando os números |
| Tamanho e estrutura | header 8 + corpo fixo 13 + `4 × PlyrAttrbts.length`; validado antes da primeira leitura |
| Pacotes truncados/malformados | recusados com mensagem legível; sem atribuição parcial de campos |
| Versões incompatíveis | cliente novo × servidor antigo: recusa com motivo; cliente antigo × servidor novo: **não detectado** (R15) |
| Sincronização | um `BigTPLog` por processo com versão registrada na inicialização do `TpAccess` |

Não foi introduzida compatibilidade retroativa: não existe layout anterior com cabeçalho, e os
`MIN/MAX` iguais em 2 tornam isso explícito.

**Versões que devem ser usadas em conjunto:** os exatos três JARs de `INSTALLATION_AND_ROLLBACK.md`
§1 (protocolo 2 nos dois lados). Qualquer outro JRMCore no par é incompatível.

---

## 5. Ars Magica 2 — correção da análise

| Evidência | Resultado |
|---|---|
| `am2.preloader.BytecodeTransformers` reescreve `readByte→readInt` e `writeByte→writeInt` em `S1DPacketEntityEffect` | **confirmado no bytecode** |
| Registro da transformação | `MysteriumPatchesFixLoaderMagicka.getASMTransformerClass()` → `FirstClassTransformer` + `BytecodeTransformers` |
| Coremod declarado pelo JAR AM2 do projeto | `net.tclproject.mysteriumlib.asm.fixes.MysteriumPatchesF` — **não** é o `am2.preloader.AM2PreloaderContainer` do AM2 original |
| Guardas (`foundDragonAPI`, `checkIsDragonApiFilePresent`) | **independentes do lado**; dependem de nomes em `mods/` e do diretório de trabalho; nenhum arquivo deste projeto casa com "dragonapi" |
| Logs de cliente | transformação aplicada em **3/3** |
| Logs de servidor | **0/4** — compatível com "classe nunca carregada", não prova ausência de transformação |

Conclusão: **B4 = NÃO VERIFICADO**. A explicação que resta para o crash assimétrico é **artefato AM2
diferente em cada lado**. Fechamento com três checagens de uma linha em `COMPATIBILITY_MATRIX.md`
§4.5. O patch set do BigTP não participa: 0 referências a `S1DPacketEntityEffect` nos três JARs.

---

## 6. Testes executados

`bash tools/build.sh` → **EXIT=0** (duas execuções, hashes idênticos)

```text
PASSED: 78      FAILED: 0        (unitários, com -Xverify:all)
PASS log: -Dbigtp.log=0 disables the diagnostic file   (JVM separada)
=== 42 passed, 0 failed ===      (verificador JRMCore)
=== 10 passed, 0 failed ===      (verificador NPCDBC)
=== 10 passed, 0 failed ===      (verificador DBC)
```

4 casos novos: frame truncado após o cabeçalho (1), replay por evento (1), escrita legada saturada
(1), log do ganho aceito (1).

**Migração em cópia** (`PlayerdataMigration --apply`, 5 arquivos reais):

```text
resumo: arquivos=5 migrados=1 valor_alterado=1 ignorados=0 falhas=0
185c2048-…: jrmcTpint 2147483647 / jrmcTplong 899998438457555 -> jrmcTpL 899998438457555
5ed16a47-…: 522000000 -> 522000000 (preservado)
```

SHA-256 dos arquivos de origem comparados antes e depois: **idênticos** (origem não tocada).

Não executados (detalhe em `TEST_RESULTS.md` §6): multiplayer, sessão longa, in-game com este build,
aplicação de efeito com AM2, migração do mundo **ativo**, HUD visual, cliente antigo montado,
instalação limpa.

---

## 7. Riscos residuais (resumo; detalhe em `REMAINING_RISKS.md`)

| # | Risco | Gravidade | Estado |
|---|---|---|---|
| B3 | Sem teste de carga/sessão longa (fora do escopo) | lacuna de evidência | documentado |
| B4 | AM2 sem prova de simetria entre os dois lados | **ALTO** | **não verificado** |
| R1 | CustomNPCs `setTP` inerte | MÉDIO | analisado |
| R2 | Repetição de solicitação de compra | MÉDIO | reformulado; contador do servidor + validação remota + log `INGRESS ACCEPT` |
| R6 | `NPCDBC.DBCData.TP` é `int` | MÉDIO | documentado |
| R15 | Servidor não identifica cliente antigo | MÉDIO | documentado |
| R18 | AM2 é o único mod que reescreve classe de rede vanilla | MÉDIO | documentado; registrar SHA do AM2 |
| R5/R8–R11/R13/R14 | HUD visual, migração do mundo ativo, técnicas/quad/accept, atributos, log desligado em jogo, `-Xverify` parcial, outro ambiente | MÉDIO/BAIXO | não testado |

---

## 8. Recomendação antes de liberar para jogadores

1. Seguir `HOMOLOGATION_SINGLE_PLAYER.md` (um jogador, servidor descartável) com os JARs desta
   rodada. Fecha P1/C6 em jogo.
2. Comparar o SHA-256 do JAR AM2 nos dois lados e repetir a checagem de log de
   `COMPATIBILITY_MATRIX.md` §4.5. Fecha ou confirma B4.
3. Migrar uma **cópia** de `world/playerdata` do mundo ativo com `bigtp.migrate.PlayerdataMigration`
   e conferir 3 saldos antes de subir o mundo real.
4. Só então promover `APROVADO COM RESSALVAS` → `APROVADO` para homologação.

Nada neste documento foi inferido de relatório anterior: cada linha tem o artefato indicado no
documento correspondente (`TEST_RESULTS.md`, `COMPATIBILITY_MATRIX.md`, `TECHNICAL_CHANGES.md`).
