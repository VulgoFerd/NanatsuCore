# 01 — Armazenamento e dados do TP original

**Estado de evidência:** tudo nesta página foi lido diretamente do bytecode de
`BIGTP_REBUILD/originals/JRMCore-v1.3.51-original.jar` (nenhuma inferência de relatório
anterior). Método: `javap -p -c -constants` + scanner ASM próprio (`tools/src/bigtp/scan`).
Dumps preservados em `logs/disasm/`.

---

## 1. Onde o TP mora

O TP é um campo de um `NBTTagCompound` chamado **`pres`** (player statistics), obtido por
`JinRyuu.JRMCore.JRMCoreH.nbt(Entity, String)`.

| Item | Valor | Evidência |
|---|---|---|
| Composto | `pres` | `JRMCoreH.getInt`: `ldc_w #1291 // String pres` seguido de `JRMCoreH.nbt` |
| Chave do TP | `jrmcTpint` | `JRMCoreH.TPint = "jrmcTpint"` (constante `public static final String`) |
| Tipo NBT | `TAG_Int` (id 3) | leitura `func_74762_e(String)I`, escrita `func_74768_a(String,I)V` |
| Chave ancestral | `jrmcTp` | `TAG_Short`; migrada por `JRMCoreComTickH.updatePlayersData` |

Não existe campo de instância `tp` em `EntityPlayer`, nem `IExtendedEntityProperties` para TP.
Todo o estado vem do composto `pres`. Isso é importante: qualquer implementação nova precisa
persistir no mesmo composto para sobreviver a save/load sem tocar em outras estruturas.

### Acessores genéricos do JRMCore

```text
JRMCoreH.getInt(EntityPlayer, String) : I
    -> nbt(player, "pres").func_74762_e(key)

JRMCoreH.setInt(I, EntityPlayer, String) : V
    -> nbt(player, "pres").func_74768_a(key, value)
```

Há sobrecargas `setInt(short,…)`, `setInt(byte,…)`, `setInt(float,…)` com o mesmo corpo.
Nenhuma delas limita o valor: o limite de 32 bits é imposto pelo **tipo NBT**, não por uma
checagem explícita.

---

## 2. O limite real não é `Integer.MAX_VALUE`

`JRMCoreH.getMaxTP()` é um método com corpo de duas instruções:

```text
public static int getMaxTP();
   0: ldc_w  #1059   // int 2000000000
   3: ireturn
```

Portanto o teto de projeto do mod é **2.000.000.000**, um bilhão abaixo de
`Integer.MAX_VALUE` (2.147.483.647). `getMaxTP()` é usado em:

- `ComJrmctp` (comando `/jrmctp`), para limitar o valor pedido;
- `JRMCoreH.expPls`, `JRMCoreH.jrmcExp`, `JRMCoreH.tpalgn` (ganho de TP por EXP/alinhamento);
- `JRMCorePacHanS.handleData`, `handleQuad` (recompensas de minigame);
- verificações de custo em `handleUpgrade`/`handleStats3`.

Consequências para a nova implementação:

1. O teto de 2e9 é uma **regra de gameplay do mod**, não uma limitação de armazenamento.
   Uma solução nova precisa decidir explicitamente se mantém, eleva ou remove esse teto nos
   caminhos de ganho.
2. Caminhos que **gastam** TP não consultam `getMaxTP()`; eles apenas subtraem. Se o saldo
   puder passar de 2e9, esses caminhos continuam corretos desde que a aritmética seja feita no
   tipo certo.

---

## 3. Vetor de overflow confirmado

O padrão dominante no bytecode é leitura-int, aritmética-int, escrita-int:

```text
ILOAD curTp ; ILOAD delta ; IADD ; ISTORE novo
... ; LDC "jrmcTpint" ; ILOAD novo ; INVOKEVIRTUAL func_74768_a(String,I)V
```

