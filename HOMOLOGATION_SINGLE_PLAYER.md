> **HISTÓRICO — SUPERADO PELA HOMOLOGAÇÃO FINAL DE 06/12/2026.** Roteiro da rodada de 2026-12-04.
> A execução final está em `FINAL_HOMOLOGATION_REPORT.md` §I.

# Homologação individual — roteiro reproduzível (1 jogador)

**Escopo:** validar os três JARs de `dist/` (build 2026-12-04, rodada 3) em um servidor descartável,
com **um único jogador**. Não cobre multiplayer, carga ou sessão longa — por instrução, o hardware
disponível não comporta. Nada neste documento foi executado; cada item está marcado como
**NÃO EXECUTADO** até que alguém rode e registre a saída.

> **Execução de 2026-12-04 (1 jogador):** servidor e login rodaram com os JARs de `dist/` numa cópia
do servidor de teste. Resultado item a item, evidências e o que ficou bloqueado estão em
> `TEST_RESULTS.md` §9. Resumo: 1.1, 1.2, 1.3, 2.1, 5.1–5.4 e 7.1–7.2 verdes; 2.2 não verificado
> (HUD); 2.3 divergiu do roteiro; 3.x/4.x bloqueados por falta de entrada no cliente.

Regra: **nunca** use o mundo de produção. Copie o mundo e o `playerdata` para uma pasta de teste e
trabalhe sobre a cópia.

---

## 0. Preparação

| Passo | Comando / ação | Critério de aceite |
|---|---|---|
| 0.1 | `bash BIGTP_REBUILD/tools/check_mods_duplicados.sh` em cada `mods/` | um único JAR por mod id |
| 0.2 | `sha256sum mods/*.jar` no servidor e no cliente; comparar com `INSTALLATION_AND_ROLLBACK.md` §1 | hashes idênticos nos dois lados |
| 0.3 | comparar o **SHA-256 do JAR do AM2** nos dois lados | idêntico (ver `COMPATIBILITY_MATRIX.md` §4.5) |
| 0.4 | copiar `world/` e `world/playerdata/` para a pasta de teste; `sha256sum` do original antes | backups com hash registrado |
| 0.5 | subir com `-Dbigtp.log=1` (padrão) | `bigtp-debug.log` criado |

---

## 1. Inicialização do servidor

| # | Ação | Evidência esperada | Estado |
|---|---|---|---|
| 1.1 | subir o servidor dedicado | log termina em `Done (…)` sem `DuplicateModsFoundException` | **PASS** — `Done (2,605s)` e `Done (7,107s)` após reinício |
| 1.2 | conferir a versão do protocolo | `PROTOCOL protocol v2 (magic 0x42545032, supported 2..2, header 8 bytes)` no log | **PASS** — sai no 1º login (02:56:03.663), não no boot |
| 1.3 | com AM2 instalado, conferir a transformação | `Altering definition of net.minecraft.network.play.server.S1DPacketEntityEffect` (ou ausência **nos dois** lados) | **PASS** — presente no servidor em 02:36:07 |

## 2. Login e sincronização

| # | Ação | Evidência esperada | Estado |
|---|---|---|---|
| 2.1 | entrar com o personagem de teste | login sem `ProtocolException` no cliente e sem `PROTO …` no servidor | **PASS** — `missing mods []`, 42 mods, conexão modded estabelecida |
| 2.2 | conferir o saldo na HUD e em `/jrmctp` | mesmo valor nos dois | **NÃO VERIFICADO** — HUD não lida; saldo 0 coerente entre log e `.dat` |
| 2.3 | conferir `SYNCPERIODIC` no `bigtp-debug.log` | `SYNCPERIODIC n=0..2 tp=<saldo>` (o log só cobre as 3 primeiras chamadas, por desenho) e `setCompat(jrmcTpint)` a cada ~1 s | **PASS** — o esperado anterior estava errado; ver `TEST_RESULTS.md` §9.2 |

## 3. Ganho e gasto

| # | Ação | Evidência esperada | Estado |
|---|---|---|---|
| 3.1 | ganhar TP por um caminho legítimo (regen/level-up/quest) | saldo sobe; `INGRESS ACCEPT` **não** aparece (só o caminho de pacote loga) | NÃO EXECUTADO |
| 3.2 | `/jrmctp -1000` (não existe `take`; valor negativo subtrai) | mensagem reporta o valor real; saldo cai 1000 | **PASS** — `TP take away 1000 success`, saldo 1000→0 |
| 3.3 | `/jrmctp 1000` (não existe `add`) | mensagem reporta o valor real; saldo sobe 1000 | **PASS** — `TP adding 1000 success`, `.dat` com `jrmcTpL=5000` após `+5000` |
| 3.4 | comprar TP pelo fluxo de compra (tipo 80), se `ssurl/ssc` estiverem configurados | `INGRESS ACCEPT delta=<valor do config> balance=<novo>`; repetir o mesmo código **não** credita de novo | NÃO EXECUTADO |
| 3.5 | gastar em técnica / `handleTech` / `handleQuad` | `SPENDSYNC` com o saldo novo e HUD coerente | NÃO EXECUTADO |

