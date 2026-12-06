> **HISTÓRICO — SUPERADO PELA HOMOLOGAÇÃO FINAL DE 06/12/2026.** Este relatório corresponde a uma
> build intermediária (hashes antigos de JRMCore/NPCDBC). A referência atual é
> `FINAL_HOMOLOGATION_REPORT.md` e `FINAL_FREEZE_REPORT.md`. Hashes finais dos JARs:
> JRMCore `cb182310…d48d5e3` (2.583.343 B), NPCDBC `bb7f4380…c0e31db` (5.160.642 B),
> DragonBlockC `3fdbf8c5…09c54e` (15.177.093 B).

# NanatsuCore — Relatório final de correção e homologação

**Data:** 2026-12-05
**Base:** `origin/master` em `1b490b0` (rodada 3) + esta rodada
**Build:** `BIGTP_REBUILD/tools/build.sh` → `EXIT=0`
**Natureza das provas:** bytecode dos JARs gerados, suíte offline com `-Xverify:all`, verificador
estrutural, migração em cópia de playerdata. **Sem sessão in-game nesta rodada.**

---

## A. Alterações realizadas

| Arquivo | Classe / método | Problema corrigido | Justificativa |
|---|---|---|---|
| `src/main/java/bigtp/core/AttributeCost.java` | `AttributeCost.total` | Custo de atributo usava `perPoint × atributos positivos`, sem relação com a economia do JRMCore | Reconstrói `attributeCostAboveLimit` + `attrCst(int,int)` + `attrCst(int)` do bytecode original e soma em `long` |
| `src/main/java/bigtp/core/SafeRound.java` (novo) | `round(double,int,int)`, `round(float,int,int)` | `BigDecimal(Double.toString(v))` lança `NumberFormatException` para `Infinity`/`NaN` | Mesmo caminho do original para valores finitos; devolve intacto o que não tem representação arredondável |
| `src/patcher/java/bigtp/patcher/TpPatcher.java` | `patchRoundMethods`, `retargetCostReads` | O "fix" anterior existia só no stub/teste; nada mudava no JAR; e 2 sítios de custo impresso ainda usavam `append(int)` | Reescreve o corpo real de `JRMCoreH.round(DII)D`/`(FII)F` e converte os 4 sítios de impressão de custo (`numSep` e `append`) para `attrCstLong` |
| `src/patcher/java/bigtp/patcher/TpVerifier.java` | 4 checagens novas | Verificador não olhava `round` | Falha o build se o patch não estiver no bytecode |
| `src/stubs/java/JinRyuu/JRMCore/JRMCoreH.java` | `round`, `checkLimit` | Stub simulava uma correção que não existia no produto | Deixa de fingir; testes passaram a rodar sobre o JAR real |
| `tests/java/bigtp/tests/{AttributeCostTests,GuiChargeParityTest,RoundBytecodeTest}.java` | — | Cobertura | Testes comparativos, paridade GUI×cobrança e execução do bytecode distribuído |
| `tests/java/bigtp/tests/RoundCrashFixTest.java`, `TestRunner.java`, `tools/build.sh` | — | — | Casos novos; etapa 8/8 roda o probe no JAR em staging |

Nenhum sistema já validado foi reescrito: persistência 64 bits, espelho `int`, protocolo BTP2 v2,
comando `/jrmctp`, migração e HUD permanecem como estavam.

## B. Economia dos atributos

**Fórmula original (de `javap -p -c` de `JRMCore-v1.3.51-original.jar`):**

```text
base = attributeCostAboveLimit(attrs)   // Σ attrs[i]*AttributeMulti[i] (float), satura em getMaxTP
if (base >= getMaxTP || base <= 0) return mode != 0 ? 0 : getMaxTP;
mult = attributeMultiplier(mode)        // 1 / 10 / 100 / 1000
total = Σ_{k<mult} attrCst(base+k)      // acumulado em int no original
if (attrCst(...) == 0) return 0;        // teto de atributo
return (total <= 0 || total > getMaxTP) ? 0 : total;

attrCst(v) = clamp((int)(v*atcm) - max(0, StartMinus - v), Min, getMaxTP),
             ou 0 quando v >= checkLimit()*6
```

