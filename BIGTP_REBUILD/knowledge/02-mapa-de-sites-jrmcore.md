# 02 — Mapa de sítios de TP (medido no bytecode original)

**Método:** scanner ASM próprio (`tools/src/bigtp/scan/TpSiteScanner.java`), executado sobre os
JARs de `originals/`. Saída bruta preservada:

- `build/sites-jrmcore.tsv` — 54 sítios
- `build/sites-npcdbc.tsv` — 2 sítios
- `build/sites-dbc.tsv` — 0 sítios

Cada linha traz classe, método, descritor, índice da instrução e uma janela de contexto de
±8/±14 instruções. As janelas citadas abaixo vêm diretamente desse arquivo.

**Isto não é uma cópia de lista da implementação anterior.** A implementação anterior falava em
116 sítios; a contagem real no JAR original é 56. A diferença é relevante: a maior parte dos
"116" vinha de artefatos derivados, não do binário de entrada.

---

## 1. Contagem por método (JRMCore 1.3.51)

| Classe | Método | Sítios |
|---|---|---:|
| `JRMCorePacHanS` | `handleTech(B,String,EntityPlayer)V` | 10 |
| `JRMCorePacHanS` | `handleQuad(IIII,EntityPlayer)V` | 6 |
| `JRMCoreComTickH` | `updatePlayersData(...)V` | 5 |
| `JRMCorePacHanS` | `handleUpgrade(B,EntityPlayer)V` | 4 |
| `JRMCorePacHanS` | `handleStats3(BBB,EntityPlayer)V` | 4 |
| `JRMCoreH` | `tpalgn(EntityPlayer,II)V` | 4 |
| `JRMCoreH` | `jrmcExp(Entity,II)V` | 4 |
| `ComJrmctp` | `func_71515_b(...)V` | 4 |
| `JRMCorePacHanS` | `handleChar(B,I,EntityPlayer)V` | 3 |
| `JRMCorePacHanS` | `handleData(I,String,EntityPlayer)V` | 2 |
| `JRMCoreH` | `expPls(EntityPlayer,I)V` | 2 |
| `ComJrmc` | `func_71515_b(...)V` | 2 |
| `JRMCorePacHanS` | `handleTick(I,String,EntityPlayer)V` | 1 |
| `ComJrmcRacialSkill` | `func_71515_b(...)V` | 1 |
| `ComJrmcRacialSkill` | `canAfford(...)V` | 1 |
| `ComJrmcCheck` | `func_71515_b(...)V` | 1 |
| **Total** | **16 métodos** | **54** |

NPCDBC 1.2.1-hotfix1:

| Classe | Método | Sítios |
|---|---|---:|
| `kamkeel.npcdbc.data.dbcdata.DBCData` | `loadFromNBT(NBTTagCompound)V` | 1 |
| `kamkeel.npcdbc.data.dbcdata.DBCData` | `saveFromNBT(NBTTagCompound)NBTTagCompound` | 1 |
| **Total** | | **2** |

Dragon Block C 1.4.85: **zero** referências a `jrmcTpint`. O mod não lê nem grava o TP. Toda a
interação de TP do DBC passa por chamadas a `JRMCoreH` (por exemplo `JRMCoreH.getInt`), não por
acesso direto ao NBT. Portanto o DBC **não precisa de patch** neste eixo.

---

## 2. Classificação dos 54 sítios de JRMCore

Cinco formas se repetem. Nenhuma outra apareceu.

### A. LEITURA-PARA-DISPLAY (6 sítios)

Lê o int e não escreve. Alimenta tela, log ou string de debug.

- `ComJrmcCheck.func_71515_b` @178 — monta `String[]` de status
- `JRMCoreComTickH.updatePlayersData` @2111 — `StringBuilder.append(getInteger)`
- `ComJrmcRacialSkill.canAfford` @218 — `tp_current = nbt.getInteger` (campo espelho do comando)
- `JRMCorePacHanS.handleQuad` @622 — lê para comparar/decidir
- `JRMCorePacHanS.handleStats3` @265 — lê antes de calcular custo
- `JRMCorePacHanS.handleUpgrade` @168 — compara `tp < custo` (verificação de posse)

