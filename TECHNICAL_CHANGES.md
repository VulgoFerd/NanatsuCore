# Mudanças técnicas — NanatsuCore / BigTP (rodada 2026-12-04)

Documento de registro do que mudou **nesta rodada**, com problema, causa raiz, arquivos, correção e
evidência. O que foi apenas analisado (e não alterado) está em `COMPATIBILITY_MATRIX.md` e
`REMAINING_RISKS.md`.

Nenhum JAR de produção foi substituído. Nenhum save original foi tocado. `originals/` continua
somente leitura (o build valida o SHA-256 dos três JARs de entrada antes de qualquer etapa).

---

## 1. Resumo

| # | Mudança | Tipo | Arquivos |
|---|---|---|---|
| C1 | Versionamento explícito do protocolo do pacote de estatísticas | correção (B2) | `src/main/java/bigtp/core/Protocol.java`, `ProtocolException.java`, `src/patcher/.../TpPatcher.java`, `TpVerifier.java` |
| C2 | Validação explícita do valor de TP enviado pelo cliente | correção (R2) | `src/main/java/bigtp/core/TpIngress.java`, `TpAccess.java` |
| C3 | Log de diagnóstico cria o diretório ausente | correção (R4) | `src/main/java/bigtp/core/BigTpLog.java` |
| C4 | 22 testes novos (protocolo, ingress, persistência, memória, log) | teste | `tests/java/bigtp/tests/*` |
| C5 | `-Xverify:all` na suíte + verificador cobre o cabeçalho | teste | `tools/build.sh`, `TpVerifier.java` |
| C6 | Validação do tamanho **total** do frame antes da primeira leitura (rodada 3) | correção (B5) | `src/main/java/bigtp/core/Protocol.java`, `TpPatcher.java`, `TpVerifier.java` |
| C7 | Trilha de auditoria para o ganho de TP aceito (rodada 3) | correção (R2) | `src/main/java/bigtp/core/TpAccess.java` |
| C8 | 4 testes novos (frame truncado, replay, escrita legada, log do ganho) | teste | `tests/java/bigtp/tests/*` |

Nenhuma refatoração cosmética. Nenhum sistema que já funcionava foi reescrito: o patch set existente
(64 bits no NBT, espelho int, `TpAccess`, HUD) permanece intacto e continua coberto pelos mesmos
testes.

---

## 2. C1 — Protocolo de rede sem versionamento (B2)

### Problema

`JRMCorePStats2.curTP` passou de `int` para `long` no fio. O pacote **não tinha nenhum campo de
identificação de versão**. Consequências medidas no código:

- servidor novo (8 bytes) + cliente antigo (lê 4 e continua): todos os campos seguintes lidos com
  deslocamento de 4 bytes, **sem erro**;
- cliente novo + servidor antigo: o cliente lê 8 bytes onde existem 4 e interpreta lixo;
- nenhuma forma de o código saber que o par estava incompatível.

### Causa raiz

`toBytes`/`fromBytes` escrevem e leem o payload direto, sem cabeçalho, e o formato mudou de largura
no mesmo protocolo lógico.

### Correção

Novo `bigtp.core.Protocol` (sem dependência de Minecraft/Netty/FML, testável offline):

```text
MAGIC            = 0x42545032  ("BTP2")
CURRENT_VERSION  = 2
MIN_SUPPORTED    = 2
MAX_SUPPORTED    = 2
HEADER_BYTES     = 8           (int magic + int version)
```

O patcher emite, no bytecode do pacote:

- `toBytes`: grava `magic` e `version` **antes** do primeiro campo (`writeInt` duas vezes);
- `fromBytes`: **antes de qualquer leitura de campo**, valida nesta ordem:
  1. `Protocol.checkMinimumSize(readableBytes())` — frame menor que 8 bytes é recusado com mensagem
     legível, em vez de `IndexOutOfBoundsException` do Netty;
  2. `Protocol.checkMagic(readInt())` — sem o magic, o pacote veio de um JRMCore stock/antigo;
  3. `Protocol.checkVersion(readInt())` — versão fora de `[2,2]` é recusada nomeando os números.

Qualquer falha lança `ProtocolException` (RuntimeException), grava uma linha `PROTO ...` no
`bigtp-debug.log` e **aborta antes de atribuir qualquer campo** — `curTPLong`, `curTP`, `curExp` e
`align` ficam intactos. A conexão cai com motivo legível em vez de ler dados deslocados.

