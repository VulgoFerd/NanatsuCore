> **HISTÓRICO — SUPERADO PELA HOMOLOGAÇÃO FINAL DE 06/12/2026.** Contagens e hashes deste
> documento referem-se à rodada de 2026-12-04. A referência atual é `FINAL_HOMOLOGATION_REPORT.md`
> e `FINAL_FREEZE_REPORT.md`. Hashes finais dos JARs: JRMCore `cb182310…d48d5e3` (2.583.343 B),
> NPCDBC `bb7f4380…c0e31db` (5.160.642 B), DragonBlockC `3fdbf8c5…09c54e` (15.177.093 B).

# Resultados de teste — NanatsuCore / BigTP (2026-12-04)

Só entra aqui o que foi **executado** nesta rodada, com o comando e o número real. O que não foi
executado está listado em §6, sem ser apresentado como aprovado.

Ambiente: Windows 10 Pro, 4 núcleos lógicos, 14,9 GB RAM; `javac` 17.0.20.1 (alvo `--release 8`),
`java` 1.8.0_503 64-bit.

---

## 1. Build completo

```bash
cd BIGTP_REBUILD
bash tools/build.sh
echo $?      # 0
```

Etapas: hash dos 3 JARs de `originals/` → compilação → inventário de sítios → testes →
patch em `build/staging/` → verificação → movimento para `dist/`.

Resultado: **EXIT=0**, sem `[FAIL]` do patcher.

---

## 2. Testes automatizados (offline, sem Minecraft)

```bash
java -Xverify:all -cp "build/classes;build/stub-classes;build/patcher-classes;build/test-classes;<ASM>" \
     bigtp.tests.TestRunner
```

```text
PASSED: 88
FAILED: 0
```

88 casos, **88 aprovados, 0 reprovados** (build atual; a tabela é lida do `logs/unit-tests.log`):

| Grupo | Casos |
|---|---:|
| `store` (persistência, espelho, Long.MAX) | 19 |
| `migrate` (dados antigos) | 15 |
| `ingress` (valor de TP da recompensa) | 10 |
| `protocol` (versão e tamanho do pacote) | 9 |
| `log` (suíte, diretório, rotação, colapso) | 7 |
| `access` (ciclos de vida, expiração em escala) | 7 |
| `guard`/`patch` (regras e forma do bytecode) | 11 |
| `cost` (fórmula de 64 bits) | 4 |
| `round` (não finitos, bytecode distribuído) | 3 |
| `parity` (GUI × cobrança) | 3 |
| **total** | **88** |

O teste do log desativado roda em JVM separada e não entra nesta contagem (ver §2.1).

Os 4 desta rodada: `protocol: a frame ending inside the payload is refused`,
`ingress: a replay cannot exceed one event per call`,
`ingress: a stale saturated legacy write is a no-op`,
`ingress: accepted gains are logged`.

Casos relevantes para os critérios de aprovação:

- `store: mirror write cannot override the authority` — escrever `jrmcTpint` direto **não** altera o
  saldo de 64 bits; prova que o INT não sobrescreve o LONG.
- `store: Long.MAX_VALUE round trip`, `store: a negative balance cannot be produced`.
- `migrate: *` (12 casos, já existentes) — `jrmcTplong` em 2^31, 2^32, 9e18, `Long.MAX`, zero,
  negativo, tipo errado, idempotência, sincronização para rollback.
- `access: 5000 lifecycles do not leak` — 5.000 ciclos flag→consume→forget; mapa volta a 0.
- `access: 2000 stale entries expire in one sweep`.
- `log: rotates at the size limit`, `log: collapses repeated lines`,
  `log: creates a missing directory`, `log: an unwritable path never throws`.
- `protocol: *` — aceita v2; recusa frame truncado (inclusive **um byte abaixo do tamanho total**),
  pacote stock sem magic, v1, v3 e versão absurda; registra a recusa no log.
- `ingress: a replay cannot exceed one event per call` — três requisições com `Integer.MAX_VALUE`
  somam três tetos, nunca um múltiplo maior; `a stale saturated legacy write is a no-op` — escrita
  legada absoluta com o espelho saturado não altera a autoridade.
- `ingress: an invalid amount cannot raise the balance` — negativo, zero, `Integer.MIN_VALUE`
  ignorados; `Integer.MAX_VALUE` limitado a 2e9.
- `guard: *` e `patch: *` (11 casos, já existentes) — forma do bytecode de `handleData` antes de
  qualquer reescrita.

`-Xverify:all` estava ativo na execução inteira da suíte.

### 2.1 Log desativado (JVM separada)

```bash
java -Xverify:all -Dbigtp.log=0 -cp "build/classes;build/stub-classes;build/test-classes" \
     bigtp.tests.DisabledLogTest
```

```text
PASS log: -Dbigtp.log=0 disables the diagnostic file
```

Precisa de JVM separada porque a flag é lida uma única vez na inicialização da classe.

---

## 3. Verificação estrutural dos JARs (`TpVerifier`)

| JAR | Classes lidas | Classes reprovadas | Métodos com falha | Checagens |
|---|---:|---:|---:|---|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | 362 | 0 | 0 | **51 passed, 0 failed** |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | 521 | 0 | 0 | **11 passed, 0 failed** |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | 838 | 0 | 0 | **11 passed, 0 failed** |

