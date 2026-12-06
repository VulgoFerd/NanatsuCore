# Fechamento técnico final — NanatsuCore / BigTP

Data: 2026-12-06 · Repositório: `VulgoFerd/NanatsuCore` · Branch: `master`

Este documento complementa `FINAL_HOMOLOGATION_REPORT.md` e registra **somente o que foi
executado e medido** nesta rodada. Onde não houve execução, isso é dito explicitamente.

---

## 1. Commit analisado e arquivos alterados

- **Commit-base analisado:** `16ee67d` (`fix(bigtp): /jrmctp no longer reports success on
  over-spend; close homologation`). É o commit que gerou os três JARs em `BIGTP_REBUILD/dist/`.
- **Alterações desta rodada (não commitadas no momento da escrita deste documento):**
  - `BIGTP_REBUILD/src/patcher/java/bigtp/patcher/TpPatcher.java`
  - `BIGTP_REBUILD/src/patcher/java/bigtp/patcher/TpVerifier.java`
  - `BIGTP_REBUILD/tests/java/bigtp/tests/TestRunner.java`
  - `BIGTP_REBUILD/tests/java/bigtp/patcher/CommandGuardTest.java` (novo)
  - `FINAL_HOMOLOGATION_REPORT.md`
  - `FINAL_TECHNICAL_CLOSURE.md` (este arquivo)
- Nenhum outro arquivo de código foi alterado. Os JARs em `dist/` **não** foram substituídos:
  a build reproduziu exatamente os três hashes já homologados (ver §4).

---

## 2. O caso `/jrmctp -900000000000000000` — causa confirmada nos logs

O relato do responsável foi reproduzido a partir do log de diagnóstico do servidor de teste
(`AUDITORIA_DBC/BigTP_Test_Server/bigtp-debug.log`) e do log do servidor.

Sequência real da sessão:

| Hora | Comando | Resultado no log |
|---|---|---|
| 01:09:08 | `/jrmctp 9000000000000000000` | `TP adding 9000000000000000000 success` |
| 01:09:49 | `/jrmctp -9000000000000000000` | `TP take away 9000000000000000000 success`; saldo `9223372035916660257 → 223372034460164257` |
| 01:10:41 | `/jrmctp -90000000000000000000` (20 zeros) | `Couldn't process command` — `Long.parseLong` estourou |
| (tentativas com `-9e17`) | `/jrmctp -900000000000000000` | **sem linha de comando e sem `Stats2Compat`** — saldo `2,2337e17` < `9e17` |
| 01:10:37 | `/jrmctp -900000000000000` | `TP take away 900000000000000 success` |
| 01:10:45 | `/jrmctp -90000000000000000` | `TP take away 90000000000000000 success` |

Conclusão: **não houve perda de TP nem corrupção de saldo.**

1. O primeiro `-9000000000000000000` removeu exatamente `9e18` (Long), como esperado.
2. Depois disso o saldo era `2,2337e17`. Um novo `-9e17` é **maior que o saldo**, então o guard
   injetado no bytecode salta para o fim do método: não grava, não sincroniza e **não imprime
   mensagem**. Foi exatamente o “parou de aparecer no chat e de remover TP”.
3. Com menos zeros (`-9e16`, `-9e15`) o valor cabia no saldo e a remoção voltou a funcionar.
4. `-90000000000000000000` (20 zeros) não é um valor `long` válido; o `Long.parseLong` original
   lança `NumberFormatException`, o Minecraft registra `Couldn't process command` e nada muda.

Portanto o comportamento observado é o **guard de saldo insuficiente funcionando**, não um
defeito de aritmética. O defeito real é de **experiência**: a recusa é silenciosa. Isso já estava
registrado como risco residual em `FINAL_HOMOLOGATION_REPORT.md` §H.1 e permanece como melhoria
de UX pendente (mensagem “saldo insuficiente”), fora do escopo desta auditoria corretiva.

---

## 3. Auditoria do patcher do `/jrmctp` (`TpPatcher`)

### 3.1 Problemas encontrados no código anterior

No bloco de guarda de `patchCommand`:

- a busca do sítio de gasto (`takeMatch`) podia retornar `null`; nesse caso o `if` era pulado e o
  patcher **continuava**, gerando um JAR aparentemente válido **sem a proteção**;
- o rótulo de fim só era inserido se existisse um `RETURN`; se `lastRet` fosse `null`, o guard
  gerava `GOTO` para um rótulo nunca inserido (bytecode inválido latente);
- `LLOAD 6` era usado sem provar que o local 6 é o montante `long` parseado;
- a única validação era a troca da escrita por `spendTracked`; a presença do guard no bytecode
  final não era verificada.

### 3.2 Correções aplicadas

`TpPatcher.patchCommandWrites(MethodNode)` agora:

1. exige que o local 6 seja alimentado por `Long.parseLong` (`hasParsedLongAmount`);
2. exige o sítio exato `ALOAD 12 / LDC "jrmcTpint" / ILOAD 14 / setInt`; se não existir,
   **lança `IllegalStateException`** e o patch falha;
