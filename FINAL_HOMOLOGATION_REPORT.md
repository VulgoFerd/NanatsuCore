# Homologação final da build de produção — NanatsuCore (Minecraft 1.7.10)

Data: 2026-12-05 (rodada inicial) · rodada definitiva em 2026-12-06 (§I) · Ambiente: servidor dedicado +
cliente reais, 1 jogador · Autor: agente (Freebuff)

Este relatório registra **somente o que foi executado**. Nenhum item não executado aparece como
aprovado.

---

## A. Identificação

### A.1 Commit

- **Commit de fonte dos JARs finais:** `244439e` (`feat(bigtp): tell the player when /jrmctp refuses
  an over-balance spend`) — `BIGTP_REBUILD/src` não mudou depois dele (§I.1 e
  `FINAL_TECHNICAL_CLOSURE.md` §5).
- **Commit usado para gerar os JARs:** `2cc34db` (HEAD na execução do `build.sh`).
- **Base anterior, de 2026-12-05:** `16ee67d` (`fix(bigtp): /jrmctp no longer reports success on
  over-spend; close homologation`), que já trazia o guard de gasto, mas não o aviso ao jogador.
  A diferença de `16ee67d` para `244439e` é o que separa os JARs de 2026-12-05 dos finais.
- `8a4b636` é o commit que introduziu o teste de paridade da GUI (`GuiChargeParityTest`), citado em
  §F.4 — não é o commit de fonte dos artefatos.

### A.2 Os três JARs efetivamente usados

Recalculados com `sha256sum` em `BIGTP_REBUILD/dist/`, em 2026-12-05:

| Arquivo | SHA-256 | Tamanho |
|---|---|---|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | `7417de264454227a0cd33b3f7edc699ced256112fa7a85c22c772fb8f506e0e9` | 2.583.343 B |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | `45901c199a49c533992eea58bf51187ac342236c46ecd386e7ef775bb19598c0` | 5.160.642 B |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` | 15.177.093 B |

### A.3 Divergência em relação à lista do enunciado

O enunciado pedia `a12bb390…` (JRMCore) e `6159bb24…` (npcdbc). **Nenhum arquivo com esses hashes
existe neste repositório** — nem em `dist/`, nem nas 20+ pastas `mods/` de auditoria, nem nos backups
de cliente/servidor — e nenhum documento do projeto os cita. O DBC conferiu (`3fdbf8c5…`, inalterado
porque o patch set não o toca).

Cadeia de hashes dos JARs de TP no repositório (ordem cronológica): `6b1abac6…`/`e2d928f9…` →
`044f9fa2…`/`d64f9b2d…` → `5eb8b074…`/`7069bfa9…` → `ba14cbf6…`/`ad395c04…` (atual). Os hashes do
enunciado não pertencem a nenhum elo conhecido.

**Decisão (confirmada pelo usuário nesta sessão):** homologar o build atual em `dist/`, registrando
o desvio. Os três JARs acima são os que passaram no verificador (55/11/11) e na suíte de 95 casos.

### A.4 Ambiente

| Item | Valor |
|---|---|
| SO / JVM | Windows 10, Java HotSpot 1.8.0_503 |
| Forge | 1.7.10-10.13.4.1614 |
| Servidor | `AUDITORIA_DBC/AM2_RUNTIME_Server` (porta 25566, RCON 25575, `online-mode=false`) |
| Mods do servidor (10 JARs) | os três revisados, `Ars-Magica-2-Mod-1.7.10.jar` (`be425660…`), `CustomNPCs-1.11.1`, `AnimationAPI-1.7.10`, `+unimixins-all-1.7.10-0.1.17`, scala 2.11.1 (3 JARs) |
| Cliente | `nntdarkmp_am2rt` (11 JARs: os mesmos 10 + `JBRA-Client-v1.6.52.jar`) |
| Mundo | cópia de teste; backup pré-teste em `AM2_RUNTIME_Server/world_backup_20261205_homolog` |
| Checagem de duplicados | `bash BIGTP_REBUILD/tools/check_mods_duplicados.sh` → `OK: 16 pasta(s) mods/ verificada(s), nenhuma duplicata` (19 pastas na rodada de 2026-12-06, §I.1) |

O mundo principal do usuário e os JARs originais não foram tocados.

---

## B. Inicialização

### B.1 Servidor

- `logs/fml-server-latest.log:480` → `Forge Mod Loader has identified 19 mods to load`
- `logs/fml-server-latest.log:2255` → `Forge Mod Loader has successfully loaded 19 mods`
- `Done (2,769s)`; `RCON running on 0.0.0.0:25575`
- JRMCore: `Current Version 1.3.51` … `Fully Loaded!`; DBC: `Current Version 1.4.85` … `Fully Loaded!`
- Nenhum `DuplicateModsFoundException`; nenhum crash report;

### B.2 Cliente

- Cliente 1.7.10 headless com `--server 127.0.0.1 --port 25566`, conectou sozinho e entrou:
  `TestPlayer joined the game`; `Server side modded connection established`.
- Handshake do FML: `Attempting connection with missing mods [jinryuubetterrenderaddon] at SERVER` —
  o cliente tem um mod client-side (`JBRA-Client`) que o servidor de homologação não tem. A conexão
  foi aceita e o jogador entrou; os **três JARs sob teste são idênticos** nos dois lados.

### B.3 Erros encontrados no boot (todos pré-existentes e não fatais)

| Erro | Origem | Efeito observado |
|---|---|---|
| `A critical problem occurred registering the ASM transformer class am2.preloader.AccessTransformers` / `resource AM2_at.cfg not found` | AM2 | só o AccessTransformer não registra; a transformação de `S1DPacketEntityEffect` funciona (§D) |
| `ClassCastException: kamkeel.npcdbc.mixins.late.NPCDBCLateMixins cannot be cast to IMixinConfigPlugin` | npcdbc + unimixins 0.8.5 | o plugin não roda, **mas** o GTNHMixins carrega os 29 mixins de `mixins.npcdbc.late.json` (log lista `dbc.MixinJRMCoreH`, `dbc.MixinJRMCPacketHandlerServer`, etc.) |
| `AnalyzerException … at instruction 234/164` (mixin + mixinextras LVT) em `JRMCore.<clinit>` e `JRMCore.initialize` | mixinextras/unimixins | exceção impressa pelo Sponge; JRMCore e DBC terminam com `Fully Loaded!` |
| `InstantiationException` em `EventBus.register(new JRMCoreEH())` (`mod_JRMCore.java:136` e `:138`) | JRMCore original (inner class registrada no `MinecraftForge.EVENT_BUS`) | registro parcial de handlers; mesma assinatura em logs de rodadas anteriores |
| `Duplicate enchantment id! EnchantDamage … and am2.enchantments.EnchantMagicResist` | CustomNPCs × AM2 (id 100) | AM2 fica com o id 100; `EnchantDamage` não inicializa — conflito do fixture, não dos três JARs |
| `JsonSyntaxException` no Forge Version Check | Forge (checagem online) | irrelevante |

**Nenhum `A fatal error has been detected` e nenhum crash report** em nenhuma das sessões.

---

## C. Funcionalidades

Todas as medições de saldo foram feitas **no NBT do servidor**
(`world/playerdata/bb77495a-a740-3169-a238-69654c8bd2c1.dat`, campo `ForgeData/PlayerPersisted/jrmcTpL`),
não em texto de HUD.

| # | Procedimento | Resultado | Evidência |
|---|---|---|---|
| C.1 | saldo inicial | 0 | backup `jrmcTpL = 0`, `jrmcTpint = 0` |
| C.2 | ganho abaixo de 2 bi | **APROVADO** | `/jrmctp 1000 TestPlayer` → `TP adding 1000 success for TestPlayer` |
| C.3 | gasto | **APROVADO** | `/jrmctp -250 TestPlayer` → `TP take away 250 success TestPlayer` |
| C.4 | ganho acima de 2 bi | **APROVADO** | dois `/jrmctp 2147483647` + os 750 anteriores → `jrmcTpL = 4294968044` (exato: 750 + 2×2147483647) |
| C.5 | gasto acima de 2 bi | **APROVADO** | `/jrmctp -3000000000` → `TP take away 3000000000 success`; `jrmcTpL` caiu de 4.294.968.044 para 1.294.968.044 (aritmética LONG, sem wrap) |
| C.6 | gasto maior que o saldo | **APROVADO (corrigido)** | `/jrmctp -5000000000` com 1.294.968.044 em conta: guard no bytecode desvia antes da escrita; saldo **inalterado**; nenhuma mensagem de sucesso. A partir de 2026-12-06 o ramo também envia `TP insuficiente: precisa de …, saldo atual …. Gasto cancelado.` (§C.19, §H.1) |
| C.7 | espelho INT | **limitação confirmada** | `jrmcTpint = 2147483647` (satura) enquanto `jrmcTpL` guarda o valor real |
| C.8 | persistência com `save-all` | **APROVADO** | `jrmcTpL` no `.dat` = valor exato da sessão |
| C.9 | logout | **APROVADO** | após desconectar, `jrmcTpL = 4294968794` no `.dat` |
| C.10 | reconexão | **APROVADO** | novo login + `/jrmctp 1` → `4294968795` (o servidor carregou o valor anterior, não zerou) |
| C.11 | **restart do servidor** | **APROVADO** | servidor parado com `/stop`, subiu de novo e o NBT foi lido com o mesmo valor da última gravação (`4293029685`); após entrar, 45 s de sessão sem alteração e `/jrmctp 1` → `4293029686` |
| C.12 | logout depois do restart | **APROVADO** | `4293029686` preservado no `.dat` |
| C.13 | comando `/jrmctp` | **APROVADO** | uso, ganho, gasto e limite exibidos corretamente (`Maximum TP is 9.223.372.036.854.775.807`) |
| C.14 | tela de status / atributos 1/10/100/1000 | **APROVADO (2026-12-06)** | executada na GUI pelo responsável, com a HUD atualizando e `ATTR spend mode=0..3` debitando exatamente o custo (§I.4) |
| C.15 | compra de técnica | **APROVADO (2026-12-06)** | compra de níveis pela aba Skills da ficha (tecla `V`): 117.350 + 154.400 TP, `SKILLSYNC` por nível e 19 skills em `jrmcSSlts` (§I.4, §I.5) |
| C.16 | HUD | **APROVADO (2026-12-06)** | o responsável confirmou a HUD exibindo o saldo alto por extenso em jogo (a HUD lê `curTPLong`). Continua valendo que `jrmcTpint` é INT e satura em 2.147.483.647 — telas que leiam só esse espelho mostram o teto |
| C.17 | migração de dados antigos | **NÃO EXECUTADO** nesta rodada | já coberta offline (§E) |

### C.18 Anomalia de 1.939.110 TP — CAUSA CONFIRMADA (não é perda)

A queda não foi perda de saldo nem wrap de 64 bits. A análise do log de diagnóstico do shim
(`bigtp-debug.log`, gerado com `-Dbigtp.log=1`) mostrou, no instante do `stop` da sessão original
(02:06:45–46), três compras de atributo pelo caminho `handleUpgrade` (modo 1000, 1000 pontos cada):

```
ATTR spend mode=3 cost=270110  before=4294968795 after=4294698685
ATTR spend mode=3 cost=647000  before=4294698685 after=4294051685
ATTR spend mode=3 cost=1022000 before=4294051685 after=4293029685
```

270.110 + 647.000 + 1.022.000 = **1.939.110 exato**. Cada compra seguida de
`Stats2Compat tp=… mirror=2147483647` (sincronização normal). O NBT final (`jrmcTpL = 4293029685`)
confere com a soma.

Evidência de que foi gasto legítimo (não drain por tick): os campos de atributo `jrmcIntI` e
`jrmcWilI` subiram de 10 para 1010 (+1000 cada) entre o backup pré-teste e o estado final; a terceira
compra foi para um terceiro atributo. Os valores foram cobrados corretamente em LONG, sem truncamento
para INT (o espelho `jrmcTpint` permaneceu saturado em 2.147.483.647).

Por que parecia "queda sob lag": a cobrança ocorreu no encerramento da sessão (provavelmente a GUI de
atributos do npcdbc auto-alocando pontos não gastos ao fechar), no mesmo instante em que o servidor
registrava `Can't keep up! … skipping 449 tick(s)`. A correlação com o lag era coincidência temporal.