Checagens por JAR: parse de todas as classes, versão de classe ≤ 52 (Java 8), análise de fluxo
(ASM `BasicVerifier`) em todo método, nenhuma entrada original removida, runtime injetado apenas
onde é referenciado, contrato do patch (`curTPLong:J`, construtor `(JIB[I)V`, `writeLong`/`readLong`,
`handleStats2L`, `Stats2L`, `gainTracked`/`spendTracked`, `Stats2Compat` com descritor original,
3 pushes de 64 bits, `handleData` → `gainCompat` 1×, 2 mensagens de 64 bits, 2 ramos "wasted"
neutralizados, HUD lendo `curTPLong`).

Checagens novas desta rodada:

- `PStats2.toBytes writes the protocol magic before the payload` — PASS
- `PStats2.toBytes writes the protocol version before the payload` — PASS
- `PStats2.fromBytes validates the header before reading the payload` — PASS
- `PStats2.fromBytes validates the full frame size (header + body)` — PASS
- `no TP write outside handleData is fed by a client-parsed amount` — PASS (0 sítios)

`TpVerifier` prova validade de bytecode e presença do patch. **Não** prova comportamento em jogo.

---

## 4. Verificação pela JVM (`-Xverify:all` com classpath do Forge)

As classes de Minecraft usam nomes MCP, que só existem depois do remapeamento do FML, então a
verificação de classe só é possível para classes que não referenciam Minecraft por nome MCP —
justamente o pacote de rede:

```bash
java -Xverify:all -cp ".;dist/JRMCore-v1.3.51-bigtp-rebuild.jar;\
forge-1.7.10-10.13.4.1614-universal.jar;minecraft_server.1.7.10.jar" LoadCheck \
  JinRyuu.JRMCore.p.JRMCorePStats2 'JinRyuu.JRMCore.p.JRMCorePStats2$Handler'
```

```text
VERIFIED JinRyuu.JRMCore.p.JRMCorePStats2        <- dist/JRMCore-v1.3.51-bigtp-rebuild.jar
VERIFIED JinRyuu.JRMCore.p.JRMCorePStats2$Handler <- dist/JRMCore-v1.3.51-bigtp-rebuild.jar
```

`bigtp.core.TpAccess` e demais classes do runtime referenciam `net.minecraft.entity.Entity` (nome
MCP) e **não** podem ser carregadas fora do FML; para elas a evidência é a análise ASM do
verificador.

---

## 5. Inspeção de bytecode (estática)

| Verificação | Comando | Resultado |
|---|---|---|
| Cabeçalho do pacote no fio | `javap -p -c JinRyuu/JRMCore/p/JRMCorePStats2.class` | `ldc 1112821810 (0x42545032)`+`writeInt`, `ldc 2`+`writeInt`, depois `writeLong(curTPLong)` |
| Validação antes da leitura | idem | `readableBytes`→`checkMinimumSize`, `readInt`→`checkMagic`, `readInt`→`checkVersion`, só então `readLong` |
| Nenhum JAR toca `S1DPacketEntityEffect` | `unzip -l dist/*.jar \| grep -c S1DPacketEntityEffect` | 0 / 0 / 0 |
| Único valor de TP vindo do cliente | verificador | `handleData` → `gainCompat` 1×; 0 escritas de TP alimentadas por `parseInt` fora dele |

---

## 6. Testes que NÃO foram executados

Não são falhas do projeto; são limites do ambiente. Nenhum deles é apresentado como aprovado.

| # | Teste | Motivo |
|---|---|---|
| N1 | Multiplayer com 3–20 jogadores (TPS, MSPT, GC, RAM) | fora do escopo desta rodada por instrução; a máquina já não sustenta 3 clientes (2,26 GB livres com servidor + 2 clientes) |
| N2 | Sessão longa (> 30 min) com os JARs desta rodada | não executada |
| N3 | In-game com um jogador usando os JARs desta rodada | **parcialmente executada depois deste quadro** — servidor + login + HUD não lida por falta de entrada permitida; ver §9 |
| N4 | Aplicação real de efeito de poção com AM2 e cliente conectado | **executado em 2026-12-05** em servidor dedicado com RCON (ver §10.6) |
| N5 | Migração de playerdata real | a ferramenta existe e é testada; a execução sobre save real não foi feita nesta rodada |
| N6 | HUD/telas inspecionadas visualmente | não executado |
| N7 | Cliente antigo contra servidor novo | exigiria montar um cliente stock; o comportamento está descrito a partir do formato do fio |
| N8 | Instalação limpa do modpack em outra JVM/SO | não executado |

Consequência direta: **não há evidência de capacidade multiplayer** e não há teste de fumaça do
pacote novo em jogo. O que existe é: protocolo validado offline em 8 cenários, testado no bytecode
gerado e verificado pela JVM; suíte de 74 casos verde.

---

## 7. Hashes dos artefatos