3. exige um `RETURN` para ancorar o rótulo de fim; sem ele, falha;
4. insere o guard `TpAccess.read(nbt) ; LLOAD 6 ; LCMP ; IFGE proceed ; GOTO end`;
5. troca o gasto por `spendTracked(nbt, LLOAD 6)` e o ganho por `gainTracked(nbt, LLOAD 6)`;
6. reexamina a lista final e falha se o guard não estiver presente (`hasTakeGuard`) ou se as
   escritas não receberem `LLOAD 6` (`tracksLongAmount`).

`TpVerifier` passou a checar no **JAR final**:

- guard presente (`read/LLOAD 6/LCMP/IFGE/GOTO→RETURN`);
- `spendTracked` e `gainTracked` chamados com `LLOAD 6`;
- montante vindo de `Long.parseLong` no local 6.

### 3.3 Prova no bytecode real

Desmontagem de `ComJrmctp.func_71515_b` no JAR homologado:

```
672: aload 12
674: invokestatic bigtp/core/TpAccess.read:(Lnet/minecraft/nbt/NBTTagCompound;)J
677: lload 6
679: lcmp
680: ifge 686
683: goto 915          // saldo insuficiente: fim do método
686: aload 12
688: lload 6
690: invokestatic bigtp/core/TpAccess.spendTracked:(...;J)V
...
915: (RETURN)
```

O método original grava `Long.parseLong(args[0])` em `lstore 6`; o guard e a escrita usam esse
mesmo slot. Não há uso do espelho `int` para decidir o gasto.

---

## 4. Testes e build executados

Comando: `bash BIGTP_REBUILD/tools/build.sh` (exit 0).

| Etapa | Resultado |
|---|---|
| Compilação Java 8 (stubs, runtime, patcher, testes, ferramentas) | OK |
| Suíte offline (`TestRunner`, `-Xverify:all`) | **94 PASS / 0 FAIL** |
| Novos testes do guard (bytecode real) | 5 PASS |
| Patcher nos três JARs | OK |
| `TpVerifier` JRMCore | **54 PASS / 0 FAIL** |
| `TpVerifier` npcdbc | **11 PASS / 0 FAIL** |
| `TpVerifier` DragonBlockC | **11 PASS / 0 FAIL** |
| `RoundBytecodeTest` | 6 PASS |

Novos testes em `CommandGuardTest`:

1. guard inserido no bytecode **real** de `ComJrmctp`;
2. patch recusado quando o sítio de gasto não existe;
3. patch recusado quando não há `RETURN`;
4. patch recusado quando o local 6 não vem de `Long.parseLong`;
5. gasto rastreado: saldo insuficiente não altera autoridade **nem espelho** e reporta 0;
   saldo suficiente debita o valor exato.

---

## 5. Proveniência e integridade dos JARs

A build usa timestamp fixo (`946684800000L`) e ordenação determinística, portanto é
reprodutível. Nesta rodada os três JARs foram regerados a partir de `originals/` e o resultado
foi **byte a byte idêntico** aos arquivos já commitados (`diff` dos `sha256sum`: IDENTICAL).

