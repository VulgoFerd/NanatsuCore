# BIGTP — Relatório Final de Prontidão para Produção

**Data da auditoria:** 2026-11-25
**Auditor:** Buffy (agente de código), a pedido do responsável do projeto
**Escopo:** `BIGTP_REBUILD/` — implementação de TP de 64 bits para Minecraft 1.7.10 / Forge
**Natureza:** auditoria somente leitura. Nenhum arquivo de código do mod foi alterado, nenhum JAR foi
substituído, nenhum commit ou push foi feito.

---

## 0. VEREDITO

# ❌ NOT READY FOR PRODUCTION

A implementação é tecnicamente sólida no núcleo (armazenamento, saturação, delta legado,
sincronização e persistência passaram em testes reais), **mas existe um caminho reproduzido de perda
silenciosa de TP** para mundos gerados pela implementação anterior do BigTP, além de uma quebra de
protocolo de rede que obriga a atualização de todos os clientes e de requisitos críticos sem
evidência (carga, HUD, regressão completa).

**Bloqueadores (impedem produção):**

| # | Bloqueador | Severidade |
|---|---|---|
| B1 | ~~Migração ignora a chave `jrmcTplong`~~ — **CORRIGIDO** na branch `fix/b1-jrmcTplong-migration` (precedência `jrmcTpL > jrmcTplong > jrmcTpint > jrmcTp`, migração explícita, ferramenta dry-run, 15 testes, JARs novos `b997…`/`770b…`). Ver `BIGTP_B1_FIX_REPORT.md`. | **Resolvido em código; smoke funcional em jogo pendente** |
| B2 | Formato do pacote de estatísticas mudou de `int` para `long`; cliente sem o JAR novo dessincroniza | **Crítico — indisponibilidade** |
| B3 | Nenhum teste de carga/TPS/MSPT, nenhum teste de longa duração, nenhum teste em outra máquina | **Crítico — sem evidência** |

**Condições que precisariam ser cumpridas para reconsiderar:** resolver B1 com migração explícita e
testada em cópia de save real; validar B2 no processo de distribuição; executar carga com o número
de jogadores previsto.

---

## 1. IDENTIFICAÇÃO EXATA DA VERSÃO AUDITADA

### 1.1 Git

| Item | Valor |
|---|---|
| Repositório | `https://github.com/VulgoFerd/NanatsuCore.git` |
| Branch | `master` |
| Commit | `10b7a05a1f24a72db19e855aec0a4c9c5dd6b8f0` |
| Data do commit | 2026-11-18 22:48:56 -0300 |
| Mensagem | `chore: snapshot completo (BigTP 1.1.2, auditoria, ajustes NPCDBC mixins e estado de teste)` |
| Arquivos sujos (`git status --porcelain`) | **318 entradas** |

**Achado de procedência (importante):** o diretório `BIGTP_REBUILD/` **não está versionado** —
`git ls-files BIGTP_REBUILD` retorna **0 arquivos**, e não há regra de `.gitignore` cobrindo o
diretório. Ou seja: o commit `10b7a05` **não identifica o código auditado**. O código do mod existe
apenas no disco desta máquina. A versão auditada é identificável somente pelos SHA-256 dos JARs e
pelo hash dos arquivos-fonte listados na §1.4.

Entre as 318 entradas sujas estão: configurações do servidor de teste (`server.properties`,
`ops.json`, `usercache.json`), configs do modpack, dados de mundo, o grafo `graphify-out/` e o
próprio `BIGTP_REBUILD/` (untracked). Nenhuma alteração foi feita pelo auditor.

### 1.2 Versão do BigTP

- Linhagem: `BIGTP_REBUILD` (reimplementação independente). o `README.md` do diretório cita "1.1.2"
  no commit; os JARs gerados não declaram versão própria (mantêm `mcmod.info`/manifesto originais).
- Chave de armazenamento: `jrmcTpL` (TAG_Long) + espelho `jrmcTpint` (TAG_Int).

### 1.3 JARs finais (auditados)

| Arquivo | Bytes | SHA-256 |
|---|---:|---|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | 2.571.742 | `b9971467cd324f8f3aa3346b471f25b8144af85d9c2cd3280d77480a73f73133` |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | 15.177.093 | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | 5.149.161 | `770b01460ce1e232a725c90b99494bc724a8faa7ddee845f579c1831fc347e98` |

Os mesmos três hashes estão presentes em `AUDITORIA_DBC/BigTP_Test_Server/mods/` e em
`nntdarkmp_testD/mods/`, **com os nomes originais dos arquivos**. Os JARs realmente carregados na
sessão de teste são, byte a byte, os auditados.

**JARs de entrada (originais preservados):**

| Arquivo | SHA-256 |
|---|---|
| `originals/JRMCore-v1.3.51-original.jar` | `0614265D665B6E60456D460255C1488377CAD1200AD6BD9444128D835FC28946` |
| `originals/DragonBlockC-v1.4.85.jar` | `BE8C849AB107B1126018BC5B0D0D254D751129F70F3349261F1469F0C220DC9D` |
| `originals/npcdbc-1.2.1-hotfix1.jar` | `1711C81FB2258EB9A66E3301AB46F85C90F2248CC2733B1ED5103CADFDB5A60E` |

O `MANIFEST.md` do projeto já declara corretamente que **a autenticidade oficial desses JARs de
entrada não foi comprovada**.

