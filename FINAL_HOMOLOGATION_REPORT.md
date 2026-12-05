# Homologação final da build de produção — NanatsuCore (Minecraft 1.7.10)

Data: 2026-12-05 · Ambiente: servidor dedicado + cliente reais, 1 jogador · Autor: agente (Freebuff)

Este relatório registra **somente o que foi executado**. Nenhum item não executado aparece como
aprovado.

---

## A. Identificação

### A.1 Commit

- Fonte desta build: commit `8a4b636` (`test(bigtp): prova que a GUI mostra exatamente o que o
  handleUpgrade desconta`). Nenhuma alteração de código foi feita nesta rodada; a árvore de trabalho
  estava limpa no início e continua limpa em código após os testes.
- Documentação atualizada depois dos testes: ver commit desta rodada.

### A.2 Os três JARs efetivamente usados

Recalculados com `sha256sum` em `BIGTP_REBUILD/dist/`, em 2026-12-05:

| Arquivo | SHA-256 | Tamanho |
|---|---|---|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | `ba14cbf6c0d80a3195bdce6b131fcc67d9e0eb5d1950884d79ae744faa336198` | 2.582.928 B |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | `ad395c0429a244f810102bd5451014f512102a6b7a91ac6d963155fbf5156dff` | 5.160.291 B |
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
o desvio. Os três JARs acima são os que passaram no verificador (51/11/11) e na suíte de 88 casos.

### A.4 Ambiente

| Item | Valor |
|---|---|
| SO / JVM | Windows 10, Java HotSpot 1.8.0_503 |
| Forge | 1.7.10-10.13.4.1614 |
| Servidor | `AUDITORIA_DBC/AM2_RUNTIME_Server` (porta 25566, RCON 25575, `online-mode=false`) |
| Mods do servidor (10 JARs) | os três revisados, `Ars-Magica-2-Mod-1.7.10.jar` (`be425660…`), `CustomNPCs-1.11.1`, `AnimationAPI-1.7.10`, `+unimixins-all-1.7.10-0.1.17`, scala 2.11.1 (3 JARs) |
| Cliente | `nntdarkmp_am2rt` (11 JARs: os mesmos 10 + `JBRA-Client-v1.6.52.jar`) |
| Mundo | cópia de teste; backup pré-teste em `AM2_RUNTIME_Server/world_backup_20261205_homolog` |
| Checagem de duplicados | `bash BIGTP_REBUILD/tools/check_mods_duplicados.sh` → `OK: 16 pasta(s) mods/ verificada(s), nenhuma duplicata` |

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
| C.6 | gasto maior que o saldo | **REPROVADO (mensagem)** | `/jrmctp -5000000000` com 1.294.968.044 em conta respondeu `success`; o saldo foi **limitado a 0** (sem negativo, sem overflow). O valor está correto; o comando mente sobre o sucesso |
| C.7 | espelho INT | **limitação confirmada** | `jrmcTpint = 2147483647` (satura) enquanto `jrmcTpL` guarda o valor real |
| C.8 | persistência com `save-all` | **APROVADO** | `jrmcTpL` no `.dat` = valor exato da sessão |
| C.9 | logout | **APROVADO** | após desconectar, `jrmcTpL = 4294968794` no `.dat` |
| C.10 | reconexão | **APROVADO** | novo login + `/jrmctp 1` → `4294968795` (o servidor carregou o valor anterior, não zerou) |
| C.11 | **restart do servidor** | **APROVADO** | servidor parado com `/stop`, subiu de novo e o NBT foi lido com o mesmo valor da última gravação (`4293029685`); após entrar, 45 s de sessão sem alteração e `/jrmctp 1` → `4293029686` |
| C.12 | logout depois do restart | **APROVADO** | `4293029686` preservado no `.dat` |
| C.13 | comando `/jrmctp` | **APROVADO** | uso, ganho, gasto e limite exibidos corretamente (`Maximum TP is 9.223.372.036.854.775.807`) |
| C.14 | tela de status / atributos 1/10/100/1000 | **NÃO EXECUTADO** | exige abrir a GUI e clicar; o ambiente não recebe entrada sintética (regra do projeto) |
| C.15 | compra de técnica | **NÃO EXECUTADO** | depende da árvore de técnicas (GUI) |
| C.16 | HUD | **NÃO EXECUTADO (visual)** | não foi possível ler a tela; o campo que a alimenta (`jrmcTpint`) é INT e satura em 2.147.483.647 |
| C.17 | migração de dados antigos | **NÃO EXECUTADO** nesta rodada | já coberta offline (§E) |

### C.18 Anomalia observada (não reproduzida)

Na sessão que terminou às 02:06, o saldo caiu **1.939.110** entre o `save-all` das 02:06:22
(`4294968795`) e o das 02:06:43 (`4293029685`), sem nenhum comando de gasto no log. Naquele intervalo
o servidor registrou `Can't keep up! … Running 22483ms behind, skipping 449 tick(s)`.