| Arquivo | Bytes | SHA-256 |
|---|---:|---|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | 2.582.928 | `ba14cbf6c0d80a3195bdce6b131fcc67d9e0eb5d1950884d79ae744faa336198` |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | 5.160.291 | `ad395c0429a244f810102bd5451014f512102a6b7a91ac6d963155fbf5156dff` |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | 15.177.093 | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` |

Build determinístico (timestamp fixo e ordem ordenada): duas execuções consecutivas de
`tools/build.sh` com os mesmos `originals/` produziram estes mesmos hashes.

---

## 8. Migração de playerdata em cópia (executada nesta rodada)

Entrada: cópia de `AUDITORIA_DBC/AM25_Test_Server/_backup_playerdata_20261203_210200/playerdata`
(5 arquivos) em `/tmp/pd_in`; saída em `/tmp/pd_out`.

```bash
java -cp "build/tool-classes;build/classes" bigtp.migrate.PlayerdataMigration \
     --in /tmp/pd_in --out /tmp/pd_out --apply --report /tmp/pd_report.txt
```

```text
resumo: arquivos=5 migrados=1 valor_alterado=1 ignorados=0 falhas=0
```

| Arquivo | `jrmcTpint` / `jrmcTplong` antes | `jrmcTpL` depois | Outras chaves |
|---|---:|---:|---|
| `185c2048-…` | 2.147.483.647 / 899.998.438.457.555 | **899.998.438.457.555** | intactas |
| `5ed16a47-…` | 522.000.000 | 522.000.000 | intactas |
| `3fe964d7-…`, `c9723cc3-…`, `821b7707-…` | 0 | 0 | intactas |

`sha256sum` dos 5 arquivos de origem comparado antes e depois: **idêntico** — a origem não foi
tocada.

---

## 9. Homologação individual em jogo (2026-12-04, 1 jogador)

Roteiro de `HOMOLOGATION_SINGLE_PLAYER.md` executado sobre uma **cópia** do servidor de teste,
com os 3 JARs de `dist/` (hashes de §7) nos dois lados. **Um único jogador** (`max-players=1`);
nenhum teste de carga.

Ambiente montado: `AUDITORIA_DBC/HOMOLOG_SINGLE_PLAYER` (cópia de `BigTP_Test_Server`, sem tocar
no original), porta **25566** (a 25565 estava ocupada por outro processo do sistema), `online-mode=false`,
`-Xmx3G -Dbigtp.log=1`, Java 1.8.0_503. Cliente: `nntdarkmp_testD`, `-Xmx2G`, `FMLTweaker`,
`--server 127.0.0.1 --port 25566 --username TestPlayer`.

### 9.1 Resultado item a item

| # | Ação | Resultado | Evidência |
|---|---|---|---|
| 0.1 | `check_mods_duplicados.sh` | **PASS** | 14 pastas `mods/` sem duplicata (1 JAR por mod) |
| 0.2 | hashes dos 3 JARs nos dois lados | **PASS** | servidor e cliente com `5eb8b074…`, `7069bfa9…`, `3fdbf8c5…` |
| 0.3 | SHA-256 do JAR do Ars Magica 2 nos dois lados | **PASS** | `be425660daa136a83c5c736544862507e2d153464a4b0bca72315f91a7f369df` nos dois |
| 0.4 | mundo copiado, hash registrado | **PASS** | cópia; `level.dat` = `0253d3bb…` (original intocado) |
| 0.5 | subir com `-Dbigtp.log=1` | **PASS** | `bigtp-debug.log` criado no primeiro login (02:56:03) |
| 1.1 | servidor dedicado | **PASS** | `Done (2,605s)` e, após reinício, `Done (7,107s)`; nenhum `DuplicateModsFoundException` |
| 1.2 | versão do protocolo no log | **PASS** (com ressalva de momento) | `02:56:03.663 PROTOCOL protocol v2 (magic 0x42545032, supported 2..2, header 8 bytes)`; repetida em `03:01:28.484`. **Não** sai no boot: sai quando `TpAccess` carrega, no primeiro login |
| 1.3 | transformação do AM2 com o mod instalado | **PASS** | servidor registrou `Core: Altering definition of net.minecraft.network.play.server.S1DPacketEntityEffect` (02:36:07), além de `PotionEffect` (02:35:55) e `World` (02:35:32) |
| 2.1 | entrar com o personagem de teste | **PASS** | `Client protocol version 2`, `Client attempting to join with 42 mods`, `Attempting connection with missing mods []`, `Server side modded connection established`, `TestPlayer joined the game` |
| 2.2 | saldo na HUD e em `/jrmctp` | **NÃO VERIFICADO** | HUD não lida (sem entrada sintética); o saldo do servidor era 0 em §2.3 e no `.dat` (§5.4) — consistente, mas a tela não foi vista |
| 2.3 | `SYNCPERIODIC` no `bigtp-debug.log` | **DIVERGE DO ROTEIRO** | só `n=0,1,2` por sessão (0,25–0,43 s entre eles) e mais nada até o fim da sessão; no lugar, `setCompat(jrmcTpint)` a cada ~1 s. Ver §9.2 |
| 3.2 | `/jrmctp -1000` (gasto) | **PASS** | `TP take away 1000 success TestPlayer`; saldo 1000 → 0 no `.dat` |
| 3.3 | `/jrmctp 1000` (ganho) | **PASS** | `TP adding 1000 success for TestPlayer`; `jrmcTpL = 5000` após novo `+5000` |
| 3.1 | ganho por caminho legítimo (regen/level-up/quest) | **NÃO EXECUTADO** | exigiria jogar; o caminho de pacote ficou coberto offline |
| 3.4 | compra tipo 80 | **NÃO EXECUTADO** | exige `ssurl/ssc` configurados e o fluxo de compra |
| 3.5 | gasto em técnica / `handleTech` / `handleQuad` | **NÃO EXECUTADO** | exige GUI do jogo |
| 4.1 | passar de `Integer.MAX_VALUE` | **PASS** (com ressalva de sintaxe) | o comando limita **o valor do argumento** a `getMaxTP()`; dois `+2147483647` deram `jrmcTpL = 4294970330`, sem sinal negativo |
| 4.2 | HUD e tela de status com valor de 64 bits | **FALHOU** | cliente crashou com `StatSheetGui.func_73876_c` → `JRMCoreH.round` → `NumberFormatException`; ver §9.7.2 |
| 4.3 | gastar 1 ponto de atributo nesse estado | **NÃO EXECUTADO** | depende da GUI que crasha em 4.2 |
| 4.4 | reconectar com saldo de 64 bits | **PASS** | `save-all` gravou `jrmcTpL = 4294970330`; valor sobreviveu ao logout e ao reinício |
| 5.1 | logout grava playerdata | **PASS** | ao parar o servidor, `world/playerdata/bb77495a-….dat` (1.345 B, 02:57) com `jrmcTpL = 0` |
| 5.2 | reconectar | **PASS** | novo login em 03:01:28, sem `Disconnect` nem erro de protocolo |
| 5.3 | parar e subir o servidor | **PASS** | segundo boot `Done (7,107s)`; saldo lido no log (`tp=0`) igual ao de antes |
| 5.4 | inspecionar o `.dat` (dry-run) | **PASS** | `jrmcTpL: TAG_Long = 0`, `jrmcTpint: TAG_Int = 0`, `jrmcTplong: absent`, `divergencia: false`, `outras chaves intactas: true`, `falhas=0` |
| 6.1–6.4 | migração de dados antigos | **já executado em cópia** (§8) | 5 arquivos, 1 migrado, 0 falhas; origem com hash idêntico |
| 7.1 | `PROTO` nos logs | **PASS** | 0 linhas `PROTO ` no `bigtp-debug.log`; nenhum `ProtocolException` no cliente |
| 7.2 | `INGRESS NOT_POSITIVE`/`CAPPED` | **PASS** | 0 ocorrências em operação normal |
| 7.3 | rotação do log | **PARCIAL** | arquivo em 14.456 B, não chegou ao limite; a rotação só tem a evidência offline (§2) |
| 7.4 | `-Dbigtp.log=0` em jogo | **NÃO EXECUTADO** | coberto só pelo teste em JVM separada (§2.1) |
| 7.5 | cliente novo × servidor antigo | **NÃO EXECUTADO** | exigiria montar servidor stock; comportamento descrito só pelo formato do fio |

### 9.2 Item 2.3 — `SYNCPERIODIC` para em n=2: **intencional**, o roteiro é que estava errado

O código (`TpAccess.syncClientPeriodic`) só escreve a linha nas três primeiras chamadas:

```java
int n = state.syncCalls++;
if (n < 3) {
    debug("SYNCPERIODIC n=" + n + " tp=" + readP(player));
}
if (n < 100 || n % 40 == 0) {
    syncClient(player);   // <- o push continua acontecendo
}
```

O `register` de debug é um **guarda de volume de log**: sem ele, cada jogador geraria até 100 linhas
idênticas por login. O envio em si continua nas 100 primeiras chamadas e depois a cada 40 — é isso
que aparece no log como `setCompat(jrmcTpint)` a cada ~1 s (o push vira escrita do espelho). O
`syncCalls` reinicia em cada login (o estado por UUID é descartado no logout), e foi o que se viu:
`n=0,1,2` de novo em 03:01:29.

**Conclusão:** não é bug; o critério do roteiro ("linhas com `tp=` nos primeiros ~100 ticks e depois
a cada 40") descrevia um log que o código nunca prometeu. O roteiro foi corrigido. O observado foi:

```text
02:56:04.017 SYNCPERIODIC n=0 tp=0
02:56:04.413 SYNCPERIODIC n=1 tp=0
02:56:04.843 SYNCPERIODIC n=2 tp=0
(silêncio até 02:57 e novamente até o servidor parar)
```

Depois disso o log recebe `setCompat(jrmcTpint) newValue=0 before=0 after=0 mirror=0` cerca de uma
vez por segundo, durante toda a sessão. Não há erro, exceção ou recusa: o saldo lido pelo servidor
permaneceu 0 e o `.dat` saiu com `jrmcTpL = 0`. Fica registrado como **divergência entre roteiro e
comportamento observado**, sem alteração de código nesta rodada.

### 9.3 Por que 3.x e 4.x não rodaram na primeira passada

> **Atualização (mesma data):** com RCON os comandos rodam sim — o §9.7 traz os resultados de
> 3.2, 3.3, 4.1, 4.2 e 4.4. O texto abaixo fica como registro da primeira tentativa.

Os comandos `/jrmctp` são de jogador. As três formas de executá-los sem tocar no mouse/teclado do
usuário não estavam disponíveis:

1. digitar no cliente — proibido (entrada sintética);
2. console do servidor — o processo foi iniciado com `java … \| tee log`, e a escrita no PTY não
   chegou ao `stdin` do Java; `help` enviado dessa forma não produziu saída;
3. RCON — exigiria reiniciar com `enable-rcon=true` e o comando continuaria sendo emitido pelo
   console, sem `EntityPlayer`.

Nada disso é falha dos JARs; é limite do ambiente desta sessão.

### 9.4 Duplicatas de mod (achado desta rodada)

As três primeiras tentativas de login morreram em `Timeout waiting for client thread to catch up!`
com `Found a duplicate mod …` para 33 mods. Duas causas, ambas corrigidas **fora dos JARs**:

1. o launcher de homologação colocava os JARs de `mods/` **também no classpath**, então o FML via
   cada um três vezes (pasta + duas entradas) — o launcher passou a levar só bibliotecas;
2. backups (`_backup_homolog_20261204/`, `_backup_1.1.1/`) estavam **dentro** de `mods/`, e o FML
   varre subpastas — foram movidos para `nntdarkmp_testD/mods_backup/`.

Com a lista limpa, o mesmo cliente entrou de primeira (02:56:03). O `check_mods_duplicados.sh`
também passou a varrer subpastas (`find` sem `-maxdepth 1`), porque antes ele dava `[ok]` numa pasta
que o FML reprovaria.

### 9.5 Efeito colateral observado (fora do escopo do BigTP)

`am2.preloader.AccessTransformers` falha ao registrar com `resource AM2_at.cfg not found`, o que
impede o AccessTransformer do Ars Magica 2 de ser aplicado. As transformações de mixin
(`S1DPacketEntityEffect`, `PotionEffect`, `World`) continuam ativas. É um problema de empacotamento
do AM2 presente também nas rodadas anteriores; **não** foi alterado.

### 9.7 Comandos `/jrmctp` por RCON — 3.2, 3.3, 4.1, 4.2 e 4.4 fechados

O comando **não é só de jogador**: `JinRyuu.JRMCore.ComJrmctp` tem a forma
`/jrmctp <amount> [playerName] [(nbtdata)]`, com nível de permissão 2, e resolve o alvo por nome
(`CommandBase.func_82359_c`). Só quando o nome é omitido ele exige um jogador como emissor. Por isso
o RCON (nível 4) consegue aplicá-lo a um jogador online.

Habilitado na cópia de homologação: `enable-rcon=true`, `rcon.port=25575`, `rcon.password` local, e
um cliente mínimo em `tools/rcon.py` (`list`, `save-all`, `jrmctp …`).

| Teste | Comando | Resposta | Efeito verificado |
|---|---|---|---|
| 3.3 ganho | `jrmctp 1000 TestPlayer` | `TP adding 1000 success for TestPlayer` | `+5000` depois → `jrmcTpL = 5000` no `.dat` |
| 3.2 gasto | `jrmctp -1000 TestPlayer` | `TP take away 1000 success TestPlayer` | saldo 1000 → 0 |
| 4.1 acima de 2^31 | `jrmctp 2147483647 TestPlayer` ×2 | `TP adding 2147483647 success` | `jrmcTpL = 4294970330`, `jrmcTpint = 2147483647` (espelho saturado), **sem valor negativo** |
| 4.4 persistência | `save-all`, logout e reconexão | — | valor de 64 bits intacto; reconectou com 4.294.970.330 sem erro |

Duas ressalvas medidas:

- o comando **limita o argumento** a `±JRMCoreH.getMaxTP()` (int) antes de somar; "três bilhões de
  uma vez" não passa. Para cruzar 2^31 foram necessários dois `+2147483647`;
- o espelho `jrmcTpint` satura em `Integer.MAX_VALUE`, então o `PlayerdataMigration` imprime
  `divergencia: true` (a checagem é apenas `antes != depois`) — é saturação esperada, não corrupção.

#### 9.7.1 Diagnóstico: `before=0` no `setCompat` não significa saldo zero

Depois de `jrmctp 5000`, o log repete `setCompat(jrmcTpint) newValue=5000 before=0 after=5000`.
O `before=0` vem do composto entregue àquele sítio de chamada (cópia do HUD), não do saldo
autoritativo: `save-all` gravou `jrmcTpL = 5000` e `jrmcTpint = 5000`. Ou seja, o ganho persiste; a
linha de log é enganosa para quem lê isolada.

#### 9.7.2 4.2 FALHOU — crash do cliente na tela de status (bug pré-existente)

Com `jrmcTpL = 4.294.970.330` e a tela de status do DBC aberta, o **cliente** crashou:

```text
Description: Ticking screen
java.lang.NumberFormatException
  at java.math.BigDecimal.<init>
  at JinRyuu.JRMCore.JRMCoreH.round(JRMCoreH.java:6588)
  at kamkeel.npcdbc.client.gui.dbc.StatSheetGui.func_73876_c(StatSheetGui.java:441)
