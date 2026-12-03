# BIGTP — Relatório da Correção B1 (migração `jrmcTplong`)

**Branch:** `fix/b1-jrmcTplong-migration` (a partir de `master` @ `d2c3a23`)
**Data:** 2026-11-26
**Status:** B1 corrigido em código, testado em unitários + migração real de playerdata + build de JARs.
Smoke test em jogo parcialmente executado (ver §7). Veredito global continua **NOT READY FOR PRODUCTION**
(B2 e B3 intactos; outros bloqueadores não resolvidos).

## 1. Causa raiz

A implementação anterior do BigTP (linhagem `bignum`) armazenava o saldo de 64 bits em
`pres.jrmcTplong` (TAG_Long, L minúsculo) e mantinha `pres.jrmcTpint` saturado em
`Integer.MAX_VALUE` como espelho legado.

A nova implementação (`BIGTP_REBUILD`) conhecia apenas `jrmcTpL`, `jrmcTpint` e `jrmcTp`.
`TpStore.read()` não inspecionava `jrmcTplong`, então ao carregar um save antigo:

    [bignum] jrmcTplong = 9.000.000.000.000.000.000  jrmcTpint = 2147483647
             -> read = 2147483647   (perda de 8.999.999.997.852.516.353 TP)

A perda era silenciosa (sem erro, sem log) e irrecuperável após o primeiro save gravado pela
versão nova (`write()` sobrescrevia a autoridade com o valor lido e deixava `jrmcTplong` órfão).

## 2. Correção implementada

### 2.1 Precedência de leitura (obrigatória)

    jrmcTpL  ->  jrmcTplong  ->  jrmcTpint  ->  jrmcTp  ->  0

`TpStore.read()` agora valida o tipo NBT de cada chave antes de usá-la:

- `jrmcTpL` (TAG_Long) vence sempre.
- Se `jrmcTpL` ausente mas `jrmcTplong` existir como TAG_Long, recupera o LONG completo e o
  trata como autoridade (sem truncar, sem somar o INT ao LONG).
- Se a autoridade atual existir mas com tipo inválido, ela é ignorada com diagnóstico e a
  leitura cai para as chaves legadas (não corrompe, não trava).
- `jrmcTpint` é lido como espelho e nunca como autoridade quando uma chave LONG está presente.

### 2.2 `migrate()`

Método explícito `TpStore.migrate(Tag)`:

- se `jrmcTpL` ausente e `jrmcTplong` presente como TAG_Long -> grava `jrmcTpL` com o valor
  LONG completo, recalcula `jrmcTpint = min(valor, Integer.MAX_VALUE)`;
- idempotente: segunda chamada não altera nada;
- não apaga `jrmcTplong` (preservado para rollback);
- valida tipo NBT; em conflito registra diagnóstico via sink plugável.

### 2.3 `write()` e rollback

- `jrmcTpL` e `jrmcTpint` (espelho saturado) sempre regravados.
- `jrmcTplong` é sincronizado apenas quando a chave já existe como TAG_Long (save vindo da
  versão anterior). Mundos novos nunca ganham a chave.
- Consequência para rollback: se a chave antiga já existia, ela acompanha o saldo -> voltar aos
  JARs antigos não perde TP. Se não existia, o rollback segue a regra já documentada em §15.3
  do relatório de prontidão (TP acima de INT_MAX volta a INT_MAX). O relatório deixa explícito
  que não se deve presumir que deixar a chave antiga a mantém sincronizada — a sincronização é
  condicional à existência prévia.

### 2.4 Tipo NBT

Adicionado `Tag.type(String)` + constantes `TYPE_ABSENT / TYPE_SHORT / TYPE_INT / TYPE_LONG / ...`
em `Tag.java`, implementado em `McTag` via `NBTTagCompound.func_74781_a(key).func_74732_a()`
(ambos os métodos já referenciados pelo JRMCore, confirmados em runtime). `FakeTag` (testes)
implementa a mesma API.

### 2.5 Diagnósticos

Sink plugável em `TpStore.setDiagnostics(...)`. `TpAccess` liga o sink ao `bigtp-debug.log` no
static block, com prefixo `TPSTORE` (ex.: `TPSTORE read legacy-long tp=...`,
`TPSTORE migrate ...`, `TPSTORE type-mismatch key=...`).

## 3. Testes

- `TpMigrationTests.java` com 15 casos novos, registrados em `TestRunner` sem remover os testes
  antigos.
- Build: `PASSED: 45`, `FAILED: 0`; verificadores `10 passed, 0 failed` (JRMCore e NPCDBC).
- Casos cobrem: precedência `jrmcTpL > jrmcTplong > jrmcTpint > jrmcTp`; recuperação de LONG
  completo a partir de `jrmcTplong`; migração idempotente; tipo inválido ignorado com diagnóstico;
  espelho saturado em `Integer.MAX_VALUE`; sem truncar; sem somar INT ao LONG; chave antiga
  preservada; mundos novos não ganham `jrmcTplong`; conflito registrado.

## 4. Migração de playerdata (ferramenta)

`PlayerdataMigration.java` (+ linha de compilação em `tools/build.sh`), Java, executa o `TpStore`
real sobre NBT real. Modos:

- `--in <dir>` (dry-run por padrão): nunca sobrescreve a origem.
- `--apply --out <dir>`: grava em diretório de saída separado; recusa `in == out`.
- Compara o canônico das chaves não-TP antes/depois; relê e valida o resultado.