`TpAccess` registra a versão uma vez na inicialização (`PROTOCOL protocol v2 (magic 0x42545032,
supported 2..2, header 8 bytes)`), então o log do servidor diz qual formato aquele build fala.

### Limite conhecido (não maquiado)

O **servidor não consegue identificar um cliente antigo** por este mecanismo: o pacote de
estatísticas é somente servidor → cliente, então não há pacote do cliente para validar antes do
envio. O que a correção garante:

- cliente novo + servidor antigo → recusa controlada com motivo (não há leitura deslocada);
- cliente novo + servidor novo → OK;
- **cliente antigo + servidor novo → o servidor não detecta**; o cliente antigo lê o magic como se
  fosse `curTP` e mostra valor errado. O playerdata do servidor **não** é afetado (o servidor nunca
  lê TP do cliente nesse pacote), mas a HUD do cliente antigo fica errada.

Por isso a regra de distribuição continua sendo: **cliente e servidor com o mesmo
`JRMCore-*-bigtp-rebuild.jar`**, versão de protocolo 2. Ver `INSTALLATION_AND_ROLLBACK.md` §2 e
`REMAINING_RISKS.md` R15.

### Evidência

- Bytecode gerado (JAR de `dist/`):

```text
toBytes:   ldc 1112821810 (0x42545032) / writeInt ; ldc 2 / writeInt ; ... ; writeLong(curTPLong)
fromBytes: readableBytes ; Protocol.checkMinimumSize ; readInt ; Protocol.checkMagic ;
           readInt ; Protocol.checkVersion ; ... ; readLong ; putfield curTPLong
```

- Verificador: 3 checagens novas por JAR (`toBytes` magic, `toBytes` version, `fromBytes` valida
  antes do `readLong`) — PASS.
- 8 testes offline de negociação (aceita v2, recusa truncado, recusa stock, recusa v1, recusa v3,
  recusa versão absurda, descreve o layout, registra a recusa no log) — PASS.
- `-Xverify:all` carregando `JinRyuu.JRMCore.p.JRMCorePStats2` e `$Handler` do JAR patchado contra
  `forge-1.7.10-10.13.4.1614-universal.jar` + `minecraft_server.1.7.10.jar` — VERIFIED.

---

## 3. C2 — Valor de TP vindo do cliente (R2)

### Problema

`JRMCorePacHanS.handleData` recebe um valor de TP do cliente, faz `Integer.parseInt`, soma ao saldo e
grava. O teto por evento (`getMaxTP()` = 2e9) vem do mod original. Não havia validação explícita nem
registro de valores absurdos.

### Causa raiz

A recompensa nasce no cliente por decisão do design original do JRMCore. O servidor é autoridade do
**saldo**, mas não recalcula a **recompensa**.

### Correção

Novo `bigtp.core.TpIngress`, chamado por `TpAccess.gainCompat` (único caminho cujo valor vem do
cliente):

- valor `<= 0` (zero, negativo, `Integer.MIN_VALUE`, `Long.MIN_VALUE`) → **recusado**, saldo não
  muda;
- valor acima de `TpStore.MAX_GAIN_PER_EVENT` (2.000.000.000, o teto original de `getMaxTP()` por
  evento) → **limitado** ao teto, como no original;
- opcional `-Dbigtp.maxgain=<n>` para baixar o teto administrativamente (nunca acima de 2e9);
- toda recusa/limite gera linha `INGRESS ...` no log e incrementa contadores
  (`TpAccess.rejectedIngress()`, `cappedIngress()`).

Não houve mudança de comportamento funcional: `TpStore.gain` já ignorava `<= 0` e já limitava por
evento. A diferença é que agora a validação é **explícita, centralizada, registrada** e testada.

### O que continua limitado pela arquitetura original

Um cliente modificado ainda pode **repetir** um pacote válido (recompensa de até 2e9 por evento). O
servidor não tem como recalcular a recompensa porque a regra está no cliente. Fechar isso exigiria
reescrever o caminho de recompensa do JRMCore — mudança de sistema que já funciona, fora do escopo
desta rodada. Registrado em `REMAINING_RISKS.md` R2 (agora com a mitigação explícita).

### Evidência

- 7 testes: recusa de não-positivos, clamp do teto, aceitação de valores legítimos, contadores,
  pacote inválido não aumenta o saldo, pacotes repetidos somam um evento cada, outras chaves
  encaminhadas intactas — PASS.