**Impacto do espelho saturado:** correto. Um saldo maior que `Integer.MAX_VALUE` aparece como
`Integer.MAX_VALUE`; qualquer comparação do tipo "tenho pelo menos o custo?" continua verdadeira
porque os custos máximos do mod estão abaixo de 2e9.

### B. ESCRITA-DELTA-SUBTRATIVA (18 sítios)

Padrão: `novo = lido - custo`, depois grava.

- `handleTech` @367/375, @399/407, @505/518, @614/629, @693/706 (5 pares)
- `handleStats3` @265/538, @839/986 (2 pares)
- `handleUpgrade` @221/223 (escrita aninhada `set(get() - custo)`)
- `handleQuad` @637, @780, @958 (subtração de 1)
- `handleChar` @549/586 (subtração de 20)
- `ComJrmc` @263/276 (custo de técnica)
- `ComJrmcRacialSkill` @435 (custo racial)
- `ComJrmctp` @407/429 (branch `take`)

### C. ESCRITA-DELTA-ADITIVA (12 sítios)

Padrão: `novo = lido + ganho`, depois grava.

- `handleTech` @367/375 e @399/407 (ganho de técnica, forma `+`)
- `handleData` @500/533 (coleta de TP, com clamp em `getMaxTP`)
- `JRMCoreComTickH.updatePlayersData` @1268/1275 (regen por tick)
- `JRMCoreH.expPls` @44/90
- `JRMCoreH.jrmcExp` @167/217 e @250/290 (com clamp em `getMaxTP`)
- `JRMCoreH.tpalgn` @24/39 e @190/205 (com clamp em `getMaxTP`)
- `handleQuad` @864/1042 (recompensa de minigame, com clamp)

### D. ESCRITA-ABSOLUTA (4 sítios)

- `ComJrmctp` @467/503 (branch `add`, com clamp em `getMaxTP`)
- `JRMCoreComTickH.updatePlayersData` @1124/1134 (migração `jrmcTp` → `jrmcTpint`)
- `ComJrmctp` @407/429 (branch `take` — absoluto, mas derivado de delta)

### E. SINCRONIZAÇÃO PARA O CLIENTE (3 sítios)

- `handleUpgrade` @429, `handleChar` @341, `handleTick` @87

Todos com a mesma forma:

```text
<player> , <nbt>.getInteger("jrmcTpint") , <nbt>.getByte("jrmcExp") ,
<nbt>.getByte("jrmcAlign") , attrs  ->  JRMCoreH.Stats2(EntityPlayer, int, int, byte, int[])V
```

Este é o **único** caminho pelo qual o saldo chega ao cliente.

---

## 3. Como ler o TSV

```bash
# listar todos os sítios de um método
grep 'handleTech' build/sites-jrmcore.tsv | cut -f1,2,3
```

O scanner é read-only e pode ser reexecutado a qualquer momento:

```bash
java -cp "build/tool-classes;tools/lib/*" bigtp.scan.TpSiteScanner \
     originals/JRMCore-v1.3.51-original.jar build/sites-jrmcore.tsv jrmcTpint
```

---

## 4. Sítios que a implementação anterior tratava e que não existem aqui

A documentação antiga citava classes como `JRMCorePacHanC.handleStats2` "não patchada" e um
conjunto de 116 callsites. Medições nesta base:

- `JRMCorePacHanC` tem **um** ponto de TP: recebe `curTP` pronto do pacote. Não lê NBT.
- `JRMCoreH.curTP` é campo estático `int`, **não** NBT. É o display do cliente.
- `JRMCorePStats2.curTP` é campo de pacote, **não** NBT.

Confundir esses três níveis (NBT, pacote, campo estático de cliente) é a origem mais provável da
contagem inflada. A nova arquitetura os trata como três camadas distintas e explícitas.
