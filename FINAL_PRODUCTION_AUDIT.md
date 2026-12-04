# NanatsuCore — Auditoria final de produção (BigTP)

**Data:** 2026-12-04 (rodada 2)
**Escopo:** `BIGTP_REBUILD/` — runtime `bigtp.core`, patcher, verificador, testes, JARs de `dist/`
**Commit de partida:** `4f60445`
**Natureza:** análise estática de bytecode + suíte offline + verificação pela JVM. **Sem** teste de
carga e **sem** teste in-game nesta rodada. Nenhum JAR de produção foi substituído; nenhum save
original foi tocado.

---

## 1. Veredito

# ⚠️ APROVADO COM RESSALVAS — para homologação

O que está comprovado: persistência de 64 bits com o INT apenas como espelho, migração de saves
antigos, versionamento e validação do protocolo de rede, validação do único valor de TP que vem do
cliente, correção do vazamento de referências de jogador, log limitado e com rotação, build limpo e
JARs verificáveis. Suíte de **74/74** casos e **61** checagens do verificador nos três JARs.

O que **não** está comprovado e impede o carimbo "APROVADO para produção":

1. o **formato novo do pacote nunca rodou em jogo** (o cabeçalho de protocolo foi adicionado nesta
   rodada e só foi exercitado offline);
2. a **incompatibilidade do Ars Magica 2** com `S1DPacketEntityEffect` continua **NÃO VERIFICADA** —
   e a evidência anterior de que estava resolvida **não existe nos logs** (§5);
3. HUD, telas, `handleTech`/`handleQuad`/`/jrmc accept`/atributos não foram exercitados em jogo com
   este build;
4. capacidade multiplayer não foi medida (fora do escopo por instrução — e não deve ser inferida).

Não é **REPROVADO**: não há falha crítica conhecida no código do BigTP. É **APROVADO COM RESSALVAS**
porque tudo o que o ambiente permite provar está provado e documentado, e o que falta está nomeado
com o teste exato que o fecha.

---

## 2. Pendências reais desta rodada (lista objetiva)

Levantadas **antes** de alterar código, a partir dos relatórios anteriores e do bytecode.

| # | Pendência | Estado após esta rodada |
|---|---|---|
| P1 | Protocolo de stats 32→64 bits sem identificação de versão (B2) | **corrigido** — cabeçalho magic+versão, validação antes de ler campos, 8 testes, verificador |
| P2 | `handleData` aceita valor de TP do cliente sem validação explícita (R2) | **corrigido** — `TpIngress` (recusa ≤ 0, teto por evento, log, contadores, 7 testes) |
| P3 | `BigTpLog` não criava diretório ausente | **corrigido** — `mkdirs` + teste |
| P4 | `TpAccess` com referências de jogador / crescimento | **já corrigido** (UUID + expiração); agora com testes de 5.000 ciclos e 2.000 expirações |
| P5 | `BigTpLog` sem limite / rotação | **já corrigido**; testes de rotação, colapso, diretório e caminho inválido |
| P6 | Persistência LONG x espelho INT | **comprovada offline**; teste novo prova que escrita no INT não sobrescreve o LONG |
| P7 | NPCDBC `DBCData.TP` continua `int` | **risco documentado** (R6) — decisão de não alterar API do addon |
| P8 | CustomNPCs `ScriptDBCPlayer.setTP/getTP` | **analisado**: leitura devolve espelho, escrita é inerte; sem corrupção (R1) |
| P9 | AM2 `S1DPacketEntityEffect` | **NÃO VERIFICADO** — ver §5; a evidência anterior estava errada |
| P10 | Nenhum teste de carga / sessão longa | **fora do escopo** por instrução; registrado como lacuna de evidência (B3) |
| P11 | `-Xverify:all` com classpath do Forge | **executado** para o pacote de stats; limitado por nomes MCP para o resto |

Não houve reimplementação de sistema que já funcionava: o patch set de 64 bits, o espelho e o HUD
permanecem os mesmos, cobertos pelos mesmos testes.

---

## 3. O que foi verificado diretamente no código

| Afirmação | Verificação | Resultado |
|---|---|---|
| Autoridade em `jrmcTpL` (TAG_Long), espelho em `jrmcTpint` | `TpStore.read`/`write`/`migrate` | **confirmado** |
| Precedência `jrmcTpL → jrmcTplong → jrmcTpint → jrmcTp → 0` | `TpStore.migrate` | **confirmado** |
| Tipo NBT validado antes do uso | `Tag.type` + comparações | **confirmado** |
| Espelho saturado em `Integer.MAX_VALUE` e incapaz de sobrescrever o LONG | `TpStore.mirror`, teste novo | **confirmado** |
| Negativo normalizado para 0 | `clamp`/`write`/`migrate` | **confirmado** |
| Pacote com cabeçalho de protocolo e validação antes dos campos | `javap` do JAR + 3 checagens do verificador | **confirmado** |
| Nenhuma escrita de TP do JRMCore fora do patch set | varredura das 7 classes com `jrmcTpint` × `TP_METHODS` | **confirmado** |
| Único valor de TP vindo do cliente é `handleData` | checagem estática "sem `parseInt` alimentando escrita de TP" + leitura de `handleTech`/`handleQuad` | **confirmado** (heuristicamente, ver §7) |
| Nenhum JAR do projeto toca `S1DPacketEntityEffect` | `unzip -l`/varredura | **confirmado** (0 referências) |

---

## 4. Correções desta rodada (detalhe em `TECHNICAL_CHANGES.md`)

### 4.1 Protocolo versionado (P1/B2)