```

`round(double,int,int)` faz `new BigDecimal(Double.toString(d))`. O `Double.toString` do Java muda
para notação científica a partir de **1e7** (`4.29497033E9`), e `BigDecimal(String)` não aceita `E`.
Portanto o limite do crash é ~10 milhões de TP, não 2^31 — qualquer saldo grande já quebrava a tela
antes desta rodada. **Não é regressão do BigTP** e não foi corrigido aqui: fica registrado como
risco de UI (o número é exibido em telas que não suportam 64 bits).

Confirmação de que não é o login: reconectar com 4.294.970.330 entrou normalmente, sem crash; o
crash só ocorre com a tela de status aberta.

### 9.8 O que continua faltando para promover o veredito

Faltam 3.2–3.4, 4.1–4.4 e a leitura visual da HUD (2.2). O resto do critério do §8 do roteiro está
verde **no nível de logs**.

## 9.9 Homologação com servidor homolog e cliente TestPlayer (2026-12-04T23:57 BRT)

### 9.9.1 Ambiente

- Servidor homolog: `AUDITORIA_DBC/HOMOLOG_SINGLE_PLAYER/` com `server.properties` (25566, rcon 25575, `homolog1`, `max-players=2`).
- Cliente TestPlayer: `nntdarkmp_testD/` (mods em `mods/`, `options.txt` com `lastServer:localhost:25566`).
- JARs BigTP em uso: `JRMCore-v1.3.51-bigtp-rebuild.jar`, `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar`, `DragonBlockC-v1.4.85-bigtp-rebuild.jar` (SHA conferidos, mesma versão do `dist/`).

### 9.9.2 Servidor homolog

- Subiu: `Done (2,647s)!` + `RCON running on 0.0.0.0:25575`.
- RCON: `AUTH OK`, `list` → 0/2 players online.

### 9.9.3 Cliente TestPlayer

- **NÃO SUBIDO**: sem script de boot (`.sh/.bat`) na instância e sem entrada sintética/dispositivo, não foi possível subir o cliente TestPlayer aqui.
- `options.txt` corrigido: `lastServer:localhost:25566` (era `25565`).

### 9.9.4 Itens do roteiro

- **3.1 ganho por caminho legítimo**: NÃO EXECUTADO (exige cliente conectado e fluxo visual ou probe; sem cliente, não reproduzível).
- **3.4 compra tipo 80**: NÃO EXECUTADO (GUI de compra).
- **3.5 gasto em técnica**: NÃO EXECUTADO (GUI `handleTech`/`handleQuad`).
- **4.2 HUD/status com TP grande**: NÃO EXECUTADO (exige cliente com o JAR corrigido conectado e abrir a tela de status — confirmação em jogo pendente da correção do round).
- **4.3 gastar 1 ponto de atributo**: NÃO EXECUTADO (GUI `handleUpgrade`/`handleChar`).
- **Conferência visual da HUD**: NÃO EXECUTADA (só visual).

### 9.9.5 Limitações

- Sem cliente TestPlayer conectado, não há player no `list` do servidor, logo não foi possível rodar comandos de TP (`jrmctp`) para TestPlayer neste turno.
- Os itens de GUI dependem de interação/visual no cliente; não há como rodá-los via RCON/console, e entrada sintética/dispositivo não é permitida.

### 9.9.6 Próximo passo

- Subir o cliente TestPlayer com o launcher do computador (ou script de boot) conectando ao `localhost:25566`, confirmar login, e então rodar 3.1/3.4/3.5/4.2/4.3 + conferência visual HUD; registrar os resultados reais.

---

## 10. Rodada 4 — economia, round no bytecode real e custo exibido (2026-12-05)

### 10.1 Testes automatizados (todos executados)

`bash tools/build.sh` → `EXIT=0`

```text
PASSED: 88      FAILED: 0        (suíte offline, com -Xverify:all)
=== 51 passed, 0 failed ===      (verificador JRMCore — era 42 na rodada 3)
=== 11 passed, 0 failed ===      (verificador NPCDBC)
=== 11 passed, 0 failed ===      (verificador DBC)
PASS patched: round(+Inf,2,4) = Infinity
PASS patched: round(NaN,1,4) = NaN
PASS patched: round(1234.567,2,1) = 1234.57
PASS patched: round(1.0E7,0,4) = 1.0E7
PASS patched: round(4294970330.0,2,4) = 4.29497033E9
PASS stock: round(+Inf) throws java.lang.NumberFormatException
=== round bytecode: OK ===
```

Contagem exata do build: **88** casos na suíte principal (`^  PASS` em `logs/unit-tests.log`), **1**
no `DisabledLogTest` (JVM separada) e **6** verificações no `RoundBytecodeTest` — 95 verificações em
3 etapas. Verificador: 51/11/11.

Casos novos (10): 3 de `SafeRound` (não finitos; equivalência exata com `BigDecimal(String)` para
double e float em 5 escalas × 8 modos), 4 de custo de atributo (equivalência com a fórmula original
em 11 conjuntos de atributos × modos 0–4; ×1000 acima do teto `int`; soma grande; guardas
originais) e 3 de paridade GUI×cobrança. O verificador ganhou 1 checagem por classe de HUD ("custo
formatado em `long`") + 2 de paridade (`attrCstLong` e `spendAttrUpgrade` usam `AttributeCost.total`),
o que leva 46→51 no JRMCore e 10→11 em NPCDBC e DBC.

Casos removidos: as **7** entradas de `round` que existiam (todas sobre o **stub**; eram 3
comportamentos, alguns repetidos). Entraram 10: 3 de `SafeRound` + 4 de custo + 3 de paridade
GUI×cobrança. Por isso o total fica em **88** (78 casos que não eram de `round` + 10).

### 10.2 Bytecode efetivamente distribuído

```text
public static double round(double, int, int);
   0: dload_0 ; 1: iload_2 ; 2: iload_3
   3: invokestatic bigtp/core/SafeRound.round:(DII)D
   6: dreturn

