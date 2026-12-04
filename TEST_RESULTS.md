# Resultados de teste — NanatsuCore / BigTP (2026-12-04)

Só entra aqui o que foi **executado** nesta rodada, com o comando e o número real. O que não foi
executado está listado em §6, sem ser apresentado como aprovado.

Ambiente: Windows 10 Pro, 4 núcleos lógicos, 14,9 GB RAM; `javac` 17.0.20.1 (alvo `--release 8`),
`java` 1.8.0_503 64-bit.

---

## 1. Build completo

```bash
cd BIGTP_REBUILD
bash tools/build.sh
echo $?      # 0
```

Etapas: hash dos 3 JARs de `originals/` → compilação → inventário de sítios → testes →
patch em `build/staging/` → verificação → movimento para `dist/`.

Resultado: **EXIT=0**, sem `[FAIL]` do patcher.

---

## 2. Testes automatizados (offline, sem Minecraft)

```bash
java -Xverify:all -cp "build/classes;build/stub-classes;build/patcher-classes;build/test-classes;<ASM>" \
     bigtp.tests.TestRunner
```

```text
PASSED: 74
FAILED: 0
```

78 casos, **78 aprovados, 0 reprovados**. Eram 52 antes da rodada 2; 22 entraram lá e 4 nesta
rodada:

| Grupo | Casos |
|---|---:|
| `store` (persistência, espelho, Long.MAX) | 19 |
| `migrate` (dados antigos) | 15 |
| `access` (ciclos de vida, expiração em escala) | 7 |
| `log` (suíte, diretório, rotação, colapso) | 7 |
| `protocol` (versão e tamanho do pacote) | 9 |
| `ingress` (valor de TP da recompensa) | 10 |
| `patch`/`guard` (forma do bytecode) | 11 |
| **total** | **78** |

O teste do log desativado roda em JVM separada e não entra nesta contagem (ver §2.1).

Os 4 desta rodada: `protocol: a frame ending inside the payload is refused`,
`ingress: a replay cannot exceed one event per call`,
`ingress: a stale saturated legacy write is a no-op`,
`ingress: accepted gains are logged`.

Casos relevantes para os critérios de aprovação:

- `store: mirror write cannot override the authority` — escrever `jrmcTpint` direto **não** altera o
  saldo de 64 bits; prova que o INT não sobrescreve o LONG.
- `store: Long.MAX_VALUE round trip`, `store: a negative balance cannot be produced`.
- `migrate: *` (12 casos, já existentes) — `jrmcTplong` em 2^31, 2^32, 9e18, `Long.MAX`, zero,
  negativo, tipo errado, idempotência, sincronização para rollback.
- `access: 5000 lifecycles do not leak` — 5.000 ciclos flag→consume→forget; mapa volta a 0.
- `access: 2000 stale entries expire in one sweep`.
- `log: rotates at the size limit`, `log: collapses repeated lines`,
  `log: creates a missing directory`, `log: an unwritable path never throws`.
- `protocol: *` — aceita v2; recusa frame truncado (inclusive **um byte abaixo do tamanho total**),
  pacote stock sem magic, v1, v3 e versão absurda; registra a recusa no log.
- `ingress: a replay cannot exceed one event per call` — três requisições com `Integer.MAX_VALUE`
  somam três tetos, nunca um múltiplo maior; `a stale saturated legacy write is a no-op` — escrita
  legada absoluta com o espelho saturado não altera a autoridade.
- `ingress: an invalid amount cannot raise the balance` — negativo, zero, `Integer.MIN_VALUE`
  ignorados; `Integer.MAX_VALUE` limitado a 2e9.
- `guard: *` e `patch: *` (11 casos, já existentes) — forma do bytecode de `handleData` antes de
  qualquer reescrita.

`-Xverify:all` estava ativo na execução inteira da suíte.

### 2.1 Log desativado (JVM separada)

```bash
java -Xverify:all -Dbigtp.log=0 -cp "build/classes;build/stub-classes;build/test-classes" \
     bigtp.tests.DisabledLogTest
```

```text
PASS log: -Dbigtp.log=0 disables the diagnostic file
```

Precisa de JVM separada porque a flag é lida uma única vez na inicialização da classe.

---

## 3. Verificação estrutural dos JARs (`TpVerifier`)

| JAR | Classes lidas | Classes reprovadas | Métodos com falha | Checagens |
|---|---:|---:|---:|---|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | 362 | 0 | 0 | **42 passed, 0 failed** |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | 521 | 0 | 0 | **10 passed, 0 failed** |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | 838 | 0 | 0 | **10 passed, 0 failed** |

Checagens por JAR: parse de todas as classes, versão de classe ≤ 52 (Java 8), análise de fluxo
(ASM `BasicVerifier`) em todo método, nenhuma entrada original removida, runtime injetado apenas
onde é referenciado, contrato do patch (`curTPLong:J`, construtor `(JIB[I)V`, `writeLong`/`readLong`,
`handleStats2L`, `Stats2L`, `gainTracked`/`spendTracked`, `Stats2Compat` com descritor original,
3 pushes de 64 bits, `handleData` → `gainCompat` 1×, 2 mensagens de 64 bits, 2 ramos "wasted"
neutralizados, HUD lendo `curTPLong`).

Checagens novas desta rodada:

- `PStats2.toBytes writes the protocol magic before the payload` — PASS
- `PStats2.toBytes writes the protocol version before the payload` — PASS
- `PStats2.fromBytes validates the header before reading the payload` — PASS
- `PStats2.fromBytes validates the full frame size (header + body)` — PASS
- `no TP write outside handleData is fed by a client-parsed amount` — PASS (0 sítios)

