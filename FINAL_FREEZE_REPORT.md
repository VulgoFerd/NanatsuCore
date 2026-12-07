# Relatório final de congelamento — NanatsuCore / BigTP

Data: 2026-12-06 · Repositório: `VulgoFerd/NanatsuCore` · Branch: `master`

## A. Estado do repositório

- **Commit inicial (base obrigatória):** `dadb789105b834f0a4ed706ebe432fcab9fbe23e`.
- **HEAD de referência desta rodada:** `8acfdc814ec28dafd73923289ab9a38eb638b090`.
- **Commit final:** o commit que contém este arquivo (ver `git log -1 --format=%H`).
- **Branch:** `master`.
- **Arquivos alterados nesta rodada (4):** `BIGTP_REBUILD/tools/tests/test_rollback.py`,
  `FINAL_FREEZE_REPORT.md`, `INSTALLATION_AND_ROLLBACK.md`,
  `ROLLBACK_SECURITY_AUDIT.md`.
- **Arquivos removidos:** nenhum.
- **JARs finais / binários:** nenhum alterado (ver §D).

## B. Correções realizadas

1. **Hashes contraditórios em `INSTALLATION_AND_ROLLBACK.md` §1**
   - Problema: hashes/tamanhos antigos de JRMCore (`ba14cbf6…`, 2.582.928 B) e NPCDBC
     (`ad395c04…`, 5.160.291 B).
   - Evidência: `sha256sum` dos JARs em `BIGTP_REBUILD/dist/`.
   - Solução: §1 atualizada com os hashes finais homologados; nota de superação adicionada.
   - Arquivos: `INSTALLATION_AND_ROLLBACK.md`.

2. **Comentário de `TpIngress.java`**
   - Problema: o comentário afirmava que o valor da recompensa é calculado pelo cliente.
   - Evidência: bytecode de `handleData` no JAR final (offsets 587–993): o valor nasce do
     servidor via `JRMCoreConfig.ssc` (`parseInt(sscEntry.substring(2))`); o cliente envia apenas o
     código de compra e o tipo 80.
   - Solução: somente o comentário foi corrigido; nenhuma alteração funcional.
   - Arquivos: `BIGTP_REBUILD/src/main/java/bigtp/core/TpIngress.java`.

3. **Rollback: segunda `prepare` rejeitada sem mensagem clara**
   - Problema: após um ciclo concluído, uma segunda `prepare` era rejeitada com
     `InconsistentState` genérica ("ledger incompativel ... (NBT nao no estado preparado)").
   - Evidência: leitura de `rollback_prepare.py` + `bigtp_journal.py`.
   - Decisão: **Alternativa B (ciclo único formal)** — menor risco operacional; não se implementou
     histórico independente por transação.
   - Solução: pré-verificação em `prepare_world` que levanta `InconsistentState` com mensagem
     "ciclo unico: ... ja foi restaurado em ciclo anterior" **antes** de qualquer escrita.
   - Arquivos: `BIGTP_REBUILD/tools/rollback_prepare.py`.

4. **Teste automatizado do segundo ciclo**
   - Adicionado `TestSingleCycle` (2 testes): rejeição clara do segundo `prepare` e ausência de
     modificação em playerdata, ledger, backup e diretório.
   - Arquivos: `BIGTP_REBUILD/tools/tests/test_rollback.py`.

5. **Higiene documental (rodada anterior)**
   - Banners "HISTÓRICO — SUPERADO PELA HOMOLOGAÇÃO FINAL DE 06/12/2026" adicionados a
     `FINAL_RELEASE_REPORT.md`, `TEST_RESULTS.md`, `HOMOLOGATION_SINGLE_PLAYER.md`,
     `BIGTP_REBUILD/README.md`, `BIGTP_REBUILD/MANIFEST.md`.
   - `REMAINING_RISKS.md` aponta para este relatório.
   - `INSTALLATION_AND_ROLLBACK.md` ganhou §6.1 (limitação formal de ciclo único).

