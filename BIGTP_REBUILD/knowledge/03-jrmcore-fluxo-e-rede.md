# 03 — JRMCore: classes, métodos e fluxo de rede do TP

**Evidência:** `javap -p -c -constants` sobre os JARs de `originals/`; dumps em `logs/disasm/`.

---

## 1. Camadas do TP (são três, não uma)

Confundir estas camadas é a principal fonte de erro em qualquer análise deste mod.

| Camada | Símbolo | Tipo | Onde vive | Autoridade? |
|---|---|---|---|---|
| Persistência | `pres.jrmcTpint` | NBT `TAG_Int` | NBT da entidade | sim, no original |
| Pacote | `JRMCorePStats2.curTP` | `int` (campo) | mensagem de rede | não |
| Display do cliente | `JRMCoreH.curTP` | `static int` | memória do cliente | não |

O cliente **não** lê NBT de jogador. Ele só recebe o valor pelo pacote e guarda em
`JRMCoreH.curTP`. Qualquer solução que mude apenas o NBT deixa a HUD mostrando valor errado;
qualquer solução que mude apenas o pacote perde o valor no save.

---

## 2. Acessores e auxiliares

```text
JRMCoreH.nbt(Entity, String) : NBTTagCompound
JRMCoreH.getInt(EntityPlayer, String) : I
JRMCoreH.setInt(I, EntityPlayer, String) : V
JRMCoreH.setInt(S, EntityPlayer, String) : V
JRMCoreH.setInt(B, EntityPlayer, String) : V
JRMCoreH.setInt(F, EntityPlayer, String) : V
JRMCoreH.getLong(EntityPlayer, String) : J      // existe, mas faz l2i; i2l no setLong
JRMCoreH.setLong(J, EntityPlayer, String) : V   // idem: não serve como autoridade
JRMCoreH.getMaxTP() : I                         // retorna 2000000000
JRMCoreH.TPint = "jrmcTpint"                    // constante pública
```

Atenção: `JRMCoreH.setLong` **trunca** antes de gravar (`lload_0; l2i; i2l;
func_74772_a`). Ela não pode ser reutilizada como escrita de 64 bits. A nova implementação
ignora esses helpers e usa `TpAccess`.

---

## 3. Caminho oficial de alteração: `/jrmctp`

Classe `JinRyuu.JRMCore.ComJrmctp extends CommandBase`.

| Método | Papel |
|---|---|
| `func_71517_b() : String` | retorna `"jrmctp"` |
| `func_82362_a() : int` | retorna `2` (nível de permissão) |
| `func_71518_a(ICommandSender) : String` | string de uso; diz "Maximum TP is 1 000 000 000" |
| `func_71515_b(ICommandSender, String[]) : V` | implementação |
| `returnMathL(J D B String String D String D) : J` | modo com expressão NBT entre colchetes |
| `methodD(String, D, D) : D` | auxiliar aritmético |
| `getListOfPlayers() : String[]` | autocomplete |

Fluxo de `func_71515_b`:

```text
1. if (args.length <= 0) throw WrongUsageException
2. long amount = Long.parseLong(args[0])          // já é 64 bits
3. clamp amount em [-getMaxTP(), +getMaxTP()]     // teto 2e9
4. boolean negativo = amount < 0
5. resolve alvo (args[1]) e, opcionalmente, expressão NBT (args[2] contendo '[' e ']')
6. nbt = JRMCoreH.nbt(alvo, "pres")
7. se modo NBT: split, para cada atributo chama returnMathL(...) e re-clampa em getMaxTP
8. se negativo e sem modo NBT: amount = -amount
9. se pwrtyp == 3 -> exp gain, não TP
10. se negativo -> branch "take": novo = (long) nbt.getInteger(TP) - amount ; l2i ; setInteger
11. senão        -> branch "add" : novo = (long) nbt.getInteger(TP) + amount
                                       clamp em getMaxTP ; l2i ; setInteger
```

Consequências comprovadas:

- O comando **já lê o argumento como long**, então a superfície de entrada não é o problema.
- O teto de 2e9 é aplicado ao **argumento** e de novo ao **resultado**.
- A escrita final sempre passa por `func_74768_a(String, int)`.
- `notifyAdmins` só loga; não altera estado.

---

## 4. Sincronização servidor → cliente

### 4.1 Pacote

`JinRyuu.JRMCore.p.JRMCorePStats2 implements IMessage`

