# Procedimento de rollback testado — NanatsuCore (BigTP → build stock)

Documento gerado em 2026-12-06. Testado em ambiente real (servidor dedicado + cliente real)
na porta 25568, com o playerdata de `TestPlayer` (saldo 2.996.220.978, acima de 2^31).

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

Conclusão: a perda de TP acima de 2^31 durante a janela stock é **inevitável** (o espelho
não cabe), mas a **divergência e o dupe são evitáveis** com a sequência abaixo.

## 3. Procedimento (obrigatório, nesta ordem)

### 3.1 Antes de desligar o BigTP (preparação)

```bash
python BIGTP_REBUILD/tools/rollback_prepare.py --world <servidor>
```

- Cria `bigtp_rollback_backup/` com cópia dos `.dat` e `ledger.json`.
- Para cada playerdata: grava `jrmcTpint = min(saldo, 2147483647)`, remove `jrmcTpL`
  e `jrmcTplong` (este último tem precedência na migração e reintroduziria a autoridade).
- Use `--dry-run` para conferir antes de gravar.
- **Não pule este passo.** Sem ele, o BigTP ao retornar usa a autoridade antiga.

### 3.2 Downgrade (instalar a build stock)

1. Parar o servidor (`stop` via RCON — grava o playerdata).
2. Substituir os três JARs pelos de `BIGTP_REBUILD/originals/`:
   - `JRMCore-v1.3.51-original.jar`
   - `npcdbc-1.2.1-hotfix1.jar`
   - `DragonBlockC-v1.4.85.jar`
3. Rodar `bash BIGTP_REBUILD/tools/check_mods_duplicados.sh` (sem duplicatas).
4. Subir o servidor stock.

### 3.3 Durante a janela stock

- O jogador vê no máximo `2.147.483.647`. O excesso acima de 2^31 está guardado no ledger.
- Ganhos/gastos de TP durante essa janela são preservados **apenas se** o passo 3.1 foi
  feito (autoridade removida → BigTP migrará do espelho ao retornar).

### 3.4 Antes de religar o BigTP (restauração)

```bash
python BIGTP_REBUILD/tools/rollback_restore.py --world <servidor>
```

- Soma o excesso guardado: `jrmcTpL = espelho_atual + excesso`.
- Rode **antes** de qualquer jogador entrar (a primeira leitura do BigTP migra o espelho
  para a autoridade; o excesso precisa estar somado antes disso).
- Idempotente: a entrada do ledger é marcada como restaurada e não é aplicada duas vezes.
- Use `--dry-run` para conferir.

### 3.5 Reinstalar o BigTP

1. Parar o servidor stock (`stop` via RCON).
2. Restaurar os três JARs do BigTP (`*-bigtp-rebuild.jar`).
3. `check_mods_duplicados.sh`.
4. Subir.

## 4. Limitações conhecidas

- **Perda inevitável:** TP acima de `2.147.483.647` não é representável na build stock.
  O jogador fica limitado a esse teto durante a janela stock; o excesso é devolvido apenas
  quando o BigTP retorna (passo 3.4).
- O procedimento foi testado com **um** jogador e **um** mundo. Multiplayer (vários
  playerdata) não foi exercitado, mas o script itera sobre todos os `.dat` em
  `playerdata/`.
- O ledger é por mundo. Copie `bigtp_rollback_backup/` junto com o mundo se for migrar
  o servidor.
- Teste de carga multiplayer continua fora de escopo (instrução do projeto).

## 5. Ferramentas

- `BIGTP_REBUILD/tools/bigtp_nbt.py` — leitor/escritor NBT tipado (preserva TAG_Int vs TAG_Long).
- `BIGTP_REBUILD/tools/rollback_prepare.py` — passo 3.1.
- `BIGTP_REBUILD/tools/rollback_restore.py` — passo 3.4.
- Evidência bruta: `AUDITORIA_DBC/ROLLBACK_TEST_Server/` (servidor de teste, porta 25568).