- Verificador: checagem estática "nenhuma escrita de TP fora de `handleData` é alimentada por
  `Integer.parseInt`" — 0 sítios.

---

## 4. C3 — Log de diagnóstico com diretório ausente

`BigTpLog.append` agora cria o diretório pai antes de escrever. Antes, um caminho com diretório
inexistente fazia a escrita falhar silenciosamente (comportamento correto quanto a não derrubar o
servidor, mas sem diagnóstico algum). Falha de criação continua sendo engolida como qualquer outra
`IOException`. Teste novo cobre o caso.

---

## 5. C4 — Testes novos

22 casos, 74 no total (era 52). Detalhe e resultados em `TEST_RESULTS.md`.

---

## 6. Arquivos modificados / criados

| Arquivo | Ação |
|---|---|
| `BIGTP_REBUILD/src/main/java/bigtp/core/Protocol.java` | criado |
| `BIGTP_REBUILD/src/main/java/bigtp/core/ProtocolException.java` | criado |
| `BIGTP_REBUILD/src/main/java/bigtp/core/TpIngress.java` | criado |
| `BIGTP_REBUILD/src/main/java/bigtp/core/TpAccess.java` | `gainCompat` valida via `TpIngress`; log da versão de protocolo; contadores |
| `BIGTP_REBUILD/src/main/java/bigtp/core/BigTpLog.java` | cria diretório pai |
| `BIGTP_REBUILD/src/patcher/java/bigtp/patcher/TpPatcher.java` | cabeçalho em `toBytes`/`fromBytes`; `TP_METHODS` visível ao verificador |
| `BIGTP_REBUILD/src/patcher/java/bigtp/patcher/TpVerifier.java` | 4 checagens novas |
| `BIGTP_REBUILD/tests/java/bigtp/tests/ProtocolTests.java` | criado |
| `BIGTP_REBUILD/tests/java/bigtp/tests/TpIngressTests.java` | criado |
| `BIGTP_REBUILD/tests/java/bigtp/tests/DisabledLogTest.java` | criado |
| `BIGTP_REBUILD/tests/java/bigtp/tests/{TestRunner,Assert,TpStoreTests,TpAccessTests,BigTpLogTests}.java` | casos novos |
| `BIGTP_REBUILD/tools/build.sh` | `-Xverify:all`; JVM do log desativado |
| `BIGTP_REBUILD/knowledge/10-protocolo-e-validacao.md` | criado |

Nada em `originals/`, `mods/` ou nos saves foi alterado.

---

## 7. Rodada 3 — homologação (2026-12-04)

### 7.1 C6 — Frame truncado depois do cabeçalho

**Problema.** `fromBytes` validava `readableBytes() >= 8` e o magic/versão. Um frame com 8 bytes
válidos e o resto cortado passava em todas as checagens e morria em `readLong` com
`IndexOutOfBoundsException` do Netty — sem dizer qual lado estava errado, e potencialmente com
campos já parcialmente atribuídos em outros layouts.

**Causa raiz.** O tamanho do corpo não é fixo no código: `8 (header) + 13 (long+int+byte) + 4 ×
PlyrAttrbts.length`. A checagem emitida só conhecia o cabeçalho.

**Correção.** `Protocol.checkFrameSize(int readableBytes, int[] attrs)` (e a sobrecarga com `int`)
calcula o tamanho esperado e recusa antes de qualquer leitura, nomeando os dois tamanhos e o número
de atributos. O patcher emite

```text
ALOAD 1 ; ByteBuf.readableBytes()I
ALOAD 0 ; GETFIELD JRMCorePStats2.PlyrAttrbts [I
INVOKESTATIC bigtp/core/Protocol.checkFrameSize (I[I)V
```

A sobrecarga que recebe o array trata `null` como zero atributos, então a nova checagem não pode
trocar um `IndexOutOfBoundsException` por um `NullPointerException`.

**Evidência.** `javap` do JAR de `dist/`: a chamada aparece **antes** de `readInt`/`checkMagic`, e a
checagem `PStats2.fromBytes validates the full frame size (header + body)` do verificador passa.
Teste `protocol: a frame ending inside the payload is refused` (tamanho exato aceito, um byte abaixo
recusado, header-only recusado, array nulo aceito).

### 7.2 C7 — Ganho aceito sem rastro

**Problema.** `gainCompat` registrava `INGRESS NOT_POSITIVE`/`CAPPED`, mas um ganho aceito não
deixava linha nenhuma. Uma repetição de solicitação legítima (mesmo delta, mesma conta) não podia ser
vista no log.

