# Matriz de compatibilidade — NanatsuCore / BigTP

Atualizado em 2026-12-04 (rodada 3). Só entram como "compatível" os itens cuja interação com o TP foi
**efetivamente analisada**. O resto está como "não verificado", com o motivo.

Método: leitura de bytecode (`javap -p -c -constants`) e varredura de todas as `.class` dos JARs
procurando as chaves `jrmcTpint`, `jrmcTplong` e `jrmcTpL`. A varredura é reproduzível e cobre os
**10 JARs da pasta `mods/` do servidor de teste**.

---

## 1. Onde o TP mora (confirmado no bytecode)

`JRMCoreH.nbt(Entity, String)` com chave contendo `"pres"` e entidade `EntityPlayer` devolve o
composto **`PlayerPersisted`** de `entity.getEntityData()`. Todas as classes do jogo que citam
`jrmcTpint` escrevem nesse composto.

Consequência: qualquer mod que use `player.getEntityData().getCompoundTag("PlayerPersisted")` com a
chave `jrmcTpint` está mexendo **no TP real**, não em uma cópia.

---

## 2. Varredura das chaves de TP

| JAR (pasta `mods/` do servidor) | `jrmcTpint` | `jrmcTplong` | `jrmcTpL` |
|---|---:|---:|---:|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | 12 (9 classes) | 3 | 3 |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | 6 (3 classes) | 3 | 3 |
| `CustomNPCs-1.11.1.jar` | **1 (1 classe)** | 0 | 0 |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | 0 | 0 | 0 |
| `Ars-Magica-2-Mod-1.7.10.jar` | 0 | 0 | 0 |
| `AnimationAPI-1.7.10.jar` | 0 | 0 | 0 |
| `+unimixins-all-1.7.10-0.1.17.jar` | 0 | 0 | 0 |
| `scala-library/compiler/reflect-2.11.1.jar` | 0 | 0 | 0 |

Nos JARs **originais**, a chave aparece em 7 classes do JRMCore (ComJrmc, ComJrmcCheck,
ComJrmcRacialSkill, ComJrmctp, JRMCoreComTickH, JRMCoreH, JRMCorePacHanS), 1 do NPCDBC (DBCData) e 1
do CustomNPCs (ScriptDBCPlayer); 0 no Dragon Block C. **Todas as 7 classes do JRMCore estão no patch
set** — não existe classe do próprio JRMCore com escrita de TP fora do patch.

---

## 3. Compatibilidade por componente

| Componente | Estado | Evidência / observação |
|---|---|---|
| **JRMCore 1.3.51** | **APROVADO (offline)** | 7 classes com a chave, todas patchadas; `TpVerifier` 42/42 no JAR gerado. Comportamento em jogo desta rodada: não testado. |
| **Dragon Block C 1.4.85** | **APROVADO (offline)** | 0 referências à chave: nenhuma escrita de TP. Única mudança é a leitura para exibição em `DBCTalkGui`. Verificador 10/10. |
| **NPCDBC 1.2.1-hotfix1** | **APROVADO COM RESSALVA** | 1 escrita em `DBCData.saveFromNBT`, redirecionada ao shim (delta). `DBCData.TP` continua `int`: NPC com TP acima de 2.147.483.647 vê o espelho saturado. |
| **CustomNPCs 1.11.1** | **PARCIALMENTE COMPATÍVEL** | `ScriptDBCPlayer.setTP(int)` grava `jrmcTpint` **absoluto** no composto real; `getTP()` lê o espelho. Sob o BigTP: leitura saturada, escrita inerte (a autoridade `jrmcTpL` não é tocada). Sem corrupção; usar `/jrmctp` em scripts. |
| **Ars Magica 2 1.4.0.009** | **NÃO VERIFICADO — risco aberto** | Ver §4. A transformação existe e reescreve a largura do id do efeito; o que falta é prova de que os **dois lados** rodam o mesmo transformador. |
| **AnimationAPI 1.2.4** | **SEM INTERAÇÃO** | 0 referências à chave; dependência do AM2. |
| **UniMixins 0.1.17 / mixinbooterlegacy** | **SEM INTERAÇÃO** | 0 referências à chave; carregador de mixins. |
| **Scala 2.11.1** | **SEM INTERAÇÃO** | 0 referências; dependência do DBC. |
| **Forge 10.13.4.1614 / Java 8** | **APROVADO** | Todo o bytecode gerado tem versão de classe ≤ 52; `-Xverify:all` na suíte. |

---

## 4. Ars Magica 2 e `S1DPacketEntityEffect`

### 4.1 Como a transformação é registrada (comprovado no bytecode)

O artefato AM2 usado nas investigações neste projeto é `am25_nocofh.jar`. O manifesto dele declara:

```text
FMLCorePlugin: net.tclproject.mysteriumlib.asm.fixes.MysteriumPatchesF
FMLCorePluginContainsFMLMod: true
```