6. **Rodada final (2026-12-06) — correção do dry-run e ciclo único**
   - Problema: `prepare --dry-run` retornava antes da verificação de ciclo único, podendo
     indicar que a preparação seria permitida após um ciclo concluído (divergência com o
     fluxo normal).
   - Solução: `_cycle_completed(ledger)` (somente leitura) aplicado ao dry-run e ao fluxo
     normal; pre-check antes de qualquer escrita + revalidação sob lock (concorrência).
     Mensagem padronizada: "REJEITADO — ciclo único já concluído para este mundo. Uma nova
     preparação não é suportada." Dry-run não lança exceção e não escreve.
   - Recuperação de transações interrompidas preservada: a rejeição aplica-se apenas a um
     ciclo completamente concluído (sem transações pendentes). `restored=True` isolado não
     bloqueia recuperação legítima (restore parcial).
   - Arquivos: `BIGTP_REBUILD/tools/rollback_prepare.py`.

7. **Testes adicionados (rodada final)**
   - `TestSingleCycle` ampliado de 6 para 8 testes: dry-run da primeira preparação permitida;
     dry-run da segunda rejeitada; rejeição completa (integridade de todos os arquivos,
     journals, locks, diretórios, temporários); recuperação de prepare interrompido permite
     nova prepare; recuperação de restore interrompido rejeita nova prepare; rejeição normal;
     exclusão mútua do lock; corrida determinística entre pré-check e aquisição do lock
     (processo B executa restore real, revalidação de A detecta ciclo concluído e rejeita).
   - Arquivos: `BIGTP_REBUILD/tools/tests/test_rollback.py`.

## C. Rollback

- **Decisão sobre múltiplos ciclos:** Alternativa B — ciclo único formal por instância/cópia do mundo. Um
  segundo `prepare` após restore concluído é rejeitado com `InconsistentState` antes de qualquer
  escrita. Justificativa: evitar complexidade (TXID por transação, backups independentes,
  recuperação individual) que aumentaria o risco de corrupção do ledger sem benefício operacional
  comprovado.
- **Suíte Python:** `python -m unittest discover -s BIGTP_REBUILD/tools/tests -p "test_rollback.py"`
  → **57 testes, 0 falhas, 0 erros, exit 0**, 6.006 s (após a correção).
- **Testes de segurança:** cobertos pela suíte existente — prepare/restore normais, idempotência,
  LONG acima de 2.147.483.647, ganho/gasto, integridade de backup, hash incorreto, ledger
  corrompido, lock existente, tags NBT inválidas, interrupção antes/depois da gravação do NBT,
  recuperação após crash, ledger legado, rejeição de operações incompatíveis, ciclo repetido.
  Resultado: OK.
- **Dry-run (somente leitura):** `TestDryRunReadOnly` (7 testes) + `TestDryRunParent` (2 testes)
  comparam SHA-256 e listagem de diretório antes/depois de `prepare --dry-run` e
  `restore --dry-run`, inclusive com transação pendente e playerdata/ledger inválidos.
  Resultado: nenhum arquivo criado, removido ou alterado; nenhum hash modificado.
- **Hashes antes/depois do dry-run:** inalterados (SHA-256 por arquivo).
- **Limitações restantes:** ciclo único formal (documentado); resolução manual de estado `SUSPECT`;
  backup externo não automatizado; perda do excesso acima de INT_MAX durante a janela stock
  (inerente ao espelho INT).

## D. Artefatos finais

| Arquivo | SHA-256 | Tamanho (bytes) |
|---|---|---:|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | `7417de264454227a0cd33b3f7edc699ced256112fa7a85c22c772fb8f506e0e9` | 2.583.343 |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | `45901c199a49c533992eea58bf51187ac342236c46ecd386e7ef775bb19598c0` | 5.160.642 |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | `3fdbf8c51cba94b9c72777d55618154834995fce5c25450bf7043138dd09c54e` | 15.177.093 |

Confirmação de integridade: hashes idênticos aos da homologação final de 06/12/2026
(`FINAL_HOMOLOGATION_REPORT.md` §A.2 / §I.1). Nenhum JAR foi alterado nesta missão.

## E. Build

- **Pré-requisitos:** Java 8 (execução), `javac` 17 (compilação, alvo `--release 8`), ASM 9.7.1
  (`BIGTP_REBUILD/tools/lib/`), os três JARs originais em `BIGTP_REBUILD/originals/`.
