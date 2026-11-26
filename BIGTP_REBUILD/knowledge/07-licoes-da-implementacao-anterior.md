# 07 — Lições da implementação anterior

Esta página é **análise de documentos da referência funcional**, não transcrição de código.
Cada afirmação é marcada com o estado de evidência usado no projeto.

Legenda: **COMPROVADO** (artefato/log verificável) · **INDÍCIO** (relatório coerente, sem
artefato) · **HIPÓTESE** · **NÃO TESTADO** · **BLOQUEADO**.

---

## 1. O que os documentos antigos declaram

| Declaração | Onde | Evidência real | Estado |
|---|---|---|---|
| 116 callsites de TP no total (78 JRMCore + 38 DBC + 4 NPCDBC) | `GPT_CONTEXT_PACKAGE.md`, `bigtp/analysis/*.csv` | CSV existe; contagem não reconcilia com o bytecode original (54 + 0 + 2) | **DIVERGENTE** |
| 121/121 testes unitários PASS | `GPT_CONTEXT_PACKAGE.md` | relatório; binários de teste existem em `build/test-classes` | **INDÍCIO** |
| Testes in-game não executados | `GPT_CONTEXT_PACKAGE.md`, `TESTE_INTEGRACAO.md` | o próprio documento diz "NÃO EXECUTADO NESTE AMBIENTE" | **COMPROVADO** (que não foram feitos) |
| Pacote `JRMCorePTpSync` com ID 22 registrado | `TESTE_INTEGRACAO.md` | instrução de teste, não log | **NÃO TESTADO** |
| JARs de dist com hashes em `SHA256SUMS.txt` | `dist/1.1.1`, `1.1.2` | hashes internos não batem com os JARs presentes em `dist/1.1.1` | **DIVERGENTE** |
| Manifest de 1.1.2 diz `Implementation-Version 1.1.1` | Fase 0, item 4.1 | inconsistência observada | **COMPROVADO** |
| `DuplicateModsFoundException` em inicializações com dois JARs do mesmo mod id | Fase 0 / logs | falha de instalação, não de código | **COMPROVADO para aquelas execuções** |

---

## 2. Soluções que os relatórios indicam ter funcionado

- **Espelho int + autoridade long.** A separação entre valor autoritativo de 64 bits e campo
  legado de 32 bits é a ideia central. Esta execução chegou à mesma conclusão por análise
  independente do bytecode, mas com um mecanismo diferente (delta em vez de reescrita de
  aritmética). **INDÍCIO** de que funcionou; **não testado em jogo**.
- **Pacote próprio de sincronização.** A implementação anterior adicionou um pacote
  (`JRMCorePTpSync`) em vez de estender o `PStats2` existente. Esta execução faz o oposto:
  estende o pacote que já existe e já é registrado pelo próprio mod. Menos peças novas, menos
  risco de registro duplicado. **Decisão nova, não cópia.**
- **Fail-fast no patcher.** A implementação anterior declara verificação de entrada
  transacional. Adotado como princípio e implementado de forma independente.

---

## 3. Soluções que os relatórios indicam ter falhado

| Tentativa | Sintoma registrado | Causa provável | Como a nova implementação evita |
|---|---|---|---|
| `*-tp-long`, `*-maxTP`, `*-bignum`, `*-6class` (muitas variantes em `artifacts/`) | várias builds, nenhuma declarada aprovada em jogo | escopo grande demais por iteração | patch set pequeno, verificável, com regras que falham alto |
| `maxTP` patch (subir só o teto) | não resolve 64 bits | `getMaxTP` é `int`; o teto não é o gargalo real | teto mantido; autoridade mudou de tipo |
| Reescrever 116 sítios individualmente | fragilidade, refactors constantes | contagem inflada e sítios mal classificados | 54 sítios reais, 4 formas, substituição por descritor |
| Misturar JARs de builds diferentes na pasta `mods` | `DuplicateModsFoundException` | instalação, não código | regra de 1 JAR por mod id, registrada no README |

Nenhuma dessas conclusões foi usada como prova de que o novo código está correto. Elas informaram
**o que não repetir**.

---

## 4. Problemas de ambiente que não são defeito do BigTP

| Problema | Evidência | Classificação |
|---|---|---|
| `object scala in compiler mirror not found` com Java 8u503 | logs do servidor de teste, relatado na Fase 0 | ambiente / CustomNPCs Scala, **não** TP |
| Erros de consulta de status a `localhost:25565` | logs históricos | ping/handshake, **não** TP |
| `VerifyJar` falhando em JARs originais também | `GPT_CONTEXT_PACKAGE.md` §Limitações | classpath MCP incompleto, **não** regressão |

Estes itens **não** foram atribuídos ao patch.

---

## 5. Divergências que a nova base corrigiu na prática

| Divergência | Situação agora |
|---|---|
| Contagem de sítios 116 vs 56 | medida e documentada em `02-mapa-de-sites-jrmcore.md`, com TSV reproduzível |
| "DBC tem 38 sítios" | **zero** sítios no DBC 1.4.85; DBC usa a API do JRMCore |
| "`JRMCorePacHanC` não patchado" | não precisa: ele recebe `curTP` pronto do pacote |
| Hashes de `SHA256SUMS.txt` inconsistentes com os JARs | nova base calcula e registra tudo em `logs/*-sha256.txt` e `MANIFEST.md` |
| Pacote novo ID 22 vs pacote existente | `PStats2` estendido, sem novo registro |

---

## 6. O que ainda falta provar (herdado como risco)

1. Que o `PStats2` com payload de 64 bits trafega corretamente entre cliente e servidor
   **com o mesmo JAR nos dois lados**. Se um cliente tiver o JAR antigo, o `readLong` vai ler
   lixo. Isso é uma mudança de protocolo incompatível e precisa ser tratada na instalação.
2. Que a migração roda antes de qualquer leitura de TP na primeira entrada do jogador.
3. Que `EntityPlayer.clone`/respawn preserva `pres.jrmcTpL` exatamente como preserva
   `pres.jrmcTpint`.
4. Que nenhum mixin do NPCDBC reescreve `DBCData.saveFromNBT` de um jeito que anule o patch.

Todos ficam como **NOT TESTED** e estão listados em `06-testes.md`.

---

## 7. Regra de leitura desta documentação

Nenhum número desta base foi copiado de relatório anterior. Contagens, descritores e fluxos
vieram do bytecode em `originals/`. Onde um relatório antigo divergiu, a divergência está
registrada acima em vez de silenciada.