```text
int   curTP;        // <- TP (no rebuild: espelho saturado)
long  curTPLong;    // <- TP de 64 bits (campo adicionado pelo rebuild)
int   curExp;
byte  align;
int[] PlyrAttrbts;

JRMCorePStats2()                          // inicializa PlyrAttrbts com o tamanho de JRMCoreH.PlyrAttrbts
JRMCorePStats2(int, int, byte, int[])     // (curTP, curExp, align, attrs) - original
JRMCorePStats2(long, int, byte, int[])    // (curTPLong, curExp, align, attrs) - rebuild

// formato de fio do rebuild (protocolo 2, ver knowledge/10):
//   int magic(0x42545032) | int version(2) | long curTPLong | int curExp | byte align | N x int
void toBytes(ByteBuf)                     // cabeçalho + writeLong(curTPLong) + writeInt(curExp) + writeByte(align) + attrs
void fromBytes(ByteBuf)                   // valida tamanho/magic/versão, depois lê os campos
```

### 4.2 Emissor

```text
JRMCoreH.Stats2(EntityPlayer p, int curTP, int curExp, byte align, int[] attrs) : V
    new JRMCorePStats2(curTP, curExp, align, attrs)
    PD.sendTo(msg, (EntityPlayerMP) p)
```

Chamado apenas de `JRMCorePacHanS`: `handleUpgrade` (@429), `handleChar` (@341), `handleTick` (@87).

### 4.3 Receptor (cliente)

```text
JRMCorePStats2$Handler.handleClientMessage(EntityPlayer, JRMCorePStats2, MessageContext)
    JRMCoreClient.phc.handleStats2(curTP, curExp, align, PlyrAttrbts, player)

JRMCorePacHanC.handleStats2(int, int, byte, int[], EntityPlayer) : V
    JRMCoreH.curTP   = curTP
    JRMCoreH.curExp  = curExp
    JRMCoreH.align   = align
    JRMCoreH.PlyrAttrbts = attrs
    // recalcula maxBody, maxEnergy, maxStamina a partir dos atributos
```

`handleServerMessage` do handler retorna `null` — o pacote é **apenas servidor → cliente**. Não há
caminho cliente → servidor para TP neste pacote.

### 4.4 Registro

`JinRyuu.JRMCore.p.PD` registra `JRMCorePStats2` e `JRMCorePStats2$Handler` no
`SimpleNetworkWrapper` (referências diretas no `sendToServer`/tabela de registro). O registro é
feito pela própria classe; não há configuração externa.

### 4.5 Quem desenha o valor

Referenciam `JRMCoreH.curTP` diretamente:

| JAR | Classe |
|---|---|
| JRMCore | `JRMCoreGuiBars` |
| JRMCore | `JRMCoreGuiSCM` |
| JRMCore | `JRMCoreGuiScreen` |
| Dragon Block C | `JinRyuu.DragonBC.common.Gui.DBCTalkGui` |
| NPCDBC | `kamkeel.npcdbc.client.gui.dbc.StatSheetGui` |

Como `curTP` é `static int`, **dois desses três são de outros JARs** e foram compilados contra o
descritor `JRMCoreH.curTP:I`. Mudar o tipo do campo para `long` causaria `NoSuchFieldError` em
DBC e NPCDBC. A nova implementação mantém o campo `int` e adiciona um campo novo
(`curTPLong:J`), preservando a assinatura pública.

---

## 5. Outros consumidores de custo (não escrevem TP)

Somente calculam quanto uma habilidade custa:

```text
JRMCoreH.techDBCtpc(String[]) : I
JRMCoreH.techDBCtpc(String[], boolean) : I
JRMCoreH.skillTPCost(String, String[], int[][]) : I
JRMCoreH.skillTPCost(String, String[], int[][], boolean) : I
JRMCoreH.getSkillTPCost(int, int, boolean) : I
JRMCoreH.getDBCSkillTPCost(int, int) : I
JRMCoreH.getNCSkillTPCost(int, int) : I
```

Todos retornam `int` e são consumidos por comparações `tp >= custo`. Como os custos são bem
menores que 2e9, um saldo saturado continua satisfazendo a comparação. Não precisam de alteração
para o requisito "TP acima de INT_MAX".

---

## 6. Eventos de ciclo de vida observados

| Evento | Onde | O que faz com TP |
|---|---|---|
| tick de jogador | `JRMCoreComTickH.updatePlayersData` | migra `jrmcTp`, aplica regen |
| login / envio inicial | `JRMCorePacHanS.handleTick` → `Stats2` | envia saldo ao cliente |
| upgrade de atributo | `handleUpgrade` → `Stats2` | gasta e reenvia |
| troca de personagem | `handleChar` → `Stats2` | gasta 20 e reenvia |
| morte/respawn/dimensão | não há sítio direto de TP | o valor persiste no NBT da entidade |

Não foi encontrado nenhum sítio de TP em `clone`, `respawn` ou `travelToDimension`. Isso é
relevante: o valor só sobrevive a respawn/dimensão porque o composto `persist`/`pres` é copiado
pela entidade. **Isso não foi validado em jogo nesta execução** (ver `06-testes.md`).