### 1.4 Fontes auditadas

Runtime: `TpStore.java` (186 l.), `TpAccess.java` (~430 l.), `Tag.java`, `McTag.java`,
`AttributeCost.java`.
Patcher: `TpPatcher.java` (2.144 l.), `TpVerifier.java` (428 l.), `AsmSpec.java`, `RoundTrip.java`.
Testes: `TpStoreTests`, `TpAccessTests`, `MessageRewriteTest`, `DeltaGuardTest`, `TestRunner`,
`FakeTag`, `Assert`.

### 1.5 Dependências exatas

| Componente | Versão |
|---|---|
| Minecraft | 1.7.10 |
| Forge | 10.13.4.1614 |
| Java de execução | Oracle JRE 1.8.0_503 (64-bit, HotSpot 25.503-b01) |
| Java de compilação | `javac 17.0.20.1` com `--release 8` |
| JRMCore | 1.3.51 |
| Dragon Block C | 1.4.85 |
| NPCDBC | 1.2.1-hotfix1 |
| CustomNPC+ | 1.11.1 (`CustomNPCs-1.11.1.jar`) |
| Scala | 2.11.1 (library/compiler/reflect) |
| UniMixins | 1.7.10-0.1.17 |
| ASM (ferramenta de patch) | 9.7.1 |

---

## 2. AMBIENTE DE COMPILAÇÃO E EXECUÇÃO

| Item | Valor |
|---|---|
| SO | Windows 10 Pro 10.0.19045, 64 bits |
| CPU | Intel Core i5-4460 @ 3.20 GHz, 4 núcleos / 4 threads |
| RAM | 16.021.659.648 bytes (15,3 GiB) |
| Servidor | dedicado, `-Xmx2G -Xms1G`, porta 25565, `online-mode=false`, `max-players=20` |
| Clientes | 2 instâncias independentes, `-Xmx1536M -Xms1024M` |
| Assets | compartilhados do `.minecraft` do usuário, índice 1.7.10 |

**Limitação:** os dois clientes usam a **mesma máquina** e o **mesmo JRE**. Nada foi testado em
outro computador, outro Windows, outro fornecedor de JVM, nem em instalação limpa de modpack.

---

## 3. AUDITORIA ESTÁTICA DO CÓDIGO

### 3.1 Modelo de armazenamento (verificado no bytecode original)

- TP vive em `pres.jrmcTpint` (`TAG_Int`), obtido por `JRMCoreH.nbt(Entity, "pres")`.
- Não existe campo em `EntityPlayer` nem `IExtendedEntityProperties` para TP.
- `JRMCoreH.getMaxTP()` retorna `2.000.000.000` (teto de gameplay, não de armazenamento).
- Padrão dominante: `ILOAD tp; ILOAD delta; IADD; ISTORE; LDC "jrmcTpint"; INVOKEVIRTUAL
  NBTTagCompound.func_74768_a(String,I)V` — 54 sítios no JRMCore, 2 no NPCDBC, 0 no DBC.

### 3.2 Conversões INT↔LONG (todas verificadas na fonte)

| Local | Operação | Risco | Situação |
|---|---|---|---|
| `TpStore.mirror(long):int` | saturação explícita antes do cast | truncamento | **OK** — valores > `INT_MAX` viram `INT_MAX`, negativos viram 0 |
| `TpStore.applyLegacyIntWrite(Tag,int)` | `(long)newValue - (long)mirrorNow` | overflow de int | **OK** — ambos promovidos a `long` antes da subtração |
| `TpStore.addSaturated(long,long)` | guarda `a > MAX - b` / `a < MIN - b` | overflow | **OK** — testado com `Long.MAX_VALUE + Long.MAX_VALUE` |
| `TpStore.gain` | `Math.min(delta, MAX_GAIN_PER_EVENT)` | injeção de ganho | OK (cap 2e9 por evento) |
| `TpAccess.spendTracked` | `before - after` em `long` | underflow | OK (`Math.max(0, …)`) |
| `AttributeCost.total` | acumula em `long`, aborta em `total < 0` | overflow | OK |
| `JRMCoreH.setLong/getLong` (original) | `l2i` antes de gravar | **truncamento** | não usado pelo runtime novo — confirmado |

### 3.3 Semântica de escrita legada (o ponto mais delicado)

Toda escrita `func_74768_a("jrmcTpint", v)` é reinterpretada como **delta** contra o espelho:

```
delta       = v - espelhoAtual            (exato mesmo com espelho saturado)
autoridade' = saturar(autoridade + delta, 0, Long.MAX_VALUE)
espelho'    = min(autoridade', Integer.MAX_VALUE)
```

Isso resolve corretamente os caminhos `novo = lido ± custo` (18 sítios de gasto). **Porém** qualquer
caminho que pretenda gravar um valor **absoluto** em `jrmcTpint` passa a ser tratado como delta.
Exemplos de risco:

- `NPCDBC DBCData.saveFromNBT` — é patchado (1 sítio → `setCompat`), portanto coberto.
- **Qualquer outro mod/addon que escreva `jrmcTpint` diretamente não é patchado** e terá a escrita
  interpretada como delta ou ignorada. Não existe varredura de terceiros no classpath real.
- Ferramentas de administração externas que "setam" TP por NBT não funcionam mais como antes.

### 3.4 Guarda de wrap

