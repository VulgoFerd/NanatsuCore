# 09 — Roteiro de validação em jogo

Este documento é o plano de teste para a **Fase 7/8** do plano mestre: um servidor dedicado
descartável, com mundo novo, antes de qualquer afirmação de que o BigTP funciona em jogo.

Nada aqui foi executado. Todos os itens começam como `NOT TESTED`.

---

## 0. Pré-requisitos e instalação

1. **Backup do mundo original** — fora de escopo do roteiro, mas obrigatório.
2. Instalar **um** JAR por mod id (dois JARs do mesmo mod derrubam o FML):
   - `JRMCore-v1.3.51-bigtp-rebuild.jar` (SHA `aee254be…8b3033d1`? **Não** — usar o da build mais recente:
     `29dc1c7c903f93350a9e366bd184ab2ad8fceb90472182823c541e9f29688cff`)
   - `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar`
   - `DragonBlockC-v1.4.85-bigtp-rebuild.jar`
   - CustomNPCs 1.11.1 + os três JARs Scala (sem mudança)
3. **Cliente e servidor com o mesmo JRMCore patcheado.** Se um dos lados for o original, o pacote
   de stats lê lixo no primeiro sync.
4. Confirmar versões: MC 1.7.10, Forge 10.13.4.1614, Java 8, JRMCore 1.3.51, DBC 1.4.85,
   NPCDBC 1.2.1-hotfix1.
5. Arrancar o servidor com `-Xverify:all` e verificar que não há `VerifyError`/`NoSuchFieldError`.

---

## 1. Preparação do estado de teste

| Passo | Comando / ação | Resultado esperado |
|---|---|---|
| 1.1 | Entrar como jogador `A` | mundo carrega, sem erros no log |
| 1.2 | `/jrmctp add A 2147483647` | HUD mostra `2,147,483,647` |
| 1.3 | `/jrmctp view A` (ou equivalente) | confirma 2.147.483.647 |
| 1.4 | Inspecionar `playerdata/<uuid>.dat` → `pres.jrmcTpint` e `pres.jrmcTpL` | int = 2.147.483.647, long = 2.147.483.647 |

Se o passo 1.4 falhar, **parar**: a migração não correu ou o patch não está activo.

---

## 2. Coleta que empurra o saldo acima de `Integer.MAX_VALUE`

Escolher um caminho de coleta real que passe por `JRMCorePacHanS.handleData` (minigame de
coleta / compra de TP por EXP). Se nenhum estiver disponível, usar `/jrmctp add A 100` como
substituto de teste — mas isso **não** exercita a mensagem de coleta.

| Passo | Acção | O que observar |
|---|---|---|
| 2.1 | Saldo em 2.147.483.647, disparar uma coleta de 100 TP | — |
| 2.2 | Ler o chat do jogador | `You have successfully bought 100 TP and now has 2,147,483,747.` |
| 2.3 | Ler o log do servidor (`PWSPlog`) | mesmo número, mesmo formato |
| 2.4 | Olhar a HUD | `2,147,483,747` (não `2,147,483,647`) |
| 2.5 | Confirmar que **não** aparece "and N has gone wasted!" | — |
| 2.6 | Inspecionar o NBT guardado | `pres.jrmcTpint` = 2.147.483.647 (saturado), `pres.jrmcTpL` = 2.147.483.747 |
| 2.7 | Sair e voltar ao mundo | HUD, chat e NBT iguais ao passo 2.4/2.6 |

**Critério de PASS:** passos 2.2, 2.3, 2.4 e 2.6 todos com o mesmo número, e 2.5 sem aviso de
excedente. **Um** deles a divergir é FAIL.

---

## 3. Valores de fronteira

Repetir o passo 2 com saldos iniciais diferentes, para apanhar o ponto exacto em que o `int`
transborda:

| Saldo inicial | Ganho | Total esperado | O que verificar |
|---|---:|---:|---|
| 2.147.483.646 | 1 | 2.147.483.647 | sem saturação, HUD exacto |
| 2.147.483.647 | 1 | 2.147.483.648 | HUD passa de `INT_MAX`; mensagem com 2.147.483.648 |
| 2.147.483.647 | 100 | 2.147.483.747 | o aviso "has gone wasted" **não** aparece |
| 3.000.000.000 | 1.000.000.000 | 4.000.000.000 | HUD com 25 caracteres; verificar corte/clipping (ver §5) |
| 9.000.000.000 | 223.372.036.854.775.807 | `Long.MAX_VALUE` | saturação em `gain` |

Para o último caso, o HUD deve mostrar `9,223,372,036,854,775,807` e uma nova coleta não deve
aumentar o saldo.

---

## 4. Isolamento entre jogadores

1. Jogador `A` com 3.000.000.000 TP, jogador `B` com 500 TP.
2. `A` dispara uma coleta de 10.
3. Chat de `A` mostra 3.000.000.010; `B` continua a ver 500 na sua HUD.
4. NBT de `B` não muda.

---

## 5. Visual (o que nenhum verificador estático apanha)

Executar com o saldo em 4.000.000.000 e em `Long.MAX_VALUE`, nas três telas e em duas
resoluções (GUI scale 1 e 3):

