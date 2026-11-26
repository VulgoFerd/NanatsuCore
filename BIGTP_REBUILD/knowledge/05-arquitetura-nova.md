# 05 — Arquitetura da nova implementação

Documento de projeto **e** registro do que já foi construído nesta execução. Separa
explicitamente o que está implementado do que está projetado.

---

## 1. Princípio

> O espelho `int` continua sendo o que o jogo **lê**. A autoridade `long` é o que o jogo **altera**.

A maior parte dos 54 sítios faz `novo = lido ± delta` e grava `novo`. Se a leitura continua
devolvendo um `int`, toda a aritmética existente continua funcionando sem ser reescrita. O que
muda é apenas **a interpretação da escrita**: uma escrita int é tratada como variação em relação
ao espelho atual, não como valor absoluto.

```text
delta      = novoInt - espelhoAtual          (sempre exato, mesmo saturado)
autoridade'= saturar(autoridade + delta, 0, Long.MAX_VALUE)
espelho'   = min(autoridade', Integer.MAX_VALUE)
```

Por que o delta é exato quando o espelho está saturado: um caminho de **gasto** leu
`espelho = Integer.MAX_VALUE` e gravou `Integer.MAX_VALUE - custo`. O delta calculado é
`-custo`, exatamente a intenção. A saturação se cancela.

Isso resolve 18 sítios de gasto e boa parte dos absolutos com **uma única substituição de
instrução por sítio**, sem tocar em aritmética, frames ou tabelas de variáveis locais.

---

## 2. Camadas da solução

| Camada | Componente | Responsabilidade |
|---|---|---|
| Lógica pura | `bigtp.core.TpStore` | saturação, migração, delta, espelho — testável sem Minecraft |
| Abstração | `bigtp.core.Tag` / `bigtp.core.McTag` | isola NBT do Minecraft |
| Fachada | `bigtp.core.TpAccess` | API chamada pelo bytecode transformado |
| Transformação | `bigtp.patcher.TpPatcher` | valida baseline, aplica regras, emite JAR |
| Verificação | `bigtp.patcher.TpVerifier` | parsing, dataflow, contratos, versão de classe |
| Varredura | `bigtp.scan.TpSiteScanner` | inventário de sítios, read-only |
| Testes | `bigtp.tests.*` | 18 casos de armazenamento e fachada |

Tudo foi escrito do zero nesta execução. Nenhuma classe, método, corpo de método, patcher, lista
ou script da implementação anterior foi copiado ou adaptado. As **descobertas** (chaves NBT,
descritores, fluxo de rede) foram reobtidas por análise do bytecode original, não herdadas.

---

## 3. Contrato do bytecode

Toda substituição troca **destino de chamada**, mantendo descritor e forma de pilha. Isso é
deliberado: instruções inseridas mudariam frames de `StackMapTable` e exigiriam
`COMPUTE_FRAMES`, que não tem hierarquia de classes disponível fora do jogo.

| Método original | Substituto | Descritor |
|---|---|---|
| `NBTTagCompound.func_74768_a(String, int)` | `TpAccess.setCompat` | idêntico |
| `NBTTagCompound.func_74768_a(String, int)` (ganho) | `TpAccess.gainCompat` | idêntico |
| `JRMCoreH.setInt(int, EntityPlayer, String)` | `TpAccess.setCompatP` | idêntico |
| `JRMCoreH.Stats2(EntityPlayer, int, int, byte, int[])` | `TpAccess.Stats2Compat` | idêntico |

O substituto encaminha a chamada original quando a chave não é `jrmcTpint`. Assim a substituição
é segura mesmo em métodos que gravam outros atributos.

---

## 4. Patch set aplicado (JRMCore 1.3.51)

| # | Classe | Transformação | Estado |
|---|---|---|---|
| 1 | `JRMCorePStats2` | campo `curTPLong:J`; construtor `(JIB[I)V`; `toBytes` grava `writeLong`; `fromBytes` lê `readLong` e recompõe o espelho | aplicado |
| 2 | `JRMCorePStats2$Handler` | lê `curTPLong` e chama `handleStats2L` | aplicado |
| 3 | `JRMCoreH` | campo `static curTPLong:J`; método `Stats2L(EntityPlayer,J,I,B,[I)V` | aplicado |
| 4 | `JRMCorePacHanC` | método `handleStats2L(J,I,B,[I,EntityPlayer)V`; grava `curTPLong` e delega ao `handleStats2` com o espelho | aplicado |
| 5 | `ComJrmctp` | `take` → `TpAccess.spend(nbt, amount:long)`; `add` → `TpAccess.gain(nbt, amount:long)` | aplicado |
| 6 | `JRMCoreComTickH` | migração → `TpAccess.set(nbt, shortAntigo)`; regen → `TpAccess.gain(nbt, delta)` | aplicado |
| 7 | `JRMCorePacHanS.handleData` | coleta de TP → `gainCompat` lendo o **delta** (`ILOAD 21`) em vez do total (`ILOAD 22`) | aplicado, forma provada |
| 8 | `JRMCorePacHanS` (`handleUpgrade`,`handleChar`,`handleTick`) | `Stats2` → `TpAccess.Stats2Compat` | aplicado |
| 9 | 16 métodos de TP | 23 escritas NBT e 28 `JRMCoreH.setInt` redirecionadas aos shims | aplicado |