`applyLegacyIntWrite` ignora a escrita quando `espelho == INT_MAX && novo < 0`. Reproduzido:
gravando um valor negativo com saldo 9e18, o saldo é preservado (`preserved=true`). Efeito colateral
documentado: **um ganho de gameplay que estoure `int` com espelho saturado é descartado naquele
tick** (perda do ganho, não do saldo). Isso é decisão consciente do projeto (`knowledge/05` §6).

### 3.5 Estado estático e isolamento entre jogadores

- **Não há campo estático de saldo.** O saldo vem sempre do composto `pres` do jogador.
- `TpAccess` mantém `PENDING_SYNC`, `SYNC_TICKS`, `PROBE_TICKS` — todos `ConcurrentHashMap`
  chaveados por `EntityPlayer`.
  **Achado:** `SYNC_TICKS` e `PROBE_TICKS` **nunca são limpos no logout** → referência forte ao
  `EntityPlayer` por toda a vida do processo. Em servidor longo, é vazamento de memória proporcional
  ao número de logins. Baixo impacto imediato, real em semanas de uptime.
- `LAST_WRITE_AMOUNT` é `ThreadLocal` — correto.
- `debug()` abre e fecha `FileWriter` a cada linha, **na thread do servidor**. O log chegou a
  ~1 MB em ~2 h na máquina de teste (ver §11.1).

### 3.6 Rede

- `JRMCorePStats2` ganhou `curTPLong:J`; `toBytes` passou a `writeLong`; `fromBytes` lê `readLong` e
  recompõe o espelho. Handler lê `curTPLong` e chama `handleStats2L`.
- `handleServerMessage` do handler retorna `null`: o pacote é **somente servidor → cliente**. O
  cliente não envia TP por esse pacote.
- **Achado B2:** o pacote mudou de tamanho no fio (4 → 8 bytes no primeiro campo). Um cliente com o
  JAR original lê 4 bytes, os 4 restantes são interpretados como `curExp` → todos os campos seguintes
  saem errados. Não há handshake nem degradação graciosa: **todo cliente precisa do JAR novo**.
- Existe caminho de ganho originado no cliente (`JRMCorePacHanS.handleData`, recompensas de
  minigame). Ele é limitado a `getMaxTP()` por evento, mas a origem do valor é o cliente — um
  cliente modificado pode injetar até 2e9 por pacote. **Comportamento herdado do mod original**,
  não introduzido aqui, mas relevante para um servidor público.

---

## 4. AUDITORIA DE PERSISTÊNCIA

### 4.1 Cenários exigidos

| # | Cenário | Resultado | Evidência |
|---|---|---|---|
| 1 | Personagem novo | **PASS** | `Auditor2` criado 21:25; `jrmcTpL = 0`, `jrmcTpint = 0`; `SYNCPERIODIC tp=0` |
| 2 | Save antigo com TP < INT_MAX | **PASS** | `MigrationAudit`: `jrmcTpint=1500000 → 1500000`, autoridade semeada |
| 3 | Save antigo em INT_MAX | **PASS*** | lê 2147483647 — *ver B1: se o save tiver mais em `jrmcTplong`, esse excedente é perdido* |
| 4 | TP > INT_MAX | **PASS** | playerdata real `jrmcTpL = 899999927715687` com espelho `2147483647` |
| 5 | Próximo de LONG_MAX | **PASS (offline)** | round-trip exato de `Long.MAX_VALUE`; saturação em `gain`. **Não testado em jogo** |
| 6 | Save / load | **PASS** | ver §4.3 |
| 7 | Logout / login | **PASS** | clientes conectaram/desconectaram 3× mantendo saldo |
| 8 | Desligamento e reinício | **PASS** | kill + restart + login: saldo idêntico (§4.4) |
| 9 | NBT ausente/inconsistente | **PASS** | tag vazia → 0; `jrmcTpint=-5` → 0 e espelho corrigido |
| 10 | Migração de personagens existentes | **PASS (offline)** | `jrmcTplong → jrmcTpL` recuperado integralmente em 8 saves reais (`migrados=6, valor_alterado=2, falhas=0`); `9e18` preservado. Ver `BIGTP_B1_FIX_REPORT.md` §4. |

### 4.2 Estrutura persistida (arquivo real do servidor)

`world/playerdata/185c2048-2dcf-3535-b283-076368b5c897.dat`:

```
/ForgeData/PlayerPersisted/jrmcTpL   = 899999927715687   (TAG_Long)
/ForgeData/PlayerPersisted/jrmcTpint = 2147483647        (TAG_Int, espelho)
```

O composto `pres` é persistido pelo Forge como `ForgeData/PlayerPersisted`. A autoridade `long`
sobrevive ao save.

### 4.3 Sequência observada (sessão real)

| Hora | Evento | Saldo |
|---|---|---|
| 21:05:24 | compras de skill | 899.999.927.831.687 |
| 21:06:36 | racial +1 nível | 899.999.927.828.187 |
| 21:06:47 | racial +4 níveis (4 débitos) | 899.999.927.715.687 |
| 21:08–21:17 | 2 reincarnações, logout normal (`Stopping!`) | 899.999.927.715.687 |
| 21:17:58 | save gravado no logout | 899.999.927.715.687 |
| 21:24:35 | login (`SYNCPERIODIC n=0`) | 899.999.927.715.687 |
| 21:25:05 | segundo jogador entra | 0 (jogador novo) |

### 4.4 Desligamento abrupto + reinício

