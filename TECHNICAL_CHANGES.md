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