**Correção.** Uma linha `INGRESS ACCEPT delta=<aplicado> balance=<novo>` por ganho aceito. O caminho
é raro (uma compra/recompensa por evento), então o volume é irrelevante; recusas continuam no mesmo
formato de antes.

**Limite.** Isso é **observabilidade**, não bloqueio: um cliente modificado ainda pode repetir uma
solicitação válida, e a defesa real é o contador de usos do servidor + a validação remota do
`handleData` (ver §7.3).

### 7.3 Correção de premissa sobre a origem do valor de TP (fase 2)

A rodada 2 registrou que "a recompensa nasce no cliente". O bytecode original de
`JRMCorePacHanS.handleData` mostra o contrário:

```text
587  getstatic JRMCoreConfig.ssc        // tabela de recompensas do servidor
610  ssc.split(";")
786  parseInt(local16[id])             // contador de usos, do servidor
796  local10 - local17 ; iflt aborta    // saldo de compras, do servidor
881  getUrlContents(ssurl …)            // validação remota
948  getInteger("jrmcTpint")             // saldo atual
957  parseInt(local15[id].substring(2)) // VALOR, do servidor
993  setInteger("jrmcTpint", 22)         // hoje: gainCompat
```

O cliente envia só o código de compra e o tipo. Portanto `TpIngress` valida um valor que **já** é
server-side; ele continua útil como defesa em profundidade (config errada, valor absurdo, delta
negativo), mas não é a barreira principal. O que segue aberto é a **repetição da solicitação**, e ela
é barrada pelo contador do servidor e pela resposta "has used up" — não por cooldown do BigTP.

### 7.4 C8 — Testes novos

4 casos: frame truncado após o cabeçalho, replay por evento, escrita legada saturada como no-op, log
do ganho aceito. Total 78.

### 7.5 Arquivos alterados nesta rodada

| Arquivo | Ação |
|---|---|
| `BIGTP_REBUILD/src/main/java/bigtp/core/Protocol.java` | `FIXED_BODY_BYTES`, `frameBytes`, `checkFrameSize` |
| `BIGTP_REBUILD/src/main/java/bigtp/core/TpAccess.java` | linha `INGRESS ACCEPT` |
| `BIGTP_REBUILD/src/patcher/java/bigtp/patcher/TpPatcher.java` | emite `checkFrameSize` |
| `BIGTP_REBUILD/src/patcher/java/bigtp/patcher/TpVerifier.java` | checagem do tamanho total |
| `BIGTP_REBUILD/tests/java/bigtp/tests/{ProtocolTests,TpIngressTests,TestRunner}.java` | 4 casos |
| `HOMOLOGATION_SINGLE_PLAYER.md` | criado (roteiro de 1 jogador, nada executado em jogo) |

Nada em `originals/`, `mods/`, `dist/` além do rebuild, ou nos saves foi alterado.

---

## 8. Rodada 4 — economia dos atributos, round real e custo exibido (2026-12-05)

### 8.1 C9 — `AttributeCost` não preservava a fórmula do JRMCore (crítico)

**Problema.** `AttributeCost.total` fazia `perPoint * quantidadeDeAtributosPositivos`, o que não tem
relação com a economia original: o custo de subir 1.000 pontos era tratado como "1000 × número de
atributos > 0". O custo exibido e o custo descontado divergiam do jogo original.

**Fórmula original (extraída do bytecode de `JRMCoreH` 1.3.51).**

```text
attributeCostAboveLimit(attrs):            // soma float, índice 0..5
    sum = 0
    for i in 0..5:
        if AttributeUpgradeCost_AttributeMulti[i] > 0:
            sum += attrs[i] * AttributeUpgradeCost_AttributeMulti[i]
            if sum >= getMaxTP() or sum <= 0: return getMaxTP()
    return (int) sum

attrCst(int[] attrs, int mode):            // ponto de entrada do GUI e do handleUpgrade
    return attrCst(attributeCostAboveLimit(attrs), mode)

attrCst(int value, int mode):
    if value >= getMaxTP() or value <= 0: return mode != 0 ? 0 : getMaxTP()
    total = 0; mult = attributeMultiplier(mode)      // 1, 10, 100, 1000
    for i in 0..mult-1:
        step = attrCst(value); value++
        if step == 0: return 0
        total += step
    return (total <= 0 || total > getMaxTP()) ? 0 : total

attrCst(int value):                        // custo de UM ponto
    if value >= checkLimit() * 6: return 0
    a = (int)(value * JRMCoreConfig.atcm)
    b = max(0, AttributeUpgradeCost_StartMinus - value)
    c = clamp(a - b, AttributeUpgradeCost_Min, getMaxTP())
```

