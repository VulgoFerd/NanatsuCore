# Teste de carga multiplayer — plano e estado

**Estado: NÃO EXECUTADO nesta rodada.** Os cenários funcionais A, B e **C (dois clientes,
`VulgoFerd` e `Auditor2`, com ganho e gasto)** foram executados em 2026-12-03 — ver
`BIGTP_INGAME_SMOKE_TEST.md`. O que segue não executado é o teste de carga progressivo
(5/10/15/20 jogadores) com medição de TPS/MSPT/CPU/RAM/GC.
Não existe, até esta data, nenhuma medição de TPS, MSPT, CPU, RAM, GC ou latência de TP com o
número de jogadores do servidor. O máximo já observado foi **2 jogadores simultâneos** numa sessão de
teste (evidência de 2026-11-25, com os JARs anteriores a esta rodada). Nenhuma afirmação de
capacidade multiplayer é feita aqui.

---

## 1. Ambiente necessário

| Item | Valor |
|---|---|
| Servidor | `AUDITORIA_DBC/BigTP_Test_Server` (**cópia**, nunca o mundo de produção) |
| JARs | `JRMCore c4b62f3e…`, `npcdbc 5ae7b85e…`, `DBC 3fdbf8c5…` |
| Java | Oracle JRE 1.8.0_503 64-bit (mesma JVM de execução do jogo) |
| Memória do servidor | `-Xmx2G -Xms1G` (ponto de partida; registrar se precisar subir) |
| Porta | 25565, `online-mode=false`, `max-players` ≥ número testado |
| Clientes | instâncias independentes com os três JARs, `-Xmx1536M -Xms1024M` |
| Mundo | cópia de `world/` + `world/playerdata/` de um save aprovado, com backup zipado antes |

Pré-requisito obrigatório antes de subir:

```
bash BIGTP_REBUILD/tools/check_mods_duplicados.sh
```

Cada pasta `mods/` precisa ter **um único JAR por mod** (mesmo mod id, mesmo nome ou mesmo SHA-256
derruba o FML com `DuplicateModsFoundException`).

---

## 2. Etapas progressivas

| Etapa | Jogadores | Duração | Métricas obrigatórias |
|---|---:|---|---|
| 1 | 2 | 10 min | TPS, MSPT, CPU, RAM, GC, erros, tempo de sync, crescimento do log |
| 2 | 5 | 15 min | idem + login/logout no meio |
| 3 | 10 | 20 min | idem + reincidência de login/logout |
| 4 | 15 | 20 min | idem + `save-all` sob carga |
| 5 | 20 (se o servidor suportar) | 20 min | idem |

Registrar por etapa:

- TPS e MSPT (`/forge tps` com console aberto ou leitura no log);
- uso de CPU, memória do processo e frequência de GC;
- erros/exceções no `last_run.log` e no `bigtp-debug.log`;
- tempo de sincronização de TP no login (`SYNCPERIODIC`) e após gasto (`SPENDSYNC`);
- tamanho de `bigtp-debug.log` e, se passar de 1 MiB, existência de `bigtp-debug.old.log`;
- comportamento de login e logout simultâneo (dois clientes entrando/saindo na mesma janela).

---

## 3. Cenários funcionais a exercitar (independentes da carga)

- **A — TP acima de 2^31**: carregar jogador com TP `9.999.999.999`, confirmar no servidor, gastar,
  confirmar no cliente, salvar, reiniciar e reabrir.
- **B — Migração**: playerdata antigo com `jrmcTplong`, backup, migração com
  `PlayerdataMigration --in <origem> --out <destino> --apply`, login, conferência do saldo.
- **C — Multiplayer**: dois ou mais jogadores com ganho e gasto simultâneos, reconexão, persistência
  independente.
- **D — Sessão longa**: ≥ 2 h de uptime com login/logout alternado; monitorar memória e log.
- **E — Reconexões**: 20 ciclos de login/logout do mesmo jogador; confirmar que não há estado
  remanescente do jogador anterior e que o mapa de bookkeeping não cresce
  (`TpAccess.trackedPlayers()`).

---

## 4. Limitação de máquina

O ambiente registrado é um único Windows 10 Pro (i5-4460, 4 núcleos, 15,3 GiB) — clientes
multiplayer reais disputam a mesma CPU. Se não houver máquinas suficientes:

- executar com o máximo que a máquina suportar e marcar as etapas restantes como **NÃO EXECUTADAS**;
- ou montar o servidor de homologação descrito em §1 em outra máquina e repetir o plano;
- **nunca** apresentar teste automatizado, simulação ou teste unitário como se fosse multiplayer real.

---

## 5. Resultado

Pendente. Tabela preenchida somente depois da execução; sem execução, permanece
**NÃO EXECUTADO**.
