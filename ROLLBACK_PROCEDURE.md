# Procedimento de rollback testado — NanatsuCore (BigTP → build stock)

Documento atualizado em 2026-12-06. Testado em ambiente real (servidor dedicado + cliente real)
na porta 25568, com o playerdata de `TestPlayer` (saldo 2.996.220.978, acima de 2^31).

**ATENÇÃO:** o núcleo BigTP (JARs, fórmulas, HUD, persistência) não foi tocado. Este
documento cobre exclusivamente o utilitário de rollback.

## 1. Risco que este procedimento cobre

A build stock (os três JARs originais em `BIGTP_REBUILD/originals/`) **só conhece `jrmcTpint`**,
um `TAG_Int` que satura em `2.147.483.647`. O BigTP guarda a autoridade em `jrmcTpL`
(`TAG_Long`). Um rollback ingênuo (trocar os três JARs e ligar) **não apaga** `jrmcTpL`,
mas produz dois problemas:

1. **Perda visível:** o jogador passa a ver `2.147.483.647` em vez de `2.996.220.978`.
   O excesso (848.737.331) fica "congelado" em `jrmcTpL` e não é acessível.
2. **Divergência ao voltar:** se o jogador ganhar ou gastar TP durante a janela stock, o
   BigTP, ao retornar, **ignora** essas mudanças, porque lê a autoridade antiga.
   Gasto = TP "refunded" (dupe); ganho = TP "perdido".

## 2. Evidência empírica (teste real, 2026-12-06)

Ambiente: `AUDITORIA_DBC/ROLLBACK_TEST_Server` (cópia do pack 34, portas 25568/25578),
JARs stock substituídos pelos originais, cliente real (patched, 42 mods) conectado.

| Passo | Observado |
|---|---|
| Login com stock | `jrmcTpL = 2.996.220.978` intocado; `jrmcTpint = 2.147.483.647` |
| `/jrmctp -500` (stock) | "TP take away 500 success" |
| `save-all` + leitura do NBT | `jrmcTpL = 2.996.220.978` (intocado); `jrmcTpint = 2.147.483.147` (−500) |
| Voltar para BigTP **sem** preparação | balance lido = `2.996.220.978` (o gasto de 500 é **refunded** → dupe) |
| `rollback_prepare.py` | `jrmcTpL` removido, `jrmcTpint = 2.147.483.647`, excesso `848.737.331` guardado no ledger |
| Voltar para BigTP após prepare | balance lido = `2.147.483.647` (migração do espelho, sem dupe) |
| `rollback_restore.py` | `jrmcTpL = 2.147.483.647 + 848.737.331 = 2.996.220.978` |
| Voltar para BigTP após restore | balance lido = `2.996.220.978` (saldo original restaurado) |

## 3. Protocolo transacional

### 3.1 Princípios

- **O ledger (`ledger.json`) é a única fonte de verdade** para transações. Não há mais
  journals separados; arquivos antigos em `bigtp_rollback_backup/journal/` podem existir
  por compatibilidade histórica, mas não são lidos nem atualizados.
- **Escrita atômica:** todo arquivo (NBT, ledger) é gravado em arquivo temporário no
  mesmo diretório, `fsync`, `os.replace` (rename atômico), `fsync` do diretório.
  Sem escrita parcial visível.
- **Lock por mundo:** `bigtp_rollback_backup/.rollback.lock` criado com `O_CREAT|O_EXCL`.
  Duas execuções concorrentes sobre o mesmo mundo são serializadas; a segunda espera
  ou falha com timeout.