Patch set NPCDBC:

| # | Classe | Transformação | Estado |
|---|---|---|---|
| 10 | `kamkeel.npcdbc.data.dbcdata.DBCData.saveFromNBT` | escrita de TP → `setCompat` | aplicado |

Patch set DBC (exibição apenas):

| # | Classe | Transformação | Estado |
|---|---|---|---|
| 11 | `JinRyuu.DragonBC.common.Gui.DBCTalkGui` | 25 leituras formatadas → `curTPLong:J` | aplicado |

Dragon Block C: **nenhuma transformação no armazenamento** (zero sítios). A única mudança é a
leitura para exibição, e o JAR não recebe as classes `bigtp.core` porque não as referencia.

HUD de JRMCore e NPCDBC: 2 sítios em `JRMCoreGuiBars`, 1 em `JRMCoreGuiSCM`, 6 em
`JRMCoreGuiScreen`, 1 em `StatSheetGui`, todos `curTP:I` + `I2L` + `numSep` → `curTPLong:J`. Ver
`08-hud-e-validacao-visual.md`.

### 4.1 Porque `ILOAD 21` é o delta e `ILOAD 22` é o total

Medido no bytecode original de `handleData` (offsets 938–1000):

```text
 938: aload 6
 940: ldc "jrmcTpint"
 943: getInteger(String)I      -> istore 20   // 20 = saldo atual
 953: substring(2)
 957: Integer.parseInt(String)I -> istore 21  // 21 = valor vindo do pacote
 962: iload 20
 964: iload 21
 966: iadd                     -> istore 22   // 22 = 20 + 21 = NOVO TOTAL
 974: getMaxTP()                 // e o teto, com overflow em 23
 998: iload 22                 // <- valor escrito pelo original
1000: setInt("jrmcTpint", int)
```

O chat logo depois confirma a semântica: `iload 21` aparece em *"bought X TP"* e `iload 22` em
*"and now has Y"*. Portanto 21 é o incremento e 22 é o total — a regra que troca 22 por 21 está
correta.

O patcher não confia nisso: `isAdditiveTotalOf(data, 22, 21, write)` exige `ILOAD atual; ILOAD 21;
IADD; ISTORE 22`, que 21 venha de `Integer.parseInt`, que a base venha de
`getInteger("jrmcTpint")` e que, entre o total e a escrita, só `IADD` ou `getMaxTP()` alimentem o
local 22 — ou seja, o slot nunca é reutilizado para outro valor antes da gravação. Se a forma
divergir, o patch é abortado com `[FAIL]` em vez de adivinhar (teste em `06-testes.md` §6).

### 4.2 Mensagem de confirmação da coleta

A mesma mensagem que informa o ganho imprimia o total limitado (`ILOAD 22`) em dois pontos: no log
(`PWSPlog`) e no chat do jogador ("You have successfully bought X TP and now has Y"). Com um saldo
acima do tecto, o chat dizia 2.147.483.647 enquanto a HUD — já corrigida — mostrava o valor real.

Os dois sítios passaram a empilhar o saldo de 64 bits:

```text
ILOAD 22                     ->  ALOAD <tag>
invokevirtual append(I)          invokestatic TpAccess.read(NBTTagCompound)J
                                 invokevirtual append(J)
```

O escopo é o bloco em que o local 22 ainda vale o total: a varredura para no primeiro `ISTORE 22`
seguinte (onde o método reutiliza o slot) e em qualquer `return`. As outras três ocorrências de
"You have successfully bought" no mesmo método imprimem nomes de itens (`ALOAD 20`/`ALOAD 21`), não
TP, e não são tocadas.

