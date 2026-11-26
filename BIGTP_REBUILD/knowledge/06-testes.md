# 06 — Testes: o que foi executado e o que não foi

Regra aplicada: nada é "PASS" sem saída de ferramenta que o comprove. Relatório anterior não é
prova.

**Ambiente:** Windows, `java 1.8.0_503` (runtime), `javac 17.0.20.1` com `--release 8` (bytecode
alvo Java 8). Nenhum cliente ou servidor Minecraft foi iniciado.

---

## 1. Testes unitários — 29/29 PASS

Comando:

```bash
java -cp "build/classes;build/stub-classes;build/test-classes" bigtp.tests.TestRunner
```

| # | Caso | Resultado |
|---|---|---|
| 1 | tag vazia lê zero e semeia a autoridade | PASS |
| 2 | valores de fronteira `0,1,2147483646,2147483647,2147483648,3e9,1e12,1e15,Long.MAX` (round-trip) | PASS |
| 3 | migração a partir de `jrmcTpint` | PASS |
| 4 | migração a partir de `jrmcTp` (short) | PASS |
| 5 | migração idempotente (espelho obsoleto não sobrepõe) | PASS |
| 6 | valor negativo armazenado normaliza para 0 | PASS |
| 7 | ganho satura em `Long.MAX_VALUE` | PASS |
| 8 | gasto tem piso em 0 | PASS |
| 9 | espelho satura em `Integer.MAX_VALUE` | PASS |
| 10 | escrita int legada com saldo acima de `INT_MAX` | PASS |
| 11 | escrita int legada com saldo abaixo de `INT_MAX` | PASS |
| 12 | escrita legada não aplica o custo duas vezes | PASS |
| 13 | ganho com wrap negativo é rejeitado | PASS |
| 14 | dois jogadores isolados | PASS |
| 15 | chaves não relacionadas preservadas | PASS |
| 16 | `setCompat` encaminha chave não-TP | PASS |
| 17 | `setCompat` aplica o delta de TP | PASS |
| 18 | `readInt` satura acima de `INT_MAX` | PASS |
| 19 | as duas mensagens de confirmação passam a ler o saldo de 64 bits (fixture ASM) | PASS |
| 20 | o delta continua no overload `append(I)` | PASS |
| 21 | a reescrita para onde o slot do total é reutilizado | PASS |
| 22 | o número de sítios é reportado (para o chamador poder abortar) | PASS |
| 23 | a forma correta da guarda de delta é aceita (fixture ASM) | PASS |
| 24 | delta que não vem de `Integer.parseInt` é recusado | PASS |
| 25 | slot do total reutilizado antes da escrita é recusado | PASS |
| 26 | base que não vem de `getInteger("jrmcTpint")` é recusada | PASS |
| 27 | `delta + delta` é recusado | PASS |
| 28 | delta gravado depois da soma é recusado | PASS |
| 29 | o aviso "has gone wasted" é neutralizado (fixture ASM) | PASS |

Os casos 19–22 estão em `tests/java/bigtp/patcher/MessageRewriteTest.java` e os casos 23–28 em
`tests/java/bigtp/patcher/DeltaGuardTest.java`. Ambos montam uma fixture `MethodNode` com a forma
real, sem precisar do Minecraft. Ver §6.2 e §6.3.

Log: `logs/unit-tests.log` (gerado por `tools/build.sh`).

**O que isso prova:** as regras de armazenamento, saturação, migração e delta funcionam como
especificado, sobre uma implementação de NBT funcional (`src/stubs/java/net/minecraft/nbt/NBTTagCompound.java`).

**O que isso NÃO prova:** que o `NBTTagCompound` real do Minecraft 1.7.10 se comporta igual.
Os nomes SRG usados (`func_74762_e`, `func_74768_a`, `func_74763_f`, `func_74772_a`,
`func_74764_b`, `func_74765_d`) foram confirmados presentes no bytecode original, mas o
comportamento em runtime não foi exercitado.

---

## 2. Verificação do JAR patcheado — 24/24 PASS

Comando:

```bash
java -cp "build/patcher-classes;tools/lib/*" bigtp.patcher.TpVerifier \
     dist/JRMCore-v1.3.51-bigtp-rebuild.jar originals/JRMCore-v1.3.51-original.jar
```

