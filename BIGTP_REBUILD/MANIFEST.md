> **HISTÓRICO — SUPERADO PELA HOMOLOGAÇÃO FINAL DE 06/12/2026.** Hashes de `dist/` neste
> manifesto são da build inicial; os hashes finais homologados estão em `FINAL_HOMOLOGATION_REPORT.md`
> §I.1 e `FINAL_FREEZE_REPORT.md`.

# BigTP Rebuild — Manifesto de Artefatos e Procedência

**Gerado em:** 2026-11-20
**Escopo:** base de preservação, cópias de trabalho, dependências e saídas geradas nesta execução.

---

## 1. Ressalva de procedência — LEIA ANTES DE USAR

A procedência oficial dos três JARs de entrada **não está comprovada**. Os arquivos foram
selecionados na Fase 0 por coerência interna (nome, versão, tamanho, estrutura, `mcmod.info`
quando presente) e por SHA-256 estável e reprodutível.

O SHA-256 abaixo prova que **os arquivos não mudaram** desde a auditoria. Ele **não** prova que
os arquivos vieram de uma distribuição oficial do autor do mod.

Classificação: **candidato provável a original, origem não verificada formalmente.**
Não os trate como "autenticados".

---

## 2. JARs originais preservados (`originals/`)

| Arquivo | Bytes | SHA-256 | Situação |
|---|---:|---|---|
| `JRMCore-v1.3.51-original.jar` | 2.560.555 | `0614265D665B6E60456D460255C1488377CAD1200AD6BD9444128D835FC28946` | hash confere com o esperado |
| `DragonBlockC-v1.4.85.jar` | 15.187.123 | `BE8C849AB107B1126018BC5B0D0D254D751129F70F3349261F1469F0C220DC9D` | hash confere com o esperado |
| `npcdbc-1.2.1-hotfix1.jar` | 5.143.019 | `1711C81FB2258EB9A66E3301AB46F85C90F2248CC2733B1ED5103CADFDB5A60E` | hash confere com o esperado |

Verificação de integridade da movimentação:

- Hash calculado **antes** da movimentação: `logs/pre-move-sha256.txt`
- Hash calculado **depois** da movimentação: `logs/post-move-sha256.txt`
- Comparação: os três valores permaneceram idênticos. `cmp` byte a byte contra as cópias de
  trabalho também confirma identidade.

**Regra permanente:** `originals/` é somente leitura. Nenhum processo escreve nesse diretório.

---

## 3. Cópias de trabalho (`mods/`)

Criadas por `cp` a partir de `originals/`, byte a byte idênticas no momento da criação.

| Arquivo | SHA-256 | Igual a `originals/` |
|---|---|---|
| `JRMCore-v1.3.51.jar` | `0614265D...FC28946` | sim (`cmp` OK) |
| `DragonBlockC-v1.4.85.jar` | `BE8C849A...20DC9D` | sim (`cmp` OK) |
| `npcdbc-1.2.1-hotfix1.jar` | `1711C81F...FB5A60E` | sim (`cmp` OK) |

Estado atual: **as três cópias de `mods/` continuam não modificadas.** Todo o trabalho de patch
foi feito lendo `originals/` e escrevendo em `dist/`, o que é mais seguro e mantém `mods/`
disponível como segunda referência limpa.

---

## 4. Dependências (`dependencies/`)

Copiadas de `AUDITORIA_DBC/BigTP_Test_Server/mods/` sem mover nem alterar a origem.

| Arquivo | Bytes | SHA-256 |
|---|---:|---|
| `CustomNPCs-1.11.1.jar` | 23.639.526 | `C661850591B67C080B8D5A0B0A10E1763495FB564C6F471EB4CE7FB148856E3D` |
| `scala-compiler-2.11.1.jar` | 13.449.765 | `3AA616F5C56D2052FC5E3231F3E8CF1736F876CAFF0142A66096FC5B4DC87AE5` |
| `scala-library-2.11.1.jar` | 5.538.130 | `088BCB80F71B6E6A2A31D2FE7288C1FD64F19663CE281B924CDFAB3FB105F4F3` |
| `scala-reflect-2.11.1.jar` | 4.372.892 | `41938D1E89670979DD783102777A8B879999F4FB00A5B811B51C105B02A9D4F8` |