**Aviso de excedente suprimido.** O trecho *"and N has gone wasted!"* era verdadeiro quando o
total acima de `getMaxTP()` era descartado. A autoridade de 64 bits guarda esse excedente, então o
aviso passou a ser falso — e contradizia o próprio número ao lado ("now has 2,000,000,100 and 100
has gone wasted").

O local que guarda o excedente (`total - getMaxTP()`) é derivado da forma do bytecode e não fixado
no patcher. Nos dois pontos que testam esse local antes de imprimir, `ILOAD wasted` foi trocado por
`ICONST_0`: a pilha mantém o tipo `int`, o branch passa a ir sempre para o caminho simples `"."`, e
o resto do bloco permanece intacto mas inalcançável. O patcher exige exactamente 2 sítios e aborta
se a contagem mudar.

Porque suprimir e não repor um tecto (ver `08` §6.4b): um tecto voltaria a limitar o **saldo** a
2e9, que é precisamente o que esta implementação existe para remover. Se for preciso equilíbrio de
gameplay, o lugar certo é limitar o **ganho por evento**, não o saldo.

---

## 5. Onde o ganho de TP acima de `Integer.MAX_VALUE` acontece

| Caminho | Mecanismo |
|---|---|
| `/jrmctp add <jogador> <valor>` | `TpAccess.gain` com o `long` já analisado pelo comando; **sem** teto de 2e9 |
| `/jrmctp take` | `TpAccess.spend` com o `long` |
| migração de save antigo | `TpAccess.set` a partir de `jrmcTp`/`jrmcTpint` |
| regen por tick | `TpAccess.gain` com o delta int |
| coleta de minigame | `gainCompat` com o delta |
| demais ganhos (`expPls`, `jrmcExp`, `tpalgn`, recompensa de `handleQuad`) | delta via `setCompat` com guarda de wrap |

O teto de 2e9 em `getMaxTP()` **não foi alterado**. Ele continua limitando o quanto um ganho de
gameplay comum pode somar de uma vez — o que é comportamento original — mas deixa de limitar o
saldo. Subir/remover esse teto é uma decisão de gameplay, não de armazenamento, e fica registrada
como pendência consciente.

---

## 6. Argumento de correção por classe de sítio

**Gasto (18 sítios).** O código leu `m` e gravou `m - c`. Delta `= -c`. Autoridade `-= c`.
Correto para qualquer `m`, inclusive saturado.

**Ganho com clamp em `getMaxTP()`.** Com saldo acima de `Integer.MAX_VALUE` o espelho é
`2147483647`. Somar um ganho `g ≤ 2e9` estoura `int` e produz valor **negativo**. A guarda
`espelho == Integer.MAX_VALUE && novo < 0` reconhece exatamente esse caso e ignora a escrita,
re-saturando o espelho. Não há corrupção; há perda do ganho naquele tick, que é o comportamento
seguro.

**Ganho explícito** (`ComJrmctp add`, `ComTickH` regen, `handleData`): usa `gain(long)`, sem
passar por `int`. É aqui que o saldo cresce de verdade acima de 2e9.

**Escrita absoluta de NPC** (`DBCData`): delta 0 quando nada mudou; delta real quando o NPC
alterou o valor.

**Sincronização.** O pacote carrega `long`. O cliente guarda `curTPLong` e o espelho `curTP`.
A HUD continua lendo `curTP` (int) — **essa é a limitação visual conhecida**, ver §8.

---

## 7. Garantias do patcher

1. Verifica SHA-256 da entrada contra baseline declarada.
2. Recusa entrada já patcheada (`bigtp/core/TpAccess.class` presente).
3. Recusa classe-alvo ausente ou regra não encontrada — aborta sem gerar saída.
4. Recusa sobrescrever arquivo de saída.
5. Preserva toda entrada não transformada byte a byte.
6. Emite JAR determinístico (ordem ordenada, timestamp fixo).

---

## 8. Limitações conhecidas desta primeira entrega

| Limitação | Impacto | Próximo passo |
|---|---|---|
| HUD: número corrigido, **layout não validado** | 35 sítios passaram a ler `curTPLong`, mas nenhuma tela foi vista renderizada; texto de 25 caracteres pode vazar da caixa | validar itens 1–19 de `08-hud-e-validacao-visual.md` em jogo |
| Barras proporcionais continuam em `int` | acima de 2.147.483.647 a largura da barra satura, ainda que o número esteja correto | usar `curTPLong` no cálculo de largura, se o visual incomodar |
| Nenhum teste em jogo | comportamento em runtime desconhecido | fase 7/8 do plano mestre |
| `NPCDBC.DBCData.TP` permanece `int` | NPC acima de 2e9 vê espelho | adicionar `TPLong` e usar nas GUIs do addon |
| Teto de 2e9 em `getMaxTP()` mantido | ganho por gameplay limitado a 2e9 por evento | decisão de produto |
| `ComJrmctp` mensagem de admin ainda formata int | log mostra espelho truncado | cosmético |
| Nenhuma validação de `DuplicateModsFoundException` | fora de escopo | instalação limpa, fase 7 |

---

## 9. Estrutura de código

```text
BIGTP_REBUILD/
├── src/main/java/bigtp/core/        runtime injetado no JAR
├── src/stubs/java/                  stubs de compilação (NUNCA empacotados)
├── src/patcher/java/bigtp/patcher/  patcher + verificador + diagnóstico
├── tools/src/bigtp/scan/            scanner ASM read-only
├── tests/java/bigtp/tests/          suíte offline sem dependências
├── tools/build.sh                   pipeline completo
├── originals/                       preservação, somente leitura
├── mods/                            cópias de trabalho
├── dependencies/                    CustomNPCs + Scala
├── build/                           saídas intermediárias
├── dist/                            JARs gerados
├── logs/                            hashes, disassembly, logs de execução
└── knowledge/                       esta documentação
```