| # | Verificação | Resultado |
|---|---|---|
| 1 | manifesto presente | PASS |
| 2 | runtime `bigtp/core` injetado | PASS |
| 3 | nenhuma entrada original removida (915 → 919) | PASS |
| 4 | todas as 349 classes fazem parsing | PASS |
| 5 | todas as classes em Java 8 ou inferior (major ≤ 52) | PASS |
| 6 | todos os métodos passam análise de fluxo de pilha (`BasicVerifier`) | PASS |
| 7 | `JRMCorePStats2` declara `curTPLong:J` | PASS |
| 8 | `JRMCorePStats2` tem construtor `(JIB[I)V` | PASS |
| 9 | `toBytes` grava `writeLong` | PASS |
| 10 | `fromBytes` lê `readLong` | PASS |
| 11 | handler lê `curTPLong` | PASS |
| 12 | handler chama `handleStats2L` | PASS |
| 13 | `JRMCoreH` declara `curTPLong:J` | PASS |
| 14 | `JRMCoreH` tem `Stats2L` | PASS |
| 15 | `JRMCorePacHanC` tem `handleStats2L` | PASS |
| 16 | `ComJrmctp` usa `TpAccess.gain` e `.spend` | PASS |
| 17-19 | três sítios de sync com descritor original preservado | PASS |
| 20 | zero pushes legados de `Stats2` | PASS |
| 21 | exatamente três pushes de 64 bits | PASS |
| 22 | nenhuma escrita int direta de TP restante em `ComJrmctp` | PASS |

NPCDBC: parsing e round-trip de `DBCData` OK; 1216 → 1220 arquivos; 0 removidos.

**O que isso prova:** o JAR é estruturalmente válido, todas as classes carregam no ASM, os
métodos passam checagem de pilha/locais e o contrato de 64 bits está presente onde deveria.

**O que isso NÃO prova:** verificação da JVM real (`-Xverify:all`) dentro do jogo, nem
comportamento funcional. `BasicVerifier` não resolve hierarquia de classes do Minecraft.

---

## 3. Testes exigidos pelo plano e ainda não executados

| Cenário | Estado | Motivo |
|---|---|---|
| TP acima de `INT_MAX` em jogo | **NOT TESTED** | requer Minecraft 1.7.10 + Forge |
| Valores próximos de `Long.MAX_VALUE` em jogo | **NOT TESTED** | idem |
| Salvamento e carregamento entre sessões | **NOT TESTED** | idem |
| Migração de save antigo real | **NOT TESTED** | idem |
| Uso de TP por habilidades | **NOT TESTED** | idem |
| Comandos `/jrmctp` em jogo | **NOT TESTED** | idem |
| HUD/GUI exibindo o valor | **NOT TESTED** | implementado (35 sítios); falta validação visual — ver `08-hud-e-validacao-visual.md` |
| Sincronização servidor/cliente real | **NOT TESTED** | idem |
| Dois jogadores simultâneos | **NOT TESTED** | idem |
| Inicialização com CustomNPCs/NPCDBC | **NOT TESTED** | idem |
| Entrada/saída de jogadores | **NOT TESTED** | idem |
| `-Xverify:all` sob Java 8 real | **BLOCKED** | precisa do classpath Forge/Minecraft |

Nenhum desses foi marcado como aprovado.

---

## 4. Verificações estáticas feitas por outra via

| Verificação | Método | Resultado |
|---|---|---|
| Integridade dos JARs de entrada | SHA-256 antes/depois da movimentação | idênticos |
| Cópias de `mods/` idênticas a `originals/` | `cmp` byte a byte | idênticas |
| Refmap/configs de Mixin do NPCDBC preservados | comparação de entradas | presentes |
| Nenhuma chave `jrmcTpL` pré-existente nos três JARs | busca por string | confirmado ausente |
| Sítios de TP no DBC | scanner ASM | zero |

---

## 5. HUD: implementado, não visto

`JRMCoreH.curTP` continua `static int`, porque é lido por classes de **três JARs diferentes**
compiladas contra `curTP:I`; mudar o tipo causaria `NoSuchFieldError`. Em vez disso, os pontos de
desenho passaram a ler `JRMCoreH.curTPLong:J` — 35 sítios nas cinco telas.

O verificador confirma a forma (nenhum `curTP:I` seguido de `I2L` restou, existe leitura de
`curTPLong`), mas **não vê pixels**. O que falta olhar está listado em
`08-hud-e-validacao-visual.md` §6, incluindo o risco de o número de 25 caracteres vazar da caixa.

---

## 6. Teste negativo da guarda de delta em `handleData`

O patch de coleta troca o valor escrito (`ILOAD 22`, total) pelo ganho (`ILOAD 21`, delta). Isso só
é correto se 21 for de fato o delta. O patcher agora prova três factos antes de reescrever:

1. `ISTORE 21` é alimentado por `Integer.parseInt(...)` — 21 é o valor vindo do pacote;
2. existe `ILOAD base; ILOAD 21; IADD; ISTORE 22` com `base != 21`, e a base é gravada a partir de
   `getInteger("jrmcTpint")` — 22 é `saldo + delta`;