Ou seja: **não** é o `am2.preloader.AM2PreloaderContainer` do AM2 original — é uma variante
modificada, e o coremod ativo é o da biblioteca Mysterium.

Cadeia de chamada, confirmada por `javap`:

```text
MysteriumPatchesFixLoaderMagicka.getASMTransformerClass()
    -> { FirstClassTransformer, am2.preloader.BytecodeTransformers }
BytecodeTransformers.transform(name, transformedName, bytes)
    transformedName.equals("net.minecraft.network.play.server.S1DPacketEntityEffect")
    if (CustomLoadingPlugin.foundDragonAPI)               -> não faz nada
    if (checkIsDragonApiFilePresent())                    -> não faz nada
    LogHelper.info("Core: Altering definition of " + nome)
    alterS1DPacketEntityEffect(bytes, obfuscated, nome)
```

Dentro de `alterS1DPacketEntityEffect` (bytecode, pares obf/deobf):

```text
readByte ()B   -> readInt  ()I     // id do efeito na leitura
writeByte (I)  -> writeInt (I)     // id do efeito na escrita
classe alvo: net/minecraft/network/play/server/S1DPacketEntityEffect
```

### 4.2 Os dois guardas são independentes do lado

| Guarda | Como é decidido | Depende do lado? |
|---|---|---|
| `CustomLoadingPlugin.foundDragonAPI` | `coremodList.contains("DragonAPIASMHandler")` **ou** nome de arquivo em `mods/` contendo `dragonapi` | **não** |
| `BytecodeTransformers.checkIsDragonApiFilePresent()` | varre `new File(".")` recursivamente e casa o **caminho absoluto** com `DragonAPI`/`dragonapi`/`Dragonapi` terminando em `.jar` | **não** (depende do conteúdo do diretório de trabalho) |

Nenhum diretório deste projeto contém arquivo com "dragonapi" no nome (`find . -iname "*dragonapi*"`
→ 0 resultados). Com o mesmo conjunto de mods nos dois lados, os dois guardas avaliam igual.

### 4.3 O que os logs mostram — e o que eles não provam

| Log | Linha `Core: Altering definition of ...S1DPacketEntityEffect` |
|---|---|
| `invest-client.log` | presente (20:56:56) |
| `rerun-client.log` | presente (21:10:06) |
| `loadtest-client-VulgoFerd.log` | presente (20:06:05) |
| `invest-server.log`, `invest-server2.log`, `rerun-server.log`, `rerun-server2.log` | **ausente** (0/4) |

A linha é escrita **no momento em que a classe é transformada**, isto é, quando o FML carrega
`S1DPacketEntityEffect`. Em servidor dedicado essa classe só é carregada quando um efeito de poção
precisa ser enviado. Logo:

- ausência da linha no servidor **não prova** que a transformação não roda ali;
- prova apenas que, naquelas sessões, a classe não passou pelo transformador — o caso mais simples
  é ela nunca ter sido carregada (nenhum efeito enviado).

A conclusão anterior deste projeto ("B4 resolvido, linha confirmada no servidor") estava errada e
foi corrigida na rodada 2. A conclusão oposta — "o servidor comprovadamente não transforma" — também
não é sustentada: nenhum dos dois logs prova o estado da transformação no servidor.

#### 4.3.1 Runtime medido em 2026-12-05 (checagem fechada)

Ambiente: servidor dedicado novo `AUDITORIA_DBC/AM2_RUNTIME_Server` (Forge 1.7.10-10.13.4.1614,
`online-mode=false`, 19 mods: AM2 `be425660…`, CustomNPCs, AnimationAPI, unimixins e os três JARs
revisados — JRMCore `ba14cbf6…`, NPCDBC `ad395c04…`, DBC `3fdbf8c5…`) e cliente 1.7.10 com o mesmo
AM2 e os mesmos três JARs. Logs preservados em `AUDITORIA_DBC/AM2_RUNTIME_Server/logs/`
(`fml-server-latest.log`, `client-2026-12-05.log`).

| Evento | Log | Linha |
|---|---|---|
| Carga do AM2 no servidor | `fml-server-latest.log:1513` | `Core: Altering definition of net.minecraft.network.play.server.S1DPacketEntityEffect, (obfuscated)` (01:37:25) |
| Mesma classe no cliente | `client-2026-12-05.log:1826` | `Core: Altering definition of net.minecraft.network.play.server.S1DPacketEntityEffect, (obfuscated)` (02:41:39) |
| Jogador conectado | `fml-server-latest.log` | `TestPlayer joined the game` (01:42:48); na conexão o AM2 também transforma `S1EPacketRemoveEntityEffect` (01:42:46) e `NetHandlerPlayServer` (01:42:48) |
| Efeito aplicado | `latest.log:22` | `[Rcon: Given Speed (ID 1) * 3 to TestPlayer for 60 seconds]` (01:45:11), seguido de `[Rcon: Took all effects from TestPlayer]` |