- **Hashes SHA-256** do original, do backup e do modificado são registrados e
  verificados como evidência/histórico. Um hash divergente do backup (sem hash
  confiável) bloqueia a re-preparação; o hash integral do playerdata preparado
  **não** é mais condição de bloqueio, pois durante a janela stock o jogo pode
  modificar/salvar normalmente (incluindo TP). A detecção de estado inválido é
  **estrutural**: arquivo ausente, NBT corrompido, `ForgeData`/`PlayerPersisted`
  ausente, autoridade LONG `jrmcTpL` inesperada, ou espelho INT `jrmcTpint`
  ausente/tipo inválido/negativo. Alterações legítimas do espelho e de outros
  campos não marcam `SUSPECT` nem bloqueiam a restauração.
- **Nenhuma operação é considerada concluída** apenas porque começou. O estado final é
  determinado pelo ledger + verificação do NBT, nunca por timestamp ou existência de
  arquivo.

### 3.2 Estados de uma transação

| Estado | Significado |
|---|---|
| `PREPARED` | Intenção registrada; NBT pode ou não ter sido alterado. |
| `COMMITTED` | NBT alterado e verificado; ledger atualizado. |
| `ABORTED` | Operação desfeita usando o backup (após falha recuperável). |
| `SUSPECT` | Playerdata divergiu do esperado; requer resolução manual. |

### 3.3 Fluxo de `rollback_prepare`

1. Validar playerdata e valores (saldo não negativo).
2. Adquirir lock.
3. Recuperar transações pendentes (`recover_pending`).
4. Migrar ledger antigo se necessário (preserva formato anterior, atribui txid, sem journals).
5. Idempotência: se o NBT já está no estado preparado (sem autoridade, espelho ==
   `mirror_after` registrado), no-op.
6. Backup verificável: copiar `.dat` para `bigtp_rollback_backup/` (se já existir,
   verificar hash).
7. Ledger `PREPARED` (fsync) **antes** de tocar no NBT.
8. NBT atômico: `jrmcTpint = min(saldo, 2^31-1)`, remover `jrmcTpL` e `jrmcTplong`.
9. Verificar NBT resultante (reler e confirmar `authority is None and mirror == mirror_after`).
10. Ledger `COMMITTED` (atômico).

Pontos de injeção de falha testados: `after_prepare_ledger`, `after_prepare_nbt`.

### 3.4 Fluxo de `rollback_restore`

1. Validar ledger + playerdata (hashes, txid, estado).
2. Adquirir lock.
3. Recuperar transações pendentes.
4. Migrar ledger antigo.
5. Idempotência: se `restored == True` no ledger, no-op.
6. Ledger `PREPARED` (fsync).
7. NBT atômico: `jrmcTpL = espelho_atual + excesso` (clamp em `Long.MAX`), espelho
   saturado.
8. Verificar.
9. Ledger `COMMITTED` (marca `restored=True`, `restored_at`, `balance_after`).

Pontos de injeção de falha testados: `after_restore_ledger`, `after_restore_nbt`.

### 3.5 Recuperação após crash (`recover_pending`)

Para cada entrada não-`COMMITTED` do ledger, a recuperação é determinística e idempotente:

**Prepare:**
- NBT já no estado preparado (sem autoridade, espelho == `mirror_after`) → completa
  (ledger `COMMITTED`, `prepared=True`).
- NBT ainda no estado original (autoridade presente, espelho == `mirror_before`) →
  re-aplica uma vez; se verificar, completa; senão restaura backup e marca `ABORTED`.
- NBT divergente estruturalmente (arquivo ausente, NBT corrompido,
  `ForgeData`/`PlayerPersisted` ausente, autoridade LONG `jrmcTpL` inesperada) →
  marca `SUSPECT`, não toca. Alterações legítimas do espelho `jrmcTpint`
  (ganho/gasto de TP) e de outros campos **não** marcam `SUSPECT` nem bloqueiam
  a restauração: o hash integral do prepare deixou de ser condição de bloqueio e
  permanece apenas como evidência/histórico.

**Restore (cenários A/B/C/D):**
- **A — NBT ainda não alterado** (autoridade ausente, espelho == `mirror_after` do
  prepare): permanece `PREPARED`, permite re-execução sem duplicação.