3. o delta é gravado antes do total, e entre o total e a escrita só `IADD` ou `getMaxTP()`
   alimentam o local 22 — o slot nunca é reutilizado para outro valor.

Teste executado: compilou-se uma cópia do patcher com a expectativa trocada para o local 23.

```text
[FAIL] JRMCorePacHanS.handleData: local 21 is not the parsed TP delta
[FAIL]   expected: ILOAD current; ILOAD 21; IADD; ISTORE 22, with 21 = Integer.parseInt(...)
[FAIL]   and 22 must stay a total until the write (only IADD or getMaxTP feed it)
[FAIL]   refusing to patch rather than guess which local holds the gain
[patcher] result: FAILED
GUARD_TEST_EXIT=1      (nenhum JAR de saída foi produzido)
```

Com a expectativa correta (21), o log normal é:

```text
[patcher] JRMCorePacHanS.handleData: local 21 confirmed as the delta, 22 as the new total
```

Cópia temporária do patcher removida após o teste.

### 6.0 Cobertura da guarda por teste unitário

`DeltaGuardTest` constrói o esqueleto do método peça por peça (`stashBalance`, `stashDeltaFromParse`,
`sum`, `cap`, `write`) e cada caso parte exactamente um dos factos:

| Teste | Facto que quebra |
|---|---|
| `acceptsCorrectShape` | nenhum — valida que a guarda aceita a forma real |
| `rejectsDeltaNotFromParse` | o delta é `iconst_5`, não `parseInt` |
| `rejectsSlotReuseBeforeWrite` | `istore 22` recebe `iconst_1` depois do tecto |
| `rejectsBaseNotFromTag` | a base é um literal, não `getInteger("jrmcTpint")` |
| `rejectsDeltaAddedToItself` | a soma é `21 + 21` |
| `rejectsDeltaStoredAfterTotal` | o delta é gravado depois do total |

Duas mutações executadas na guarda:

| Mutação | Resultado |
|---|---|
| `isAdditiveTotalOf` sempre devolve `true` | `PASSED: 23`, `FAILED: 5` — os cinco casos negativos falham |
| `isAdditiveTotalOf` sempre devolve `false` | `PASSED: 27`, `FAILED: 1` — o caso positivo falha |

Juntas, as duas mutações mostram que os seis casos cobrem os dois lados da guarda.

### 6.1 Mensagem de confirmação

A reescrita da mensagem exige exactamente dois sítios. Com a forma esperada:

```text
[patcher] patched JRMCorePacHanS.handleData: 2 confirmation message(s) print the 64-bit balance
[patcher] patched JRMCorePacHanS.handleData: 'gone wasted' claim suppressed (2 site(s))
  PASS handleData writes the gain through gainCompat (1 call(s))
  PASS handleData messages print the 64-bit balance (2 long render(s))
  PASS handleData no longer claims the excess is wasted (2 suppressed branch(es))
```

Bytecode final da mensagem de chat (deslocamentos no JAR reconstruído):

```text
1149: ldc " TP and now has"
1152: StringBuilder.append(String)
1155: aload 6
1157: invokestatic bigtp/core/TpAccess.read:(Lnet/minecraft/nbt/NBTTagCompound;)J
1160: StringBuilder.append:(J)Ljava/lang/StringBuilder;
```

Se o número de sítios for diferente de 2, o patch aborta em vez de corrigir metade da mensagem.

### 6.2 Cobertura por teste

`MessageRewriteTest` exercita a regra sobre uma fixture montada com ASM:

| Teste | O que falha se a regra quebrar |
|---|---|
| `rewritesBothMessages` | nenhum sítio reescrito, ou `append` ainda `(I)` |
| `leavesTheDeltaAsInt` | a reescrita a apanhar o local 21 |
| `stopsWhereTheTotalSlotIsReused` | a reescrita a invadir o bloco onde o 22 já é outro valor |
| `reportsTheSiteCount` | contagem errada devolvida ao chamador |
| `neutralisesTheWastedClaim` | o aviso de excedente continuar a ser impresso |

Teste de mutação executado: com `retargetTotalMessages` forçado a devolver 0 sem reescrever,
3 dos 4 casos falham (`PASSED: 25`, `FAILED: 3`, exit 1). O quarto (`leavesTheDeltaAsInt`) passa
corretamente, porque a mutação não toca no tratamento do delta.

O mesmo para a supressão do aviso: com `neutraliseWastedClaim` a devolver 0 sem tocar na lista,
`neutralisesTheWastedClaim` falha (`neutralised branches: expected 1 but was 0`).