Tentativa de reprodução: sessão nova, mesmo personagem, `save-all` → 45 s parado → `save-all`: saldo
**idêntico** (`4293029685`). Depois, `/jrmctp 1` → `4293029686`, logout → preservado. **A queda não se
repetiu.** Fica registrada como risco residual (§F.4), não como defeito comprovado.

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
- **Não verificado:** o efeito **aparecer na tela** e magia do AM2 conjurada pela árvore de magia —
  isso exigiria olhar a tela e clicar.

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
| Mensagem de sucesso do `/jrmctp` em gasto acima do saldo | **REPROVADO** (cosmético) |
| Persistência com `save-all` | **APROVADO** |
| Logout / reconexão / conservação do saldo | **APROVADO** |
| Restart do servidor e releitura | **APROVADO** |
| `/jrmctp` (uso, limites) | **APROVADO** |
| Transformação AM2 no servidor e no cliente | **APROVADO** |
| Aplicação de efeito com jogador conectado, sem erro de pacote | **APROVADO** |
| Efeito visível na tela / sincronização visual | **NÃO EXECUTADO** |
| Tela de status sem crash | **NÃO EXECUTADO** |
| Compra de atributos 1/10/100/1000 pela GUI e custo = débito | **NÃO EXECUTADO** (provado no bytecode: `GuiChargeParityTest` 3 casos ×1000 = 135.499.500.000, verificador 51/51) |
| Compra de técnica | **NÃO EXECUTADO** |
| HUD (leitura visual e valores altos) | **NÃO EXECUTADO**; componente INT identificado (`jrmcTpint`) |
| Migração de playerdata antiga | **NÃO EXECUTADO** nesta rodada (já validada offline em rodada anterior) |
| Teste de carga multiplayer | **NÃO APLICÁVEL** (fora de escopo por instrução) |

---

## F. Problemas restantes

### F.1 Defeitos comprovados

1. **`/jrmctp` responde `success` quando o gasto excede o saldo** e apenas zera o valor
   (`-5000000000` sobre 1.294.968.044). O saldo nunca fica negativo e não há overflow — o defeito é
   de mensagem/estado de retorno, não de dados. Não bloqueia implantação; um `REPROVADO` no teste
   correspondente está registrado em §E.

Nenhum outro defeito reproduzível foi encontrado nos três JARs.

### F.2 Limitações conhecidas

1. `jrmcTpint` é `int` e satura em 2.147.483.647; qualquer tela/HUD que leia esse campo mostra o
   teto, não o saldo real (o saldo real está em `jrmcTpL`).
2. AM2 não registra `AccessTransformers` (`AM2_at.cfg` ausente no JAR).
3. `NPCDBCLateMixins` rejeitado como plugin de mixin pelo unimixins 0.8.5 (mixins carregam via
   GTNHMixins).
4. CustomNPCs e AM2 disputam o id de encantamento 100; o CustomNPCs perde.
5. `InstantiationException` no registro de handlers do JRMCore (código original, inner classes).

### F.3 Testes não realizados

- Tela de status, compra de atributos nos quatro modos, compra de técnica, HUD e qualquer leitura
  visual: exigem entrada de mouse/teclado ou observação de tela, proibidas nesta sessão.
- Migração de playerdata real nesta build (coberta offline antes).
- Modpack completo de 34 mods (o par testado tem 10 JARs no servidor e 11 no cliente).

### F.4 Riscos residuais

1. **Queda de 1.939.110 TP em uma sessão sob lag extremo** (`skipping 449 ticks`), não reproduzida
   em duas tentativas controladas. Merece um teste dedicado com lag induzido antes de produção.
2. Par de mods menor que o modpack final: nada nos três JARs referencia `S1DPacketEntityEffect` nem
   depende de mods ausentes, mas a combinação completa não foi exercitada.
3. O cliente de teste tem um mod a mais (`JBRA-Client`) que o servidor; sem efeito observado.

---

## G. Veredito final

# APROVADO COM RESSALVAS

**Por quê:**

- As funcionalidades centrais da build foram verificadas **no jogo**: os três JARs carregam, o
  jogador entra, `/jrmctp` ganha e gasta, os valores acima de 2^31 são gravados e lidos
  **exatamente** em `jrmcTpL` (LONG), o saldo sobrevive a `save-all`, logout, reconexão e restart do
  servidor.
- A compatibilidade com AM2 foi comprovada em runtime nos dois lados (mesmo JAR `be425660…`, linha de
  transformação no servidor e no cliente, efeitos aplicados sem erro de pacote).
- **Não** é APROVADO pleno porque a etapa que o próprio enunciado chama de mais importante — tela de
  status, compra de atributos nos modos 1/10/100/1000 e HUD — não pôde ser executada: exige abrir a
  GUI e clicar, e esta sessão não usa entrada sintética no computador do usuário. O que existe para
  ela é prova de bytecode (custo exibido = custo descontado) e o fato de `jrmcTpint` ser INT.
- Também pesa a queda de TP não reproduzida sob lag (§C.18) e o `success` incorreto do `/jrmctp` em
  gasto acima do saldo.

**Próximo passo recomendado:** uma sessão humana curta (5–10 min) abrindo a tela de status e
comprando 1/10/100/1000 com saldo acima de 2,1 bi. Se essa sessão passar, o veredito sobe para
**APROVADO**; se a queda de TP reaparecer sob lag, o veredito cai para **REPROVADO** até a causa ser
encontrada.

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