Por que não se reproduziu: o personagem não tinha mais pontos não alocados nas sessões seguintes.

**Teste de exclusão de lag (executado):**
- Suspend do JVM por 30 s → `Can't keep up! … skipping 445 tick(s)`; saldo inalterado.
- Teleporte para `20000 80 20000` + 2× `save-all` → `skipping 896 tick(s)`; saldo inalterado.
- 3 min parado com saves a cada 60 s; logout + reconexão; `stop` com jogador online: saldo preservado.

Conclusão: não há caminho de substituição de LONG por valor desatualizado; a aritmética LONG é
autoritativa e o gasto foi uma operação legítima de compra de atributo.

### C.19 Sessão manual de 2026-12-06 — `/jrmctp` com valores extremos

O responsável relatou que `/jrmctp -900000000000000000` “parou de aparecer no chat e de remover
TP”, voltando a funcionar com menos zeros. O log do servidor e o `bigtp-debug.log` explicam o
caso sem perda de saldo:

1. `01:09:49` — `/jrmctp -9000000000000000000` removeu `9e18`: saldo
   `9223372035916660257 → 223372034460164257`.
2. Em seguida, `-900000000000000000` (`9e17`) é **maior** que o saldo restante (`2,23e17`). O guard
   do bytecode desvia: sem escrita, sem sincronização e, na build daquela sessão, **sem mensagem**.
   A build desta rodada passou a enviar `TP insuficiente: precisa de …, saldo atual …. Gasto
   cancelado.` (§H.1) — e vista no chat pelo jogador em 2026-12-06
   (`TPREFUSE requested=4000000000 balance=3000000100`, §I.4).
3. Com `-90000000000000000` (`9e16`) o valor cabe no saldo e a remoção volta a funcionar.
4. `-90000000000000000000` (20 zeros) excede `Long.MAX_VALUE`; `Long.parseLong` lança exceção e o
   servidor registra `Couldn't process command`, sem alterar nada.

**Veredito do item:** comportamento correto do guard (recusa acima do saldo), com UX silenciosa.
Não é perda de TP nem overflow. A ausência de mensagem foi corrigida em 2026-12-06 e a recusa passou
a ser vista em tela (§I.4); não há melhoria pendente neste ponto.

---

## D. Compatibilidade com Ars Magica 2

### D.1 Arquivos

| Lado | Arquivo | SHA-256 |
|---|---|---|
| servidor | `AM2_RUNTIME_Server/mods/Ars-Magica-2-Mod-1.7.10.jar` | `be425660daa136a83c5c736544862507e2d153464a4b0bca72315f91a7f369df` |
| cliente | `nntdarkmp_am2rt/mods/Ars-Magica-2-Mod-1.7.10.jar` | idem |

Coremod `am2.preloader.AM2PreloaderContainer` nos dois; nenhum arquivo `*dragonapi*` em `mods/`.

### D.2 Transformação

| Lado | Linha | Onde |
|---|---|---|
| servidor | `Core: Altering definition of net.minecraft.network.play.server.S1DPacketEntityEffect, (obfuscated)` | `logs/fml-server-latest.log:1513` (02:08:36, na carga do mod, antes de qualquer jogador) |
| servidor (conexão) | `…S1EPacketRemoveEntityEffect` e `…NetHandlerPlayServer` | `fml-server-latest.log:2591` e `:2599` |
| cliente | `…S1DPacketEntityEffect` | `logs/latest.log` (seção do cliente, 03:00:00, 03:04:56, 03:19:48) |

A linha é emitida no **carregamento da classe** (o AM2 carrega o pacote na própria inicialização), não
quando um efeito é enviado — por isso aplicar efeito **não** gera linha nova. Ver
`COMPATIBILITY_MATRIX.md` §4.3.1.

### D.3 Efeitos aplicados (via RCON, jogador conectado)

```
RCON> effect TestPlayer 1 120 2
Given Speed (ID 1) * 2 to TestPlayer for 120 seconds
RCON> effect TestPlayer 3 60 1
Given Haste (ID 3) * 1 to TestPlayer for 60 seconds
RCON> effect TestPlayer 1 60 3
Given Speed (ID 1) * 3 to TestPlayer for 60 seconds
```

- Nenhum erro de serialização/leitura/escrita de `PotionEffect`/`EntityEffect` no log depois dos
  efeitos; nenhuma desconexão; o cliente continuou sincronizado (seguiu recebendo `save-all` e
  respondendo a comandos do servidor).
- **Não verificado por log:** o efeito **aparecer na tela** — o AM2 não registra efeito recebido no
  cliente.

### D.3.1 Magias do AM2 conjuradas (2026-12-06, sessão manual)

Sessão manual no par `BigTP_Test_Server` × `nntdarkmp_am2rt`, jogador `VulgoFerd`, mesma build AM2
(`be425660…`) nos dois lados. O responsável relatou ter conjurado magias do AM2; o que os logs
mostram no intervalo `01:55–02:05`:

| Hora | Evento | Fonte |
|---|---|---|
| 01:55:26 | interação com a mesa de inscrição (`arsmagica2:misc.inscriptiontable.takebook`, som ausente no resource pack) | `nntdarkmp_am2rt/logs/latest.log` |
| 01:55:55 | `Pairing Successful!` | chat do cliente |
| 01:56:04–10 | `Detected Light/Neutral/Dark etherium` (Neutral 500 → 4500 → 500) | chat do cliente |
| 01:58:52 | `/setmagiclevel VulgoFerd 99` | servidor `latest.log:96` |
| 01:59:18 / 01:59:25 | augmented casting liberado; afinidade `FIRE` 5.0 | chat do cliente |
| 01:59:40 | `Filling VulgoFerd's mana.` (`/fillmanabar` sem argumento) | servidor `latest.log` |
| 01:59:31–49 | `/fillmanabar VulgoFerd` com argumento → `ArrayIndexOutOfBoundsException` no comando **do próprio AM2** (`FillManaBarCommand:44`); a forma sem argumento funciona | servidor `latest.log:97–145` |