| # | Tela | O que ver |
|---|---|---|
| V1 | `JRMCoreGuiBars` | o número não vaza da caixa nem sobrepõe "TP:" |
| V2 | `JRMCoreGuiSCM` | idem |
| V3 | `JRMCoreGuiScreen` | nenhuma linha/botão é empurrado |
| V4 | `StatSheetGui` (NPCDBC) | o valor cabe na coluna da ficha |
| V5 | `DBCTalkGui` (DBC) | caixas estreitas não cortam o número |
| V6 | mensagem de chat | a linha não quebra a meio nem sai da largura da mensagem |

Se algum destes falhar, é um problema de layout, não de armazenamento: o número está correcto e
a barra continua a saturar (ver `08-hud-e-validacao-visual.md` §4).

---

## 6. Instalação e compatibilidade

| # | Cenário | Resultado esperado |
|---|---|---|
| I1 | Servidor com os 3 JARs patcheados + cliente com JRMCore original | `NoSuchFieldError` no primeiro desenho — falha visível |
| I2 | Cliente com DBC patcheado + JRMCore original | idem, no primeiro frame da `DBCTalkGui` |
| I3 | Dois JARs do mesmo mod id em `mods/` | `DuplicateModsFoundException` no arranque |
| I4 | Servidor com os 3 JARs + cliente com os 3 JARs | arranque limpo, sync correcto |

I1 e I2 são comportamento esperado, não bugs — servem para confirmar que a dependência é real.

---

## 6b. Validação do teto por evento (novo)

Com o saldo a 0, disparar uma coleta que, na origem, tentaria dar 5.000.000.000 TP num só
evento (ex.: recompensa de minigame ou `/jrmctp` de admin com valor alto).

| Passo | Acção | Resultado esperado |
|---|---|---|
| C1 | Saldo 0, coleta de 5e9 num evento | saldo = 2.000.000.000 (teto aplicado) |
| C2 | Repetir mais duas vezes | saldo = 6.000.000.000 (acumula livremente) |
| C3 | Verificar HUD após C2 | 6.000.000.000 (acima de 2e9, sem teto ao saldo) |
| C4 | `/jrmctp add A 9000000000` (admin, sem teto) | saldo = 9.000.000.000 (o teto é só por evento via `gain`) |

Se C1 der 5e9, o teto não está activo; se C2 não acumular, o teto foi aplicado ao saldo em
vez de ao evento.

## 7. O que está por validar **antes de fechar a mensagem de coleta**

A mensagem está implementada e coberta por teste estrutural e por fixture. Ainda falta:

1. **Comportamento real da mensagem.** O verificador confirma que `TpAccess.read` foi inserido e que
   `append` mudou para `(J)`. Não confirma que o valor impresso é o saldo real. Só o passo 2.2
   prova isso.
2. **A supressão do aviso.** O `iconst_0` força o branch, mas não foi visto em execução. Se a JVM
   rejeitar o código morto ou o `if` se comportar de forma inesperada, a mensagem pode mostrar
   ` and  has gone wasted!` (com o número vazio). Passos 2.5 e 13d/13e do `08`.
3. **O log do servidor.** `PWSPlog` usa `iload 22` no original; o patch troca para `TpAccess.read`
   no mesmo sítio. Falta confirmar que o log não é escrito por outro caminho (ex.: chamada
   separada a `jrmcDataToP`) que ainda use o int.
4. **`jrmcDataToP`.** Chamado em 1026, depois da escrita. Se empurrar o TP para o cliente por
   outro canal que não o pacote de stats, a HUD pode receber o valor limitado mesmo com a mensagem
   correcta. Verificar se `jrmcDataToP` chama `Stats2` e, em caso afirmativo, se passa o long.
5. **Outros sítios de exibição de TP.** A varredura encontrou `curTP` em 8 classes, mas só 5
   foram patcheadas (as que formatam com `numSep`). Se alguma das 3 restantes (`JRMCoreH`,
   `JRMCorePacHanC`, `JRMCorePacHanS`, `JRMCorePStats2`) desenhar o valor por outro caminho, fica
   por cobrir. Confirmar por grep no código fonte do mod, se disponível, ou por análise do
   bytecode das classes não listadas em `08` §3.
6. **Coleta por EXP/alinhamento.** `JRMCoreH.expPls` e `tpalgn` somam TP via `setInt`. O patch
   intercepta (`setCompat`), mas a mensagem de coleta específica (`handleData`) não é usada nesse
   caminho — não há mensagem de chat. Confirmar que o saldo cresce acima de 2e9 mesmo assim.
7. **Dois jogadores em simultâneo.** O `pres` compound é por jogador, mas o pacote de stats é
   enviado por jogador. Confirmar que `curTPLong` do cliente A não é sobrescrito pelo sync de B.
8. **Respawn e mudança de dimensão.** O campo estático `curTPLong` pode ficar obsoleto se o pacote
   não for reenviado. Verificar se `handleTick`/`handleChar` reenviam após respawn.

Os itens 3 e 4 são os mais prováveis de revelar um bug real; os restantes são de robustez.

---

## 8. Formato de registo

Para cada passo, anotar `PASS`, `FAIL` ou `NOT TESTED` com a evidência (captura, linha de log,
hash do save). Só `PASS` com evidência conta. Um `FAIL` num dos itens 2–4 bloqueia o fecho da
mensagem de coleta; um `FAIL` em 5–8 bloqueia o fecho da HUD, mas não da mensagem.