**Fórmula implementada:** idêntica, com `total` em `long` e sem o corte `total > getMaxTP → 0`
(esse corte é consequência do saldo de 32 bits e é o motivo de o ×1000 nunca funcionar).

**Comparação:** 11 conjuntos de atributos × modos 0–4 com a configuração real do servidor de
homologação (`Attribute Maximum` 30000, `Attribute Multi` 0,75, `Minimum` 16, `Start Minus` 140,
`atcm` 0,5). Dentro do intervalo `int` os valores são **iguais** ao original; acima de 2.147.483.647 o
resultado é a soma exata (ex.: 1000 pontos a partir de 135000 = 677.495.000 na config padrão; com
`atcm` alto, valores acima de 2e9 retornam exatos em vez de 0).

**Testes:** 4 casos em `AttributeCostTests` — **APROVADO**.

**Custo exibido × custo descontado (verificação pedida, no bytecode):**

| Etapa | Bytecode |
|---|---|
| Tela calcula o custo | `JRMCoreH.PlyrAttrbts` + `mcu` (JRMCoreGuiScreen) / `upgradeCounter` (StatSheetGui) → `TpAccess.attrCstLong:([II)J` → `numSep` / `append(J)` |
| Clique envia o modo | `Upg((byte)(atributo + modo*6))` — `JRMCoreGuiScreen:9799`, `StatSheetGui:156` |
| Servidor deriva o modo | `bipush 6; idiv; istore 16` — `handleUpgrade:305-308` |
| Servidor calcula o custo | `310: aload 6` (attrs) `312: iload 16` (modo) `314: invokestatic TpAccess.attrCstLong:([II)J` |
| Servidor autoriza | `317: aload_2` (player) `318: affordUpgrade:(JL...;)Z` |
| Servidor cobra | `402: aload_2` `403: aload 6` `405: iload 16` `407: invokestatic TpAccess.spendAttrUpgrade:(L...;[II)V` |

Bytecode de `TpAccess` no JAR final (o mesmo ponto de cálculo nos dois lados):

```text
attrCstLong(int[], int):            invokestatic  AttributeCost.total:([II)J
spendAttrUpgrade(EntityPlayer,[I,I): invokestatic AttributeCost.total:([II)J
```

`handleUpgrade` tem **uma** referência a custo (`attrCstLong` em 314) e **uma** cobrança (407); não
sobrou `attrCst([II)I` nessa classe. Logo a cobrança usa a mesma função de 64 bits da tela, com o
mesmo modo e a mesma fórmula. O que **não** é o mesmo é o array de entrada: a tela usa
`JRMCoreH.PlyrAttrbts` (espelho do cliente), o servidor usa `JGPlayerMP.getAttributes()` (NBT).
Para o mesmo array os dois números são idênticos por construção (uma única implementação, provada em
`AttributeCostTests`); em jogo a igualdade depende da sincronização, não verificada
(`REMAINING_RISKS.md` R19).

**Teste de paridade (novo).** `GuiChargeParityTest` chama as duas entradas reais —
`TpAccess.attrCstLong` (tela) e `AttributeCost.total` (o que `spendAttrUpgrade` desconta) — com o mesmo
array e modo, debita num `TpStore` real e compara:

| Cenário | Resultado |
|---|---|
| 4 conjuntos × modos 0–3, saldo 5e9, config de homologação | mostrado == descontado, saldo exato |
| ×1000 acima de 2.147.483.647 (`Attribute Cost multiplier` = 1000,0, máximo documentado) | mostrado = descontado = 135.499.500.000; espelho `int` satura em 2.147.483.647 |
| modo desconhecido (9) | multiplicador padrão 1 nos dois lados |

Com a config de homologação ×1000 chega a ~67,7 milhões; acima do teto `int` só com uma configuração
extrema e legal do mod, que é a usada no teste.

## C. JRMCoreH.round()