**Correção.** `AttributeCost` reproduz a fórmula acima. O valor por ponto continua vindo do método
original (`JRMCoreH.attrCst(int)`), e a configuração (`getMaxTP`, `attributeMultiplier`,
`attributeCostAboveLimit`) é lida da classe original em runtime. A única diferença é a soma: feita
em `long` e sem o corte `total > getMaxTP() → 0`, que era a consequência do `int` de 32 bits e é
exatamente o que impedia o botão ×1000 de funcionar.

**Evidência.** 4 testes comparativos (`AttributeCostTests`) contra uma transcrição literal do
bytecode, com a configuração real do servidor de homologação (`Attribute Maximum` 30000,
`Attribute Multi` 0,75, `Minimum` 16, `Start Minus` 140, `atcm` 0,5), modos 0–4 e valores até o
teto de atributo: resultados idênticos dentro do intervalo `int`; acima do teto antigo, a soma exata.

### 8.2 C10 — `JRMCoreH.round` agora é corrigido no bytecode distribuído

**Causa raiz (confirmada no JAR original, não em stub).** `StatSheetGui.func_73876_c` calcula
`Math.max(attr, attrs[2]) / attrs[2]`; com `attrs[2] == 0` o resultado é `Infinity`/`NaN`. O corpo
original de `round(double,int,int)` é `new BigDecimal(Double.toString(v)).setScale(s,i).doubleValue()`
e `new BigDecimal(String)` recusa `"Infinity"`/`"NaN"` → `NumberFormatException`. O crash de
2026-12-04 tem exatamente essa pilha. (A hipótese antiga de "notação científica a partir de 1e7"
estava errada: `BigDecimal(String)` aceita `1.0E7`.)

**Correção.** `TpPatcher.patchRoundMethods` substitui o corpo de `round(DII)D` e `round(FII)F` por uma
chamada a `bigtp.core.SafeRound`, que devolve o valor intacto para não finitos e usa exatamente o
mesmo `BigDecimal(Double.toString(v)).setScale(s,m)` para todo valor finito. As sobrecargas de 2
argumentos só delegam e herdam a correção.

**Evidência no JAR final.**

```text
public static double round(double, int, int);
   0: dload_0
   1: iload_2
   2: iload_3
   3: invokestatic  bigtp/core/SafeRound.round:(DII)D
   6: dreturn
```

`TpVerifier` (51 checagens no JRMCore) confirma que os dois métodos chamam `SafeRound`, que não
sobrou `BigDecimal.<init>(String)`/`Double.toString` neles e que `SafeRound.class` está no JAR.
`RoundBytecodeTest` extrai o método **do JAR gerado**, carrega num classloader isolado e verifica
`+Inf → +Inf`, `NaN → NaN`, `1234.567 → 1234.57`, `1.0E7 → 1.0E7`, `4294970330 → 4294970330`; no JAR
original o mesmo método lança `NumberFormatException` para `+Inf`.

### 8.3 C11 — custo exibido em 64 bits

Havia **dois formatos** de impressão do custo no bytecode, e ambos aparecem para o jogador:

```text
A) attrCst:([II)I ; I2L ; numSep:(J)            (JRMCoreGuiScreen 33446, StatSheetGui 1008)
B) attrCst:([II)I ; StringBuilder.append:(I)    (JRMCoreGuiScreen 37914, 43612)
```

O primeiro já era convertido; o segundo **continuava mostrando o espelho saturado** quando o custo
passava de 2.147.483.647. Agora os dois viram `TpAccess.attrCstLong:([II)J`: no formato A o `I2L` é
removido, no formato B o descriptor do `append` vira `(J)`. O tipo na pilha é `long` antes e depois
da chamada de formatação, então nenhum frame muda.

Resultado no JAR final: `JRMCoreGuiScreen` tem 3 chamadas `attrCstLong` (33446, 37912, 43607) e
`StatSheetGui` tem 1 (1007); o verificador falha se sobrar qualquer sítio que imprima o custo via
`numSep`/`append(int)`. As chamadas `attrCst([II)I` que restam (2 em `JRMCoreGuiScreen`, 1 em
`StatSheetGui`) guardam o valor em `int` apenas para lógica (estado de botão e comparação de saldo) e
**não imprimem nada**.