- **B — NBT já alterado corretamente** (autoridade == `balance_after` e espelho ==
  `min(balance_after, INT_MAX)`): finaliza como `COMMITTED` com `restored=True`,
  preservando a informação de restauração.
- **C — NBT contém valor inesperado**: marca `SUSPECT`, preserva arquivos, exige
  resolução manual.
- **D — Playerdata ausente ou corrompido**: não inventa saldo, não recria dados, não
  restaura backup automaticamente; marca `SUSPECT` e preserva evidências.

A recuperação **nunca soma o excesso novamente** quando o LONG já foi gravado.

A recuperação roda automaticamente no início de cada execução de prepare/restore.

### 3.6 Dry-run (somente leitura)

`--dry-run` não altera playerdata, ledger, journals, não cria backups, não cria
diretórios, não adquire locks e não executa recuperação com escrita. Apenas inspeciona
o estado atual e informa o que seria feito. Se houver transação pendente, informa que a
recuperação precisa ser executada em modo normal.

O dry-run avalia a mesma política de ciclo único da execução normal: após um ciclo
concluído, informa "REJEITADO — ciclo único já concluído para este mundo. Uma nova
preparação não é suportada." e retorna sem modificar nada; quando a operação é permitida,
continua simulando normalmente. O dry-run nunca apresenta a operação como permitida
quando o ciclo já foi concluído.

### 3.7 Compatibilidade com ledgers antigos

`load_ledger` migra entradas antigas (sem `state`/`txid`) de forma segura:
- `restored == True` → `state = COMMITTED`.
- `prepared == True` → `state = PREPARED`.
- caso contrário → `state = UNKNOWN`, depois marcado como `SUSPECT` por
  `recover_pending` (requer resolução manual, não é interpretado como transação nova).
`migrate_old_ledger` atribui `txid` e `op` a entradas sem txid, sem criar journals.

## 4. Procedimento operacional (obrigatório, nesta ordem)

### 4.1 Antes de desligar o BigTP (preparação)

```bash
python BIGTP_REBUILD/tools/rollback_prepare.py --world <servidor>
```

- Cria `bigtp_rollback_backup/` com cópia dos `.dat`, `ledger.json`.
- Use `--dry-run` para conferir antes de gravar.
- **Não pule este passo.** Sem ele, o BigTP ao retornar usa a autoridade antiga.

### 4.2 Downgrade (instalar a build stock)

1. Parar o servidor (`stop` via RCON — grava o playerdata).
2. Substituir os três JARs pelos de `BIGTP_REBUILD/originals/`:
   - `JRMCore-v1.3.51-original.jar`
   - `npcdbc-1.2.1-hotfix1.jar`
   - `DragonBlockC-v1.4.85.jar`
3. Rodar `bash BIGTP_REBUILD/tools/check_mods_duplicados.sh` (sem duplicatas).
4. Subir o servidor stock.

### 4.3 Durante a janela stock

- O jogador vê no máximo `2.147.483.647`. O excesso acima de 2^31 está guardado no ledger.
- Ganhos/gastos de TP durante essa janela são preservados **apenas se** o passo 4.1 foi
  feito (autoridade removida → BigTP migrará do espelho ao retornar).

### 4.4 Antes de religar o BigTP (restauração)

```bash
python BIGTP_REBUILD/tools/rollback_restore.py --world <servidor>
```

- Soma o excesso guardado: `jrmcTpL = espelho_atual + excesso`.
- Rode **antes** de qualquer jogador entrar (a primeira leitura do BigTP migra o espelho
  para a autoridade; o excesso precisa estar somado antes disso).
- Idempotente: a entrada do ledger é marcada como restaurada e não é aplicada duas vezes.
- Use `--dry-run` para conferir.

### 4.5 Reinstalar o BigTP