public static int attrCst(int[], int);
   0: aload_0 ; 1: iload_1
   2: invokestatic bigtp/core/TpAccess.attrCstLong:([II)J
   5: invokestatic bigtp/core/TpAccess.mirror:(J)I
   8: ireturn

// custo impresso (JRMCoreGuiScreen) — 3 sítios, todos em 64 bits
33446: invokestatic bigtp/core/TpAccess.attrCstLong:([II)J   ; numSep
37912: invokestatic bigtp/core/TpAccess.attrCstLong:([II)J   ; StringBuilder.append:(J)
43607: invokestatic bigtp/core/TpAccess.attrCstLong:([II)J   ; StringBuilder.append:(J)

// custo impresso (StatSheetGui) — 1 sítio
1007:  invokestatic bigtp/core/TpAccess.attrCstLong:([II)J    ; numSep

// cobrança do upgrade (JRMCorePacHanS.handleUpgrade) — mesma função
310: aload 6 (attrs) ; 312: iload 16 (modo)
314: invokestatic bigtp/core/TpAccess.attrCstLong:([II)J
318: invokestatic bigtp/core/TpAccess.affordUpgrade:(JLnet/minecraft/entity/player/EntityPlayer;)Z
407: invokestatic bigtp/core/TpAccess.spendAttrUpgrade:(Lnet/minecraft/entity/player/EntityPlayer;[II)V

// bigtp/core/TpAccess (JAR final)
attrCstLong(int[], int):            invokestatic AttributeCost.total:([II)J
spendAttrUpgrade(EntityPlayer,[I,I): invokestatic AttributeCost.total:([II)J
```

`handleUpgrade` tem uma única referência a custo e uma única cobrança; não resta `attrCst([II)I`
nessa classe. O array de entrada difere (cliente × NBT), o que está registrado em R19.

`0` referências a `S1DPacketEntityEffect` nos três JARs (reconferido nesta build).

### 10.3 Paridade GUI × cobrança (teste novo, sem depender de validação visual)

`GuiChargeParityTest` chama as **mesmas duas entradas do jogo** — `TpAccess.attrCstLong` (a tela) e
`AttributeCost.total` (o valor que `TpAccess.spendAttrUpgrade` desconta) — com o mesmo array e o mesmo
modo (`b = atributo + modo*6`, servidor faz `b/6`), aplica o valor num `TpStore` real e confere o saldo.
A configuração do JRMCore é injetada por `AttributeCost.setConfig`, porque o valor por ponto só existe
em jogo; a implementação executada é a mesma do JAR.

| Cenário | Config | Resultado |
|---|---|---|
| 4 conjuntos de atributos × modos 0–3, saldo 5.000.000.000 | homologação (multi 0,75 / atcm 0,5 / min 16 / start 140) | `mostrado == descontado`, saldo = antes − mostrado |
| ×1000 acima de 2.147.483.647 | mesma config, `Attribute Cost multiplier` = 1000,0 (máximo documentado) | mostrado = descontado = **135.499.500.000**; espelho `int` satura em 2.147.483.647 (o valor que a build antiga mostrava) |
| modo desconhecido (9) | homologação | os dois lados usam o multiplicador padrão 1; paridade mantida |

Com a config de homologação, ×1000 fica em ~67,7 milhões (abaixo do teto `int`) — por isso o caso
acima do teto usa uma configuração legal e extrema do próprio mod, e não um número inventado.

A igualdade não depende do teste “torcer” para os dois lados: o bytecode final mostra uma única
referência a custo no `handleUpgrade` (`attrCstLong`, 314), uma única cobrança (`spendAttrUpgrade`,
407) e o verificador confirma que `attrCstLong` e `spendAttrUpgrade` chamam `AttributeCost.total`.
O que continua não coberto é a **fonte do array** (cliente × NBT do servidor) — ver R19.

### 10.4 Migração/persistência (cópia, sem tocar no original)

`PlayerdataMigration --in <cópia> --out <saída> --apply`:

```text
bb77495a-…: jrmcTpint 2147483647 / jrmcTpL 4294970330 -> 4294970330
resumo: arquivos=2 migrados=0 valor_alterado=1 ignorados=0 falhas=0
```

SHA-256 da origem conferido antes/depois: **idêntico** (2/2 OK).

### 10.5 Itens que continuam NÃO EXECUTADOS

| Item | Motivo |
|---|---|
| Abrir a tela de status com TP > 2,1 bi sem crash | exige cliente conectado |
| Comprar 1/10/100/1000 pontos pela GUI e conferir o débito | idem |
| ~~Conferência visual da HUD~~ | **executada em 2026-12-06** — saldo alto exibido por extenso; o espelho `jrmcTpint` (INT) continua saturando em telas que leiam só ele |
| Conferência visual da tela de status | exige abrir a GUI |
| Ver em jogo que o custo mostrado é o mesmo que foi descontado | idem; depende da sincronização `PlyrAttrbts` (cliente) × NBT (servidor) |
| ~~Ver a transformação do AM2 no log do servidor~~ | **executado em 2026-12-05** — ver §10.6 |
| Login/logout/reconexão/salvamento em jogo | exige sessão |

Nenhum desses itens é declarado aprovado por ausência de teste.

### 10.6 AM2 em runtime — efeito de poção e linha de transformação (2026-12-05)

Servidor dedicado novo (`AUDITORIA_DBC/AM2_RUNTIME_Server`): Forge 1.7.10-10.13.4.1614,
`online-mode=false`, 19 mods — AM2 `be425660…`, CustomNPCs, AnimationAPI, unimixins, scala e os três
JARs revisados (JRMCore `ba14cbf6…`, NPCDBC `ad395c04…`, DBC `3fdbf8c5…`). Cliente 1.7.10 com o
mesmo AM2 e os mesmos três JARs, conectando em `127.0.0.1:25566`. Console fechado para comandos por
stdin (o servidor não consumia a entrada); os comandos foram enviados por **RCON** (porta 25575).

| # | Ação | Resultado | Evidência |
|---|---|---|---|
| 1 | subir o servidor com AM2 | **PASS** | `Done (4,350s)`; `Starting Minecraft server on *:25566`; `RCON running on 0.0.0.0:25575` |
| 2 | carregar a classe no servidor | **PASS** | `fml-server-latest.log:1513` — `[ArsMagica2/]: Core: Altering definition of net.minecraft.network.play.server.S1DPacketEntityEffect,  (obfuscated)` (01:37:25), antes de qualquer jogador |
| 3 | conectar o jogador | **PASS** | `TestPlayer[/127.0.0.1:…] logged in with entity id 720` (01:42:48); na conexão o AM2 transforma também `S1EPacketRemoveEntityEffect` (01:42:46) e `NetHandlerPlayServer` (01:42:48) |
| 4 | aplicar efeito de poção | **PASS** | RCON: `Given Speed (ID 1) * 3 to TestPlayer for 60 seconds` (01:45:11); `list` → `There are 1/20 players online:TestPlayer`; `Took all effects from TestPlayer` |
| 5 | a linha aparece de novo ao aplicar o efeito? | **NÃO** | nenhuma linha nova para `S1DPacketEntityEffect` — a classe já estava transformada desde a carga do mod |
| 6 | mesmo par no cliente | **PASS** | `client-2026-12-05.log:1826` — mesma linha (02:41:39), no mesmo arquivo AM2 |

Conclusões:

- O AM2 **funciona em runtime** neste par: o servidor dedicado transforma `S1DPacketEntityEffect`
  com os JARs revisados carregados e um jogador conectado recebendo efeito.
- A linha não depende do efeito: ela sai no **carregamento da classe**, que o AM2 provoca na própria
  inicialização. A explicação anterior ("faltava a linha porque nenhum efeito foi enviado") está
  errada e foi corrigida.
- Fora de escopo: modpack completo de 34 mods (o par testado tem 19 no servidor e o conjunto de
  homologação no cliente).

Logs preservados localmente em `AUDITORIA_DBC/AM2_RUNTIME_Server/logs/` (pasta ignorada pelo git):
`fml-server-latest.log` e `client-2026-12-05.log`.

### 10.7 AM2 — magias conjuradas em jogo (2026-12-06)

Sessão manual no par `AUDITORIA_DBC/BigTP_Test_Server` × `nntdarkmp_am2rt`, jogador `VulgoFerd`,
mesmo AM2 `be425660…` nos dois lados. O responsável conjurou magias do AM2; a linha do tempo abaixo
é o que os logs registram (o AM2 não loga conjuração individual).

| # | Ação | Resultado | Evidência |
|---|---|---|---|
| 1 | mesa de inscrição | **PASS** | `arsmagica2:misc.inscriptiontable.takebook` (01:55:26); som ausente no resource pack, não é erro de código |
| 2 | pareamento/inscrição | **PASS** | chat `Pairing Successful!` (01:55:55) |
| 3 | leitura de etherium | **PASS** | chat `Detected Neutral etherium: 500,00` → `4500,00` → `500,00` (01:56:04–10) |
| 4 | preparação do personagem | **PASS** | `/setmagiclevel 99` (01:58:52), augmented casting (01:59:18), afinidade FIRE 5.0 (01:59:25), mana cheia (01:59:40) |
| 5 | conjuração | **PASS (confirmado pelo responsável)** | sem exceção/`crash-report`/desconexão no cliente ou servidor no intervalo 01:55–02:05 |
| 6 | `/fillmanabar <jogador>` com argumento | **FALHA DO AM2** | `ArrayIndexOutOfBoundsException: 1` em `FillManaBarCommand:44`; a forma sem argumento funciona (01:59:40) |

- **Ressalva de build:** a sessão rodou com JRMCore 2.582.995 B / npcdbc 5.160.331 B — anteriores ao
  endurecimento de 2026-12-06. Os JARs `cb182310…`/`bb7f4380…` não foram testados em jogo com AM2.
- Nenhum `crash-report` novo: cliente só tem arquivos de 2026-12-05; servidor, até 2026-12-03.

---
(atualizado 2026-12-05)