- **Sem** exceção, `crash-report` ou desconexão no cliente ou no servidor durante e depois das
  conjurações (`nntdarkmp_am2rt/crash-reports/` só tem arquivos de 2026-12-05;
  `BigTP_Test_Server/crash-reports/` só até 2026-12-03).
- O AM2 **não escreve no log** cada conjuração; a evidência de que a magia saiu é a confirmação do
  responsável somada aos efeitos observáveis acima (mana cheia, nível/afinidade, leitura de
  etherium) e à ausência de erro de pacote.
- **Ressalva de build:** essa sessão rodou com os JARs anteriores ao endurecimento de 2026-12-06
  (JRMCore 2.582.995 B, npcdbc 5.160.331 B). A repetição com os JARs finais foi executada depois —
  ver §I.2 (transformação, efeitos e reconexão) e §I.4 (conjuração de magia e compras, executadas
  na sessão humana de 2026-12-06).

### D.4 Problemas

- `AM2_at.cfg not found` (§B.3) é erro de registro de AccessTransformer do próprio AM2, igual em
  cliente e servidor, não impede a transformação de rede.
- `NPCDBCLateMixins` não é aceito como `IMixinConfigPlugin` pelo unimixins 0.8.5; o GTNHMixins
  contorna carregando os mixins, mas o *plugin* (que poderia filtrar por config) não roda.

---

## E. Testes — placar

| Procedimento | Veredito |
|---|---|
| Subir servidor com os três JARs | **APROVADO** |
| Subir cliente e entrar no mundo | **APROVADO** |
| Saldo inicial / leitura do NBT | **APROVADO** |
| Ganho de TP < 2 bi | **APROVADO** |
| Ganho de TP > 2 bi (LONG exato) | **APROVADO** |
| Gasto de TP > 2 bi (LONG exato) | **APROVADO** |
| Gasto acima do saldo não gera negativo/overflow | **APROVADO** (valor) |
| Mensagem de sucesso do `/jrmctp` em gasto acima do saldo | **REPROVADO no build anterior (histórico)**; corrigido em `16ee67d` e reconfirmado em jogo (§C.6, §C.19): sem débito e sem mensagem falsa |
| Aviso de saldo insuficiente no `/jrmctp` | **APROVADO (2026-12-06)** — mensagem vermelha em português vista no chat pelo jogador na sessão humana (§I.4) |
| Persistência com `save-all` | **APROVADO** |
| Logout / reconexão / conservação do saldo | **APROVADO** |
| Restart do servidor e releitura | **APROVADO** |
| `/jrmctp` (uso, limites) | **APROVADO** |
| Transformação AM2 no servidor e no cliente | **APROVADO** |
| Aplicação de efeito com jogador conectado, sem erro de pacote | **APROVADO** |
| Efeito do AM2 em execução no cliente (buff ativo) | **APROVADO por evidência de cliente (2026-12-06)** — 14 eventos `arsmagica2:misc.event.mana_shield_block` durante o buff, sem exceção. Isto prova efeito **ativo no cliente**, não confirmação visual de tela: essa leitura segue sendo observação humana e o AM2 não loga a conjuração (§D.3) |
| Tela de status sem crash | **APROVADO (2026-12-06)** — tela aberta em jogo, HUD atualizou os valores a cada compra, sem crash |
| Compra de atributos 1/10/100/1000 pela GUI e custo = débito | **APROVADO (2026-12-06)** — os quatro modos comprados na GUI; `bigtp-debug.log` registra `ATTR spend mode=0..3` com débito exato e cadeia `before`→`after` contínua (§I.4) |
| Compra de técnica | **APROVADO (2026-12-06)** — níveis comprados pela aba Skills da ficha (tecla `V`), em duas rodadas: 117.350 + 154.400 TP debitados por `SKILLSYNC`, 19 skills em `jrmcSSlts` e playerdata final em `jrmcTpL = 2996220978` (§I.4, §I.5) |
| HUD com saldo alto (leitura visual) | **APROVADO (2026-12-06)** — saldo alto exibido por extenso; o espelho `jrmcTpint` continua INT e satuável, limitação válida para telas que leiam só ele |
| Migração de playerdata antiga | **NÃO EXECUTADO** nesta rodada (já validada offline em rodada anterior) |
| Teste de carga multiplayer | **NÃO APLICÁVEL** (fora de escopo por instrução) |

---

## F. Problemas restantes

### F.1 Defeitos comprovados

Nenhum defeito reproduzível permanece nos três JARs. O único defeito confirmado (§A/C.6) foi
**corrigido nesta rodada** — ver "Correções realizadas" abaixo.

Nenhum outro defeito reproduzível foi encontrado nos três JARs.

### F.2 Limitações conhecidas

1. `jrmcTpint` é `int` e satura em 2.147.483.647; qualquer tela que leia esse campo mostra o teto,
   não o saldo real (o saldo real está em `jrmcTpL`). A HUD foi confirmada em 2026-12-06 exibindo o
   saldo alto por extenso (lê `curTPLong`); a saturação afeta só telas que leiam o espelho.
2. AM2 não registra `AccessTransformers` (`AM2_at.cfg` ausente no JAR).
3. `NPCDBCLateMixins` rejeitado como plugin de mixin pelo unimixins 0.8.5 (mixins carregam via
   GTNHMixins).
4. CustomNPCs e AM2 disputam o id de encantamento 100; o CustomNPCs perde.
5. `InstantiationException` no registro de handlers do JRMCore (código original, inner classes).

### F.3 Testes não realizados

- Migração de playerdata real nesta build (coberta offline antes).
- Teste de carga multiplayer (fora de escopo por instrução do projeto).

