# Instalação e rollback — BigTP

## 1. JARs necessários (conjunto compatível único — build homologado 2026-12-06)

| Arquivo | Bytes | SHA-256 |
|---|---:|---|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | 2.583.343 | `cb1823108d8664a476a51931141760f2ad6ed53d3f5118a40afca69f0d48d5e3` |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | 5.160.642 | `bb7f4380574675073ccc73d80668ad4b82ff3e52cc250bdedb1526a94c0e31db` |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | 15.177.093 | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` |

Valores antigos (`ba14cbf6…` / `ad395c04…`, 2.582.928 / 5.160.291 B) pertenciam a um build
intermediário anterior e foram superados pela homologação final de 06/12/2026. Ver
`FINAL_HOMOLOGATION_REPORT.md` §A.2 e §I.1.

Mudanças desta build em relação à de 2026-12-04: `AttributeCost` passou a reproduzir a fórmula
original do JRMCore (antes calculava `perPoint × atributos positivos`), `JRMCoreH.round` é
reescrito no bytecode distribuído e **todas** as telas que imprimem custo de upgrade passaram a
usar 64 bits (3 sítios em `JRMCoreGuiScreen`, 1 em `StatSheetGui`). Esta última revisão também
adiciona o teste de paridade GUI×cobrança e a verificação de que `attrCstLong` e
`spendAttrUpgrade` chamam a mesma `AttributeCost.total`. Dragon Block C não mudou.

- Cliente e servidor precisam dos **três** JARs, com exatamente estes nomes (nomes do build).
- **Não** renomeie JAR com prefixo (`aaa_…`): prefixo de nome de arquivo é só ordem alfabética do FML
  e não controla ordem de carregamento.
- Os três JARs carregam `bigtp/core/*` (JRMCore e NPCDBC) com classes idênticas. Se um dia
  divergirem, a primeira cópia do classpath vence, sem aviso: os hashes acima são o par verificado
  junto.
- Nenhum JAR de produção foi substituído nesta auditoria. Preserve os artefatos anteriores (§6).

## 2. Compatibilidade

| Item | Exigência |
|---|---|
| Minecraft | 1.7.10 |
| Forge | 10.13.4.1614 |
| Java de execução | 8 64-bit (testado: Oracle JRE 1.8.0_503) |
| JRMCore | 1.3.51 (**somente** o JAR `-bigtp-rebuild` desta tabela) |
| Dragon Block C | 1.4.85 (**somente** o JAR `-bigtp-rebuild`) |
| NPCDBC | 1.2.1-hotfix1 (**somente** o JAR `-bigtp-rebuild`) |
| CustomNPC+ | 1.11.1 (não modificado; `setTP` de script fica inerte, ver `COMPATIBILITY_MATRIX.md`) |
| UniMixins / Scala | 1.7.10-0.1.17 / 2.11.1 (não modificados) |
| Ars Magica 2 | **o mesmo arquivo** (mesmo SHA-256) nos dois lados — e conferir §2.2 |

### 2.1 Protocolo de rede (versão mínima)

O pacote de estatísticas passou a levar um cabeçalho:

```text
int magic = 0x42545032 ("BTP2")   |   int version = 2
```

**Versão mínima:** cliente **e** servidor no protocolo **2**, ou seja, os três JARs desta tabela nos
dois lados.

| Combinação | Comportamento |
|---|---|
| novo + novo | OK |
| cliente novo + servidor antigo | cliente **recusa** o pacote com `ProtocolException` e mensagem no log (`PROTO BigTP protocol: ...`); conexão cai com motivo |
| cliente antigo + servidor novo | **não detectado pelo servidor**; HUD do cliente mostra valor errado; playerdata do servidor **não** é afetada |

O log de inicialização registra a versão falada (`PROTOCOL protocol v2 (magic 0x42545032, supported
2..2, header 8 bytes)`). Compare servidor e cliente antes de abrir.

### 2.2 Ars Magica 2 — verificação obrigatória

1. **Mesmo arquivo nos dois lados:** comparar o SHA-256 do JAR do AM2 em `mods/` do cliente e do
   servidor. Diferente é a causa mais provável do crash de efeito de poção (o AM2 usado neste projeto
   declara o coremod `net.tclproject.mysteriumlib.asm.fixes.MysteriumPatchesF`, não o do AM2
   original).
2. **Mesma transformação nos dois lados:** com um efeito de poção aplicado, o log de cada lado deve
   conter (ou não conter em **nenhum** dos dois):

   ```text
   Core: Altering definition of net.minecraft.network.play.server.S1DPacketEntityEffect
   ```

Um lado com a linha e o outro sem é incompatível: o cliente lê 4 bytes onde o servidor gravou 1.
Ver `COMPATIBILITY_MATRIX.md` §4. Não libere o servidor sem essa checagem.

## 3. Instalação no servidor

1. Parar o servidor e **não** apagar nada antes do backup.
2. Backup completo datado: `world/`, `world/playerdata/`, `mods/` e configs. Registrar o SHA-256 dos
   playerdata antes e depois.
3. Conferir que `mods/` tem **um único JAR por mod**:

   ```bash
   bash BIGTP_REBUILD/tools/check_mods_duplicados.sh
   ```

4. Colocar os três JARs de §1 em `mods/`, removendo as versões antigas do **mesmo mod id** na mesma
   pasta (nunca manter dois JRMCore/DBC/NPCDBC).
5. Se o servidor vier da linhagem anterior (`jrmcTplong`), migrar os playerdata **em cópia** antes de
   subir:

   ```bash
   java -cp "BIGTP_REBUILD/build/tool-classes;BIGTP_REBUILD/build/classes" \
        bigtp.migrate.PlayerdataMigration --in world/playerdata --out playerdata-migrado --apply
   ```

   A ferramenta recusa `in == out`, valida a releitura e nunca sobrescreve a origem.
6. Subir o servidor e conferir o saldo de 2–3 jogadores com `/jrmctp`.
7. Flags opcionais:
   - `-Dbigtp.log=0` desliga o log de diagnóstico; `-Dbigtp.log=1` (padrão) mantém com rotação em
     1 MiB;
   - `-Dbigtp.maxgain=<n>` baixa o teto por evento do valor de TP vindo do cliente (máximo 2e9).

## 4. Instalação nos clientes

1. Mesma versão dos três JARs do servidor (comparar SHA-256).
2. Uma única cópia de cada JAR por mod na pasta `mods/` do cliente.
3. Cliente antigo **não deve entrar**: sem o JAR novo o protocolo não é 2 e o pacote de estatísticas
   é incompatível.

## 5. Atualização

1. Backup do mundo e dos playerdata.
2. Substituir os três JARs em clientes e servidor na mesma janela de manutenção.
3. Subir o servidor, entrar com um personagem de teste, confirmar saldo, gastar TP e reconectar.
4. Distribuir os clientes antes de liberar o servidor para os jogadores.

## 6. Rollback

**Rollback seguro (recomendado):** restaurar os JARs antigos **e** o backup do mundo/playerdata
feito no passo 2. Os JARs novos gravam `jrmcTpL` e deixam `jrmcTpint` saturado; os antigos não leem
`jrmcTpL`.

**Rollback só dos JARs (atenção):**

- build original: lê `jrmcTpint` → todo jogador acima de 2.147.483.647 volta para 2.147.483.647 e o
  excedente é perdido na gravação seguinte;
- linhagem `bignum`: lê `jrmcTplong` → precisa de conversão prévia `jrmcTpL → jrmcTplong`.

A sincronização condicional do `jrmcTplong` (só quando a chave já existia como TAG_Long) faz a chave
antiga acompanhar o saldo nos saves que vieram da linhagem anterior, mas **não** se deve presumir que
ela esteja atualizada em saves criados pela implementação nova (esses nunca ganham a chave).

**Build imediatamente anterior (rodada 2, para rollback de uma geração):**

| Arquivo | Bytes | SHA-256 |
|---|---:|---|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | 2.580.759 | `896e613251247c734fe702a8dca98c35611556c024be0387b365395869f0e164` |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | 5.158.068 | `c080b36548ec137aebedd92f483eb720132e009d8ea0c85d13c09ff8d02b575f` |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | 15.177.093 | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` |

É o mesmo protocolo 2; difere só na validação do tamanho total do frame e na linha de log do ganho
aceito. Cliente e servidor podem ficar em gerações diferentes **sem** quebrar o fio (o cabeçalho é o
mesmo), mas o par deve ser atualizado junto.

**Build de duas gerações atrás (sem cabeçalho de protocolo):**

| Arquivo | Bytes | SHA-256 |
|---|---:|---|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | 2.574.669 | `044f9fa26198e6f285794f1ed3437f5f9360048707b0d461fe142d75ba9bcd03` |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | 5.152.088 | `d64f9b2ddeaecbae14f17f0d84c030b9bceffa68d4ca8a9ff6f405ab8c03f42b` |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | 15.177.093 | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` |

Esse build **não** tem cabeçalho de protocolo: cliente e servidor precisam ser trocados juntos, e o
servidor não valida versão.

## 6.1 Limitação formal do rollback: ciclo único por instância/cópia do mundo

O utilitário de rollback (BIGTP_REBUILD/tools/rollback_prepare.py /
rollback_restore.py) suporta formalmente **um único ciclo completo** `prepare → restore` por
**instância/cópia do mundo**. A primeira preparação abrange os playerdata existentes naquele
mundo; a restauração encerra o ciclo. Não se trata de ciclos independentes por jogador.

Depois de um ciclo concluído (`restored = true` no ledger, sem transações pendentes), uma
segunda `prepare` para o mesmo mundo é **rejeitada** com `InconsistentState` (mensagem
"REJEITADO — ciclo único já concluído para este mundo. Uma nova preparação não é suportada.")
**antes** de qualquer escrita: nenhum playerdata, ledger, backup, journal, lock ou arquivo
temporário é modificado.

O dry-run (`--dry-run`) avalia a mesma política de ciclo único: após um ciclo concluído, informa
a rejeição (sem lançar exceção) e retorna sem modificar nada; quando a operação é permitida,
continua simulando normalmente. O dry-run nunca escreve, recupera, migra, cria diretórios,
locks, modifica NBT ou altera o ledger.

Recuperação de operações interrompidas não é bloqueada: `recover_pending()` pode concluir
transações pendentes (inclusive marcando `restored = true`) sem que isso seja considerado uma
nova preparação. A rejeição aplica-se apenas a um ciclo **completamente concluído** (sem
transações pendentes/incompletas). A decisão é revalidada sob lock (concorrência).

Essa decisão (Alternativa B) foi tomada por menor risco operacional: suportar múltiplos ciclos
exigiria TXID independente por transação, backups independentes e recuperação individual,
aumentando o risco de corrupção do ledger sem benefício operacional comprovado. Para iniciar um
novo ciclo, restaure o mundo a partir de um backup integral consistente e rode o procedimento do
zero. Não edite o ledger manualmente, não apague `restored = true`, não gere TXIDs novos sobre
transações antigas e não sobrescreva backups.

Cobertura: `BIGTP_REBUILD/tools/tests/test_rollback.py` — `TestSingleCycle` (8 testes).

## 7. Resolução de conflitos de mods duplicados

Sintoma: o servidor não inicia e o log registra `DuplicateModsFoundException`.

1. Rodar `bash BIGTP_REBUILD/tools/check_mods_duplicados.sh` — ele compara nome, SHA-256 e `mod id`
   de cada pasta `mods/`.
2. Remover a cópia antiga ou obsoleta; manter **um** JAR por mod, com o nome do build.
3. Nunca "resolver" o conflito renomeando com `aaa_`; o prefixo não controla ordem de carregamento.
4. Repetir a checagem em todas as pastas `mods/` (servidor e cada cliente) antes de subir.