1. Snapshot do save, espera de autosave, `taskkill /F` no processo do servidor (PID 7184).
2. Save relido com o dumper: `jrmcTpL = 899999927715687` (intacto).
3. Servidor reiniciado: `Done (1,560s)!` às 21:28:28.
4. Login às 21:30:58 → `SYNCPERIODIC n=0 tp=899999927715687`.

**PASS** também para queda não limpa (o save de logout/autosave é atômico o bastante para este caso).

### 4.5 Compatibilidade autoridade × espelho

- Espelho sempre regravado junto da autoridade (`write`, `read`, `rewriteMirror`).
- Valor acima de `INT_MAX` → espelho satura em `2147483647`, consistente com o que os 54 sítios
  legados leem.
- Valor negativo armazenado é normalizado para 0 (não corrompe, não propaga).

### 4.6 B1 — Perda de TP na migração da implementação anterior (CORRIGIDO — ver `BIGTP_B1_FIX_REPORT.md`)

A implementação anterior presente neste repositório (`JRMCore-v1.3.51-bignum.jar` e a linhagem
`artifacts/JRMCore-v1.3.51-tp-long-*.jar` / `AUDITORIA_DBC/bigtp/dist/1.1.x`) grava o saldo de 64
bits em **`pres.jrmcTplong`** (L minúsculo) e mantém `jrmcTpint` saturado:

```
JRMCoreH.writeTP(nbt, long):
    nbt.func_74772_a("jrmcTplong", value)
    nbt.func_74768_a("jrmcTpint", saturateTP(value))
```

A nova implementação conhece apenas `jrmcTpL`, `jrmcTpint` e `jrmcTp`. Execução real do
`TpStore.read` sobre um composto no formato da versão anterior:

```
[bignum] jrmcTplong=9.000.000.000.000.000.000 jrmcTpint=2147483647
         -> read=2147483647  loss=8999999997852516353
```

Isso é **perda silenciosa de 8,999,999,997,852,516,353 TP** por jogador no primeiro login, sem erro,
sem log, sem aviso. O valor perdido é irrecuperável depois que o servidor gravar o save (o novo
`read` grava `jrmcTpL` e o espelho, e `jrmcTplong` fica órfão).

Prova adicional de que esse formato existe em saves reais deste projeto:
`world/playerdata/821b7707-…dat` contém `jrmcTplong = 0`; `nntdarkmp_copy/saves/Novo Mundo--/…`
contém `jrmcTpint = 2147483647` **sem** `jrmcTpL` (save saturado sem autoridade).

**Ação necessária antes de qualquer produção:** verificar qual JAR roda no servidor real e, se for
a linhagem `bignum`, migrar `jrmcTplong → jrmcTpL` (criptografia: `read` deve, quando `jrmcTpL`
ausente, usar `jrmcTplong` **antes** de `jrmcTpint`), em cópia do save, com conferência por jogador.

---

## 5. AUDITORIA DE REDE E MULTIPLAYER

### 5.1 Teste executado (2 clientes independentes, servidor dedicado)

| Verificação | Resultado | Evidência |
|---|---|---|
| Dois clientes simultâneos | **PASS** | `VulgoFerd joined` 21:24:35 e `Auditor2 joined` 21:25:05; ambos visíveis no chat do outro |
| Sincronização inicial no login | **PASS** | `SYNCPERIODIC n=0 tp=899999927715687` e `n=0 tp=0` |
| Isolamento entre jogadores | **PASS (observação)** | valores distintos ao mesmo tempo; sem estado estático de saldo no código |
| Atualização de TP em jogo | **PASS (gasto)** | 5× `SPENDSYNC site=racial` batendo com o `after` do `setCompat` |
| Envio de long completo | **PASS** | `Stats2Compat tp=899999927715687`, cliente recebe HUD (não inspecionado visualmente) |
| Reconexão após desconexão | **PASS** | cliente fechado e relançado 3×; saldo reenviado |
| Atualizações simultâneas de jogadores diferentes | **NOT TESTED** | exigiria segundo jogador com permissão para `/jrmctp` (sem console/op no servidor de teste) |
| Pacotes inválidos/malformados | **NOT TESTED** | sem harness de rede |
| Alteração de TP pelo cliente | **NOT TESTED (estático)** | pacote é unidirecional servidor→cliente; ganho via `handleData` vem do cliente (herdado) |
| Duplicação/perda de atualizações | **NOT TESTED** | sem contador de sequência nem teste de estresse |
| Mudança de dimensão | **NOT TESTED** | não exercitado |
| Entrada/saída simultânea sob carga | **NOT TESTED** | apenas 2 jogadores |

### 5.2 Autoridade do servidor

O servidor é a autoridade do saldo em todos os caminhos auditados: o cliente só recebe
`curTPLong` + espelho. A exceção herdada é o pacote de recompensa de minigame
(`handleData`), cujo valor nasce no cliente — mitigado pelo cap de 2e9 por evento.

### 5.3 Consequência operacional de B2

Servidor novo + cliente antigo = dessincronização de leitura do pacote (não é crash garantido, mas
os campos seguintes são lidos do lugar errado). Não existe versionamento de protocolo. O modpack
inteiro precisa ser redistribuído de uma vez.

---

## 6. MATRIZ DE COMPATIBILIDADE

