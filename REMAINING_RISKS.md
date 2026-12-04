# Riscos residuais — NanatsuCore / BigTP

Atualizado em 2026-12-04 (rodada 2). Só entra aqui risco **não eliminado** ou **não comprovável** no
ambiente. Nada sai daqui sem teste e evidência registrados.

Regra de leitura: risco "mitigado" significa que o dano foi limitado e registrado, **não** que o
problema desapareceu.

---

## 1. Abertos

### B4 — AM2 `S1DPacketEntityEffect` sem comprovação no servidor (ALTO)

**O que se sabe (bytecode):** `am2.preloader.BytecodeTransformers.alterS1DPacketEntityEffect`
substitui `PacketBuffer.readByte()B → readInt()I` e `writeByte(I) → writeInt(I)` dentro de
`S1DPacketEntityEffect`, para o id do efeito. A transformação é pulada quando algum arquivo em
`mods/` contém `dragonapi` no nome (nenhum contém).

**O que os logs mostram:**

| Log | Transformação do `S1DPacketEntityEffect` |
|---|---|
| `invest-client.log`, `rerun-client.log`, `loadtest-client-VulgoFerd.log` | **aplicada** (3/3) |
| `invest-server.log`, `invest-server2.log`, `rerun-server.log`, `rerun-server2.log` | **não registrada** (0/4; com AM2 instalado, só `World` foi alterado) |

**Correção de registro:** a versão anterior deste documento (e `MULTIPLAYER_LOAD_TEST.md`) afirmava
B4 "RESOLVIDO" com base em uma linha de log "confirmada" no servidor. Essa linha **não existe** nos
logs de servidor. A conclusão anterior não é sustentada pela evidência.

**Estado:** NÃO VERIFICADO. O crash de 2026-12-03 (cliente lendo 4 bytes onde o servidor gravou 1)
é consistente com a assimetria, e não há prova de que ela tenha sido eliminada.

**Fechamento:** com um cliente conectado e AM2 nos dois lados, verificar no log do servidor a linha
`Core: Altering definition of net.minecraft.network.play.server.S1DPacketEntityEffect`. Ausente → a
assimetria persiste e o modpack precisa ser corrigido (mesmo conjunto de mods nos dois lados, ou AM2
fora dos dois).

Nenhum JAR do projeto referencia `S1DPacketEntityEffect` (0 referências nos três): o risco é de
modpack, não do BigTP.

### R2 — Recompensa de TP originada no cliente (ALTO, mitigado)

O valor de TP de `JRMCorePacHanS.handleData` vem do cliente. Desde esta rodada, `TpIngress` valida
antes de alterar o saldo:

- `<= 0` → recusado (log `INGRESS`, contador);
- `> 2.000.000.000` → limitado ao teto original por evento;
- `-Dbigtp.maxgain=<n>` permite baixar o teto administrativamente.

**Continua aberto:** um cliente modificado pode **repetir** um pacote válido. Recalcular a recompensa
no servidor exigiria reescrever o caminho de recompensa do JRMCore (mudança de sistema funcional,
fora do escopo). Mitigação operacional: usar permissão de operador para `/jrmctp` e monitorar o log
`INGRESS`/`SYNCPERIODIC`.

### R1 — Addons que gravam `jrmcTpint` absoluto (MÉDIO)

Varredura dos 10 JARs de `mods/` do servidor: só JRMCore (7 classes originais), NPCDBC (1) e
**CustomNPCs (1)** citam a chave. JRMCore e NPCDBC estão no patch set; CustomNPCs não.

`noppes.npcs.scripted.entity.ScriptDBCPlayer`:

```text
setTP(int v): getEntityData().getCompoundTag("PlayerPersisted").setInteger("jrmcTpint", v)
getTP()    : getEntityData().getCompoundTag("PlayerPersisted").getInteger("jrmcTpint")
```

`JRMCoreH.nbt(player, "pres")` devolve exatamente esse composto, então a API mexe no TP real. Sob o
BigTP: `getTP()` devolve o espelho (satura em 2.147.483.647) e `setTP()` **não altera o saldo** (a
autoridade `jrmcTpL` não é tocada e o espelho é reescrito na próxima leitura). Não há corrupção nem
perda, mas a escrita por script fica inerte.

Não corrigido de propósito: exigiria patchear um quarto JAR (CustomNPCs) e mudar semântica de API de
terceiro. Recomendação: usar `/jrmctp` em scripts.

### R6 — `NPCDBC.DBCData.TP` é `int` (MÉDIO)

O espelho do NPC continua 32 bits. Um NPC com TP acima de 2.147.483.647 vê o valor saturado nas
telas que leem o campo `int`; `StatSheetGui` já lê `curTPLong`. Não alterado para não mudar a API do
addon.

### R15 — Servidor não identifica cliente antigo (MÉDIO)

O pacote de estatísticas é somente servidor→cliente; o cabeçalho de protocolo protege o **cliente**
novo contra servidor antigo, mas o servidor não tem como recusar um cliente stock antes de enviar.
Playerdata do servidor não é afetado; a HUD do cliente antigo mostra valor errado. Mitigação: os três
JARs são distribuídos juntos (protocolo 2 nos dois lados), conferindo SHA-256.

### B3 — Sem carga nem sessão longa (lacuna de evidência)

Nenhuma medição de TPS/MSPT/CPU/GC ou sessão longa com o número de jogadores do servidor. Fora do
escopo por instrução; **não** deve ser lido como "capacidade aprovada". O único número medido até
hoje (build anterior) é de 1 jogador: 20 TPS, MSPT 4,94–8,88 ms, RSS ~1,93 GB.

---

## 2. Não testados (ambiente)

| # | Item | Motivo |
|---|---|---|
| R5 | HUD/telas não inspecionadas visualmente | sem sessão in-game nesta rodada |
| R8 | Migração de playerdata real não reexecutada com este build | ferramenta existe; execução sobre save real pendente |
| R9 | `handleTech`, `handleQuad`, `/jrmc accept` sem teste em jogo | idem |
| R10 | Atributos/upgrade (`attrCstLong`, `affordUpgrade`) sem teste em jogo | idem |
| R11 | `-Dbigtp.log=0` em jogo | testado só em JVM de teste (PASS) |
| R13 | `-Xverify:all` nas classes que referenciam Minecraft | nomes MCP só resolvem sob FML; feito para o pacote de stats |
| R14 | Outra JVM/SO/instalação limpa | não executado |
| R16 | `S1DPacketEntityEffect` de ponta a ponta com efeito aplicado | sem display para LWJGL |
| R17 | Mods que só existem no cliente (witchery, wizardry, journeymap, NEI…) | fora da varredura de `mods/` do servidor |

---

## 3. Fechados nesta rodada

| Item | Como foi fechado |
|---|---|
| B2 — sem versionamento de protocolo | cabeçalho magic+versão, validação antes dos campos, 8 testes, 3 checagens no verificador (resta R15) |
| Log sem limite / sem rotação | `BigTpLog` com rotação 1 MiB, colapso de repetidas, `-Dbigtp.log=0` (testes + JVM separada) |
| Diretório do log ausente | `mkdirs` + teste |
| Vazamento de referência de jogador | chave por UUID + expiração 10 min; agora com 5.000 ciclos e 2.000 expirações testados |
| Espelho INT sobrescrevendo LONG | teste novo prova o contrário |

---

## 4. Regras deste documento

- Risco só sai daqui com teste e evidência no relatório correspondente.
- "Mitigado" ≠ "resolvido".
- Nenhum número de desempenho é estimado; o que não foi medido está escrito como não medido.