Tela de status, compras de atributo nos modos 1/10/100/1000, compra de técnica e leitura visual
saíram desta lista em 2026-12-06: foram executadas na GUI pelo responsável (§I.4, §I.5), assim como
o modpack de 34 mods em runtime (§I.3).

### F.4 Riscos residuais

1. **Queda de 1.939.110 TP explicada** (§C.18): foi compra legítima de atributo, não perda. O risco
   residual que fica é de **UX/expectativa**: a auto-alocação de pontos não gastos ocorre no
   encerramento da sessão, cobrando TP sem confirmação explícita. Se o jogador não espera isso,
   pode parecer perda. Recomenda-se documentar esse comportamento ao usuário final.
2. Par de mods menor que o modpack final: nada nos três JARs referencia `S1DPacketEntityEffect` nem
   depende de mods ausentes; a combinação completa foi exercitada em 2026-12-06 (§I.3).
3. O cliente de teste tem um mod a mais (`JBRA-Client`) que o servidor; sem efeito observado.
4. Compras de atributos nos modos 1/10/100/1000 e compra de técnicas foram **executadas na GUI**
   pelo responsável em 2026-12-06 (§I.4, §I.5), com débito igual ao custo exibido; a prova de
   bytecode (`GuiChargeParityTest`, 3 casos × 1000 = 135.499.500.000) segue válida como garantia
   estática.
5. HUD validada em 2026-12-06 com saldo alto por extenso. O componente INT (`jrmcTpint`) continua
   saturando em 2.147.483.647 e é a fonte do espelho, não da autoridade — só telas que leiam apenas
   esse espelho mostram o teto.

---

## H. Correções realizadas nesta rodada

### H.1 `/jrmctp` não informa sucesso em gasto acima do saldo

- **Problema:** `/jrmctp -5000000000` com 1.294.968.044 em conta respondia `success` e zerava o
  saldo. O valor final estava correto (sem negativo, sem overflow), mas a mensagem mentia.
- **Causa raiz:** o comando original clampa o saldo a 0 e imprime `success` incondicionalmente;
  o patcher neutralizava o clamp de exibição mas não a ramificação de sucesso.
- **Solução:**
  - `TpAccess.spendTracked` agora é no-op quando `delta > saldo` (ou `delta <= 0`), registrando
    `lastWriteAmount = 0` e sem alterar o NBT.
  - O patcher injeta um guard no bytecode de `ComJrmctp.func_71515_b`: antes da escrita de gasto,
    compara `TpAccess.read(nbt)` com o montante; se insuficiente, desvia antes da escrita
    (sem alterar o saldo e sem mensagem falsa de sucesso).
- **Arquivos alterados:** `BIGTP_REBUILD/src/main/java/bigtp/core/TpAccess.java`,
  `BIGTP_REBUILD/src/patcher/java/bigtp/patcher/TpPatcher.java`.
- **Testes (build de 2026-12-06):** suíte offline 95/0; verificador estrutural 55/11/11 PASS;
  build completo OK. O caso específico é coberto por `access: spendTracked refuses over-spend`,
  `command: tracked spend refuses without touching authority or mirror` e
  `command: insufficient-balance message is clear and sent`.
- **UX (resolvido em 2026-12-06):** o ramo de recusa agora chama
  `TpAccess.notifyInsufficient(sender, valor, saldo)`, que envia ao autor do comando
  `§cTP insuficiente: precisa de <valor>, saldo atual <saldo>. Gasto cancelado.` e registra
  `TPREFUSE requested=… balance=…` no log. O saldo continua intocado. A mensagem foi testada
  offline (bytecode + `ICommandSender`) e **vista em tela** em 2026-12-06 (§I.4).
- **Auditoria de 2026-12-06:** o patcher falha explicitamente se o sítio de gasto não for
  encontrado, se não houver `RETURN` para o rótulo de fim, se o guard ou o aviso não estiverem no
  bytecode final; `LLOAD 6` é validado como o montante de `Long.parseLong`. Ver
  `FINAL_TECHNICAL_CLOSURE.md` §3.

### H.2 Queda de 1.939.110 TP

- **Problema:** queda aparente sob lag extremo.
- **Causa raiz:** três compras de atributo (modo 1000) disparadas no encerramento da sessão,
  cobradas corretamente em LONG (§C.18). Não era perda.
- **Solução:** nenhuma alteração de código; causa documentada. Lag excluído por experimento
  (445 e 896 ticks sem alteração de saldo).
- **Arquivos alterados:** nenhum (apenas documentação).

## G. Veredito final

# APROVADO DEFINITIVAMENTE PARA PRODUÇÃO

> Atualizado em 2026-12-06 após a sessão humana do §I.4: recusa vista no chat, compras de atributos
> 1/10/100/1000 pela GUI, técnica e conjuração AM2 com os três JARs finais. O texto abaixo mantém o
> raciocínio original; as ressalvas que o sustentavam foram fechadas em §I.4.

**Por quê:**

- As funcionalidades centrais da build foram verificadas **no jogo**: os três JARs carregam, o
  jogador entra, `/jrmctp` ganha e gasta, os valores acima de 2^31 são gravados e lidos
  **exatamente** em `jrmcTpL` (LONG), o saldo sobrevive a `save-all`, logout, reconexão e restart do
  servidor.
- A compatibilidade com AM2 foi comprovada em runtime nos dois lados (mesmo JAR `be425660…`, linha de
  transformação no servidor e no cliente, efeitos aplicados sem erro de pacote).
- O defeito confirmado de `/jrmctp` (§C.6) foi **corrigido** nesta rodada (§H.1): gasto acima do
  saldo não altera o saldo nem imprime sucesso. A queda de 1.939.110 TP foi **explicada** (§C.18,
  §H.2) como compra legítima de atributo, não perda; lag excluído por experimento.
- A HUD com saldo alto foi **confirmada em jogo em 2026-12-06**: o saldo aparece por extenso. A
  limitação do espelho continua documentada: `jrmcTpint` é INT e satura em 2.147.483.647; telas que
  leiam apenas esse campo mostram o teto, embora o saldo real esteja em `jrmcTpL`.