- **Situação original:** `new BigDecimal(Double.toString(v)).setScale(s,m).doubleValue()`.
- **Causa raiz do crash:** `StatSheetGui.func_73876_c` faz `Math.max(attr, attrs[2]) / attrs[2]`; com
  `attrs[2] == 0` o argumento é `Infinity`/`NaN`, e `BigDecimal(String)` recusa essas strings. A
  hipótese registrada antes ("notação científica a partir de 1e7") estava **errada**: `BigDecimal`
  aceita `1.0E7`.
- **Alteração:** `round(DII)D` e `round(FII)F` reescritos para `bigtp.core.SafeRound`; sobrecargas de
  2 argumentos herdam (só delegam). Valores finitos: mesmo `BigDecimal` sobre a mesma string →
  resultado bit a bit igual.
- **Bytecode final (extraído de `dist/JRMCore-v1.3.51-bigtp-rebuild.jar`):**

```text
public static double round(double, int, int);
   0: dload_0 ; 1: iload_2 ; 2: iload_3
   3: invokestatic bigtp/core/SafeRound.round:(DII)D
   6: dreturn
```

- **Testes:** `RoundBytecodeTest` roda o método **do JAR gerado** em classloader isolado:
  `+Inf→+Inf`, `NaN→NaN`, `1234.567→1234.57`, `1.0E7→1.0E7`, `4294970330→4294970330`; e confirma que
  o JAR **original** lança `NumberFormatException` para `+Inf`. **APROVADO**.

## D. Compatibilidade

| Componente | Estado | Base |
|---|---|---|
| Dragon Block C 1.4.85 | **Comprovado (offline)** | 0 referências a chave de TP; só a leitura de exibição muda; verificador 10/10 |
| JRMCore 1.3.51 | **Comprovado (offline)** | 7 classes com a chave, todas no patch set; verificador 51/51; bytecode de `round`, dos 4 sítios de custo e das 2 entradas de preço inspecionado |
| NPCDBC 1.2.1-hotfix1 | **Comprovado com ressalva** | escrita redirecionada para o shim; `DBCData.TP` continua `int` (espelho saturado) |
| Ars Magica 2 | **Comprovado em runtime** | mesmo JAR (SHA `be425660…`) nos dois lados, mesmo coremod `AM2PreloaderContainer` → `BytecodeTransformers`; servidor dedicado transforma `S1DPacketEntityEffect` (log 01:37:25) e o cliente também (02:41:39), com jogador conectado e efeito aplicado por RCON |
| CustomNPCs 1.11.1 | Parcial | `setTP` de script inerte (documentado) |

## E. Segurança do protocolo BTP2

- **Validação:** magic `0x42545032` + versão `2`; `checkFrameSize` valida o frame completo antes da
  primeira leitura; `ProtocolException` aborta sem atribuir campos.
- **Valores inválidos:** `TpIngress` recusa `<= 0` e limita a 2e9 por evento (`getMaxTP`); toda
  recusa/limite é logada.
- **Replay:** **não há proteção contra replay, e o limite por evento não é uma.** O pacote de
  estatísticas é servidor→cliente, então não existe replay perigoso nele. O único caminho com ganho
  aditivo explícito (`TpAccess.gainCompat`, uma única chamada em `handleData:1000`) é `handleData`
  (tipo 80); os outros métodos (`handleChar`, `handleQuad`, `handleStats3`, `handleUpgrade`) usam
  `setCompat`, cujo valor é calculado no servidor: o valor nasce de `JRMCoreConfig.ssc`
  (servidor) e a autorização de uso vem da contagem devolvida pelo serviço HTTP configurado em
  `ssurl`/`ssc` (`getUrlContents` em `handleData:509`, guarda `local10 - local17 < 0` em
  `handleData:796`). Com `ssc`/`ssurl` vazios o caminho é inerte. Um cliente modificado que repita a
  solicitação consome uma nova autorização no serviço remoto; cada aceite é limitado a 2e9 e deixa
  linha `INGRESS ACCEPT delta=… balance=…`.
