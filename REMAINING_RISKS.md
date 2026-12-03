# Riscos residuais — NanatsuCore / BigTP

Atualizado em 2026-12-03. Só entram aqui riscos que **não** foram eliminados ou que **não** puderam ser
testados. Nada é marcado como concluído sem evidência.

## 1. Críticos

### B2 — Protocolo de rede sem versionamento (CRÍTICO de distribuição)

O pacote de estatísticas mudou de 32 para 64 bits:

```text
JRMCorePStats2.toBytes:  writeInt(curTP)   ->  writeLong(curTPLong)
JRMCorePStats2.fromBytes: readInt/curTP     ->  readLong/curTPLong + espelho recalculado
JRMCorePStats2$Handler:  handleStats2(...I...) -> handleStats2L(...J...)
```

Não existe campo de versão nem handshake no pacote. Cliente antigo com servidor novo lê 4 bytes onde
há 8 e interpreta os campos seguintes deslocados — **sem erro explícito**. Mitigação atual:
redistribuir o modpack inteiro de uma vez e conferir SHA-256 dos três JARs em cliente e servidor.
Não testado: cliente antigo contra servidor novo (não há cliente antigo montado nesta rodada).

### B3 — Ausência de evidência de carga e de sessão longa (CRÍTICO de evidência)

Nenhuma medição de TPS, MSPT, CPU, RAM, GC ou sessão longa com o número de jogadores do servidor.
Em 2026-12-03, com os JARs desta rodada, só a **Etapa 1 (2 jogadores) rodou em parte**: 11 min 38 s
com os dois online, depois amostragem válida com 1 jogador (20 TPS, MSPT 4,94–8,88 ms, RSS 1,93 GB,
30 young GC / 0 full). **Não há número medido com 2 jogadores** (bug do amostrador naquela janela).
As Etapas 2–5 (3/5/10/15/20 jogadores) estão **NÃO EXECUTADAS**: máquina de 15,3 GB/4 núcleos com
2,26 GB livres para um 3º cliente. Detalhe e evidência em `MULTIPLAYER_LOAD_TEST.md`.

### B4 — Cliente cai decodificando `S1DPacketEntityEffect` sob sincronização de TP

Em 2026-12-03, dois clientes independentes encerraram sob `jrmctp` com
`IndexOutOfBoundsException: readerIndex(9) + length(1) exceeds writerIndex(9)` no
`S1DPacketEntityEffect.func_148837_a` (frame de 9 bytes, leitura do 10º). Repetido 2× (20:19:05 e
20:22:04). **Causa não atribuída** — não se sabe se o servidor emitiu frame truncado durante a
sincronização de TP ou se há incompatibilidade de efeito. Precisa de reprodução com captura no
servidor antes de tratar como bug do mod. Evidência em `MULTIPLAYER_LOAD_TEST.md` §5.

## 2. Altos

### R1 — Addons de terceiros que gravam `jrmcTpint`

Toda escrita `func_74768_a("jrmcTpint", v)` é reinterpretada como **delta** contra o espelho. O
NPCDBC foi patchado (1 sítio, `DBCData.saveFromNBT`), mas **não existe varredura de terceiros** no
classpath real. Um addon que grave valor absoluto em `jrmcTpint` terá a escrita interpretada como
delta ou ignorada. Mitigação: inventariar addons antes de abrir o servidor.

### R2 — Ganho originado no cliente (`handleData`)

O caminho de recompensa de minigame nasce no cliente (`JRMCorePacHanS.handleData`), limitado a
`getMaxTP()` (2e9) por evento. Herdado do mod original, mas relevante num servidor público: um
cliente modificado pode pedir até 2e9 por pacote. Não validado em rede.

### R3 — Correção do vazamento de `EntityPlayer`

Etapa 5 substituiu as chaves de `EntityPlayer` por `UUID` e adicionou expiração de 10 minutos
(varredura a cada 512 chamadas periódicas), porque o JRMCore não tem handler de
`PlayerLoggedOutEvent`. Evidência: 2 testes offline (`forget`, `expireStale`) + build.
Em jogo (2026-12-03): `STATE tracked=2 removed=0` com dois jogadores; após o kick do Auditor2
(19:19:25) → `STATE tracked=1 removed=1` (19:32:03); após o re-login (19:38:12) → `STATE
tracked=2` (19:39:30). O ciclo entrar/sair/entrar foi medido em jogo e a entrada foi liberada.
**Pendente:** apenas o caso de uptime muito longo (dias) e muitos jogadores distintos.

### R4 — Log com rotação testada só offline

`BigTpLog` foi testado com arquivos temporários (rotação, colapso de repetidas, falha de escrita).
Em jogo (2026-12-03): colapso de repetidas confirmado (`. linha anterior repetida 5x`) e arquivo
em 74.836 bytes após 3 sessões. **Pendente:** a rotação em 1 MiB não chegou a disparar no jogo, e
`File.renameTo` dentro do processo do Minecraft não foi observado.

## 3. Médios

| # | Risco | Estado |
|---|---|---|
| R5 | HUD e barras não inspecionadas visualmente (número de 19 dígitos, layout) | não testado |
| R6 | `NPCDBC.DBCData.TP` continua `int`; NPC acima de 2e9 vê espelho | conhecido |
| R7 | `getMaxTP()` mantém teto de 2e9 por evento de gameplay | decisão de produto |
| R8 | Migração de playerdata real não reexecutada com os JARs desta rodada | pendente (validação anterior: 8 saves, 2026-11-26) |
| R9 | Técnica (`handleTech`), quad (`handleQuad`), `/jrmc accept` sem teste em jogo | não testado |
| R10 | Atributos/upgrade (`AttributeCost`, `affordUpgrade`) sem teste em jogo | não testado |

## 4. Baixos

| # | Risco | Estado |
|---|---|---|
| R11 | `-Dbigtp.log=0` não exercitado em jogo (só o caminho padrão foi testado) | não testado |
| R12 | `.opencode/skills/graphify/references/` gera "Permission denied" no `git status` | ruído de ferramenta |
| R13 | `-Xverify:all` com classpath completo do Forge | não executado |
| R14 | Outra JVM/SO/instalação limpa do modpack | não testado |

## 5. Regras de leitura deste documento

- Um risco só sai daqui com teste e evidência registrada no relatório correspondente.
- B2 não se resolve com a redistribuição: ela apenas torna o defeito administrável; resolver exige
  versionamento de protocolo (mudança incompatível, exige definir versão mínima de cliente e servidor).
- B3 não se resolve com teste unitário, simulação ou teste automatizado.