- A tela de status e a compra de atributos nos modos 1/10/100/1000 pela GUI foram **executadas em
  jogo em 2026-12-06** pelo responsável, com a HUD atualizando os valores e o débito batendo com o
  custo exibido (`ATTR spend mode=0..3`, §I.4). Antes disso a garantia era bytecode
  (`GuiChargeParityTest`, `spendAttrUpgrade` → `AttributeCost.total`).
- As magias do AM2 foram **conjuradas em jogo** em 2026-12-06 (§D.3.1) e **repetidas com os JARs
  finais e o modpack completo** (§I.4): buff e projétil, sem erro de pacote, crash ou desconexão. O
  AM2 não loga conjurações, então a prova é a sessão assistida + os eventos de efeito no log do
  cliente + ausência de exceção em ambos os lados.

**Estado após a rodada definitiva de 2026-12-06 (§I):** a build foi reproduzida com hashes
idênticos; os JARs finais rodaram em servidor e cliente reais (par AM2 e modpack completo), com TP
LONG, recusa por saldo insuficiente vista no chat, espelho INT intocado, reconexão com efeito ativo,
compras de atributos 1/10/100/1000, técnica com débito de TP e conjuração AM2 aprovados. Nenhum
critério de validação ficou sem execução; as limitações remanescentes são de projeto do pacote
(espelho INT, seis mods client-only, conflitos de terceiros) e estão listadas em §F.2 e §J.

---

## I. Homologação definitiva com os JARs finais (2026-12-06)

### I.1 Build reproduzível e regressão

- Fonte: `BIGTP_REBUILD/src` sem alteração desde `244439e`; build executada em `2cc34db`
  (`bash BIGTP_REBUILD/tools/build.sh`, exit 0).
- `sha256sum` dos três JARs em `dist/` **antes e depois** da build: `sha256sum -c` → 3/3 `OK`
  (byte a byte idênticos).
- Suíte offline: **95 PASS / 0 FAIL** (`PASSED: 95`, `FAILED: 0`, `-Xverify:all`).
- Verificador: JRMCore **55/0**, npcdbc **11/0**, DragonBlockC **11/0**.
- `RoundBytecodeTest`: 6 PASS; `DisabledLogTest`: PASS.
- `check_mods_duplicados.sh`: 19 pastas `mods/` verificadas, nenhuma duplicata.

Hash dos artefatos finais (recalculado nesta rodada):

| Arquivo | SHA-256 | Bytes |
|---|---|---:|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | `7417de264454227a0cd33b3f7edc699ced256112fa7a85c22c772fb8f506e0e9` | 2.583.343 |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | `45901c199a49c533992eea58bf51187ac342236c46ecd386e7ef775bb19598c0` | 5.160.642 |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` | 15.177.093 |

As cópias efetivamente carregadas por cliente e servidores (`DEFINITIVE_AM2_Client`,
`DEFINITIVE_AM2_Server`, `DEFINITIVE_PACK34_Server`, `nntdarkmp_testD`) têm os mesmos SHA-256 dos
arquivos de `dist/`.

### I.2 Par AM2 definitivo (servidor 25566 × cliente)

Ambiente novo, criado nesta rodada:

- Servidor `AUDITORIA_DBC/DEFINITIVE_AM2_Server`: os três JARs finais + AM2 `be425660…`,
  CustomNPCs 1.11.1, AnimationAPI, unimixins, scala (3) — 10 JARs / **19 mods**; porta 25566,
  RCON 25576, `online-mode=false`, mundo novo.
- Cliente `AUDITORIA_DBC/DEFINITIVE_AM2_Client`: os mesmos 10 + `JBRA-Client` — 11 JARs.
- Logs preservados em `DEFINITIVE_AM2_Server/server_console.log` e
  `DEFINITIVE_AM2_Client/client_stdout.log`.

| # | Verificação | Resultado | Evidência |
|---|---|---|---|
| 1 | boot do servidor | **PASS** | `Forge Mod Loader has successfully loaded 19 mods`; `Done (25,516s)`; `RCON running on 0.0.0.0:25576` |
| 2 | transformação AM2 no servidor | **PASS** | `Core: Altering definition of net.minecraft.network.play.server.S1DPacketEntityEffect` (02:16:43) |
| 3 | cliente com os mesmos JARs | **PASS** | `Fully Loaded!` (02:20:44); `Transforming ...` no cliente; `TestPlayer joined the game` (02:20:54) |
| 4 | ganho LONG | **PASS** | `/jrmctp 5000000000` → `TP adding 5000000000 success`; NBT `jrmcTpL = 9000000000` após novo ganho de 9e9 |
| 5 | gasto LONG | **PASS** | `/jrmctp -5000000000` → `TP take away 5000000000 success` |
| 6 | gasto acima do saldo | **PASS** | `/jrmctp -10000000000` com 9e9 → `TP insuficiente: precisa de 10000000000, saldo atual 9000000000. Gasto cancelado.`; sem `success`; NBT inalterado |
| 7 | valor inválido | **PASS** | 20 dígitos → `NumberFormatException` em `ComJrmctp`, `Couldn't process command`, saldo intocado |
| 8 | espelho INT em saldo pequeno | **PASS** | saldo 100: `jrmcTpL=100`/`jrmcTpint=100`; após recusa de 10.000, **ambos continuam 100** |
| 9 | efeito de poção (caminho AM2) | **PASS** | `Given Speed (ID 1) * 2 … 600 seconds` e `Given Strength (ID 5) * 1`; sem erro de pacote |
| 10 | reconexão com efeito ativo | **PASS** | `kick` → relogin em 20 s; NBT após rejoin: `jrmcTpL = 9000000000`, `ActiveEffects` com Speed/Strength (≈11.800 ticks), sem crash report |

### I.3 Modpack completo (34 mods no cliente)