| Ambiente | Testado? | Resultado |
|---|---|---|
| Windows 10 Pro 19045, x64, Oracle JRE 1.8.0_503 | **SIM** | funciona (cliente e servidor) |
| Windows 11 | **NÃO** | não declarado |
| Outro fornecedor de JVM 8 (OpenJ9, Zulu, Temurin) | **NÃO** | não declarado |
| JVM 32 bits | **NÃO** | não declarado — `long` funciona, mas sem teste |
| RAM de cliente 1 GiB / 2 GiB | **SIM (1,5 GiB)** | funciona |
| RAM de servidor 2 GiB | **SIM** | funciona com 2 jogadores |
| Instalação limpa do modpack | **NÃO** | não testado |
| Cliente que nunca usou BigTP | **SIM** | `Auditor2` (gameDir novo, sem saves) |
| Cliente com saves antigos | **SIM (parcial)** | save de servidor com `jrmcTpL` carregou correto |
| Cliente sem arquivos residuais | **SIM** | `nntdarkmp_testE` criado do zero (mods+config+bin) |
| Servidor de produção (número real de jogadores) | **NÃO** | desconhecido |

**Requisitos reais mínimos observados:** Java 8 64-bit e os três JARs do BigTP **no cliente e no
servidor**, com os nomes originais dos arquivos. Renomear JAR com prefixo (`aaa_…`) **não** é
requisito: prefixo de nome de arquivo é só ordenação alfabética do FML e não deve ser usado como
controle de ordem. Antes de subir cliente ou servidor, conferir que cada pasta `mods/` tem **um único
JAR por mod** (mesmo mod id/hash duplicado derruba o FML com `DuplicateModsFoundException`).

---

## 7. TESTES NUMÉRICOS

Executados sobre as **classes reais** do runtime (`bigtp.core.TpStore`) — log:
`AUDITORIA_FINAL/numeric-audit.log`. Harness: `AUDITORIA_FINAL/tools/audit/NumericAudit.java`.

### 7.1 Round-trip write/read

| Valor | Gravado | Lido | Espelho | Exato |
|---:|---:|---:|---:|---|
| 0 | 0 | 0 | 0 | ✅ |
| 1 | 1 | 1 | 1 | ✅ |
| 2.147.483.646 | 2.147.483.646 | 2.147.483.646 | 2.147.483.646 | ✅ |
| 2.147.483.647 | 2.147.483.647 | 2.147.483.647 | 2.147.483.647 | ✅ |
| 2.147.483.648 | 2.147.483.648 | 2.147.483.648 | 2.147.483.647 | ✅ |
| 4.294.967.296 | 4.294.967.296 | 4.294.967.296 | 2.147.483.647 | ✅ |
| 1.000.000.000.000 | 1.000.000.000.000 | 1.000.000.000.000 | 2.147.483.647 | ✅ |
| 9.000.000.000.000.000.000 | idem | idem | 2.147.483.647 | ✅ |
| 9.223.372.036.854.775.807 | idem | idem | 2.147.483.647 | ✅ |

Nenhum wraparound, nenhum truncamento.

### 7.2 Operações nos limites

| Operação | Resultado | Esperado |
|---|---|---|
| `gain(LONG_MAX-5, +1000)` | `9223372036854775807` | satura ✅ |
| `gain(0, +5.000.000.000)` | `2.000.000.000` | cap por evento ✅ |
| `spend(100, 500)` | `0` | piso ✅ |
| `spend(100, -50)` | `100` | delta negativo ignorado ✅ |
| `gain(100, -50)` | `100` | delta negativo ignorado ✅ |
| `legacyIntWrite(mirror MAX-1000)` saldo 9e18 | 8.999.999.999.999.999.000, delta 1000 | gasto exato ✅ |
| `legacyIntWrite(negativo)` saldo 9e18 | inalterado | guarda de wrap ✅ |
| `read(autoridade -123)` | `0`, espelho `0` | normalização ✅ |
| `addSaturated(LONG_MAX, 1)` | `LONG_MAX` | ✅ |
| `addSaturated(0, -1)` | `0` | ✅ |
| `addSaturated(LONG_MAX, LONG_MAX)` | `LONG_MAX` | ✅ |

**Comportamento quando excede LONG_MAX:** saturação em `Long.MAX_VALUE`, nunca wraparound.
**Abaixo de zero:** piso 0.

**Ressalva:** todos os valores foram testados no runtime, **não em jogo**. Apenas
`899.999.927.715.687` foi exercitado dentro do Minecraft. Valores próximos de `LONG_MAX` em jogo:
**NOT TESTED**.

---

## 8. TESTES DE REGRESSÃO

| Funcionalidade | Resultado | Evidência |
|---|---|---|
| Compra/aprendizado de skill (76 eventos) | **PASS** | 76 linhas `SKILLSYNC`, cada uma batendo com o `after` do `setCompat` |
| Skill racial (custo de TP) | **PASS** | 5 débitos, 5 `SPENDSYNC site=racial` |
| Reincarnação (2×) | **PASS** | `Character reset` + `reincarnated`, saldo preservado |
| Atributos / upgrade | **NOT TESTED** | mecanismo novo (`AttributeCost`, `affordUpgrade`) não exercitado em jogo |
| Técnica com custo de TP (`handleTech`) | **NOT TESTED** | 0 linhas `site=tech` |
| Recompensa de quad/minigame (`handleQuad`) | **NOT TESTED** | 0 linhas `site=quad` |
| `/jrmc accept` (mestre) | **NOT TESTED** | 0 linhas `site=cmd` |
| Comando `/jrmctp` | **PASS (parcial)** | caminho usa `spendTracked`+`Stats2Compat`; sem linha própria por desenho |
| HUD / interfaces | **NOT TESTED visualmente** | 35 sítios reescritos; nenhum pixel inspecionado nesta auditoria |
| NPC / NPCDBC | **PASS (boot)** | NPCDBC carrega sem erro; `DBCData` patchado (1 sítio) |
| CustomNPCs | **PASS (boot)** | carrega; nenhuma classe tocada |