- **Dependências dos originais:** `originals/` não está no Git. Os scripts de rebuild dependem dos
  JARs originais de entrada (JRMCore, NPCDBC, DragonBlockC), legalmente obtidos pelo operador.
  Hashes esperados documentados em `BIGTP_REBUILD/MANIFEST.md` §2.
- **Procedimento de rebuild:** `bash BIGTP_REBUILD/tools/build.sh` (valida hashes, compila, roda
  testes, patcha em `build/staging/`, verifica, move para `dist/`). Idempotente; não escreve em
  `originals/`.
- **Limitações de um clone limpo:** sem os JARs originais em `originals/`, o build não é
  reproduzível a partir de um clone limpo. A distribuição dos JARs finais já homologados
  (`dist/`) permanece válida e verificável pelos hashes acima.

## F. Homologação

- **Testes automatizados (Java offline):** 95 casos (suíte `TestRunner`), 0 falhas, com
  `-Xverify:all` (build de 2026-12-06). Grupos: store, migrate, ingress, protocol, log, access,
  guard/patch, cost, round, parity.
- **Testes automatizados (Python):** 57 casos em `test_rollback.py`, 0 falhas (rollback,
  integridade, dry-run, recuperação, ciclo único, concorrência).
- **Testes de integração (bytecode):** `TpVerifier` — JRMCore 55/0, NPCDBC 11/0, DragonBlockC 11/0.
- **Testes dentro do jogo (cliente/servidor, 1 jogador):** executados em 2026-12-05/06 — boot,
  login, `/jrmctp` ganho/gasto, LONG acima de 2^31, persistência, logout/reconexão/restart,
  AM2 transformação/efeitos, compras de atributo 1/10/100/1000, compra de técnica, conjuração AM2,
  modpack de 34 mods. Detalhes em `FINAL_HOMOLOGATION_REPORT.md` §C/I.
- **Testes multiplayer:** não realizados em carga. O núcleo foi homologado funcionalmente nas
  condições documentadas; a capacidade sob alta concorrência não foi medida (ver `REMAINING_RISKS.md`
  B3/R5). Não se promete estabilidade para N jogadores.
- **Testes de carga:** não realizados (fora de escopo por instrução; hardware não comporta).

## G. Riscos restantes

- **Bloqueador:** nenhum.
- **Importante:**
  - `jrmcTpint` é `int` e satura em 2.147.483.647; telas que leiam só o espelho mostram o teto.
  - Seis mods client-only não sobem em servidor dedicado (limitação do pacote).
  - Conflitos de terceiros conhecidos: `AM2_at.cfg` ausente, `NPCDBCLateMixins` rejeitado como
    plugin, id de encantamento 100 (CustomNPCs × AM2).
  - Procedência histórica dos JARs originais não comprovada (apenas integridade/reprodutibilidade).
  - Rollback suporta ciclo único por instância/cópia do mundo (documentado).
  - Migração de playerdata testada em cópia, não no mundo ativo.
- **Informativo:**
  - `setCompat(jrmcTpint)` regrava o espelho saturado a cada ~1 s com `before=0` (cópia própria
    do npcdbc/GUI); sem impacto no saldo autoritativo.
  - AM2 não registra conjurações individuais em log.
  - `-Dbigtp.log=0` testado apenas em JVM de teste.

## H. Veredito final

**APROVADO COM LIMITAÇÕES DOCUMENTADAS**

Justificativa: os JARs finais permanecem byte a byte inalterados (hashes conferem com a
homologação de 06/12/2026); a suíte Python (57 testes) e a suíte Java (95 casos) passam; o
dry-run foi validado como somente leitura e consistente com o fluxo normal; a divergência do
`TpIngress` foi investigada e é exclusivamente documental (corrigida no comentário); a
limitação de ciclos do rollback foi formalmente documentada e testada, incluindo integridade
da rejeição e recuperação de transações interrompidas; as limitações de multiplayer/carga
estão descritas honestamente. Não existem bloqueadores conhecidos. As limitações restantes
são inerentes ao escopo e estão registradas, não ocultadas.