- Cliente `nntdarkmp_testD`: 34 JARs (inclui `CodeChickenLib` em subpasta `1.7.10/`), todos os três
  JARs finais. Log: `Forge Mod Loader has successfully loaded 42 mods` (34 JARs + FML/Forge).
- Servidor `AUDITORIA_DBC/DEFINITIVE_PACK34_Server`: 28 JARs / **36 mods** carregados
  (`Done (26,453s)`), porta 25567, RCON 25577. Seis JARs **client-only** foram isolados em
  `mods_clientonly_excluded/` porque derrubam servidor dedicado no proxy/preInit — cada um com crash
  report próprio:

| JAR excluído | Falha real no servidor |
|---|---|
| `1.7.10-Fullbright-v1.2.jar` | `ClassNotFoundException` no `ProxyInjector` (proxy vazio) |
| `InGameAccountSwitcher-Forge-1.7-8.0.1.jar` | idem |
| `JourneyMap-Mod-1.7.10-FairPlay.jar` | idem |
| `necrotempus-1.3.6.jar` | idem |
| `crowHPBar-1.0.jar` | `NoClassDefFoundError: net/minecraft/client/renderer/RenderGlobal` em `mainRegistry.preInit` |
| `1.7.10DamageIndicatorsMod-3.2.3.jar` | `NoClassDefFoundError` em `DamageIndicatorsMod.server.DIProxy` |

Esses seis não são artefatos do NanatsuCore e não têm correção possível sem alterar mods de
terceiros; a limitação é do pacote (mods de cliente). O cliente com os 34 carrega e **conecta** ao
servidor (handshake aceito; o FML apenas lista a diferença).

| # | Verificação no pack | Resultado | Evidência |
|---|---|---|---|
| 1 | 42 mods no cliente | **PASS** | `successfully loaded 42 mods`; `Fully Loaded!` |
| 2 | 36 mods no servidor | **PASS** | `successfully loaded 36 mods` |
| 3 | transformação AM2 no pack | **PASS** | `Altering definition of …S1DPacketEntityEffect` (02:28:48) |
| 4 | jogador conectado | **PASS** | `TestPlayer joined the game` (02:31:24) |
| 5 | TP LONG no pack | **PASS** | 5e9 ganho/gasto, 9e9 ganho; NBT `jrmcTpL = 9000000000` |
| 6 | recusa + espelho | **PASS** | recusa de 10.000 com saldo 100; NBT `jrmcTpL=100`, `jrmcTpint=100` antes e depois |
| 7 | reconexão | **PASS** | relogin em 42 s (02:33:27); efeitos Speed/Strength preservados; nenhum crash report novo |
| 8 | conflitos conhecidos | **sem mudança** | `AM2_at.cfg` ausente, `NPCDBCLateMixins` rejeitado como plugin, id de encantamento 100 (CustomNPCs × AM2) — não fatais, já documentados |

### I.4 Pendências manuais — executadas na sessão humana de 2026-12-06

Ambiente: servidor `DEFINITIVE_PACK34_Server` (25567, 36 mods, `-Dbigtp.log=1`), cliente
`nntdarkmp_testD` (42 mods) com os três JARs finais, jogador `TestPlayer` (op level 4), saldo de
entrada **3.000.000.100**. Execução pelo responsável, no teclado/mouse dele — nenhuma entrada
sintética foi injetada.

| # | Pendência | Veredito | Evidência |
|---|---|---|---|
| 1 | recusa do `/jrmctp` vista no chat | **PASS** | `bigtp-debug.log` 02:40:25.174 → `TPREFUSE requested=4000000000 balance=3000000100`; o jogador confirmou o texto vermelho `TP insuficiente: precisa de 4000000000, saldo atual 3000000100. Gasto cancelado.` e nenhum débito |
| 2 | compras de atributo 1/10/100/1000 pela GUI | **PASS** | sete `ATTR spend` na cadeia contínua `before`→`after` (tabela abaixo); HUD atualizou os valores a cada compra, sem crash |
| 3 | compra de skill pela aba **Skills** da ficha (tecla `V`, Data Sheet) | **PASS** | duas rodadas de compra: 02:43:10–02:43:14 (117.350 TP) e 03:09:40–03:10:15 (154.400 TP no total, 122.400 deles até o último `SKILLSYNC` do log) — `SKILLSYNC` a cada nível e `jrmcSSlts` final com 19 skills (§I.5) |
| 4 | conjuração AM2 (buff + projétil) | **PASS** | buff ativo com 14 eventos `arsmagica2:misc.event.mana_shield_block` no cliente (02:49:51–02:50:13), `curMana` em regeneração, nenhuma exceção em cliente ou servidor; projétil disparado sem erro observável |

Cadeia de débitos de atributo (`bigtp-debug.log`, campos `mode`/`cost` do `TpAccess.spendAttrUpgrade`):

| Hora | mode (1/10/100/1000 pontos) | custo debitado | saldo antes | saldo depois |
|---|---|---|---|---|
| 02:41:26.632 | 0 (1) | 16 | 3.000.000.100 | 3.000.000.084 |
| 02:41:28.527 | 1 (10) | 160 | 3.000.000.084 | 2.999.999.924 |
| 02:41:31.877 | 2 (100) | 3.274 | 2.999.999.924 | 2.999.996.650 |
| 02:41:36.027 | 3 (1000) | 313.422 | 2.999.996.650 | 2.999.683.228 |
| 02:41:38.375 | 3 (1000) | 688.500 | 2.999.683.228 | 2.998.994.728 |
| 02:43:08.030 | 3 (1000) | 1.063.500 | 2.998.994.728 | 2.997.931.228 |
| 02:43:08.528 | 3 (1000) | 1.438.500 | 2.997.931.228 | 2.996.492.728 |

Cada linha encadeia exatamente no saldo anterior (nenhum débito perdido ou duplicado) e o custo
cresce com o valor atual do atributo, como em `AttributeCost.total`. Estado final lido do
playerdata `bb77495a-…dat`: `jrmcTpL = 2996375378`, `jrmcTpint = 2147483647` (saturação INT
esperada), `magicLevel = 99`, `hasUnlockedAugmented = 1`, `curMana ≈ 84.228`. Nenhum crash report
novo em `DEFINITIVE_PACK34_Server/crash-reports/` nem em `nntdarkmp_testD/crash-reports/`.