**Correção importante:** a linha **não** é emitida quando o efeito é enviado. `S1DPacketEntityEffect`
é transformada no **carregamento da classe**, e o próprio AM2 carrega essa classe na inicialização
(pós-init, registro de pacotes) — por isso a linha aparece no servidor **antes** de qualquer jogador
entrar e o `effect` aplicado depois **não** gerou linha nova. A explicação antiga ("falta a linha
porque nenhum efeito foi enviado") está errada; o que faltava era um log de servidor desta build
com o AM2 carregado, e não um efeito.

### 4.4 Divergência mais provável entre cliente e servidor

O crash de 2026-12-03 (cliente lendo 4 bytes onde o servidor gravou 1) é a assinatura exata de um
lado transformado e o outro não. Como os guardas não dependem do lado, a explicação que resta é
**artefato diferente em cada lado**: o AM2 do projeto declara um coremod que **não** é o do AM2
original (§4.1). Se cliente e servidor carregarem JARs AM2 distintos (ou um deles com o coremod
reempacotado), só um lado registra `BytecodeTransformers`.

Nenhum JAR do NanatsuCore toca `S1DPacketEntityEffect` (0 referências nos três; checagem em
`TEST_RESULTS.md` §5), então o patch set não pode causar nem duplicar essa transformação.

### 4.5 Veredito e fechamento

**Atualização 2026-12-05 — checagem 1 fechada.** O cliente (`nntdarkmp_testD/mods/`) e o servidor de
homologação (`AUDITORIA_DBC/HOMOLOG_SINGLE_PLAYER/mods/`) usam o **mesmo arquivo**
`Ars-Magica-2-Mod-1.7.10.jar`, SHA-256
`be425660daa136a83c5c736544862507e2d153464a4b0bca72315f91a7f369df`, coremod
`am2.preloader.AM2PreloaderContainer` registrando `am2.preloader.BytecodeTransformers`. Como o
artefato é idêntico e nenhum arquivo `*dragonapi*` existe em `mods/`, os guardas
(`AM2PreloaderContainer.foundDragonAPI`) avaliam igual nos dois lados: a transformação de
`S1DPacketEntityEffect` é simétrica por construção. A hipótese de "AM2 diferente por lado" não se
aplica a este par. (O `am25_nocofh.jar`, SHA `e68c59ad…`, coremod `MysteriumPatchesF`, é outro
artefato, de outra instância.)

**Checagens (2026-12-05):**

1. **Mesmo AM2 nos dois lados — PASSOU.** SHA-256 `be425660…` no cliente e no servidor.
2. **Servidor carregou a classe — PASSOU.** Servidor dedicado, jogador conectado, efeito de poção
aplicado (`Given Speed (ID 1) * 3 to TestPlayer for 60 seconds`) e a linha
`Core: Altering definition of net.minecraft.network.play.server.S1DPacketEntityEffect` presente no log
do servidor (01:37:25, §4.3.1). O efeito não é o gatilho: a classe já havia sido transformada na
carga do mod.
3. **Sem transformação parcial — PASSOU.** A mesma linha aparece nos dois logs do mesmo par
(servidor 01:37:25, cliente 02:41:39), com o mesmo artefato AM2.

Ressalva de escopo: o par testado usa 19 mods no servidor e o conjunto de homologação no cliente
(AM2 + CustomNPCs + AnimationAPI + unimixins + os três JARs revisados + JBRA no lado cliente), **não**
o modpack completo de 34 mods. Nada no patch set toca `S1DPacketEntityEffect` (0 referências nos três
JARs), então o resultado se estende por construção; ainda assim, um teste com o modpack inteiro
continua não executado.

---

## 5. Addons não verificados

Não foram analisados, e portanto **não são declarados compatíveis**:

- os mods presentes apenas no cliente (witchery, wizardry, journeymap, NEI, Waila, Schematica,
  armourersWorkshop, entre outros da lista de 42 mods do handshake);
- qualquer addon que grave TP por reflexão/NBT próprio sem citar a chave literal;
- Kits de script (CustomNPCs) que usem `setTP` — ver §3.

---

## 6. Regra de distribuição

1. Os **três** JARs andam juntos, com os hashes de `INSTALLATION_AND_ROLLBACK.md` §1.
2. Cliente e servidor no **mesmo protocolo 2** (`JRMCore-*-bigtp-rebuild.jar` idêntico).
3. Um único JAR por mod id em cada pasta `mods/`
   (`bash BIGTP_REBUILD/tools/check_mods_duplicados.sh`).
4. AM2: **mesmo arquivo** (mesmo SHA-256) nos dois lados — e a checagem de §4.5 antes de liberar.
