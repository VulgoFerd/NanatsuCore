# 04 — NPCDBC e Dragon Block C

**Evidência:** scanner ASM + `javap` sobre `originals/`. Saídas em `build/sites-npcdbc.tsv`,
`build/sites-dbc.tsv` e `logs/disasm/`.

---

## 1. Dragon Block C 1.4.85

**Resultado medido: zero referências à string `jrmcTpint`.**

O DBC tem 92 classes que referenciam `JinRyuu/JRMCore/JRMCoreH`, mas nenhuma acessa o NBT do TP
diretamente. Todo consumo de TP do DBC passa pela API do JRMCore (`JRMCoreH.getInt(player,
"jrmcTpint")`, custos, `Stats2`).

Consequência prática: **o DBC não precisa de patch no eixo de armazenamento**. Como ele lê o TP
pelo acessor do JRMCore, herda automaticamente o comportamento do espelho saturado.

Ele **passou a ser patcheado** num único eixo, o de exibição: `DBCTalkGui` formata o saldo em 25
pontos de desenho e agora lê `JRMCoreH.curTPLong:J`. É a única alteração no JAR, e nenhuma classe
do DBC referencia o runtime `bigtp.core` — por isso as classes de runtime não são injetadas nele.
Detalhes em `08-hud-e-validacao-visual.md`.

Risco residual: se um caminho do DBC fizer `getInt` e depois `setInt(tp - custo)`, ele passa pelo
mesmo `JRMCoreH.setInt` que a nova implementação intercepta. Como não há sítio direto, nada mais
precisa ser feito.

`JRMCoreH.curTP` continua sendo lido por `DBCTalkGui` em 13 pontos que não formatam o valor
(comparações e um `istore`). O campo foi mantido como `int` — ver `03-jrmcore-fluxo-e-rede.md` §4.5
e `08-hud-e-validacao-visual.md` §4.

---

## 2. NPCDBC 1.2.1-hotfix1

Classe relevante: `kamkeel.npcdbc.data.dbcdata.DBCData`.

### 2.1 Estrutura observada

```text
public int TP;                  // espelho local do saldo
saveFromNBT(NBTTagCompound) : NBTTagCompound
    ...
    nbt.setInteger("jrmcTpint", this.TP)
loadFromNBT(NBTTagCompound) : V
    ...
    this.TP = nbt.getInteger("jrmcTpint")
```

Não existe campo `long` no original. `DBCData` é uma classe de dados por NPC/jogador (guardada em
`DBCData.get(player)` a partir de outro ponto do mod), não um `IExtendedEntityProperties`
registrado.

### 2.2 Por que a escrita precisa de interceptação

`saveFromNBT` grava o valor absoluto do int. Se a autoridade de 64 bits existir e o espelho
estiver saturado, uma escrita absoluta de `Integer.MAX_VALUE` sobre o composto `pres`
sobrescreveria o saldo real.

Por isso o patcher redireciona **apenas essa escrita** para o shim de delta
(`TpAccess.setCompat`). O efeito:

| Cenário | Resultado |
|---|---|
| NPCDBC não alterou `TP` desde o load | delta 0 → saldo intacto |
| NPCDBC gastou `c` | delta `-c` → saldo correto |
| saldo > INT_MAX | espelho em INT_MAX dos dois lados → delta 0 → intacto |

A leitura (`loadFromNBT`) **não** é alterada: ela apenas copia o espelho, o que é seguro e evita
introduzir dependência de classes que talvez não estejam carregadas naquele ponto do ciclo.

### 2.3 Mixins e Access Transformers — preservados

O JAR de NPCDBC declara, no manifesto:

```text
MixinConfigs: mixins.npcdbc.json
FMLCorePluginContainsFMLMod: true
FMLAT: npcdbc_at.cfg customnpcs_at.cfg
TweakClass: org.spongepowered.asm.launch.MixinTweaker
ForceLoadAsMod: true
```

`mcmod.info`: `modid=npcdbc`, nome `CustomNPC+ DBC Addon`, versão `1.2.1-hotfix1`, `mcversion=1.7.10`.

O patcher copia **todas** as entradas não transformadas sem reescrevê-las. Verificado na saída:
1216 arquivos de entrada → 1220 (as 4 novas são `bigtp/core/*`), zero removidos, refmap e configs
de mixin presentes.

### 2.4 Riscos conhecidos de carregamento

| Risco | Evidência | Estado |
|---|---|---|
| `DuplicateModsFoundException` quando há dois JARs com o mesmo mod id | relatórios anteriores; logs de FML | **comprovado para aquelas execuções**; não é defeito do patch |
| Mixins do NPCDBC precisam do JRMCore carregado antes | `FMLCorePluginContainsFMLMod` + pacotes `mixins/early` e `mixins/late` | **não testado** nesta execução |
| Ordem de carregamento via prefixo `aaa_` no nome do arquivo | servidor antigo usava; `mcmod.info` do mod declara `dependencies: []` | **descartado**: prefixo no nome é só ordem alfabética do FML, não controle de ordem; e gera JAR duplicado na pasta `mods/` |

O prefixo `aaa_` no nome do arquivo é uma prática de ordenação alfabética do FML. A nova
implementação **não** renomeia arquivos e **não** depende disso.

---

## 3. CustomNPCs / CustomNPC+ 1.11.1

Metadados do JAR de dependência: `modid=customnpcs`, nome `CustomNPC+`, versão `1.11.1`,
`mcversion=1.7.10`.

Nenhuma classe de CustomNPCs foi analisada em busca de TP: a varredura por `jrmcTpint` nos três
JARs-alvo não encontrou nada em `customnpcs`, e o CustomNPCs não referencia `JRMCoreH` no que diz
respeito a TP. A dependência existe porque o NPCDBC a exige.

CustomNPCs é Scala 2.11.1 e carrega `scala-compiler`/`scala-library`/`scala-reflect`. O
carregamento do compilador Scala em runtime foi apontado em relatórios anteriores como causa de
`object scala in compiler mirror not found` em Java 8u503. **Isso não foi testado aqui** e não
tem relação demonstrada com TP.
