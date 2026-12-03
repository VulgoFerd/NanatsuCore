# BigTP — teste em jogo (2026-12-03, 18:45–19:08)

Executado **em jogo**, no servidor de teste `AUDITORIA_DBC/BigTP_Test_Server` (cópia) com cliente
`nntdarkmp_testD`. Não é teste unitário nem simulação.

## 1. Ambiente

| Item | Valor |
|---|---|
| Servidor | `forge-1.7.10-10.13.4.1614-universal.jar nogui`, `-Xmx2G -Xms1G`, porta 25565 |
| Servidor (PID / boot) | `9676`, `Done (2,349s)!` (antes: `Done (3,594s)!` e `Done (4,942s)!`) |
| Cliente | `-Xmx1536M`, `nntdarkmp_testD`, `--server 127.0.0.1`, 3 sessões |
| Jogador | `VulgoFerd` (`185c2048-2dcf-3535-b283-076368b5c897`) |
| JARs (servidor e cliente) | JRMCore `c4b62f3e…`, npcdbc `5ae7b85e…`, DBC `3fdbf8c5…` |
| Duplicatas | `check_mods_duplicados.sh` → 5 pastas ok, nenhuma duplicata |
| Backups | `mods_backup_pre_stage56/` (servidor e cliente), `logs/playerdata-pre-stage56-20261203-184543/` |

## 2. Resultados

| # | Cenário | Resultado | Evidência |
|---|---|---|---|
| 1 | Servidor sobe com os JARs novos | **PASS** | `Done (3,594s)!`/`Done (2,349s)!`, sem `DuplicateModsFoundException`, sem erro de BigTP |
| 2 | Login com TP acima de 2^31 | **PASS** | `SYNCPERIODIC n=0/1/2 tp=899999920457555` (18:50:39), `joined the game` 18:50:37 |
| 3 | Playerdata intacto no login | **PASS** | SHA-256 igual ao backup; `jrmcTpL = 899999920457555` antes e depois |
| 4 | Gasto de 1.000.000.000 TP (console) | **PASS** | `TP take away 1000000000 success VulgoFerd`; `Stats2Compat tp=899998920457555 mirror=2147483647` |
| 5 | Aritmética do gasto | **PASS** | `899999920457555 − 1000000000 = 899998920457555` (exato, sem truncar) |
| 6 | `save-all` | **PASS** | `jrmcTpL = 899998920457555` no `.dat`, espelho `2147483647` |
| 7 | Reinício do servidor + re-login | **PASS** | boot `Done (2,349s)!`; login 19:05:34; `SYNCPERIODIC tp=899998920457555` |
| 8 | Log com colapso de repetidas | **PASS** | `. linha anterior repetida 1x/2x/4x/5x` em 18:51–19:00 |
| 9 | Log com limite (1 MiB) | **PASS (parcial)** | `bigtp-debug.log = 74.836 bytes` após 3 sessões; rotação não chegou a disparar |
| 10 | 3 logins no mesmo dia (ciclos) | **PASS** | 18:50:37, 18:59:07, 19:05:34, cada um com `SYNCPERIODIC` correto |

## 3. Observações

- `setCompat(jrmcTpint) newValue=2147483647 before=0 after=2147483647` continua aparecendo ~2/s.
  O composto atingido **não é o `pres` do jogador** (o playerdata permaneceu com
  `jrmcTpL = 899999920457555` e SHA-256 idêntico ao backup). É o comportamento conhecido da §11.1
  do relatório de prontidão: composto novo/temporário, sem corrupção — e agora o log colapsa essas
  linhas repetidas em vez de gravar cada uma.
- `Can't keep up! Running 2006ms/4798ms behind` apareceu no boot com o cliente entrando; é o custo de
  inicialização de cliente+servidor na mesma máquina (4 núcleos), não um erro do BigTP.
- Não houve `NullPointerException`, `NoSuchMethodError`, `NoSuchFieldError`, `VerifyError` ou
  `ClassFormatError` em nenhuma das três sessões.

## 4. Não executado neste teste

- **Dois jogadores simultâneos** com os JARs novos (Cenário C) — só um cliente foi usado.
- **Teste de carga** (2/5/10/15/20), TPS/MSPT/GC/RAM — não executado (ver `MULTIPLAYER_LOAD_TEST.md`).
- **HUD e telas** não inspecionados visualmente.
- **`handleTech`, `handleQuad`, `/jrmc accept`, atributos** não exercitados.
- **Rotação do log em 1 MiB** não disparou (arquivo chegou a 74 KB).
- **Leitura do mapa de bookkeeping em jogo** (`TpAccess.trackedPlayers()`): não há readout no servidor;
  a evidência dessa correção segue offline (testes `forget`/`expireStale`).

## 5. Estado final

- Servidor e cliente encerrados; porta 25565 livre.
- Playerdata do teste: `jrmcTpL = 899998920457555`, `jrmcTpint = 2147483647` (espelho saturado).
- Nenhum JAR de produção foi alterado: as cópias de teste foram feitas com backup prévio.