**Cobrança (verificada no JAR final):** `handleUpgrade` tem uma única referência a custo e uma única
cobrança de TP:

```text
310: aload 6 (JGPlayerMP.getAttributes) ; 312: iload 16 (b/6)
314: invokestatic TpAccess.attrCstLong:([II)J
318: invokestatic TpAccess.affordUpgrade:(JL...;)Z
402: aload_2 ; 403: aload 6 ; 405: iload 16
407: invokestatic TpAccess.spendAttrUpgrade:(L...;[II)V
```

e, em `bigtp/core/TpAccess`, `attrCstLong` (tela/guarda) e `spendAttrUpgrade` (débito) chamam a
mesma `AttributeCost.total:([II)J` — um único ponto de cálculo. Não sobrou `attrCst([II)I` em
`JRMCorePacHanS`.

**Limite honesto (não é igualdade provada em jogo):** o custo sai da mesma função e do mesmo modo dos
dois lados — o clique envia `b = atributo + modo*6`, `handleUpgrade` calcula `mode = b / 6`, e a tela
formata com `attrCstLong(PlyrAttrbts, modo)`. O que **difere na origem** é o array: a tela usa o
`JRMCoreH.PlyrAttrbts` (espelho do cliente) e o servidor usa `JGPlayerMP.getAttributes()` lido do NBT.
Portanto os números coincidem enquanto o cliente estiver sincronizado; isso não foi verificado em
jogo. Registrado em `REMAINING_RISKS.md` R19.

### 8.4 C12 — teste de paridade GUI × cobrança (novo)

A paridade deixou de depender de olhar a tela. `GuiChargeParityTest` chama as duas entradas reais do
JAR — `TpAccess.attrCstLong` (o que a GUI formata) e `AttributeCost.total` (a primeira instrução de
`TpAccess.spendAttrUpgrade`, que é quem desconta) — com o mesmo array e o mesmo modo que o clique
envia, e aplica o resultado a um `TpStore` real:

```text
TpStore.write(tag, 5_000_000_000L);
TpStore.spend(tag, AttributeCost.total(attrs, modo));
assert mostrado == descontado;
assert TpStore.read(tag) == 5_000_000_000L - mostrado;
```

Casos: 4 conjuntos de atributos × modos 0–3 na config de homologação; modo desconhecido (9); e ×1000
acima de 2.147.483.647 com `Attribute Cost multiplier` = 1000,0 (máximo documentado) — custo
**135.499.500.000**, com o espelho `int` saturando em 2.147.483.647, que é exatamente o que a build
antiga imprimia. Com a config de homologação ×1000 chega a ~67,7 milhões, então o caso acima do teto
precisa de uma configuração extrema e legal do mod; não é um número inventado.

Para rodar sem Minecraft, `AttributeCost` ganhou `setConfig`/`config` (o runtime usa os valores do
JRMCore; o setter nunca é chamado em produção) e o verificador ganhou 2 checagens de que
`attrCstLong` e `spendAttrUpgrade` chamam `AttributeCost.total`.

### 8.5 Arquivos alterados

| Arquivo | Ação |
|---|---|
| `src/main/java/bigtp/core/AttributeCost.java` | reescrito com a fórmula original e soma 64 bits |
| `src/main/java/bigtp/core/SafeRound.java` | criado |
| `src/patcher/java/bigtp/patcher/TpPatcher.java` | `patchRoundMethods`, `retargetCostReads` |
| `src/patcher/java/bigtp/patcher/TpVerifier.java` | 4 checagens de `round` + 1 por classe de HUD (custo em `long`) + 2 de paridade de preço |
| `src/stubs/java/JinRyuu/JRMCore/JRMCoreH.java` | `round` deixou de fingir a correção; `checkLimit` |
| `tests/java/bigtp/tests/AttributeCostTests.java` | criado (4 casos) |
| `tests/java/bigtp/tests/GuiChargeParityTest.java` | criado (3 casos; GUI × cobrança em 64 bits) |
| `tests/java/bigtp/tests/RoundCrashFixTest.java` | reescrito (3 casos, sem stub) |
| `tests/java/bigtp/tests/RoundBytecodeTest.java` | criado (JAR real) |
| `tests/java/bigtp/tests/TestRunner.java` | casos novos |
| `tools/build.sh` | etapa 8/8 roda `RoundBytecodeTest` no JAR em staging |
