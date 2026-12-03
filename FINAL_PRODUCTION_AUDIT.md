# NanatsuCore — Auditoria final de produção (BigTP)

**Data:** 2026-12-03
**Escopo auditado:** `BIGTP_REBUILD/` (runtime `bigtp.core`, patcher, verificador, testes, JARs de `dist/`)
**Commit de partida:** `9d8c668` (master após o merge do PR #1) e `044137a`
**Natureza:** auditoria com correções comprovadas por suíte offline e por **teste em jogo** no
servidor de teste (cópia) — ver `BIGTP_INGAME_SMOKE_TEST.md`. Nenhum JAR de produção foi
substituído e nenhum save real foi alterado.

---

## 1. Veredito

# ⚠️ APTO PARA HOMOLOGAÇÃO

Código e suíte de testes offline estão satisfatórios: a correção B1 está validada no código e nos
testes, o vazamento de referências de jogador e o log sem limite foram corrigidos e cobertos por
testes. **Faltam as validações reais de servidor** (jogo, carga, sessão longa) com os JARs
resultantes desta rodada, e o B2 (protocolo sem versionamento) continua sendo uma restrição de
distribuição documentada.

Não é **APROVADO PARA PRODUÇÃO** (exige testes multiplayer reais e sessão longa) e não é
**REPROVADO** (não há falha crítica conhecida em código; B1 corrigido, vazamento e log corrigidos).

---

## 2. O que foi verificado diretamente no código (não no relatório)

| Afirmação anterior | Verificação desta rodada | Resultado |
|---|---|---|
| Precedência `jrmcTpL → jrmcTplong → jrmcTpint → jrmcTp → 0` | lido em `TpStore.read`/`migrate` | **confirmado** |
| Tipo NBT validado antes de usar a chave | `Tag.type` + comparações `TYPE_LONG/TYPE_INT/TYPE_SHORT` | **confirmado** |
| Migração idempotente e sem truncar | `read` retorna cedo quando `jrmcTpL` válido; `migrate` não soma INT ao LONG | **confirmado** |
| Chave antiga preservada para rollback | `syncLegacyLong` só sincroniza se a chave já existia como TAG_Long | **confirmado** |
| Espelho INT saturado em `Integer.MAX_VALUE` | `TpStore.mirror` | **confirmado** |
| Negativo normalizado para 0 | `clamp`/`migrate` | **confirmado** (testes `negativeNormalises`, `legacyLongNegative`) |
| Testes cobrem os cenários mínimos | lidos `TpStoreTests`, `TpMigrationTests`, `TpAccessTests`, `TestRunner` | **45 casos**, cobrindo os 11 cenários pedidos |

Reprodução própria: `bash tools/build.sh` → `EXIT=0`, `PASSED: 45`, `FAILED: 0`; verificador
`10 passed, 0 failed` por JAR (354 / 513 / 838 classes parseadas, 0 reprovadas).

---

## 3. Problemas encontrados e corrigidos nesta rodada

### 3.1 Vazamento de `EntityPlayer` em `TpAccess` (ALTO) — corrigido em código

**Causa raiz confirmada na fonte:** `PENDING_SYNC`, `SYNC_TICKS` e `PROBE_TICKS` eram
`ConcurrentHashMap`/`keySet` **chaveados por `EntityPlayer`**, e nenhum deles era limpo no logout —
o JRMCore **não possui handler de `PlayerLoggedOutEvent`** (`javap` em `JRMCoreEH` lista apenas
`PlayerLoggedInEvent`, `EntityConstructing`, `Clone`, `LivingUpdate`, `LivingDeath`, `PlayerInteract`,
`ItemTooltip`, `LivingDrops`, `ItemEvent`, `BlockBreak`, `PlayerUseItem`, `LivingAttack`,
`RenderLivingEvent$Post`). Cada login retinha a entidade para sempre.

**Correção mínima (sem refatoração):**
- estado por jogador passou a ser chaveado por `UUID` (`EntityPlayer.func_110124_au()`), sem referência
  forte à entidade;
- os três mapas foram unificados em um único `State` (`syncCalls`, `probeTicks`, `probeDone`,
  `pendingSync`, `lastSeen`) — menos estado, mesma semântica;
- expiração de entradas paradas há mais de 10 minutos, varridas a cada 512 chamadas periódicas
  (`SWEEP_EVERY`), porque não existe evento de logout para hookar;
- `forget(EntityPlayer)` e `forget(UUID)` disponíveis para um hook futuro de logout;
- `expireStale(long)` e `trackedPlayers()` expostos para teste e diagnóstico.

Semântica preservada: `flagForSync` no login, `syncClientIfNeeded` no `handleTick` (uma vez),
`syncClientPeriodic` (3 primeiras + a cada 40) — os descritores chamados pelo bytecode patchado não
mudaram, e o verificador confirmou o JAR.

### 3.2 Log de diagnóstico sem limite (MÉDIO) — corrigido em código

**Causa raiz confirmada na fonte:** `TpAccess.debug()` abria e fechava `FileWriter` a cada linha, na
thread do servidor, sem rotação nem limite. `setCompat` é chamado a ~2/s no login, e o arquivo chegou
a ~1 MB em ~2 h na máquina de teste.

**Correção mínima:** novo `bigtp.core.BigTpLog`:
- rotação em 1 MiB → `bigtp-debug.old.log` (no máximo 2 arquivos, ~2 MiB);
- colapso de linhas idênticas dentro de 500 ms (o `setCompat` repetido virou uma linha
  `linha anterior repetida Nx`);
- desligamento total por `-Dbigtp.log=0` (também `false`/`off`);
- toda `IOException` engolida: disco cheio ou somente leitura não derruba o servidor nem o gameplay;
- o valor de diagnóstico continua sendo gravado (não houve perda silenciosa de erro).

---

## 4. Teste em jogo (2026-12-03) — resumo

Servidor de teste (cópia) com os três JARs desta rodada e cliente `nntdarkmp_testD`:

| Verificação | Resultado | Evidência |
|---|---|---|
| Servidor sobe, sem mods duplicados | **PASS** | `Done (3,594s)!`, `Done (2,349s)!` |
| Login com `jrmcTpL = 899999920457555` | **PASS** | `SYNCPERIODIC tp=899999920457555` |
| Playerdata intacto no login | **PASS** | SHA-256 igual ao backup |
| Gasto de 1e9 TP | **PASS** | `TP take away 1000000000 success`; `Stats2Compat tp=899998920457555` |
| `save-all` e reinício | **PASS** | `jrmcTpL = 899998920457555`; re-login com `SYNCPERIODIC tp=899998920457555` |
| Colapso de linhas repetidas no log | **PASS** | `. linha anterior repetida 5x` |
| Log limitado | **PASS (parcial)** | 74.836 bytes após 3 sessões; rotação em 1 MiB não disparou |
| 3 ciclos de login | **PASS** | 18:50:37, 18:59:07, 19:05:34 |
| Cenário C — 2 clientes, ganho e gasto | **PASS** | `TP adding 1000000000 success for Auditor2` (19:17:20) e `TP take away 1000000000 success VulgoFerd` (19:17:26); depois `+500.000.000` em VulgoFerd (19:18:10) e `−500.000.000` em Auditor2 (19:18:18) |
| Saldos independentes após C | **PASS** | VulgoFerd `899998420457555` (espelho `2147483647`); Auditor2 `500000000` (espelho `500000000`) |
| Bookkeeping em jogo | **PASS** | `STATE tracked=2 removed=0` com 2 jogadores; após o kick do Auditor2 (19:19:25) → `STATE tracked=1 removed=1` (19:32:03); após re-login (19:38:12) → `STATE tracked=2` (19:39:30) |

Detalhe completo em `BIGTP_INGAME_SMOKE_TEST.md`.

## 5. Testes executados (offline, reais, reproduzíveis)

`bash tools/build.sh` → `EXIT=0`

```
PASSED: 52
FAILED: 0
=== 37 passed, 0 failed ===   (unitários)
=== 10 passed, 0 failed ===   (verificador JRMCore)
=== 10 passed, 0 failed ===   (verificador NPCDBC)
PASS all classes parse (354 classes parsed, 0 failed)
PASS all methods pass basic verification (0 failed)
```

Novos casos desta rodada (7):

- `access: forget releases the tracked state` — `flagForSync(UUID)` → pendência consumida **uma única vez** → `forget` zera o rastreamento.
- `access: stale bookkeeping expires` — entrada recente é mantida; após 11 min é removida; mapa volta a 0.
- `log: enabled by default` / `log: writes timestamped lines`.
- `log: rotates at the size limit` — 200 linhas com limite de 600 bytes: arquivo existe, fica **≤ 700 bytes** e o `.old` é criado.
- `log: collapses repeated lines` — 3 linhas iguais + 1 diferente: a igual aparece **1 vez** e há `repetida 2x`.
- `log: an unwritable path never throws` — destino inválido (diretório) não lança exceção.

**Ressalva:** são testes offline das classes reais do runtime, com `FakeTag` e arquivos temporários.
Não substituem teste em jogo (§6).

---

## 5. Artefatos gerados

| Arquivo | Bytes | SHA-256 |
|---|---:|---|
| `dist/JRMCore-v1.3.51-bigtp-rebuild.jar` | 2.574.669 | `044f9fa26198e6f285794f1ed3437f5f9360048707b0d461fe142d75ba9bcd03` |
| `dist/npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | 5.152.088 | `d64f9b2ddeaecbae14f17f0d84c030b9bceffa68d4ca8a9ff6f405ab8c03f42b` |
| `dist/DragonBlockC-v1.4.85-bigtp-rebuild.jar` | 15.177.093 | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` (inalterado) |

Os hashes anteriores (`b9971467…`, `770b0146…`, `c4b62f3e…`, `5ae7b85e…`) **não valem mais**: o
runtime mudou nesta rodada (linha `STATE tracked=` por varredura). Nenhum desses JARs foi instalado
em servidor de produção; as cópias de teste têm backup prévio em `mods_backup_pre_state-*`.

---

## 6. O que NÃO foi validado (não inventar resultado)

1. **HUD e telas não inspecionados visualmente**; `handleTech`, `handleQuad`, `/jrmc accept` e
   atributos não exercitados em jogo.
2. **Nenhum teste de carga**: sem TPS/MSPT/CPU/GC/memória; o Cenário C foi executado com **2**
   jogadores, mas 5/10/15/20 jogadores não.
3. **Nenhuma sessão longa** (>30 min), portanto o efeito real da expiração de `State` e da rotação
   do log em uptime prolongado não foi medido.
4. **HUD não inspecionada visualmente** (número de 19 dígitos, layout, barras).
5. **Migração de playerdata real** não executada nesta rodada (a validação de 8 saves é de
   2026-11-26, com os JARs anteriores).
6. **`-Xverify:all`** com classpath completo do Forge não executado.
7. **Pacotes malformados / cliente malicioso**: sem harness de rede, não testado.
8. **Outra JVM, outro SO, instalação limpa do modpack**: não testado.

---

## 7. Riscos residuais (resumo; detalhe em `REMAINING_RISKS.md`)

| # | Risco | Gravidade |
|---|---|---|
| B2 | Pacote de estatísticas mudou de 32 → 64 bits sem campo de versão: cliente antigo lê o pacote errado, sem erro explícito | CRÍTICO de distribuição |
| B3 | Sem teste de carga nem sessão longa com número real de jogadores | CRÍTICO de evidência |
| R1 | Addons de terceiros que gravem `jrmcTpint` não são patchados (escrita interpretada como delta) | ALTO |
| R2 | Ganho originado no cliente em `handleData` (herdado, cap de 2e9 por evento) | ALTO |
| R3 | Correção do vazamento validada só em teste offline (expiração de 10 min não observada em jogo) | MÉDIO |
| R4 | Rotação do log não observada em jogo (renameTo no Windows) | BAIXO/MÉDIO |
| R5 | HUD/barras não validadas visualmente | MÉDIO |
| R6 | `NPCDBC.DBCData.TP` continua `int` | MÉDIO |

---

## 8. Recomendação

1. Rodar o Cenário A (TP acima de 2^31), B (migração em cópia de save) e C (2 jogadores) com os
   JARs `c4b62f3e…` / `5ae7b85e…` / `3fdbf8c5…` **em cópia do servidor**, conforme
   `MULTIPLAYER_LOAD_TEST.md`.
2. Confirmar em jogo que o `bigtp-debug.log` fica limitado e que o `.old` aparece após 1 MiB.
3. Confirmar em jogo que o mapa de jogadores não cresce após vários ciclos de login/logout
   (ferramenta de diagnóstico a definir; sem isso, a evidência é só a de teste offline).
4. Executar o teste progressivo de jogadores e registrar TPS/MSPT/GC antes de qualquer produção.
5. Só então reavaliar **APROVADO COM RESTRIÇÕES** (B2 documentado na distribuição).
