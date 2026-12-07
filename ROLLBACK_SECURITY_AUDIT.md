# Auditoria de segurança — utilitário de rollback (NanatsuCore)

Data: 2026-12-06. Escopo: exclusivamente o sistema de rollback
(`BIGTP_REBUILD/tools/rollback_prepare.py`, `rollback_restore.py`, `bigtp_nbt.py`,
`bigtp_journal.py`, `ROLLBACK_PROCEDURE.md`). O núcleo BigTP não foi tocado.

## 1. Riscos encontrados (estado anterior)

| # | Risco | Causa |
|---|---|---|
| R1 | Interrupção entre NBT e ledger | `rollback_prepare` gravava o NBT (`nbt.save`) e depois o ledger sem atomicidade nem journal; um crash entre os dois deixava o NBT alterado e o ledger antigo. |
| R2 | Reexecução sobrescrevia a operação | A idempotência comparava `mirror_after`/`excess` recomputados do NBT pós-prepare (que já não tem autoridade), resultando em `excess=0` e falhando a compatibilidade. |
| R3 | Restore podia duplicar TP | `restored` era um flag no ledger, mas não havia journal nem verificação de hash/estado; reexecução após crash podia re-somar o excesso. |
| R4 | Sem detecção de modificação externa | Nenhum hash era verificado; um playerdata alterado externamente era silenciosamente reprocessado. |
| R5 | Sem lock de concorrência | Duas execuções simultâneas podiam corromper o ledger. |
| R6 | Escrita não atômica | `gzip.open(..., "wb")` direto no arquivo final; crash no meio deixava arquivo truncado. |
| R7 | Sem recuperação após crash | Nenhum mecanismo para concluir ou reverter operações interrompidas. |
| R8 | Ledger antigo sem migração | Entradas sem `txid`/`state` eram tratadas de forma inconsistente. |

## 2. Alterações realizadas (primeira versão)

- `bigtp_nbt.py`: `save()` delega a `atomic_save()` (temp + fsync + `os.replace` + fsync do diretório). Leitura mantida tipada (preserva TAG_Int vs TAG_Long).
- `bigtp_journal.py` (novo): lock por mundo (`O_CREAT|O_EXCL`), escrita atômica de texto/bytes, SHA-256, journal por transação, `load_ledger`/`save_ledger` com migração segura, `recover_pending` (prepare/restore), `migrate_old_ledger`.
- `rollback_prepare.py`: protocolo transacional completo (validar → lock → recuperar → migrar → idempotência → backup verificável → journal PREPARED → NBT atômico → verificar → ledger COMMITTED → journal COMMITTED). Injeção de falha via `BIGTP_FAULT_STAGE`/`set_fault_stage`.
- `rollback_restore.py`: protocolo transacional simétrico, idempotência por flag `restored` + journal, verificação de hash/estado.
- `ROLLBACK_PROCEDURE.md`: reescrito com protocolo, estados, recuperação, conflitos, exemplos, "nunca fazer manualmente", hashes.
- `ROLLBACK_SECURITY_AUDIT.md`: este documento.

## 3. Testes executados (primeira versão)

Suíte: `BIGTP_REBUILD/tools/tests/test_rollback.py`.

```
Ran 41 tests in 4.944s
OK
```

## 3.1 Correção final do falso positivo (commit posterior)

Problema: `recover_pending()` comparava o hash integral do playerdata atual com o hash
registrado durante `rollback_prepare.py`. Qualquer divergência marcava a transação como
`SUSPECT`. Isso era incompatível com o próprio procedimento: durante a janela stock,
 o jogo pode modificar e salvar normalmente o playerdata (ganhos/gastos de TP e outros
campos). A divergência de hash bloqueava a restauração legítima.

Correção aplicada em `bigtp_journal.recover_pending()` (apenas o ramo `COMMITTED` do
prepare):

- A igualdade integral do hash do prepare **deixou de ser** condição de bloqueio.
- Os hashes permanecem registrados como evidência/histórico.
- A detecção de `SUSPECT` passou a ser **estrutural**, apenas nos casos que podem
  causar duplicação/perda de TP:
    * arquivo ausente;
    * NBT corrompido (falha de leitura);
    * `ForgeData`/`PlayerPersisted` ausente (estrutura inválida);
    * autoridade LONG (`jrmcTpL`) presente durante a janela stock (inesperada).
- Alterações legítimas do mirror `jrmcTpint` (ganho/gasto) e de outros campos não
  marcam `SUSPECT` nem alteram o NBT.