| Artefato | SHA-256 recalculado | Bytes | Commit que introduziu o artefato |
|---|---|---:|---|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | `db885a4091a01fa1ba4dcd06b8a5a4c607c7531954d834ec7799a9f84e184892` | 2.582.995 | `16ee67d` |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | `4f850a42bcb9305229c3d4329acecad0f12230dcb644151cab57df1540fcf9a2` | 5.160.331 | `16ee67d` |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` | 15.177.093 | `d2c3a23` (última mudança do arquivo; conteúdo reproduzido agora) |

Entradas: os hashes de `originals/` conferem com os baselines do `build.sh`
(`0614265D…`, `1711C81F…`, `BE8C849A…`). O patcher recusa qualquer entrada diferente.

**Limite da prova:** isso comprova que o artefato corresponde ao código-fonte atual e que o
processo é reproduzível. Não comprova a origem histórica dos JARs originais (ver
`BIGTP_REBUILD/MANIFEST.md` §1).

---

## 6. Integração AM2 e sincronização

Auditoria estática e registros anteriores (`FINAL_HOMOLOGATION_REPORT.md` §D) permanecem
válidos; nada foi alterado nesta rodada.

- Transformação de `S1DPacketEntityEffect` confirmada nos dois lados; efeitos aplicados por RCON
  sem erro de pacote.
- O caminho de sincronização de TP (`Stats2L`, `curTPLong`, protocolo com magic/versão) não foi
  tocado; `TpVerifier` continua aprovando cabeçalho, tamanho e leitura `long` em 11/11 checagens
  do npcdbc e 54/54 no JRMCore.
- **Não executado:** ver o efeito na tela e conjurar magia pela árvore do AM2.

---

## 7. Investigação de “perda” de TP sob lag

Mantida a conclusão anterior, sem reabrir a investigação:

- a diferença de `1.939.110 TP` é exatamente `270.110 + 647.000 + 1.022.000`, três compras de
  atributo modo 1000 registradas em `ATTR spend`;
- o experimento de lag (445 e 896 ticks pulados) não alterou o saldo;
- nenhuma lógica de gasto foi modificada.

Nesta rodada há evidência nova e independente de consistência: as compras manuais de
2026-12-06 (modos 0/1/2/3) debitam exatamente o custo calculado, em `long`:

```
01:14:20 ATTR spend mode=0 cost=55600     before=132472034460108649 after=132472034460053049
01:14:22 ATTR spend mode=1 cost=556025    before=132472034460053049 after=132472034459497024
01:14:24 ATTR spend mode=2 cost=5562850   before=132472034459497024 after=132472034453934174
01:14:26 ATTR spend mode=3 cost=55891000  before=132472034453934174 after=132472034398043174
```

Cada débito é seguido de `Stats2Compat` com o mesmo saldo e espelho saturado em `2147483647`.

---

## 8. Auditoria estática do modpack de 34 mods

Pasta: `nntdarkmp_testD/mods` — 33 JARs + `mods/1.7.10/CodeChickenLib-1.7.10-1.1.3.140.jar`
= **34 mods**. `check_mods_duplicados.sh` já reportou 16 pastas sem duplicata.

Varredura estática de referências:

- somente os três JARs revisados contêm classes `JinRyuu/JRMCore`, `kamkeel/npcdbc` ou
  `DragonBC`;
- nenhum dos outros 31 JARs referencia `JinRyuu/JRMCore/ComJrmctp` nem a chave `jrmcTpint`;
- portanto não há, estaticamente, um segundo consumidor do campo/TP além dos três mods.

Riscos conhecidos deste conjunto (já observados em execuções anteriores):

1. `npcdbc` + `unimixins-all-0.1.17`: `NPCDBCLateMixins` é rejeitado como
   `IMixinConfigPlugin`; os mixins ainda carregam via GTNHMixins, mas o filtro do plugin não roda.
2. `Ars Magica 2`: `AM2_at.cfg` ausente — o AccessTransformer não registra (não impede a
   transformação de rede).
3. `CustomNPCs` × AM2: disputa pelo id de encantamento 100; o CustomNPCs perde.
4. O cliente `nntdarkmp_testD` (34) não conecta ao servidor slim de homologação (10): o FML
   rejeita com “missing mods at SERVER”. É esperado; falta subir um servidor com os 34 JARs.

**Não declarado compatível:** o modpack completo **não foi executado** nesta rodada. A auditoria
acima é estática e não substitui o teste em runtime.

Observação de log (não conclusiva): durante a sessão manual apareceram gravações
`setCompat(jrmcTpint) newValue=2147483647 before=0` a cada ~1 s. O `before=0` prova que o
composto gravado **não** é o `pres` do jogador (cujo saldo era `1,3e17`); é consistente com uma
cópia própria do npcdbc/GUI sendo regravada. Não houve alteração do saldo autoritativo nos
`ATTR spend`/`Stats2Compat` do mesmo intervalo. Fica registrado como ponto a confirmar com a GUI
aberta, sem alteração de código por suspeita.

---

## 9. Pendências que dependem de validação manual

- HUD visual com saldo acima de 2^31 (o campo `curTPLong` é long; o espelho `jrmcTpint` satura).
- Compra de técnica pela árvore de técnicas.
- Efeito do AM2 visível na tela / magia conjurada.
- Modpack completo de 34 mods em servidor próprio.
- Mensagem de “saldo insuficiente” no `/jrmctp` (melhoria de UX; hoje a recusa é silenciosa).

O responsável já executou, nesta sessão, as compras de atributos 1/10/100/1000 e as compras de
skill/level-up; os débitos de atributo estão comprovados no log (§7). A conferência visual do HUD
e da técnica continua sendo manual.

---

## 10. Riscos ainda existentes

1. Recusa silenciosa do `/jrmctp` quando o valor excede o saldo (comportamento seguro, UX ruim).
2. `jrmcTpint` é `int` e satura em 2.147.483.647; telas que leiam só o espelho mostram o teto.
3. Modpack de 34 mods sem homologação em runtime.
4. Conflitos de mixin/encantamento do fixture (npcdbc/unimixins, CustomNPCs/AM2).
5. Procedência histórica dos JARs originais não comprovada (apenas integridade e reprodutibilidade).

---

## 11. Veredito

# APROVADO COM RESSALVAS

O núcleo de TP `long`, o guard do `/jrmctp`, a persistência, a sincronização e a integração AM2
estão estáveis, com build reprodutível e 94 testes offline + 76 checagens estruturais aprovadas.
O caso relatado do `/jrmctp` foi explicado por evidência de log e **não** é perda de TP. Não há
defeito confirmado em aberto nos três JARs.

Permanecem ressalvas explicitamente documentadas: validação visual manual (HUD/técnica/AM2),
modpack completo não executado e a recusa silenciosa do comando acima do saldo.