---

## 9. TESTES DE CARGA E DESEMPENHO

**NÃO EXECUTADOS.** Não há TPS, MSPT, CPU, GC, memória, latência de TP nem comportamento de
`save-all` medidos. Motivo: o servidor de teste foi iniciado com `stdin` fechado (sem console para
`/forge tps`), não há gerador de carga nem bots, e o máximo atingido foi 2 jogadores.

O que se pode afirmar com evidência:

- 2 jogadores simultâneos por ~10 min: nenhuma exceção relacionada ao BigTP.
- Servidor sobe em 1,5–2,9 s com os três JARs.
- **Custo conhecido:** `syncClientPeriodic` envia um pacote por jogador a cada 40 chamadas (~2 s) e
  o log de diagnóstico grava em disco a cada escrita legada (§11.1).

**Nenhuma afirmação de capacidade de jogadores é feita neste relatório.**

---

## 10. INTEGRIDADE DOS JARs

Log completo: `AUDITORIA_FINAL/jar-integrity.txt`.

| Jar | CRC do zip | Entradas | Removidas | Adicionadas |
|---|---|---|---|---|
| JRMCore | OK | 1013 → 1019 | 0 | 6 (`bigtp/core/*`) |
| NPCDBC | OK | 1431 → 1437 | 0 | 6 (`bigtp/core/*`) |
| DragonBlockC | OK | 3303 → 3303 | 0 | 0 |

- Versões de classe: JRMCore 345 classes em major 50 (Java 6, original) + 6 em major 52;
  NPCDBC 510 em 52; DBC 838 em 50. **Todas ≤ 52** (Java 8) — nenhuma classe em versão futura.
- `META-INF/MANIFEST.MF` presente nos três; `mcmod.info` presente no NPCDBC; recursos, mixin configs,
  refmaps e access transformers copiados sem alteração (nenhuma entrada removida).
- **Classes duplicadas no classpath:** `bigtp/core/*` existe nos dois JARs (JRMCore e NPCDBC).
  Comparação byte a byte: **6 de 6 idênticas** hoje. Risco estrutural: se um dia divergirem, a que
  carregar primeiro vence — sem aviso.
- DragonBlockC **não referencia `bigtp`** (0 classes) — correto, é só exibição.
- Verificação estrutural do projeto: 510 e 838 classes parseadas, 0 falhas; 0 métodos reprovados no
  `BasicVerifier`; veredito `10 passed, 0 failed` por JAR.
- **Verificação da JVM real:** as classes foram carregadas e executadas pelo HotSpot 8 em três
  sessões (servidor + 2 clientes) sem `VerifyError`, `NoSuchMethodError`, `NoSuchFieldError`,
  `IncompatibleClassChangeError` ou `ClassFormatError`. `-Xverify:all` explícito não foi executado
  contra o classpath do Forge (**BLOCKED**).

### 10.1 Reprodutibilidade — PASS

Build limpo em cópia isolada (`AUDITORIA_FINAL/repro/`, sem `build/` nem `dist/` prévios):

```
REPRO_EXIT=0
=== 37 passed, 0 failed ===        (unitários)
=== 10 passed, 0 failed ===        (verificador JRMCore)
=== 10 passed, 0 failed ===        (verificador NPCDBC)
```

Hashes produzidos **idênticos** aos auditados:

```
3fdbf8c5…c54e  DragonBlockC-v1.4.85-bigtp-rebuild.jar
cdbcdd44…219e  JRMCore-v1.3.51-bigtp-rebuild.jar
f742a7d4…18ed  npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar
```

O pipeline valida o SHA-256 das entradas, recusa entrada já patchada, recusa sobrescrever saída e
aborta sem gerar JAR quando uma regra não casa com o bytecode esperado.

---

## 11. ERROS ENCONTRADOS

### 11.1 Escritas `setCompat` inexplicadas a 2/s (NÃO RESOLVIDO)

```
21:08:22.823 setCompat(jrmcTpint) newValue=2147483647 before=0 after=2147483647 mirror=2147483647
21:08:23.322 setCompat(jrmcTpint) newValue=2147483647 before=0 after=2147483647 mirror=2147483647
…
```

- 7.079 linhas de `setCompat` no log (a maioria deste padrão), ~2 por segundo, desde 24/11 23:23.
- `before=0` indica que o composto atingido **não tem `jrmcTpL`** — é um composto novo/temporário,
  não o `pres` do jogador. Não há corrupção observada, mas a origem **não foi identificada**.
- Custo: cada linha abre/fecha `bigtp-debug.log` na thread do servidor. O arquivo chegou a 999 KB.
- **Classificação: risco de desempenho e de diagnóstico, não de dados.**

### 11.2 Vazamento de memória em `TpAccess` (código)

