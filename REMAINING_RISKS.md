# Riscos residuais — NanatsuCore / BigTP

Atualizado em 2026-12-06 (rodada final). Classificação final e veredito em `FINAL_FREEZE_REPORT.md` (G/H). Só entra aqui risco **não eliminado** ou **não comprovável** no
ambiente. Nada sai daqui sem teste e evidência registrados.

Rodada final (2026-12-06): corrigida a inconsistência entre `prepare` e `prepare --dry-run` na
política de ciclo único; a rejeição de uma segunda preparação concluída ocorre antes de qualquer
escrita (playerdata, ledger, backups, journals, locks, temporários, diretórios); a recuperação de
transações interrompidas não é bloqueada indevidamente; revalidação sob lock (concorrência).
Suíte: 56 testes, OK, exit 0. JARs inalterados.

Regra de leitura: risco "mitigado" significa que o dano foi limitado e registrado, **não** que o
problema desapareceu.

---

## 1. Abertos

### B4 — AM2 `S1DPacketEntityEffect` nos dois lados (FECHADO em 2026-12-05)

**O que está comprovado (bytecode):** `am2.preloader.BytecodeTransformers` transforma
`net.minecraft.network.play.server.S1DPacketEntityEffect` reescrevendo o id do efeito de 1 para 4
bytes na leitura e na escrita, e é registrado por
`MysteriumPatchesFixLoaderMagicka.getASMTransformerClass()`.

**O que também está comprovado:** os dois guardas da transformação
(`CustomLoadingPlugin.foundDragonAPI` e `checkIsDragonApiFilePresent()`) **não dependem do lado** —
dependem apenas de nomes de arquivo em `mods/` e do diretório de trabalho. Nenhum arquivo deste
projeto casa com "dragonapi".

**O que os logs mostram:** transformação aplicada em 3/3 logs de **cliente** e registrada em 0/4 logs
de **servidor**. Como a linha é escrita no carregamento da classe, a ausência no servidor é
compatível com "a classe nunca foi carregada ali" (nenhum efeito de poção enviado). Ela **não prova**
que o servidor não transforma.

**Risco real:** o crash de 2026-12-03 (cliente lendo 4 bytes onde o servidor gravou 1) exige um lado
transformado e o outro não. Como os guardas não dependem do lado, a causa restante é **artefato AM2
diferente em cada lado** — e o AM2 usado neste projeto (`am25_nocofh.jar`) declara
`FMLCorePlugin: net.tclproject.mysteriumlib.asm.fixes.MysteriumPatchesF`, que **não** é o coremod do
AM2 original.

**Estado da rodada 4 (2026-12-05): PRIMEIRA CHECAGEM FECHADA, restam as duas de runtime.**

- (1) **Mesmo arquivo nos dois lados — confirmado.** `nntdarkmp_testD/mods/Ars-Magica-2-Mod-1.7.10.jar`
  (cliente) e `AUDITORIA_DBC/HOMOLOG_SINGLE_PLAYER/mods/Ars-Magica-2-Mod-1.7.10.jar` (servidor) têm o
  mesmo SHA-256 `be425660daa136a83c5c736544862507e2d153464a4b0bca72315f91a7f369df`. Os dois declaram
  `FMLCorePlugin: am2.preloader.AM2PreloaderContainer`, que registra
  `{AccessTransformers, BytecodeTransformers}`; `BytecodeTransformers` é quem reescreve
  `S1DPacketEntityEffect` (`readByte→readInt`, `writeByte→writeInt`), com guarda
  `AM2PreloaderContainer.foundDragonAPI`.
- **Consequência:** a hipótese "artefato AM2 diferente em cada lado" **não se aplica** a este par de
  instâncias. Com o mesmo JAR e nenhum arquivo `*dragonapi*` em `mods/`, os dois guardas avaliam
  igual, então a transformação é simétrica por construção.
- (2) e (3) **fechadas em 2026-12-05 (runtime):** servidor dedicado novo com o mesmo AM2 e os três
  JARs revisados, cliente 1.7.10 do mesmo par, `TestPlayer` conectado (01:42:48) e efeito aplicado por
  RCON (`Given Speed (ID 1) * 3 to TestPlayer for 60 seconds`, 01:45:11). O log do servidor contém
  `Core: Altering definition of net.minecraft.network.play.server.S1DPacketEntityEffect` (01:37:25) e o
  do cliente a mesma linha (02:41:39). Detalhe novo e importante: a linha sai no **carregamento da
  classe** (o AM2 carrega o pacote na inicialização), não quando o efeito é enviado — aplicar o efeito
  não gera linha nova. Logs em `AUDITORIA_DBC/AM2_RUNTIME_Server/logs/`.