Em `rollback_restore.py`, a restauração já utilizava o espelho INT atual como base
(`base = authority if authority is not None else (mirror or 0)`), de modo que o excesso
registrado é somado sobre o saldo atual, limitado apenas por `LONG_MAX`. As proteções
contra duplicação (autoridade LONG já existente), concorrência (lock), corrupção
(backup/integridade) e recuperação de transações interrompidas foram preservadas.

Testes adicionados/atualizados:
- `test_legitimate_mirror_change_not_suspect`: alteração legítima do mirror não marca
  SUSPECT; NBT e ledger permanecem intactos.
- `test_structural_invalid_authority_suspect`: autoridade LONG inesperada → SUSPECT.
- `test_corrupted_nbt_suspect`: NBT corrompido → SUSPECT.
- `TestLegitimateStockChanges` (5 testes): restore após ganho, após gasto, preservação
  de outros campos, segunda execução sem duplicação, recusa de autoridade presente.

A auditoria anterior (`test_external_modification_suspect`) foi substituída por
`test_legitimate_mirror_change_not_suspect` + `test_structural_invalid_authority_suspect`,
 refletindo o comportamento implementado.

## 4. Segunda auditoria (commit `e7e7a1e`) — cinco pendências corrigidas

A revisão estática identificou cinco pendências, todas corrigidas e cobertas por testes:

1. **Proteção contra duplicação no restore**
   - `restore_world` agora exige estado compatível com a preparação (NBT sem autoridade LONG).
   - Recusa autoridade LONG já existente, salvo se for a mesma transação já concluída
     (idempotência por flag `restored`).
   - Vincula a restauração ao `txid` original do prepare (`txid_prepare` obrigatório).
   - Teste `test_second_sum_impossible` comprova que uma segunda soma é impossível.

2. **Integridade do backup**
   - `_ensure_backup` nunca aceita backup existente sem comprovar correspondência com o
     playerdata original (hash registrado ou, para backups antigos, igualdade byte a byte).
   - Backup antigo sem hash confiável bloqueia a operação e exige resolução explícita.
   - Criação do backup via `_atomic_backup` (temp + fsync + `os.replace`) — recuperável
     após interrupção.
   - Testes: `test_backup_hash_mismatch`, `test_backup_old_without_hash_blocked`.

3. **Segurança do lock**
   - Lock não é removido por idade. `_pid_alive` verifica se o proprietário está vivo
     (POSIX `os.kill(pid,0)` com fallback `tasklist` no Windows).
   - Remoção apenas se o PID for conhecido e morto. PID vivo ou desconhecido → aguarda.
   - Token por instância evita que duas instâncias assumam o mesmo lock.
   - Testes: `test_lock_not_removed_by_age_alone`, `test_lock_removed_when_owner_dead`,
     `test_concurrency_lock`.

4. **Integridade dos testes**
   - Asserções vagas substituídas por verificações reais (`test_external_modification_suspect`
     agora verifica journals; `test_backup_hash_mismatch` verifica a exceção).
   - Injeção de falha em todas as etapas críticas de restore:
     `after_journal_prepared`, `after_nbt_write`, `after_nbt_verify`, `after_ledger_commit`.
   - Restore com excesso zero interrompido após a gravação do NBT
     (`test_restore_excess_zero_interrupted_after_nbt_write`).
   - Saldo, autoridade, espelho, journal e ledger verificados após cada recuperação.

5. **Dry-run realmente somente leitura**
   - `prepare_world`/`restore_world` com `--dry-run` não executam migração, recuperação
     nem escrita. Se houver transação pendente, informa e retorna.
   - Testes `test_dry_run_does_not_modify` e `test_restore_dry_run_does_not_modify`
     comparam snapshot (hashes + tamanhos) de todos os arquivos antes e depois.

## 5. Testes executados (versão final)

Suíte: `BIGTP_REBUILD/tools/tests/test_rollback.py`.

```
Ran 57 tests in 6.006s
OK
```

Ciclo único formal: `TestSingleCycle` (8 testes) valida a rejeição clara do segundo
`prepare` após um ciclo concluído (execução normal e dry-run), a integridade de todos os
arquivos (playerdata, ledger, backups, journals, locks, diretórios, temporários), a
recuperação de transações interrompidas sem bloqueio indevido e a permissão de prepare
após recuperação de um ciclo não concluído.

Cobertura total: 57 testes, arquivos reais em diretório temporário, injeção de falha em
5 etapas do prepare + 4 do restore, além de cenários de alterações legítimas durante a
janela stock (ganho, gasto, outros campos), detecção estrutural de SUSPECT e política de
ciclo único com dry-run e concorrência.