1. Parar o servidor stock (`stop` via RCON).
2. Restaurar os três JARs do BigTP (`*-bigtp-rebuild.jar`).
3. `check_mods_duplicados.sh`.
4. Subir.

## 5. Limitações conhecidas

- **Perda inevitável:** TP acima de `2.147.483.647` não é representável na build stock.
  O jogador fica limitado a esse teto durante a janela stock; o excesso é devolvido apenas
  quando o BigTP retorna (passo 4.4). Ganho de TP acima de `INT_MAX` durante a janela
  stock também não é representável no espelho INT e é perdido.
- O procedimento foi testado com **um** jogador e **um** mundo. Multiplayer (vários
  playerdata) não foi exercitado em ambiente real, mas o script itera sobre todos os
  `.dat` em `playerdata/` e a suíte de testes cobre o comportamento por arquivo,
  incluindo alterações legítimas do playerdata durante a janela stock e detecção
  estrutural de `SUSPECT`.
- Teste de carga multiplayer continua fora de escopo (instrução do projeto).

## 6. O que nunca deve ser feito manualmente

- Editar `jrmcTpL` ou `jrmcTpint` diretamente no NBT sem atualizar o ledger.
- Apagar `bigtp_rollback_backup/` antes de confirmar `COMMITTED`.
- Reexecutar prepare/restore sem verificar o estado (`SUSPECT`/`ABORTED`).
- Copiar playerdata entre mundos sem copiar o ledger correspondente.
- Assumir que uma operação concluiu apenas porque o comando retornou.

## 7. Exemplos de execução e mensagens esperadas

### Prepare (primeira vez)

```
prep  player.dat   saldo=2996220978 -> espelho=2147483647, excesso=848737331 (txid=...)
1 arquivo(s) preparado(s) | backup em .../bigtp_rollback_backup
```

### Prepare (reexecução — idempotente)

```
keep  player.dat   ja preparado (txid=..., estado=COMMITTED)
0 arquivo(s) preparado(s) | backup em .../bigtp_rollback_backup
```

### Restore (primeira vez)

```
restore player.dat   2147483647 + 848737331 = 2996220978 (txid=...)
1 arquivo(s) restaurado(s)
```

### Restore (reexecução — idempotente)

```
keep  player.dat   ja restaurado em 2026-...
0 arquivo(s) restaurado(s)
```

## 8. Ferramentas e testes

- `BIGTP_REBUILD/tools/bigtp_nbt.py` — leitor/escritor NBT tipado (preserva TAG_Int vs TAG_Long) + escrita atômica.
- `BIGTP_REBUILD/tools/bigtp_journal.py` — ledger, lock, hashes, recuperação, migração de ledger.
- `BIGTP_REBUILD/tools/rollback_prepare.py` — passo 4.1.
- `BIGTP_REBUILD/tools/rollback_restore.py` — passo 4.4.
- `BIGTP_REBUILD/tools/rollback_verify.py` — auditoria somente leitura.
- Suíte: `BIGTP_REBUILD/tools/tests/test_rollback.py` (57 testes, arquivos reais em diretório temporário, injeção de falha em 5 etapas do prepare + 4 do restore, dry-run somente leitura com hashes, integridade de backup, ABORTED, alterações legítimas na janela stock, detecção estrutural de SUSPECT, recuperação A/B/C/D, política de ciclo único com dry-run e concorrência).
- Evidência bruta: `AUDITORIA_DBC/ROLLBACK_TEST_Server/` (servidor de teste, porta 25568).

## 9. Hashes dos JARs funcionais (inalterados)

| Arquivo | SHA-256 |
|---|---|
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` |
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | `cb1823108d8664a476a51931141760f2ad6ed53d3f5118a40afca69f0d48d5e3` |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | `bb7f4380574675073ccc73d80668ad4b82ff3e52cc250bdedb1526a94c0e31db` |

Os JARs permaneceram byte a byte idênticos (não foram tocados).
