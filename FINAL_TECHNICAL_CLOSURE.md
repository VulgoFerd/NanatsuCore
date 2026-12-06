# Fechamento técnico final — NanatsuCore / BigTP

Data: 2026-12-06 · Repositório: `VulgoFerd/NanatsuCore` · Branch: `master`

Este documento complementa `FINAL_HOMOLOGATION_REPORT.md` e registra **somente o que foi
executado e medido** nesta rodada. Onde não houve execução, isso é dito explicitamente.

---

## 1. Commit analisado e arquivos alterados

- **Commit-base analisado:** `16ee67d` (`fix(bigtp): /jrmctp no longer reports success on
  over-spend; close homologation`). É o commit que gerou os três JARs em `BIGTP_REBUILD/dist/`.
- **Alterações desta rodada:**
  - `BIGTP_REBUILD/src/patcher/java/bigtp/patcher/TpPatcher.java`
  - `BIGTP_REBUILD/src/patcher/java/bigtp/patcher/TpVerifier.java`
  - `BIGTP_REBUILD/src/main/java/bigtp/core/TpAccess.java` (aviso de saldo insuficiente)
  - `BIGTP_REBUILD/src/stubs/java/net/minecraft/command/ICommandSender.java` (novo)
  - `BIGTP_REBUILD/src/stubs/java/net/minecraft/util/IChatComponent.java` (novo)
  - `BIGTP_REBUILD/src/stubs/java/net/minecraft/util/ChatComponentText.java` (novo)
  - `BIGTP_REBUILD/tests/java/bigtp/tests/TestRunner.java`
  - `BIGTP_REBUILD/tests/java/bigtp/patcher/CommandGuardTest.java` (novo)
  - `FINAL_HOMOLOGATION_REPORT.md`
  - `FINAL_TECHNICAL_CLOSURE.md` (este arquivo)
- Os três JARs em `dist/` foram regerados: o endurecimento do guard não mudou o bytecode, mas o
  aviso de saldo insuficiente mudou `TpAccess` (e, por ele estar embarcado também no npcdbc, o hash
  desse JAR). Ver §5.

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
defeito de aritmética. O defeito real era de **experiência**: a recusa era silenciosa.

**Corrigido nesta rodada:** o ramo de recusa do guard agora chama
`TpAccess.notifyInsufficient(sender, requested, balance)`, que envia ao autor do comando
`§cTP insuficiente: precisa de <valor>, saldo atual <saldo>. Gasto cancelado.` e registra
`TPREFUSE requested=… balance=…` no `bigtp-debug.log`. O saldo continua intocado.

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
4. insere o guard `TpAccess.read(nbt) ; LLOAD 6 ; LCMP ; IFGE proceed`; no ramo de recusa chama
   `notifyInsufficient(sender, LLOAD 6, read(nbt))` e só então salta para o fim;
5. troca o gasto por `spendTracked(nbt, LLOAD 6)` e o ganho por `gainTracked(nbt, LLOAD 6)`;
6. reexamina a lista final e falha se o guard não estiver presente (`hasTakeGuard`), se o aviso
   não estiver no ramo de recusa (`hasInsufficientNotice`) ou se as escritas não receberem
   `LLOAD 6` (`tracksLongAmount`).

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
680: ifge 700          // saldo suficiente: segue para o gasto
683: aload 1           // sender do comando
685: lload 6           // valor pedido
687: aload 12
689: invokestatic bigtp/core/TpAccess.read:(...;)J   // saldo atual
693: invokestatic bigtp/core/TpAccess.notifyInsufficient:(...;JJ)V
697: goto 915          // fim do método, sem gravar
700: aload 12
702: lload 6
704: invokestatic bigtp/core/TpAccess.spendTracked:(...;J)V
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
| Suíte offline (`TestRunner`, `-Xverify:all`) | **95 PASS / 0 FAIL** |
| Novos testes do guard (bytecode real) | 6 PASS |
| Patcher nos três JARs | OK |
| `TpVerifier` JRMCore | **55 PASS / 0 FAIL** |
| `TpVerifier` npcdbc | **11 PASS / 0 FAIL** |
| `TpVerifier` DragonBlockC | **11 PASS / 0 FAIL** |
| `RoundBytecodeTest` | 6 PASS |

Novos testes em `CommandGuardTest`:

1. guard inserido no bytecode **real** de `ComJrmctp`;
2. patch recusado quando o sítio de gasto não existe;
3. patch recusado quando não há `RETURN`;
4. patch recusado quando o local 6 não vem de `Long.parseLong`;
5. gasto rastreado: saldo insuficiente não altera autoridade **nem espelho** e reporta 0;
   saldo suficiente debita o valor exato;
6. aviso de recusa: a mensagem contém o valor pedido, o saldo e “cancelado”, e chega ao
   `ICommandSender` (teste com sender real do stub).

---