`TpVerifier` prova validade de bytecode e presença do patch. **Não** prova comportamento em jogo.

---

## 4. Verificação pela JVM (`-Xverify:all` com classpath do Forge)

As classes de Minecraft usam nomes MCP, que só existem depois do remapeamento do FML, então a
verificação de classe só é possível para classes que não referenciam Minecraft por nome MCP —
justamente o pacote de rede:

```bash
java -Xverify:all -cp ".;dist/JRMCore-v1.3.51-bigtp-rebuild.jar;\
forge-1.7.10-10.13.4.1614-universal.jar;minecraft_server.1.7.10.jar" LoadCheck \
  JinRyuu.JRMCore.p.JRMCorePStats2 'JinRyuu.JRMCore.p.JRMCorePStats2$Handler'
```

```text
VERIFIED JinRyuu.JRMCore.p.JRMCorePStats2        <- dist/JRMCore-v1.3.51-bigtp-rebuild.jar
VERIFIED JinRyuu.JRMCore.p.JRMCorePStats2$Handler <- dist/JRMCore-v1.3.51-bigtp-rebuild.jar
```

`bigtp.core.TpAccess` e demais classes do runtime referenciam `net.minecraft.entity.Entity` (nome
MCP) e **não** podem ser carregadas fora do FML; para elas a evidência é a análise ASM do
verificador.

---

## 5. Inspeção de bytecode (estática)

| Verificação | Comando | Resultado |
|---|---|---|
| Cabeçalho do pacote no fio | `javap -p -c JinRyuu/JRMCore/p/JRMCorePStats2.class` | `ldc 1112821810 (0x42545032)`+`writeInt`, `ldc 2`+`writeInt`, depois `writeLong(curTPLong)` |
| Validação antes da leitura | idem | `readableBytes`→`checkMinimumSize`, `readInt`→`checkMagic`, `readInt`→`checkVersion`, só então `readLong` |
| Nenhum JAR toca `S1DPacketEntityEffect` | `unzip -l dist/*.jar \| grep -c S1DPacketEntityEffect` | 0 / 0 / 0 |
| Único valor de TP vindo do cliente | verificador | `handleData` → `gainCompat` 1×; 0 escritas de TP alimentadas por `parseInt` fora dele |

---

## 6. Testes que NÃO foram executados

Não são falhas do projeto; são limites do ambiente. Nenhum deles é apresentado como aprovado.

| # | Teste | Motivo |
|---|---|---|
| N1 | Multiplayer com 3–20 jogadores (TPS, MSPT, GC, RAM) | fora do escopo desta rodada por instrução; a máquina já não sustenta 3 clientes (2,26 GB livres com servidor + 2 clientes) |
| N2 | Sessão longa (> 30 min) com os JARs desta rodada | não executada |
| N3 | In-game com um jogador usando os JARs desta rodada | não executada nesta rodada (a evidência in-game de 2026-12-03 é do build anterior; o pacote mudou de formato) |
| N4 | Aplicação real de efeito de poção com AM2 e cliente conectado | sem display para LWJGL nesta sessão |
| N5 | Migração de playerdata real | a ferramenta existe e é testada; a execução sobre save real não foi feita nesta rodada |
| N6 | HUD/telas inspecionadas visualmente | não executado |
| N7 | Cliente antigo contra servidor novo | exigiria montar um cliente stock; o comportamento está descrito a partir do formato do fio |
| N8 | Instalação limpa do modpack em outra JVM/SO | não executado |

Consequência direta: **não há evidência de capacidade multiplayer** e não há teste de fumaça do
pacote novo em jogo. O que existe é: protocolo validado offline em 8 cenários, testado no bytecode
gerado e verificado pela JVM; suíte de 74 casos verde.

---

## 7. Hashes dos artefatos

| Arquivo | Bytes | SHA-256 |
|---|---:|---|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | 2.581.135 | `5eb8b07412d6da8f470a57182fc0f0180ee54dc96eed4470d6ef8a32d4b7a2e6` |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | 5.158.437 | `7069bfa908c42027c4389fd1d5687476d00ea5a46a068e0cf7158c25f3500d0d` |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | 15.177.093 | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` |

Build determinístico (timestamp fixo e ordem ordenada): duas execuções consecutivas de
`tools/build.sh` com os mesmos `originals/` produziram estes mesmos hashes.

---

## 8. Migração de playerdata em cópia (executada nesta rodada)

Entrada: cópia de `AUDITORIA_DBC/AM25_Test_Server/_backup_playerdata_20261203_210200/playerdata`
(5 arquivos) em `/tmp/pd_in`; saída em `/tmp/pd_out`.

```bash
java -cp "build/tool-classes;build/classes" bigtp.migrate.PlayerdataMigration \
     --in /tmp/pd_in --out /tmp/pd_out --apply --report /tmp/pd_report.txt
```

```text
resumo: arquivos=5 migrados=1 valor_alterado=1 ignorados=0 falhas=0
```

| Arquivo | `jrmcTpint` / `jrmcTplong` antes | `jrmcTpL` depois | Outras chaves |
|---|---:|---:|---|
| `185c2048-…` | 2.147.483.647 / 899.998.438.457.555 | **899.998.438.457.555** | intactas |
| `5ed16a47-…` | 522.000.000 | 522.000.000 | intactas |
| `3fe964d7-…`, `c9723cc3-…`, `821b7707-…` | 0 | 0 | intactas |

`sha256sum` dos 5 arquivos de origem comparado antes e depois: **idêntico** — a origem não foi
tocada.