`mcmod.info` de `CustomNPCs-1.11.1.jar`: `modid=customnpcs`, nome `CustomNPC+`, versão `1.11.1`,
`mcversion=1.7.10`.

Nenhum outro mod do servidor antigo foi copiado. Nenhum outro foi necessário para compilar,
patchear ou verificar o trabalho desta execução.

Biblioteca de terceiros usada pela ferramenta de patch (não é código do BigTP): ASM 9.7.1,
em `tools/lib/`, hashes em `logs/asm-lib-sha256.txt`.

---

## 5. Artefatos gerados (`dist/`)

| Arquivo | Bytes | SHA-256 | Entrada |
|---|---:|---|---|
| `JRMCore-v1.3.51-bigtp-rebuild.jar` | 2.564.063 | `29DC1C7C903F93350A9E366BD184AB2AD8FCEB90472182823C541E9F29688CFF` | `originals/JRMCore-v1.3.51-original.jar` |
| `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` | 5.142.024 | `62580DF0206442FDE90138BB1DAD9731D89EED9C0FA78517DD9A96B38DAB5B7F` | `originals/npcdbc-1.2.1-hotfix1.jar` |
| `DragonBlockC-v1.4.85-bigtp-rebuild.jar` | 15.177.093 | `3FDBF8C51CBA94B9C72777D55618154834995FCE5C25450BF7043138DD09C54E` | `originals/DragonBlockC-v1.4.85.jar` |

`DragonBlockC` **não** tem sítio de armazenamento de TP (a varredura encontrou zero referências ao
NBT). Ele é patcheado apenas na exibição: 25 leituras formatadas em `DBCTalkGui` passaram a usar
`JRMCoreH.curTPLong:J`. Nenhuma classe dele referencia `bigtp.core`, então o runtime **não** é
injetado nesse JAR (a saída tem exatamente o mesmo número de entradas da entrada: 3303).

Propriedades das saídas:

- Nenhuma entrada original removida. Contagem de entradas do ZIP (inclui diretórios): JRMCore
  1013 → 1017, NPCDBC 1431 → 1435 (as 4 novas são `bigtp/core/*` em cada um); DBC 3303 → 3303.
- Entradas de diretório são preservadas na reconstrução, para não alterar o layout do arquivo.
- Nenhuma entrada existente foi renomeada, exceto as quatro classes internas do JRMCore que
  receberam transformação, sempre no mesmo caminho.
- Manifesto FML, `mcmod.info`, configurações de Mixin, refmaps e Access Transformers preservados
  byte a byte (o patcher copia toda entrada não transformada sem tocá-la).
- Bytecode dentro do limite Java 8 (major version 52).

---

## 6. Rastreabilidade das transformações

Cada transformação aplicada está descrita em `knowledge/07-arquitetura-nova.md` (seção de
decisões) e é emitida pelo patcher em tempo de execução com uma linha de log. O log completo de
uma execução bem-sucedida está em `logs/patch.log`.

O patcher:

1. valida o SHA-256 da entrada contra a baseline declarada;
2. recusa entrada que já contenha `bigtp/core/TpAccess.class` (patch duplicado);
3. recusa classe-alvo ausente;
4. recusa sobrescrever arquivo de saída existente;
5. aborta sem gerar saída quando qualquer regra não corresponde exatamente ao bytecode esperado.

---

## 7. O que este manifesto NÃO afirma

- Não afirma autenticidade oficial dos JARs de entrada.
- Não afirma que os JARs de `dist/` funcionam em jogo: **nenhum cliente ou servidor Minecraft foi
  iniciado nesta execução**.
- Não afirma compatibilidade com CustomNPCs além de que os JARs de dependência foram preservados
  e que nenhuma de suas classes foi tocada.