## 4. Valores acima de `Integer.MAX_VALUE`

| # | Ação | Evidência esperada | Estado |
|---|---|---|---|
| 4.1 | passar de `Integer.MAX_VALUE` — o comando limita o argumento a `getMaxTP()`, então são dois `+2147483647` | mensagem e saldo reais, não negativos | **PASS** — `jrmcTpL=4294970330`, sem sinal trocado |
| 4.2 | conferir a HUD e a tela de status | valor de 64 bits exibido (HUD satura em 2.147.483.647 por desenho, `curTPLong` é lido nas telas que suportam) | **FALHOU** — `StatSheetGui` crasha com TP ≥ 1e7 (`JRMCoreH.round` → `BigDecimal`). Bug pré-existente, ver `TEST_RESULTS.md` §9.7.2 |
| 4.3 | gastar 1 ponto de atributo nesse estado | `ATTR spend mode=… cost=… before=… after=…` com a conta correta | NÃO EXECUTADO — depende da tela que crasha em 4.2 |
| 4.4 | reconectar | saldo de 64 bits preservado | **PASS** — reconectou com 4.294.970.330 |

## 5. Salvamento, reconexão e reinicialização

| # | Ação | Evidência esperada | Estado |
|---|---|---|---|
| 5.1 | sair (logout) | playerdata gravado; `jrmcTplong` acompanha o saldo **se já existia** | **PASS** — `.dat` gravado com `jrmcTpL = 0` |
| 5.2 | reconectar | saldo idêntico ao do logout | **PASS** — novo login em 03:01:28 |
| 5.3 | parar e subir o servidor | saldo idêntico após reinício | **PASS** — saldo 0 antes e depois |
| 5.4 | inspecionar o `.dat` com `PlayerdataMigration --in <cópia>` (dry-run) | `jrmcTpL` presente e igual ao saldo mostrado em jogo | **PASS** — `jrmcTpL = 0`, `divergencia: false` |

## 6. Migração de dados antigos

| # | Ação | Evidência esperada | Estado |
|---|---|---|---|
| 6.1 | copiar o `playerdata` da linhagem anterior para fora do mundo | cópia com hash registrado | NÃO EXECUTADO |
| 6.2 | `java -cp "BIGTP_REBUILD/build/tool-classes;BIGTP_REBUILD/build/classes" bigtp.migrate.PlayerdataMigration --in <cópia> --out <saída> --apply` | `falhas=0`; `outras chaves intactas: true` em todos | **EXECUTADO EM CÓPIA** nesta rodada (5 arquivos, 1 migrado, 0 falhas) |
| 6.3 | subir o servidor sobre a saída migrada e conferir 3 saldos | saldos iguais aos do relatório da ferramenta | NÃO EXECUTADO |
| 6.4 | conferir que o `playerdata` de origem não mudou | `sha256sum` idêntico ao de 6.1 | **CONFIRMADO** nesta rodada (hash antes = depois) |

## 7. Logs e erros de rede

| # | Ação | Evidência esperada | Estado |
|---|---|---|---|
| 7.1 | procurar `PROTO` no log do cliente e do servidor | nenhuma linha em operação normal | **PASS** — 0 linhas |
| 7.2 | procurar `INGRESS NOT_POSITIVE`/`CAPPED` | nenhuma em operação normal | **PASS** — 0 linhas |
| 7.3 | conferir rotação do `bigtp-debug.log` | arquivo ≤ 1 MiB; `.1` criado ao passar do limite | **PARCIAL** — 14.456 B, limite não atingido |
| 7.4 | subir com `-Dbigtp.log=0` | nenhum `bigtp-debug.log` novo; jogo normal | NÃO EXECUTADO |
| 7.5 | teste negativo de protocolo: cliente novo × servidor antigo | cliente recusa com `BigTP protocol: missing BigTP protocol header …` e cai, sem crash de índice | NÃO EXECUTADO |

## 8. Encerramento

Registrar no `TEST_RESULTS.md` §6 o que passou, o que falhou e o que não foi executado. Promover o
veredito só quando 1.1–1.3, 2.1–2.3, 3.2–3.4, 4.1–4.4 e 5.1–5.3 estiverem verdes.