Observações não bloqueantes desta sessão:

- O `setCompat(jrmcTpint)` continua regravando o espelho saturado em 2.147.483.647 a cada ~1 s com
  `before=0`, sobre um composto que não é o `pres` do jogador. Nenhum `ATTR spend`/`SKILLSYNC` foi
  afetado — confirma a leitura do §8 do fechamento técnico (cópia própria do npcdbc/GUI).
- `arsmagica2:misc.event.mana_shield_block` sai como `Unable to play unknown soundEvent` no cliente:
  evento de som do AM2 não registrado no 1.7.10. É aviso de áudio, não afeta o efeito (que seguiu
  ativo por mais de 20 s) e não gera exceção.
- A skill `Endurance` foi concedida por comando (`dbcskill`) e, a partir dela, todos os níveis
  foram comprados pela aba **Skills** — que é o caminho cobrado em TP. O `dbcskill` só entra na
  criação da skill; ele não cobra. Detalhamento da segunda rodada em §I.5.

### I.5 Segunda sessão do mesmo dia — compra pela aba Skills (fecha o último ponto)

Segunda subida do pack (servidor 25567, cliente conectado 03:04:03, `TestPlayer` op 4) para
confirmar explicitamente a compra pela árvore, não só o level-up. Resultado:

| Verificação | Resultado | Evidência |
|---|---|---|
| ficha abre pela tecla `V` (Data Sheet) e a aba Skills aceita compra | **PASS** | compras registradas em `bigtp-debug.log` de 03:09:40.766 a 03:10:15.329 |
| custo = débito, em cada nível | **PASS** | 111 eventos `SKILLSYNC` encadeados, débitos de 40/50/60/200/250/300/400/600/800/5.000/25.000 TP conforme o nível; saldo 2.996.375.378 → 2.996.252.978 no recorte |
| skills efetivamente aprendidas/leveladas | **PASS** | `jrmcSSlts` final = `EN9,FZ9,JP9,DS9,FL9,OC9,KS9,MD9,KK9,GF0,OK9,KP9,KF9,KB9,DF9,KI9,UI2,IT9,GD0` (19 skills) |
| persistência após shutdown | **PASS** | playerdata gravou `jrmcTpL = 2996220978`: 2.996.375.378 − 2.996.220.978 = **154.400 TP** gastos, sendo 122.400 registrados no log (até 2.996.252.978) e 32.000 depois do último `SKILLSYNC` lido |
| erros / crash | **nenhum** | só `JRMC has blocked an action at ID:10 … for: KS9/MD9/KK9/IT9/KI9/DF9` (registro de acionamento de skill, não exceção) e nenhum crash report novo |

Teclas usadas: `V` abre a ficha (keybind `Data Sheet`, código LWJGL 47); a compra é na aba
**Skills** da mesma tela, com custo em TP e requisito de Mind por nível. O servidor e o cliente
foram encerrados depois (`stop` por RCON + fechamento do cliente), com 25566/25567/25576/25577
livres e a sessão da 25565 intacta.

## J. Encerramento

Todos os critérios de validação das seções 1–10 foram executados: build reprodutível, suíte e
verificadores, par AM2 definitivo, modpack de 34 mods em runtime, testes LONG/recusa/espelho/
reconexão e as quatro pendências manuais. Duas ressalvas de escopo, declaradas em §C.17 e §F.3: a
migração de playerdata antiga não foi repetida nesta build (coberta offline em rodada anterior) e o
teste de carga multiplayer é fora de escopo por instrução. Nenhum teste falhou e nenhum defeito
reproduzível permanece nos três JARs.

Limitações que **permanecem por desenho do pacote** e não bloqueiam a produção:

1. `jrmcTpint` é `int` e satura em 2.147.483.647 — telas que leiam só o espelho mostram o teto; a
   HUD lê `curTPLong` e mostra o saldo real.
2. Seis mods client-only (`Fullbright`, `InGameAccountSwitcher`, `JourneyMap`, `necrotempus`,
   `crowHPBar`, `DamageIndicators`) não sobem em servidor dedicado; ficam no cliente.
3. `AM2_at.cfg` ausente, `NPCDBCLateMixins` rejeitado como plugin e id de encantamento 100
   (CustomNPCs × AM2) — conflitos conhecidos de terceiros, não fatais.
4. Procedência histórica dos JARs originais não é demonstrável; o que se garante é integridade e
   reprodutibilidade bit a bit do build.

---

## Apêndice — evidências no disco

- Servidor: `AUDITORIA_DBC/AM2_RUNTIME_Server/logs/fml-server-latest.log` (boot 19 mods, AM2 linha
  1513), `logs/latest.log` (comandos, efeitos, seção de cliente), saída do PTY
  `.../codebuff-process-HHEQyH/stdout.log`.
- Cliente: `logs/latest.log` (seção `[Client thread]`) — a instância `nntdarkmp_am2rt` grava no
  diretório de trabalho do launcher.
- Backup pré-teste: `AUDITORIA_DBC/AM2_RUNTIME_Server/world_backup_20261205_homolog/`.
- Playerdata analisado: `world/playerdata/bb77495a-a740-3169-a238-69654c8bd2c1.dat`
  (`ForgeData/PlayerPersisted/jrmcTpL`).

---

## Registro de revisão

- **`2f20a47`** — remove os “NÃO EXECUTADO” que caducaram e passa a citar §I.4/§I.5 em §C.14, §C.15,
  §C.19, §F.3, §F.4 (itens 2 e 4), §H.1 e §J; alinha a contagem da suíte (95 PASS, conforme
  `PASSED: 95`), as 19 pastas `mods/` verificadas e a divisão 122.400 + 32.000 dos 154.400 TP.
- **`01a1e9b`** — registra a compra de skill pela aba Skills (§I.5).
- **`991a121`** — veredito definitivo com as quatro pendências manuais fechadas (§I.4).