`SYNC_TICKS` e `PROBE_TICKS` nunca removem entradas; cada login mantém um `EntityPlayer` vivo para
sempre. Em servidor com muitos logins por dia é crescimento monotônico.

### 11.3 Log de diagnóstico sem limite

`bigtp-debug.log` cresce sem rotação. Em produção vira um problema de disco e de custo de I/O.

### 11.4 Erros de runtime observados no servidor (pré-existentes)

- `ClassCastException: kamkeel.npcdbc.mixins.late.NPCDBCLateMixins cannot be cast to
  IMixinConfigPlugin` e `AnalyzerException` do UniMixins — aparecem no boot, não impedem o servidor.
- `IOException: Forçado o cancelamento de uma conexão` no logout do cliente — comportamento normal
  do Netty quando o cliente fecha.
- Nenhuma exceção atribuível ao BigTP em nenhuma das sessões.

### 11.5 HUD não validado

35 sítios de desenho passaram a ler `curTPLong:J`, mas o layout não foi inspecionado. Um número de
até 19 dígitos pode vazar da caixa. **NOT TESTED.**

---

## 12. EVIDÊNCIAS E CAMINHOS

Pacote completo: `BIGTP_RELEASE_READINESS_EVIDENCE.zip` (raiz do projeto).

| Evidência | Caminho |
|---|---|
| Este relatório | `BIGTP_RELEASE_READINESS_REPORT.md` |
| Ambiente | `AUDITORIA_FINAL/environment.txt` |
| Git / procedência | `AUDITORIA_FINAL/git-info.txt` |
| SHA-256 dos JARs | `AUDITORIA_FINAL/sha256-artifacts.txt` |
| Integridade dos JARs | `AUDITORIA_FINAL/jar-integrity.txt` |
| Testes numéricos | `AUDITORIA_FINAL/numeric-audit.log` |
| Testes de migração | `AUDITORIA_FINAL/migration-audit.log` |
| Build reprodutível | `AUDITORIA_FINAL/repro-build.log` |
| Testes unitários | `AUDITORIA_FINAL/unit-tests.log` |
| Verificação dos JARs | `AUDITORIA_FINAL/verifier.log` |
| Log do servidor (sessão) | `AUDITORIA_FINAL/logs/server-last_run.log` |
| Log de TP do servidor | `AUDITORIA_FINAL/logs/bigtp-debug.log` |
| Log do cliente 1 | `AUDITORIA_FINAL/logs/client1-mp.log` |
| Log do cliente 2 | `AUDITORIA_FINAL/logs/client2-mp.log` |
| Log do cliente após restart | `AUDITORIA_FINAL/logs/client1-restart.log` |
| Dump do playerdata | `AUDITORIA_FINAL/logs/playerdata-before-restart.txt`, `playerdata-after-restart.txt` |
| Harness de auditoria | `AUDITORIA_FINAL/tools/audit/*.java`, `AUDITORIA_FINAL/tools/nbt_dump.py` |

---

## 13. ITENS NÃO TESTADOS

1. Carga real (TPS, MSPT, GC, memória, CPU) e número de jogadores do servidor.
2. Sessão longa (>30 min) com muitos jogadores e `save-all` sob carga.
3. Valores próximos de `LONG_MAX` **em jogo**.
4. Técnica com custo de TP (`site=tech`), quad (`site=quad`), `/jrmc accept` (`site=cmd`).
5. Upgrade de atributos (`AttributeCost`), especialmente o botão ×1000.
6. HUD e telas com o número de 64 bits (layout, overflow visual).
7. Migração de um save **real** da implementação anterior (o harness prova o defeito, não a correção).
8. Pacotes malformados / cliente malicioso.
9. Dimensão/respawn/dragão (cópia de dados entre entidades).
10. Outro SO, outra JVM, instalação limpa, hardware diferente.
11. `-Xverify:all` explícito com classpath completo do Forge.
12. Regressão de NPCs/CustomNPCs em uso (só o boot foi verificado).

---

## 14. RISCOS CONHECIDOS

| Risco | Probabilidade | Impacto | Mitigação necessária |
|---|---|---|---|
| Perda de TP acima de INT_MAX ao migrar de `bignum` | Alta (se o servidor real usa essa linhagem) | Catastrófico por jogador | migrar `jrmcTplong` explicitamente, em cópia, com relatório por jogador |
| Cliente sem o JAR novo dessincroniza | Certa, se o modpack não for redistribuído | Jogadores não entram / valores errados | distribuir o pack completo e bloquear versões antigas |
| Addon de terceiro que grava `jrmcTpint` | Média | escrita ignorada ou saldo errado | inventariar addons; só NPCDBC foi patchado |
| Ganho por minigame vindo do cliente | Herdada | até 2e9 por pacote | revisar em servidor público |
| Vazamento de `EntityPlayer` em `TpAccess` | Certa com uptime longo | memória | limpar mapas no logout (correção de código) |
| Log de diagnóstico crescendo sem rotação | Certa | disco/I/O | rotação ou desativar em produção |
| HUD com número de 19 dígitos | Média | cosmético | validar e ajustar layout |
| Sem dados de carga | — | desconhecido | teste de carga antes de abrir |

---

## 15. PLANO DE ROLLBACK

### 15.1 Antes de instalar (obrigatório)

