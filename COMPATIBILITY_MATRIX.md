# Matriz de compatibilidade — NanatsuCore / BigTP

Atualizado em 2026-12-04. Só entram como "compatível" os itens cuja interação com o TP foi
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
| **JRMCore 1.3.51** | **APROVADO (offline)** | 7 classes com a chave, todas patchadas; `TpVerifier` 41/41 no JAR gerado; `-Xverify:all` no pacote de stats. Comportamento em jogo desta rodada: não testado. |
| **Dragon Block C 1.4.85** | **APROVADO (offline)** | 0 referências à chave: nenhuma escrita de TP. Única mudança é a leitura para exibição em `DBCTalkGui` (HUD de 64 bits). Verificador 10/10. |
| **NPCDBC 1.2.1-hotfix1** | **APROVADO COM RESSALVA** | 1 escrita em `DBCData.saveFromNBT`, redirecionada ao shim (delta). `DBCData.TP` continua `int`: NPC com TP acima de 2.147.483.647 vê o espelho saturado. `StatSheetGui` lê `curTPLong`. |
| **CustomNPCs 1.11.1** | **PARCIALMENTE COMPATÍVEL** | `noppes.npcs.scripted.entity.ScriptDBCPlayer.setTP(int)` grava `jrmcTpint` **absoluto** no composto real; `getTP()` lê o espelho. Sob o BigTP: `getTP()` devolve o espelho (satura em 2.147.483.647) e `setTP()` **não altera o saldo** (a autoridade `jrmcTpL` não é tocada e o espelho é reescrito na próxima leitura). Não há corrupção nem perda, mas a API de script fica inerte para escrita. Correção exigiria patchear um quarto JAR e mudar semântica de API de terceiro — fora do escopo. Use `/jrmctp` (64 bits) em vez de `setTP`. |
| **Ars Magica 2 1.4.0.009** | **NÃO VERIFICADO — risco aberto** | Ver §4. O coremod reescreve `readByte`/`writeByte` de `S1DPacketEntityEffect` para `readInt`/`writeInt`. O log do **cliente** mostra a transformação; o log do **servidor** não. |
| **AnimationAPI 1.2.4** | **SEM INTERAÇÃO** | 0 referências à chave; não transforma classes de rede. Necessário pelo AM2 (dependência). |
| **UniMixins 0.1.17 / mixinbooterlegacy** | **SEM INTERAÇÃO** | 0 referências à chave; carregador de mixins. Aviso não-fatal de plugin `NPCDBCLateMixins` já registrado. |
| **Scala 2.11.1** | **SEM INTERAÇÃO** | 0 referências; dependência do DBC. |
| **Forge 10.13.4.1614 / Java 8** | **APROVADO** | Todo o bytecode gerado tem versão de classe ≤ 52; `-Xverify:all` na suíte e no pacote de stats. |

---

## 4. Ars Magica 2 e `S1DPacketEntityEffect` — o que foi comprovado

### 4.1 O que o transformador do AM2 faz (comprovado no bytecode)

`META-INF/MANIFEST.MF` do AM2 declara `FMLCorePlugin: am2.preloader.AM2PreloaderContainer`.
`am2.preloader.BytecodeTransformers.transform(String, String, byte[])` despacha por
`transformedName` e, para `net.minecraft.network.play.server.S1DPacketEntityEffect`:

```text
541: ldc "net.minecraft.network.play.server.S1DPacketEntityEffect"
543: String.equals
546: ifeq 624                       // nome não bate -> não faz nada
549: getstatic AM2PreloaderContainer.foundDragonAPI
552: ifne 624                       // DragonAPI presente -> PULA a transformação
...
617: invokespecial alterS1DPacketEntityEffect([BZLjava/lang/String;)[B
```

Dentro de `alterS1DPacketEntityEffect` (pares deobf/obf):