- **Escopo do que foi testado:** par de 19 mods no servidor (AM2, CustomNPCs, AnimationAPI, unimixins,
  scala e os três JARs) e o mesmo conjunto + JBRA no cliente — não o modpack completo de 34 mods. Os
  três JARs do BigTP não referenciam `S1DPacketEntityEffect`, então não há caminho pelo qual entrem
  nessa transformação.
- O artefato `am25_nocofh.jar` (SHA `e68c59ad…`, coremod `MysteriumPatchesF`) **não** é o usado por
  essas instâncias; ele pertence a `AUDITORIA_DBC/AM25_NOCoFH_Server/`.

Detalhe em `COMPATIBILITY_MATRIX.md` §4.

### R2 — Recompensa de TP: a origem do valor (ALTO → MÉDIO, reformulado)

**Correção de premissa desta rodada.** O valor aplicado em `JRMCorePacHanS.handleData` **não vem do
cliente**. No bytecode original, o caminho da recompensa (tipo de pacote 80) é:

```text
587  getstatic JRMCoreConfig.ssc                 // tabela de recompensas do SERVIDOR
610  ssc.split(";")                              // -> entradas por código de compra
786  parseInt(local16[id])                       // contador de usos, do SERVIDOR
796  local10 - local17 ; iflt -> aborta          // saldo de compras, do SERVIDOR
881  getUrlContents(ssurl + ... )                // validação remota, do SERVIDOR
919  local15[id].substring(0,2).contains("TP")   // tipo da recompensa, do SERVIDOR
948  getInteger("jrmcTpint")                     // saldo atual
957  parseInt(local15[id].substring(2))          // VALOR da recompensa, do SERVIDOR
993  setInteger("jrmcTpint", 22)                 // gravação (hoje: gainCompat)
```

O cliente envia apenas o **código de compra** (`data`) e o tipo (80). O valor nasce de
`JRMCoreConfig.ssc` e a autorização de uso vem do contador do servidor e da resposta remota
("has used up"). Portanto o servidor **já é autoridade** do valor nesse caminho.

**O que continua aberto:**

- um cliente modificado pode **repetir** a solicitação; a defesa é o contador de usos e a resposta
  remota, não o BigTP. Se `ssurl`/`ssc` estiverem vazios (config padrão), o caminho inteiro é
  inerte;
- um operador que configure `ssc` com valor absurdo é limitado por `TpIngress` (teto de 2e9 por
  evento);
- requisições HTTP repetidas continuam possíveis (custo de rede, sem ganho sem código válido).

**Mitigação implementada:** `TpIngress` recusa `<= 0`, limita a 2e9 e registra cada ganho aceito
(`INGRESS ACCEPT delta=... balance=...`), o que torna uma repetição visível no `bigtp-debug.log`.

### R1 — Addons que gravam `jrmcTpint` absoluto (MÉDIO)

Varredura dos 10 JARs de `mods/` do servidor: só JRMCore (7 classes originais), NPCDBC (1) e
**CustomNPCs (1)** citam a chave. `ScriptDBCPlayer.setTP(int)` grava `jrmcTpint` absoluto no composto
real; `getTP()` lê o espelho. Sob o BigTP: leitura saturada em 2.147.483.647, escrita **inerte** (a
autoridade `jrmcTpL` não é tocada). Sem corrupção nem perda; a API de script fica sem efeito de
escrita. Correção exigiria patchear um quarto JAR e mudar semântica de terceiro — fora do escopo.

### R6 — `NPCDBC.DBCData.TP` é `int` (MÉDIO)

O espelho do NPC continua 32 bits; um NPC acima de 2.147.483.647 vê valor saturado nas telas que
leem o campo `int`. `StatSheetGui` já lê `curTPLong`. Não alterado para não mudar a API do addon.

### R15 — Servidor não identifica cliente antigo (MÉDIO)

O pacote de estatísticas é somente servidor→cliente. O cabeçalho protege o **cliente novo** contra
servidor antigo; o servidor não tem como recusar um cliente stock. Playerdata do servidor não é
afetada; a HUD do cliente antigo mostra valor errado. Mitigação: distribuir os três JARs juntos,
conferindo SHA-256.

### B3 — Sem carga nem sessão longa (lacuna de evidência)

Nenhuma medição de TPS/MSPT/CPU/GC com o número de jogadores do servidor, por instrução (o hardware
não comporta). **Não** deve ser lido como "capacidade aprovada". O único número medido até hoje
(build anterior, 1 jogador): 20 TPS, MSPT 4,94–8,88 ms, RSS ~1,93 GB.

### R18 — AM2 é o único mod do modpack que reescreve classe de rede vanilla (MÉDIO)

