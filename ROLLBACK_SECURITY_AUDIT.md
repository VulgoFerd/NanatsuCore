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

## 2. Alterações realizadas

- `bigtp_nbt.py`: `save()` delega a `atomic_save()` (temp + fsync + `os.replace` + fsync do diretório). Leitura mantida tipada (preserva TAG_Int vs TAG_Long).
- `bigtp_journal.py` (novo): lock por mundo (`O_CREAT|O_EXCL`), escrita atômica de texto/bytes, SHA-256, journal por transação, `load_ledger`/`save_ledger` com migração segura, `recover_pending` (prepare/restore), `migrate_old_ledger`.
- `rollback_prepare.py`: protocolo transacional completo (validar → lock → recuperar → migrar → idempotência → backup verificável → journal PREPARED → NBT atômico → verificar → ledger COMMITTED → journal COMMITTED). Injeção de falha via `BIGTP_FAULT_STAGE`/`set_fault_stage`.
- `rollback_restore.py`: protocolo transacional simétrico, idempotência por flag `restored` + journal, verificação de hash/estado.
- `ROLLBACK_PROCEDURE.md`: reescrito com protocolo, estados, recuperação, conflitos, exemplos, "nunca fazer manualmente", hashes.
- `ROLLBACK_SECURITY_AUDIT.md`: este documento.

## 3. Testes executados

Suíte: `BIGTP_REBUILD/tools/tests/test_rollback.py`.

```
Ran 18 tests in 1.844s
OK
```

Cobertura:

- `TestBasic` (5): round-trip prepare/restore, idempotência de prepare, idempotência de restore, TP > 2^31 preservado, valor baixo sem excesso.
- `TestCrashRecovery` (6): injeção de falha em `after_backup`, `after_journal_prepared`, `after_nbt_write`, `after_nbt_verify`, `after_ledger_commit` + verificação de não-duplicação.
- `TestCrashRestore` (1): falha em `after_nbt_write` na restauração + recuperação.
- `TestIntegrity` (5): ledger corrompido, backup com hash divergente, modificação externa, lock de concorrência, migração de ledger antigo.
- `TestNBTTypePreservation` (1): tipos TAG_Int/TAG_Long preservados.

Todos os testes usam arquivos reais em diretório temporário (sem mocks para persistência).

## 4. Cenários de falha simulados

| Etapa de falha | Resultado observado |
|---|---|
| `after_backup` | Backup existe; NBT intocado; recuperação não corrompe. |
| `after_journal_prepared` | Journal PREPARED existe; NBT intocado; reexecução prepara normalmente. |
| `after_nbt_write` | NBT pode estar alterado; recuperação re-aplica ou completa; sem dupe. |
| `after_nbt_verify` | NBT alterado e verificado; recuperação completa o ledger/journal. |
| `after_ledger_commit` | Ledger COMMITTED; journal pendente; reexecução é no-op. |
| Restore `after_nbt_write` | Recuperação re-aplica ou completa; sem dupla devolução. |

## 5. Evidências de integridade

- Hashes SHA-256 registrados para original, backup e modificado em cada transação.
- Lock impede concorrência (teste `test_concurrency_lock`).
- Migração de ledger antigo preserva entradas e gera journals (`test_old_ledger_migration`).
- TP acima de 2^31 (2.996.220.978) preservado após prepare+restore (`test_tp_above_int_max_preserved_after_restore`).
- Idempotência comprovada: segunda execução de prepare/restore não altera o saldo.

## 6. Hashes dos JARs (antes e depois)

Os JARs funcionais não foram tocados em nenhuma etapa. Hashes idênticos:

| Arquivo | SHA-256 |
|---|---|
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` |
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | `cb1823108d8664a476a51931141760f2ad6ed53d3f5118a40afca69f0d48d5e3` |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | `bb7f4380574675073ccc73d80668ad4b82ff3e52cc250bdedb1526a94c0e31db` |

JARs originais (stock) também inalterados:

| Arquivo | SHA-256 |
|---|---|
| `DragonBlockC-v1.4.85.jar` | `be8c849ab107b1126018bc5b0d0d254d751129f70f3349261f1469f0c220dc9d` |
| `JRMCore-v1.3.51-original.jar` | `0614265d665b6e60456d460255c1488377cad1200ad6bd9444128d835fc28946` |
| `npcdbc-1.2.1-hotfix1.jar` | `1711c81fb2258eb9a66e3301ab46f85c90f2248cc2733b1ed5103cadfdb5a60e` |

## 7. Riscos residuais

- **Perda inevitável do excesso acima de 2^31 durante a janela stock:** o espelho `TAG_Int`
  não comporta valores acima de 2.147.483.647. O excesso é devolvido apenas quando o BigTP
  retorna (passo 4.4). Documentado em `ROLLBACK_PROCEDURE.md` §5.
- **Multiplayer não testado em ambiente real:** a suíte cobre o comportamento por arquivo,
  mas não foi exercitada com N jogadores simultâneos em servidor real.
- **Resolução manual de `SUSPECT`:** transações em estado `SUSPECT` exigem intervenção
  humana; o sistema não tenta resolver automaticamente (por segurança).
- **Backup externo não automatizado:** o procedimento assume que o operador copia
  `bigtp_rollback_backup/` junto com o mundo em caso de migração de servidor.

## 8. Veredito final

**APROVADO COM RESSALVAS**

Todos os critérios transacionais foram atendidos e demonstrados por 18 testes automatizados
com arquivos reais e injeção de falha em 5 etapas. Não existem falhas críticas de perda,
duplicação ou corrupção de TP. As ressalvas listadas na seção 7 são limitações documentadas,
não falhas críticas. Nenhuma segurança absoluta é declarada sem evidência.