```text
lê  readByte ()B   -> substitui por readInt ()I
grava writeByte(I) -> substitui por writeInt(I)
classe PotionEffect / handler (Lnet/.../S1DPacketEntityEffect;)V
```

Ou seja: a hipótese da auditoria anterior sobre o **mecanismo** está correta — o AM2 troca o id do
efeito de 1 para 4 bytes nos dois sentidos **do lado onde a transformação roda**.

`foundDragonAPI` é ligado quando algum **nome de arquivo** em `mods/` contém `dragonapi`
(`String.contains("dragonapi")`). Nenhum JAR deste modpack tem isso no nome, então esse guarda **não**
é a explicação.

### 4.2 O que os logs mostram (e o que eles não mostram)

| Log | Linha `Core: Altering definition of ...S1DPacketEntityEffect` |
|---|---|
| `invest-client.log` | **presente** (20:56:56) |
| `rerun-client.log` | **presente** (21:10:06) |
| `loadtest-client-VulgoFerd.log` | **presente** (20:06:05) |
| `invest-server.log` | **ausente** (0 ocorrências da string) |
| `invest-server2.log` (com AM2) | **ausente** — só `net.minecraft.world.World` foi alterado |
| `rerun-server.log`, `rerun-server2.log` | **ausentes** |

**Correção da auditoria anterior:** o relatório de 2026-12-04 afirmava que a linha
`Core: Altering definition of net.minecraft.network.play.server.S1DPacketEntityEffect` estava
"confirmada" no log do servidor. Ela **não está em nenhum log de servidor** desta máquina. A
conclusão "B4 RESOLVIDO" não se sustenta com a evidência disponível.

### 4.3 Veredito

**NÃO VERIFICADO.** O que se sabe:

- o transformador existe e reescreve o formato de fio quando roda (§4.1);
- o cliente roda a transformação (§4.2);
- o servidor **não** dá sinal de tê-la rodado (§4.2), e o crash observado (cliente lendo 4 bytes
  onde o servidor gravou 1) é exatamente a assinatura dessa assimetria.

Verificação a fazer em jogo, com um comando só, antes de homologar:

```bash
grep "Altering definition of net.minecraft.network.play.server.S1DPacketEntityEffect" \
     logs/latest.log
```

Se a linha aparecer no servidor, os dois lados falam o mesmo formato e o crash deixa de ter essa
causa. Se **não** aparecer, a assimetria persiste e o modpack precisa ser ajustado (mesmo conjunto de
mods nos dois lados, ou remoção do AM2 de ambos) antes de qualquer uso público.

Nenhum JAR do NanatsuCore toca `S1DPacketEntityEffect` (0 referências nos três JARs), então o patch
set não pode causar nem duplicar essa transformação: o problema é de modpack, não do BigTP.

---

## 5. Addons não verificados

Não foram analisados, e portanto **não são declarados compatíveis**:

- os mods presentes apenas no cliente e ausentes da pasta `mods/` do servidor de teste (witchery,
  wizardry, journeymap, NEI, Waila, Schematica, armourersWorkshop, entre outros da lista de 42 mods do
  handshake);
- qualquer addon que grave TP por reflexão/NBT próprio sem citar a chave literal;
- Kits de script (CustomNPCs) que usem `setTP` — ver §3.

Repetir a varredura da §2 na pasta `mods/` do cliente é o próximo passo barato para fechar isso.

---

## 6. Regra de distribuição

1. Os **três** JARs andam juntos, com os hashes de `INSTALLATION_AND_ROLLBACK.md` §1.
2. Cliente e servidor no **mesmo protocolo 2** (`JRMCore-*-bigtp-rebuild.jar` idêntico).
3. Um único JAR por mod id em cada pasta `mods/`
   (`bash BIGTP_REBUILD/tools/check_mods_duplicados.sh`).
4. AM2: presente **nos dois lados** ou ausente **nos dois lados** — e confirmar a linha do §4.3 no
   log do servidor.