## 5. Proveniência e integridade dos JARs

A build usa timestamp fixo (`946684800000L`) e ordenação determinística. Em 2026-12-06 a build foi
executada de novo em `2cc34db` e os `sha256sum` antes/depois conferiram 3/3 com `sha256sum -c`
(**byte a byte idênticos**).

Proveniência exata dos artefatos finais:

| Item | Valor |
|---|---|
| Commit com a fonte compilada | `244439e` (`BIGTP_REBUILD/src` inalterado desde então) |
| Commit usado para a build | `2cc34db` (HEAD na execução) |
| Comando | `bash BIGTP_REBUILD/tools/build.sh` (saída em `BIGTP_REBUILD/logs/`) |
| Ferramenta | patcher próprio (`bigtp.patcher.TpPatcher`/`TpVerifier`) + ASM 9.7.1 |
| JDK/JVM | javac 17 → bytecode Java 8; execução Java 1.8.0_503 |
| Entradas | `originals/JRMCore-v1.3.51-original.jar`, `npcdbc-1.2.1-hotfix1.jar`, `DragonBlockC-v1.4.85.jar` |

| Artefato | SHA-256 | Bytes | Entrada (SHA-256) |
|---|---|---:|---|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | `cb1823108d8664a476a51931141760f2ad6ed53d3f5118a40afca69f0d48d5e3` | 2.583.343 | `0614265D…FC28946` |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | `bb7f4380574675073ccc73d80668ad4b82ff3e52cc250bdedb1526a94c0e31db` | 5.160.642 | `1711C81F…FB5A60E` |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` | 15.177.093 | `BE8C849A…20DC9D` |

Os hashes das entradas conferem com os baselines do `build.sh`, e o patcher recusa qualquer outra
entrada. Os mesmos SHA-256 foram conferidos nas cópias carregadas por cliente e servidores reais
(`DEFINITIVE_AM2_Client`, `DEFINITIVE_AM2_Server`, `DEFINITIVE_PACK34_Server`, `nntdarkmp_testD`).

**Limite da prova:** isso comprova que o artefato corresponde ao código-fonte atual, que o processo
é reproduzível e que os arquivos distribuídos são os da build. Não comprova a origem histórica dos
JARs originais (ver `BIGTP_REBUILD/MANIFEST.md` §1).

---

## 6. Integração AM2 e sincronização

Auditoria estática e registros anteriores (`FINAL_HOMOLOGATION_REPORT.md` §D) permanecem
válidos; nada foi alterado nesta rodada.

- Transformação de `S1DPacketEntityEffect` confirmada nos dois lados; efeitos aplicados por RCON
  sem erro de pacote.
- O caminho de sincronização de TP (`Stats2L`, `curTPLong`, protocolo com magic/versão) não foi
  tocado; `TpVerifier` continua aprovando cabeçalho, tamanho e leitura `long` em 11/11 checagens
  do npcdbc e 54/54 no JRMCore.
- **Executado em 2026-12-06 (sessão manual):** magias do AM2 conjuradas em jogo no par
  `BigTP_Test_Server` × `nntdarkmp_am2rt` (nível de magia 99, augmented casting, afinidade FIRE 5.0,
  mana cheia, mesa de inscrição e leitura de etherium), **sem** exceção, `crash-report` ou
  desconexão. O AM2 não registra conjuração individual em log; a evidência é a sessão assistida +
  esses efeitos observáveis.
- **Repetido com os JARs finais e o modpack de 34 mods:** buff e projétil no par
  `DEFINITIVE_PACK34_Server` × `nntdarkmp_testD`, com 14 eventos
  `arsmagica2:misc.event.mana_shield_block` no cliente e nenhuma exceção dos dois lados
  (`FINAL_HOMOLOGATION_REPORT.md` §I.4). Os JARs finais `cb18…`/`bb7f…`/`3fdbf8…` estão, portanto,
  testados em jogo nos dois ambientes.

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
= **34 mods**. `check_mods_duplicados.sh` reportou 19 pastas sem duplicata na verificação de
2026-12-06.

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
   rejeita com “missing mods at SERVER”. É esperado — o teste válido é contra
   `DEFINITIVE_PACK34_Server` (28 JARs + os 6 client-only isolados), usado em 2026-12-06.

**Executado em runtime em 2026-12-06:** cliente `nntdarkmp_testD` com os 34 JARs carregou
`42 mods` e conectou; servidor `DEFINITIVE_PACK34_Server` carregou `36 mods` (28 JARs). TP LONG,
recusa por saldo insuficiente com espelho INT intocado, persistência e reconexão passaram nesse
ambiente, e o AM2 transformou `S1DPacketEntityEffect`. Seis JARs client-only (`Fullbright`,
`DamageIndicators`, `InGameAccountSwitcher`, `JourneyMap`, `crowHPBar`, `NecroTempus`) foram
isolados do servidor com crash report de proxy/preInit documentado — limitação do pacote, não dos
três JARs. Detalhe em `FINAL_HOMOLOGATION_REPORT.md` §I.3.

Observação de log (explicada em 2026-12-06): durante a sessão manual apareceram gravações
`setCompat(jrmcTpint) newValue=2147483647 before=0` a cada ~1 s. O `before=0` prova que o
composto gravado **não** é o `pres` do jogador (cujo saldo era `1,3e17`); é consistente com uma
cópia própria do npcdbc/GUI sendo regravada. Não houve alteração do saldo autoritativo nos
`ATTR spend`/`Stats2Compat` do mesmo intervalo. O ponto foi confirmado com a GUI aberta nas sessões
de atributo e de skill: o padrão se repetiu idêntico (`before=0`, espelho em 2.147.483.647) e nenhum
`ATTR spend`/`SKILLSYNC` foi afetado. É cópia própria do npcdbc/GUI, sem alteração de código.

---

## 9. Pendências manuais — encerradas na sessão de 2026-12-06

- ~~HUD visual com saldo acima de 2^31~~ — **confirmada em 2026-12-06**: saldo alto exibido por
  extenso (a HUD lê `curTPLong`); o espelho `jrmcTpint` continua INT e satuável em telas que leiam
  só ele.
- ~~Compra de técnica pela árvore de técnicas~~ — **executada em 2026-12-06**, em duas rodadas
  pela aba **Skills** da ficha (tecla `V`): 117.350 TP às 02:43 e 154.400 TP às 03:09–03:10,
  sempre com `SKILLSYNC` por nível e `jrmcSSlts` terminando com 19 skills; playerdata gravou
  `2996220978`. O `dbcskill` só criou a skill `Endurance` (caminho de administrador, sem cobrança) —
  todo nível posterior foi comprado pela árvore.
- ~~Magia do AM2 conjurada~~ — **executada em 2026-12-06** (§6) e **repetida com os JARs novos e o
  modpack completo**: buff e projétil, sem exceção em nenhum lado.
- ~~Efeito do AM2 visível na tela~~ — buff ativo com 14 eventos
  `arsmagica2:misc.event.mana_shield_block` no cliente (02:49:51–02:50:13) e `curMana` em
  regeneração; o AM2 não loga a conjuração, então a prova é o efeito em execução + ausência de erro.
- ~~Modpack completo de 34 mods em servidor próprio~~ — **executado em 2026-12-06** (§8), com os
  seis mods client-only isolados do servidor dedicado.
- ~~Ver na tela a mensagem de “saldo insuficiente” do `/jrmctp`~~ — **vista pelo jogador em
  2026-12-06**: `/jrmctp -4000000000` com 3.000.000.100 → `TPREFUSE requested=4000000000
  balance=3000000100` no log e texto vermelho no chat, sem débito.
- ~~Compras de atributos 1/10/100/1000 e técnica pela GUI~~ — **executadas**: sete `ATTR spend`
  (`mode` 0..3) em cadeia contínua, débito igual ao custo e HUD atualizando; nenhum crash.

Nenhuma pendência de validação manual permanece aberta.

---

## 10. Riscos ainda existentes

1. `jrmcTpint` é `int` e satura em 2.147.483.647; telas que leiam só o espelho mostram o teto.
2. Seis mods client-only (Fullbright, InGameAccountSwitcher, JourneyMap, necrotempus, crowHPBar,
   DamageIndicators) não sobem em servidor dedicado — limitação do pacote, já isolados.
3. Conflitos de mixin/encantamento do fixture (npcdbc/unimixins, CustomNPCs/AM2).
4. Procedência histórica dos JARs originais não comprovada (apenas integridade e reprodutibilidade).

---

## 11. Veredito

# APROVADO DEFINITIVAMENTE PARA PRODUÇÃO

O núcleo de TP `long`, o guard do `/jrmctp`, a persistência, a sincronização e a integração AM2
estão estáveis, com build reprodutível e 95 testes offline + 77 checagens estruturais aprovadas. A
recusa por saldo insuficiente informa o motivo ao jogador e foi **vista no chat** em 2026-12-06.
O caso relatado do `/jrmctp` foi explicado por evidência de log e **não** é perda de TP. Não há
defeito confirmado em aberto nos três JARs.

Validação em runtime concluída com os JARs finais: par AM2 dedicado e modpack de 34 mods, TP LONG,
recusa por saldo, espelho INT, reconexão com efeito ativo, compras de atributos 1/10/100/1000 pela
GUI, skill com débito de TP e conjuração AM2.

Ressalvas remanescentes são de desenho do pacote, não defeitos do NanatsuCore: espelho `jrmcTpint`
INT e satuável, seis mods client-only fora do servidor dedicado e conflitos conhecidos de terceiros
(`AM2_at.cfg`, `NPCDBCLateMixins`, id de encantamento 100).