Execução em 8 arquivos reais (`AUDITORIA_FINAL/migration/`):

    migrados=6   valor_alterado=2   falhas=0

- Entradas com hash idênticas antes/depois para as chaves não-TP.
- `9e18` preservado: `jrmcTpL = 9000000000000000000`, espelho `2147483647`.

Caso derivado de save real via `AUDITORIA_FINAL/tools/nbt_edit.py` a partir de
`821b7707-...dat` (que contém `jrmcTplong = 0`).

## 5. Novos JARs

| Arquivo | SHA-256 |
|---|---|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | `b9971467cd324f8f3aa3346b471f25b8144af85d9c2cd3280d77480a73f73133` |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | `770b01460ce1e232a725c90b99494bc724a8faa7ddee845f579c1831fc347e98` |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` (inalterado) |

Hashes registrados em `AUDITORIA_FINAL/sha256-b1-fix.txt`.

JARs novos copiados para `AUDITORIA_DBC/BigTP_Test_Server/mods/` (backup em
`mods_backup_pre_b1/`) e para `nntdarkmp_testD/mods/`. Servidor real não foi tocado; nenhum JAR
instalado em produção.

## 6. O que não mudou

- Formato do pacote de rede (B2 intacto).
- Nenhum save original sobrescrito.
- Nenhum teste existente removido.
- Nenhuma refatoração não relacionada.

## 7. Smoke test em jogo

Executado em 2026-12-03 (servidor de teste + cliente `nntdarkmp_testD`).

- Checagem de duplicatas antes de subir: `bash BIGTP_REBUILD/tools/check_mods_duplicados.sh` →
  `OK: 5 pasta(s) mods/ verificada(s), nenhuma duplicata`.
- Servidor reiniciado com os JARs novos: `Done (2,487s)!`, sem
  `DuplicateModsFoundException` e sem `NoSuchMethodError` / `NoSuchFieldError` / `VerifyError` /
  `ClassFormatError` / `IncompatibleClassChangeError` em `last_run.log`.
- Login de `VulgoFerd` (UUID `185c2048-2dcf-3535-b283-076368b5c897`): `joined the game` às
  17:46:57 e sync periódico às 17:47:00 no `bigtp-debug.log` do servidor:
  `SYNCPERIODIC n=0 tp=899999927715687` (n=1 e n=2 idênticos). O valor longo esperado
  atravessou o pacote de rede e chegou ao cliente sem truncar — o ponto central do B1.
- Saldo preservado: em jogo, o TP foi gasto legitimamente na sessão (`ATTR spend`:
  16 + 270.616 + 647.500 + 1.022.500 + 1.397.500 + 1.772.500 + 2.147.500 = 7.258.132), e
  `899999927715687 - 7.258.132 = 899999920457555` — exatamente o `jrmcTpL` gravado no
  playerdata (`jrmcTpint` espelhado em 2.147.483.647, saturado como projetado). Nenhum
  truncamento e nenhuma soma espúria de INT ao LONG.
- O cliente crashou às 17:52 ao abrir a aba de procura do inventário criativo:
  `NullPointerException: Rendering item` (`GuiContainerCreative` → `JBRAEnRen`, `Item Type: null`).
  Crash pré-existente de renderização de item da JBRA, fora do escopo do BigTP/B1 — não
  envolve `bigtp.core` nem o pacote de TP.

## 8. Rollback

- Seguro: restaurar os JARs antigos (`mods_backup_pre_b1/`) junto com o backup do save.
  Os novos JARs gravam `jrmcTpL` e deixam `jrmcTpint` saturado; os antigos não leem `jrmcTpL`.
- Não seguro: rollback sem conversão de dados — TP acima de `Integer.MAX_VALUE` volta a
  `Integer.MAX_VALUE` e o excedente é perdido na gravação seguinte.
- A sincronização condicional de `jrmcTplong` (só quando já existia como TAG_Long) permite que
  saves da linhagem `bignum` mantenham a chave acompanhando o saldo, mas não se deve presumir
  que deixar a chave antiga a mantém sincronizada em cenários mistos.
- Conversão manual de ida (bignum -> novo): `jrmcTplong -> jrmcTpL`, recalcular espelho,
  validar contagem e soma por jogador — procedimento já documentado em §15.4 do relatório de
  prontidão.

## 9. Riscos residuais

- HUD em jogo não foi inspecionado visualmente; a confirmação do smoke test é por log
  (`SYNCPERIODIC`) e por playerdata.
- `bigtp-debug.log` é muito ruidoso e sem rotação: `setCompat(jrmcTpint)` é reescrito dezenas
  de vezes por segundo durante o login, o que pode inflar o arquivo em sessões longas.
- B2 (quebra de protocolo de rede) intacto — todo cliente precisa do JAR novo.
- B3 (ausência de carga/longa duração) intacto.
- Vazamento de `EntityPlayer` em `TpAccess` (§11.2 do relatório de prontidão) não tratado.
- Log de diagnóstico sem rotação (§11.3) não tratado.

## 10. Veredito

B1 é considerado corrigido quanto ao código, aos testes unitários e à migração de playerdata
real. O veredito global permanece **NOT READY FOR PRODUCTION**: resolver B1 não implica aprovação
automática; B2, B3 e os demais bloqueadores/condições 
intactos e devem ser endereçados antes de qualquer produção.