Varredura do projeto: nenhum JAR do NanatsuCore referencia `S1DPacketEntityEffect`. O AM2 é o único
que reescreve uma classe de rede vanilla, e o faz por nome de arquivo/diretório. Qualquer mudança de
`mods/` (renomear, mover, adicionar DragonAPI) muda o resultado da transformação nos dois lados ao
mesmo tempo. Registrar o SHA-256 do JAR AM2 junto com o dos três JARs do BigTP.

---

### R19 — custo exibido é 64 bits, mas a origem do array difere entre tela e servidor (MÉDIO)

Estado depois da revisão: **todo** sítio que imprime custo de upgrade usa `attrCstLong` (3 em
`JRMCoreGuiScreen`, 1 em `StatSheetGui`), e o verificador falha se algum voltar a imprimir o `int`.
As chamadas `attrCst([II)I` restantes (2 em `JRMCoreGuiScreen`, 1 em `StatSheetGui`) guardam o valor
em `int` apenas para lógica (estado de botão / comparação com o saldo) e não imprimem nada.

**O que já está provado:** para a mesma entrada, o número formatado e o valor descontado são o mesmo
`long` — `GuiChargeParityTest` chama `TpAccess.attrCstLong` e `AttributeCost.total`, aplica o débito num
`TpStore` real e confere o saldo, inclusive ×1000 acima de 2.147.483.647 (135.499.500.000). O
verificador confirma que as duas entradas chamam `AttributeCost.total`.

**O que não está provado:** que o número na tela seja exatamente o número descontado, porque a
entrada não é a mesma. A tela calcula `attrCstLong(JRMCoreH.PlyrAttrbts, modoCliente)`; o servidor
calcula `attrCstLong(JGPlayerMP.getAttributes(), pacote/6)`. Fórmula, modo e função são iguais — o
**array** é que vem de lados diferentes (espelho do cliente × NBT do servidor). Se o cliente estiver
dessincronizado, a tela mostra um custo e o servidor cobra outro. Não há prova in-game de que a
sincronização esteja correta em todos os caminhos (login, compra, reconexão).

Efeito secundário: com TP > 2,147 bi e custo > 2,147 bi, a comparação de saldo do botão usa o
espelho saturado (2.147.483.647 ≥ 2.147.483.647), então o botão fica habilitado; o débito real é
feito em 64 bits pelo `handleUpgrade`. Não há perda nem desconto errado.

### R20 — nenhuma validação in-game desta build (MÉDIO)

A build de 2026-12-05 tem prova de bytecode e de fórmula offline, mas **não rodou em jogo**: abrir a
tela de status com TP > 2,1 bi, comprar 1/10/100/1000 pontos, reconectar e conferir persistência
continuam pendentes. Ver `TEST_RESULTS.md` §10.

## 2. Não testados (ambiente)

| # | Item | Motivo |
|---|---|---|
| R5 | HUD/telas não inspecionadas visualmente | sem sessão in-game nesta rodada |
| R8 | Migração em playerdata **real do mundo ativo** | executada em **cópia** (5 arquivos) nesta rodada; o mundo ativo não foi tocado por instrução |
| R9 | `handleTech`, `handleQuad`, `/jrmc accept` sem teste em jogo | idem |
| R10 | Atributos/upgrade sem teste em jogo | idem |
| R11 | `-Dbigtp.log=0` em jogo | testado só em JVM de teste (PASS) |
| R13 | `-Xverify:all` nas classes que referenciam Minecraft | nomes MCP só resolvem sob FML; feito para o pacote de stats |
| R14 | Outra JVM/SO/instalação limpa | não executado |
| R16 | `S1DPacketEntityEffect` de ponta a ponta com efeito aplicado | sem display para LWJGL |
| R17 | Mods que só existem no cliente | fora da varredura de `mods/` do servidor |

---

## 3. Fechados nesta rodada

| Item | Como foi fechado |
|---|---|
| Frame truncado **depois** do cabeçalho (fase 3) | `Protocol.checkFrameSize(readableBytes, attrs)`: recusa antes de `readLong`, nomeando os dois tamanhos; 1 teste novo + checagem no verificador |
| Ganho aceito sem trilha de auditoria (fase 2) | linha `INGRESS ACCEPT delta=... balance=...`; 1 teste novo |
| Repetição/valor excessivo sem teste (fase 2) | 2 testes: replay por evento e escrita legada saturada como no-op |
| Migração de playerdata | executada em cópia de 5 arquivos reais: 1 migrado (2.147.483.647 → 899.998.438.457.555), 0 falhas, origem intacta por hash |

## 4. Regras deste documento

- Risco só sai daqui com teste e evidência no relatório correspondente.
- "Mitigado" ≠ "resolvido".
- Nenhum número de desempenho é estimado; o que não foi medido está escrito como não medido.