- **Limite conhecido:** a contagem de usos é decidida fora do mod; sem o serviço HTTP não há defesa
  local contra repetição, e proteger isso exigiria reescrever o sistema de recompensa do JRMCore
  (fora do escopo). Registrado em `REMAINING_RISKS.md` R2.

## F. Testes

| Teste | Resultado |
|---|---|
| Suíte offline (88 casos distintos, `-Xverify:all`) + 1 caso isolado do log + 6 verificações do probe de `round` | **APROVADO** |
| Paridade GUI×cobrança, inclusive ×1000 > 2.147.483.647 | **APROVADO** |
| `AttributeCostTests` (4 casos comparativos) | **APROVADO** |
| `GuiChargeParityTest` (3 casos; GUI × débito, ×1000 > 2^31) | **APROVADO** |
| `RoundCrashFixTest` (3 casos de equivalência) | **APROVADO** |
| `RoundBytecodeTest` no JAR gerado (5 valores + 1 no original) | **APROVADO** |
| Verificador estrutural 51/11/11 | **APROVADO** |
| Migração em cópia (2 arquivos, `4294970330` preservado, origem intacta) | **APROVADO** |
| Build limpo + hashes | **APROVADO** |
| Abrir tela de status com TP > 2,1 bi sem crash | **NÃO EXECUTADO** (sem cliente) |
| Compra 1/10/100/1000 pela GUI e débito | **NÃO EXECUTADO** |
| Conferência visual da HUD | **APROVADO** (2026-12-06: saldo alto por extenso; espelho `jrmcTpint` continua INT) |
| Custo mostrado = custo descontado em jogo | **NÃO EXECUTADO** (no bytecode a fórmula e o modo são os mesmos; o array vem de lados diferentes) |
| Login/logout/reconexão/salvamento em jogo | **NÃO EXECUTADO** |
| Transformação AM2 no log do servidor | **APROVADO** (servidor + cliente, 2026-12-05) |
| Teste de carga multiplayer | **NÃO APLICÁVEL** (fora de escopo por instrução) |

## G. Arquivos finais

Gerados em `BIGTP_REBUILD/dist/`:

| Arquivo | Bytes | SHA-256 |
|---|---:|---|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | 2.582.928 | `ba14cbf6c0d80a3195bdce6b131fcc67d9e0eb5d1950884d79ae744faa336198` |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | 5.160.291 | `ad395c0429a244f810102bd5451014f512102a6b7a91ac6d963155fbf5156dff` |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | 15.177.093 | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` |

JRMCore e NPCDBC carregam as mesmas 20 classes `bigtp/core/*` (protocolo 2); Dragon Block C não
referencia o runtime (só a leitura de exibição). Nenhum JAR de instância foi substituído.

## H. Veredito de produção

# ⚠️ APROVADO COM RESSALVAS

O que está comprovado: a fórmula de custo voltou a ser a do JRMCore (teste comparativo contra
transcrição do bytecode), o `round` distribuído é o corrigido (bytecode do JAR gerado + execução
real do método + o JAR original comprovadamente falhando), o custo exibido e o descontado usam a
mesma função, o mesmo modo e a mesma fórmula de 64 bits — e `GuiChargeParityTest` compara os dois
valores e o débito real, inclusive acima de 2,1 bilhões (a origem do array difere — ver R19) —, a
persistência/migração continua íntegra e o conjunto de JARs é consistente
e verificável.

O que impede o carimbo "APROVADO": **nada desta build rodou dentro do jogo**. Abrir a tela de status
com TP acima de 2,1 bi, comprar pontos pela GUI, reconectar e conferir o salvamento continuam sem
prova; a igualdade entre o custo mostrado e o cobrado depende da sincronização cliente/servidor e não
foi observada. A simetria do AM2 foi fechada em runtime em 2026-12-05 (servidor e cliente
transformam `S1DPacketEntityEffect` com o mesmo JAR, jogador conectado e efeito aplicado por RCON),
embora com o conjunto de 19 mods do par de homologação, não com o modpack completo. Não é
**REPROVADO**: não há defeito conhecido em aberto no que foi alterado.