Payload do pacote de estatísticas passa a começar com `int magic = 0x42545032` e
`int version = 2`. `fromBytes` valida tamanho mínimo, magic e versão **antes** de ler qualquer campo;
divergência lança `ProtocolException` com motivo legível e grava `PROTO ...` no log, sem atribuir
`curTPLong`/`curTP`/`curExp`/`align`.

Evidência: bytecode gerado (`javap`), 3 checagens do verificador, 8 testes, `-Xverify:all` nas duas
classes do pacote com o classpath do Forge.

Limite honesto: o **servidor não identifica cliente antigo** (o pacote é só servidor→cliente). O
playerdata do servidor não é afetado; a HUD de um cliente antigo fica errada. Regra: distribuir os
três JARs juntos, protocolo 2 nos dois lados (R15).

### 4.2 Validação do TP vindo do cliente (P2/R2)

`TpIngress`: valor ≤ 0 recusado; acima de 2.000.000.000 (teto original por evento) limitado; tudo
registrado no log e em contadores. Comportamento funcional idêntico ao anterior (o `TpStore` já
ignorava ≤ 0 e já limitava por evento), agora explícito, centralizado e testado.

Continua limitado pela arquitetura: a **recompensa nasce no cliente**; um cliente modificado pode
repetir um pacote válido. Fechar isso exige reescrever o caminho de recompensa do JRMCore.

---

## 5. Ars Magica 2 — correção de uma conclusão anterior

A rodada anterior declarou B4 "RESOLVIDO" citando a linha
`Core: Altering definition of net.minecraft.network.play.server.S1DPacketEntityEffect` como
"confirmada no log do servidor". **Essa linha não existe em nenhum log de servidor desta máquina.**

| Evidência | Resultado |
|---|---|
| `am2.preloader.BytecodeTransformers.alterS1DPacketEntityEffect` reescreve `readByte→readInt` e `writeByte→writeInt` em `S1DPacketEntityEffect` | **confirmado no bytecode** |
| Transformador pulado se algum arquivo de `mods/` contiver `dragonapi` no nome | **confirmado**; nenhum JAR do modpack tem |
| Logs de **cliente** com a transformação aplicada | **3 de 3** |
| Logs de **servidor** com a transformação aplicada | **0 de 4** (com AM2 instalado, só `World` foi alterado) |

Conclusão: o mecanismo está comprovado, a aplicação no **servidor** não. O crash de 2026-12-03
(cliente lendo 4 bytes onde o servidor gravou 1) é exatamente a assinatura dessa assimetria, e não há
evidência de que ela tenha sido eliminada. **B4 = NÃO VERIFICADO**, com a checagem de uma linha no log
do servidor como critério de fechamento (`COMPATIBILITY_MATRIX.md` §4.3).

---

## 6. Testes executados

`bash tools/build.sh` → **EXIT=0**

```text
PASSED: 74      FAILED: 0        (unitários, com -Xverify:all)
PASS log: -Dbigtp.log=0 disables the diagnostic file   (JVM separada)
=== 41 passed, 0 failed ===      (verificador JRMCore, 362 classes)
=== 10 passed, 0 failed ===      (verificador NPCDBC, 521 classes)
=== 10 passed, 0 failed ===      (verificador DBC, 838 classes)
VERIFIED JinRyuu.JRMCore.p.JRMCorePStats2{, $Handler}   (-Xverify:all, classpath Forge)
```

22 casos novos: protocolo (8), ingress (7), persistência/espelho (3), memória (2), log (2).

Não executados (detalhe em `TEST_RESULTS.md` §6): multiplayer, sessão longa, in-game com este build,
aplicação de efeito com AM2 e cliente, migração de playerdata real, HUD visual, cliente antigo
montado, instalação limpa.

---

## 7. Riscos residuais (resumo; detalhe em `REMAINING_RISKS.md`)

| # | Risco | Gravidade | Estado |
|---|---|---|---|
| B3 | Sem teste de carga/sessão longa (fora do escopo) | lacuna de evidência | documentado |
| B4 | AM2 `S1DPacketEntityEffect` sem comprovação no servidor | **ALTO** | **não verificado** |
| R1 | Addons que gravam `jrmcTpint` absoluto — CustomNPCs `setTP` inerte | MÉDIO | analisado |
| R2 | Recompensa originada no cliente pode ser repetida | ALTO | mitigado (validação por evento) |
| R6 | `NPCDBC.DBCData.TP` é `int` | MÉDIO | documentado |
| R15 | Servidor não identifica cliente antigo | MÉDIO | documentado |
| R5/R8/R9/R10/R11/R13/R14 | HUD visual, migração real, técnicas/quad/accept, atributos, log desligado em jogo, `-Xverify` parcial, outro ambiente | MÉDIO/BAIXO | não testado |

---

## 8. Recomendação antes de liberar para jogadores

1. Instalar os três JARs de `dist/` **em cópia** de servidor e um cliente; entrar com um personagem de
   teste; conferir saldo, gastar TP, reconectar, reiniciar o servidor. Isto fecha o P1 em jogo.
2. `grep "Altering definition of net.minecraft.network.play.server.S1DPacketEntityEffect"
   logs/latest.log` no servidor com AM2 — fecha ou confirma B4.
3. Migrar uma **cópia** de `playerdata` com `bigtp.migrate.PlayerdataMigration` e conferir 3 saldos.
4. Só então promover `APROVADO COM RESSALVAS` → `APROVADO` para homologação.

Nada neste documento foi inferido de relatório anterior: cada linha tem o artefato indicado no
documento correspondente (`TEST_RESULTS.md`, `COMPATIBILITY_MATRIX.md`, `TECHNICAL_CHANGES.md`).