Em `ComJrmctp` a aritmética já é feita em `long` (`LADD`/`LSUB` com `i2l`), mas o resultado é
reduzido com `l2i` imediatamente antes da escrita:

```text
750: iload 13      // curTp
753: i2l
754: lload 6       // amount
756: ladd
757: lstore 14     // novo (long)
...                // clamp em getMaxTP()
775: lload 14
777: l2i           // <-- truncamento
778: istore 16
...
799: aload 12
801: ldc "jrmcTpint"
803: iload 16
805: invokevirtual func_74768_a(String,I)V
```

Ou seja: mesmo onde a intenção é 64 bits, a escrita final descarta 32 bits. Este é o ponto exato
onde o `/jrmctp` perde a capacidade de passar de 2e9.

---

## 4. Migração histórica já existente no mod

`JRMCoreComTickH.updatePlayersData` contém, por jogador, o bloco:

```text
if (!nbt.hasKey("jrmcTpint")) {         // func_74764_b
    short old = nbt.getShort("jrmcTp"); // func_74765_d
    nbt.setInteger("jrmcTpint", old);   // func_74768_a
    nbt.setShort("jrmcTp", (short) 0);  // func_74777_a
}
```

Isso prova três coisas:

1. O mod já teve um campo de TP de 16 bits chamado `jrmcTp`.
2. O mod já pratica migração idempotente "se ausente, copie e zere".
3. Qualquer implementação nova pode usar o mesmo gancho de migração, sem inventar um evento
   novo de login.

O campo `jrmcTp` é zerado após a migração, portanto um save que já passou por esse bloco não
fornece mais informação sobre o saldo original.

---

## 5. Requisitos de armazenamento derivados

| Requisito | Justificativa no bytecode |
|---|---|
| Representação de 64 bits | toda escrita de TP termina em `func_74768_a(String,I)` |
| Campo INT legado preservado | 54 sítios leem `jrmcTpint` como `int`; GUIs de outros mods também |
| Persistência no composto `pres` | todos os sítios usam `JRMCoreH.nbt(…, "pres")` |
| Migração de save antigo | `jrmcTp` (short) → `jrmcTpint` (int) já existe no mod |
| Idempotência | o bloco de migração roda a cada tick de atualização de jogador |
| Isolamento por jogador | o dado vive no NBT da entidade; não há campo estático de saldo |

### Limite absoluto

`Long.MAX_VALUE = 9.223.372.036.854.775.807`. Nenhum valor acima disso é representável em Java
`long`; a implementação deve saturar, nunca prometer mais.

---

## 6. Formato adotado pela nova implementação

| Chave | Tipo | Papel |
|---|---|---|
| `jrmcTpL` | `TAG_Long` (id 4) | **autoridade** do saldo |
| `jrmcTpint` | `TAG_Int` (id 3) | **espelho legado**, saturado em `Integer.MAX_VALUE` |
| `jrmcTp` | `TAG_Short` (id 2) | apenas lido quando não há nenhuma das duas acima |

Regras (implementadas e testadas em `src/main/java/bigtp/core/TpStore.java`):

- `read`: se `jrmcTpL` existe, é a única fonte. Senão migra de `jrmcTpint`, senão de `jrmcTp`,
  e grava a autoridade. Valores negativos normalizam para 0.
- `write`: satura em `[0, Long.MAX_VALUE]`, sempre regravando o espelho.
- `gain`: soma saturante; delta negativo é ignorado.
- `spend`: subtrai com piso em zero; custo negativo é ignorado.
- Escrita legada int: interpretada como **delta** contra o espelho (ver `05-arquitetura-nova.md`).

A escolha de nome `jrmcTpL` segue a convenção do próprio mod (`jrmcTpint`, `jrmcTplong` em
variantes não oficiais) sem colidir com chaves existentes — verificado: nenhuma entrada dos três
JARs contém a string `jrmcTpL`.
