# Instalação e rollback — BigTP

## 1. JARs necessários (conjunto compatível único)

| Arquivo | Bytes | SHA-256 |
|---|---:|---|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | 2.574.634 | `c4b62f3e34bb5c59ba89364a894f76fe1e4c3e36a21a0a61d26722bb16252a33` |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | 5.152.053 | `5ae7b85ec9f192b8c3a07c5f9d8d3c8085ac381de720fb2f5335c180e4e3f475` |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | 15.177.093 | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` |

- Cliente e servidor precisam dos **três** JARs, com os nomes acima (nomes do build).
- **Não** renomeie JAR com prefixo (`aaa_…`): prefixo de nome de arquivo é só ordem alfabética do
  FML e não controla ordem de carregamento.
- Os três JARs carregam `bigtp/core/*` (JRMCore e NPCDBC) com classes idênticas. Se um dia divergirem,
  a primeira cópia do classpath vence, sem aviso: os hashes acima são o par que foi verificado junto.
- Nenhum JAR de produção foi substituído nesta auditoria; os hashes são do build de `dist/` com as
  correções de vazamento (Etapa 5) e de log (Etapa 6).

## 2. Compatibilidade

| Item | Exigência |
|---|---|
| Minecraft | 1.7.10 |
| Forge | 10.13.4.1614 |
| Java de execução | 8 64-bit (testado: Oracle JRE 1.8.0_503) |
| JRMCore | 1.3.51 (**somente** o JAR `-bigtp-rebuild`) |
| Dragon Block C | 1.4.85 (**somente** o JAR `-bigtp-rebuild`) |
| NPCDBC | 1.2.1-hotfix1 (**somente** o JAR `-bigtp-rebuild`) |
| CustomNPC+ | 1.11.1 (não modificado) |
| UniMixins / Scala | 1.7.10-0.1.17 / 2.11.1 (não modificados) |

**B2 — protocolo:** o pacote de estatísticas passou de 32 para 64 bits. Cliente antigo com servidor
novo (ou o contrário) lê o pacote errado **sem erro explícito**. Não existe versionamento de
protocolo no mod; portanto o modpack inteiro precisa ser redistribuído de uma vez.

## 3. Instalação no servidor

1. Parar o servidor e **não** apagar nada antes do backup.
2. Backup completo datado: `world/`, `world/playerdata/`, `mods/` e configs. Registrar o SHA-256 dos
   playerdata antes e depois.
3. Conferir que `mods/` tem **um único JAR por mod**:

   ```
   bash BIGTP_REBUILD/tools/check_mods_duplicados.sh
   ```

4. Colocar os três JARs de §1 em `mods/`, removendo as versões antigas do **mesmo mod id** na mesma
   pasta (nunca manter dois JRMCore/DBC/NPCDBC).
5. Se o servidor vier da linhagem anterior (`jrmcTplong`), migrar os playerdata **em cópia** antes de
   subir:

   ```
   java -cp "BIGTP_REBUILD/build/tool-classes;BIGTP_REBUILD/build/classes" \
        bigtp.migrate.PlayerdataMigration --in world/playerdata --out playerdata-migrado --apply
   ```

   A ferramenta recusa `in == out`, valida a releitura e nunca sobrescreve a origem.
6. Subir o servidor e conferir o saldo de 2–3 jogadores com `/jrmctp`.
7. Opcional: `-Dbigtp.log=0` desliga o log de diagnóstico; `-Dbigtp.log=1` (padrão) mantém com
   rotação em 1 MiB.

## 4. Instalação nos clientes

1. Mesma versão dos três JARs do servidor (comparar SHA-256).
2. Uma única cópia de cada JAR por mod na pasta `mods/` do cliente.
3. Cliente antigo **não deve entrar**: sem o JAR novo, o pacote de estatísticas é lido errado.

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

## 7. Resolução de conflitos de mods duplicados

Sintoma: o servidor não inicia e o log registra `DuplicateModsFoundException`.

1. Rodar `bash BIGTP_REBUILD/tools/check_mods_duplicados.sh` — ele compara nome, SHA-256 e `mod id`
   de cada pasta `mods/`.
2. Remover a cópia antiga ou obsoleta; manter **um** JAR por mod, com o nome do build.
3. Nunca "resolver" o conflito renomeando com `aaa_`; o prefixo não controla ordem de carregamento.
4. Repetir a checagem em todas as pastas `mods/` (servidor e cada cliente) antes de subir.