## 6. Cenários de falha simulados

| Etapa de falha | Resultado observado |
|---|---|
| `after_backup` | Backup existe; NBT intocado; recuperação não corrompe. |
| `after_journal_prepared` | Journal PREPARED existe; NBT intocado; reexecução prepara normalmente. |
| `after_nbt_write` | NBT pode estar alterado; recuperação re-aplica ou completa; sem dupe. |
| `after_nbt_verify` | NBT alterado e verificado; recuperação completa o ledger/journal. |
| `after_ledger_commit` | Ledger COMMITTED; journal pendente; reexecução é no-op. |
| Restore `after_journal_prepared` | Recuperação re-aplica ou completa; sem dupla devolução. |
| Restore `after_nbt_write` | Recuperação re-aplica ou completa; sem dupla devolução. |
| Restore `after_nbt_verify` | Recuperação completa; saldo final correto. |
| Restore `after_ledger_commit` | Idempotente; saldo inalterado na segunda execução. |
| Restore excesso zero interrompido | Saldo preservado (1000); sem duplicação. |

## 7. Evidências de integridade

- Hashes SHA-256 registrados para original, backup e modificado em cada transação.
- Lock impede concorrência (teste `test_concurrency_lock`).
- Migração de ledger antigo atribui identificadores/transações e preserva entradas no próprio ledger, sem criar journals separados (`test_old_ledger_migration`).
- TP acima de 2^31 (2.996.220.978) preservado após prepare+restore.
- Idempotência comprovada: segunda execução de prepare/restore não altera o saldo.
- Dry-run comprovadamente não altera nenhum arquivo (hashes + tamanhos).

## 8. Riscos residuais

- **Perda inevitável do excesso acima de 2^31 durante a janela stock:** o espelho `TAG_Int`
  não comporta valores acima de 2.147.483.647. O excesso é devolvido apenas quando o BigTP
  retorna. Documentado em `ROLLBACK_PROCEDURE.md` §5.
- **Multiplayer não testado em ambiente real:** a suíte cobre o comportamento por arquivo,
  mas não foi exercitada com N jogadores simultâneos em servidor real.
- **Resolução manual de `SUSPECT`:** transações em estado `SUSPECT` exigem intervenção
  humana; o sistema não tenta resolver automaticamente (por segurança). A detecção agora é
  estrutural (NBT corrompido, autoridade LONG inesperada, persisted ausente, arquivo ausente),
  não mais por divergência de hash integral.
- **Backup externo não automatizado:** o procedimento assume que o operador copia
  `bigtp_rollback_backup/` junto com o mundo em caso de migração de servidor.
- **Ganho de TP acima de INT_MAX durante a janela stock:** se o jogador ganhar TP além de
  2.147.483.647 durante a janela stock, o excesso não é representável no espelho INT e é
  perdido. Limitação inerente ao espelho INT.

## 9. Hashes dos JARs (inalterados)

Os JARs funcionais não foram tocados em nenhuma etapa. Hashes idênticos:

| Arquivo | SHA-256 |
|---|---|
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` |
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | `7417de264454227a0cd33b3f7edc699ced256112fa7a85c22c772fb8f506e0e9` |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | `45901c199a49c533992eea58bf51187ac342236c46ecd386e7ef775bb19598c0` |

JARs originais (stock) também inalterados:

| Arquivo | SHA-256 |
|---|---|
| `DragonBlockC-v1.4.85.jar` | `be8c849ab107b1126018bc5b0d0d254d751129f70f3349261f1469f0c220dc9d` |
| `JRMCore-v1.3.51-original.jar` | `0614265d665b6e60456d460255c1488377cad1200ad6bd9444128d835fc28946` |
| `npcdbc-1.2.1-hotfix1.jar` | `1711c81fb2258eb9a66e3301ab46f85c90f2248cc2733b1ed5103cadfdb5a60e` |

## 10. Veredito final

**APROVADO COM RESSALVAS**

Todos os critérios transacionais foram atendidos e demonstrados por 57 testes automatizados
com arquivos reais e injeção de falha em 5 etapas do prepare + 4 do restore. O falso
positivo de `SUSPECT` por divergência de hash foi corrigido: a detecção passou a ser
estrutural, permitindo alterações legítimas do playerdata durante a janela stock sem
bloqueio. Não existem falhas críticas de perda, duplicação ou corrupção de TP. As
limitações listadas na seção 8 são inerentes ao escopo e não representam falhas no
utilitário. Nenhuma segurança absoluta é declarada sem evidência.