1. Backup completo do mundo e de `world/playerdata/` (zip datado).
2. Backup dos JARs atuais de JRMCore, DBC e NPCDBC **exatamente como estão** em produção.
3. Registrar SHA-256 de cada JAR em produção e de cada `playerdata` antes da troca.

### 15.2 Voltar aos JARs anteriores

1. Parar o servidor.
2. Restaurar os três JARs originais em `mods/` (remover os `-bigtp-rebuild.jar`; nunca manter dois
   JARs do mesmo mod id — o FML aborta com `DuplicateModsFoundException`).
3. Restaurar o mundo/`playerdata` do backup feito no passo 1.
4. Subir o servidor e conferir o saldo de 2–3 jogadores com `/jrmctp`.

### 15.3 Rollback **sem** restaurar o save (atenção)

O JAR novo grava `jrmcTpL` e deixa `jrmcTpint` saturado. Os JARs antigos:

- linhagem `bignum`: leem `jrmcTplong` (ausente) → precisam de conversão prévia
  `jrmcTpL → jrmcTplong`;
- build original: leem `jrmcTpint` → **todos os jogadores acima de 2.147.483.647 voltam para
  2.147.483.647**, e o excedente é perdido na gravação seguinte.

Portanto: **rollback sem conversão de dados não é seguro.** O caminho seguro é sempre restaurar o
backup do save junto com os JARs.

### 15.4 Conversão de ida (bignum → novo), quando aplicável

Para cada `world/playerdata/*.dat`, antes de subir o servidor novo:

1. Ler `jrmcTplong` (TAG_Long); se presente e `jrmcTpL` ausente, gravar `jrmcTpL` com o mesmo valor.
2. Recalcular `jrmcTpint = min(valor, 2147483647)`.
3. Validar contagem de jogadores e soma total antes/depois.
4. Só então iniciar o servidor.

Ferramentas de leitura usadas nesta auditoria: `AUDITORIA_FINAL/tools/nbt_dump.py`.

---

## 16. CONCLUSÃO FUNDAMENTADA

O núcleo do BigTP está **bem construído**: a lógica de saturação é correta, o delta legado funciona
inclusive com espelho saturado, o build é reprodutível byte a byte, os JARs são íntegros, e os testes
em jogo cobriram com sucesso persistência, logout/login, queda abrupta + reinício, dois clientes
simultâneos isolados e 76 eventos de compra de skill + 5 débitos raciais.

Mas prontidão para produção não se mede pelo que passou, e sim pelo que pode falhar com jogadores
reais. Três coisas impedem o aval:

1. **Perda silenciosa de TP na migração.** Reproduzida: um save da implementação anterior
   (`jrmcTplong = 9e18`) é lido como `2.147.483.647`. São 9 quintilhões de TP evaporando sem erro.
   Enquanto isso não for corrigido e testado em cópia de save real, não há como confiar o mod aos
   jogadores.
2. **Quebra de protocolo.** O pacote de estatísticas mudou de tamanho; cliente antigo dessincroniza.
   É administrável, mas exige redistribuição total do pack e bloqueio de versões antigas.
3. **Ausência de evidência de carga.** Não existe uma única medição de TPS/MSPT/GC com o número de
   jogadores do servidor, nem teste de longa duração. Para um mod que intercepta todo o caminho de TP
   a cada tick, isso é requisito, não polimento.

Também ficaram sem teste caminhos que gastam TP de verdade (técnica, quad, `/jrmc accept`) e todo o
sistema de atributos — justamente os pontos onde a arquitetura de delta é mais frágil.

**Veredito: NOT READY FOR PRODUCTION.** Com B1 corrigido e testado, B2 endereçado no processo de
distribuição, os caminhos de gasto restantes exercitados, o vazamento de memória e o log sem rotação
tratados, e um teste de carga executado, a implementação tem base técnica para ser reavaliada — e
provavelmente aprovada com condições.

---

### Assinatura da auditoria

- Código do mod alterado durante a auditoria: **não**
- JARs substituídos: **não**
- Commits/push: **não**
- Mundo de produção usado: **não** (somente `AUDITORIA_DBC/BigTP_Test_Server`)
- Todo artefato de evidência é reproduzível a partir dos comandos e caminhos citados.

---

## 17. ADDENDUM — Correção B1 (2026-11-26)

B1 foi corrigido na branch `fix/b1-jrmcTplong-migration`. Detalhes completos em
`BIGTP_B1_FIX_REPORT.md`. Resumo:

- Precedência de leitura: `jrmcTpL → jrmcTplong → jrmcTpint → jrmcTp → 0`, com validação de
  tipo NBT e diagnóstico em conflito.
- `migrate()` explícito, idempotente, preserva a chave antiga para rollback.
- `write()` sincroniza `jrmcTplong` apenas quando já existe como TAG_Long (mundos novos não
  ganham a chave).
- 15 testes novos; build `PASSED: 45, FAILED: 0`; verificadores `10 passed, 0 failed`.
- Migração real de 8 playerdata: `migrados=6, valor_alterado=2, falhas=0`, `9e18` preservado.
- Novos JARs: `b9971467…` (JRMCore), `770b0146…` (NPCDBC), `3fdbf8c5…` (DBC, inalterado).
- Smoke test em jogo: linkage de runtime OK (sem erros de classe); login não completou por
  timeout de handshake modded não relacionado ao BigTP (addon kamkeel). Veredito global continua
  **NOT READY FOR PRODUCTION** (B2, B3 e demais bloqueadores intactos).
