# 00 — Índice da base de conhecimento

Documentação técnica da nova implementação do BigTP. Todo número aqui foi medido no bytecode de
`BIGTP_REBUILD/originals/`, não herdado de relatórios anteriores.

## Legenda de evidência

| Marca | Significado |
|---|---|
| **COMPROVADO** | há artefato reproduzível: bytecode, hash, log ou saída de ferramenta |
| **INDÍCIO** | relatório coerente sem artefato direto |
| **HIPÓTESE** | inferência declarada, não verificada |
| **NÃO TESTADO** | não foi executado |
| **BLOQUEADO** | depende de ambiente indisponível (jogo, Forge, classpath MCP) |

## Ordem de leitura

| # | Documento | Para quem |
|---|---|---|
| 01 | [`01-armazenamento-e-dados.md`](01-armazenamento-e-dados.md) | formato NBT, limites numéricos, migração |
| 02 | [`02-mapa-de-sites-jrmcore.md`](02-mapa-de-sites-jrmcore.md) | inventário completo dos 56 sítios com classificação |
| 03 | [`03-jrmcore-fluxo-e-rede.md`](03-jrmcore-fluxo-e-rede.md) | classes, descritores, comando, pacote, HUD |
| 04 | [`04-npcdbc-e-dbc.md`](04-npcdbc-e-dbc.md) | integração com NPCDBC e Dragon Block C |
| 05 | [`05-arquitetura-nova.md`](05-arquitetura-nova.md) | a solução: decisões, patch set, garantias, limites |
| 06 | [`06-testes.md`](06-testes.md) | o que foi executado, com resultados reais |
| 07 | [`07-licoes-da-implementacao-anterior.md`](07-licoes-da-implementacao-anterior.md) | o que a referência antiga ensinou e onde divergiu |
| 08 | [`08-hud-e-validacao-visual.md`](08-hud-e-validacao-visual.md) | HUD de 64 bits e a lista do que falta ver na tela |
| 09 | [`09-validacao-em-jogo.md`](09-validacao-em-jogo.md) | Roteiro de teste em servidor descartável + checklist aberta |
| 10 | [`10-protocolo-e-validacao.md`](10-protocolo-e-validacao.md) | cabeçalho de protocolo do pacote, tamanho do frame, validação de entrada, limites |

Roteiro de homologação com um jogador (nada executado em jogo):
[`../HOMOLOGATION_SINGLE_PLAYER.md`](../HOMOLOGATION_SINGLE_PLAYER.md).

## Resumo de uma página

**Problema.** `pres.jrmcTpint` é `TAG_Int`. `getMaxTP()` retorna 2.000.000.000. O comando
`/jrmctp` já calcula em `long` mas faz `l2i` antes de gravar. Resultado: 32 bits de facto.

**Solução.** Autoridade em `pres.jrmcTpL` (`TAG_Long`). `jrmcTpint` vira espelho saturado em
`Integer.MAX_VALUE`. Escritas legadas de `int` são reinterpretadas como **delta** contra o
espelho, o que preserva os 54 sítios de aritmética original sem reescrevê-los. Ganhos explícitos
(`/jrmctp`, regen, coleta) usam `long` de ponta a ponta. Pacote `JRMCorePStats2` passa a carregar
`long`.

**Superfície.** 54 sítios em JRMCore (16 métodos), 2 em NPCDBC, 0 em Dragon Block C; mais 35
sítios de **leitura para exibição** nas cinco telas (`knowledge/08`).

**Estado.** Runtime implementado e testado isoladamente (29/29). JARs gerados e verificados
estruturalmente (24/24). **Nenhum teste em jogo foi executado.**

## Artefatos de apoio

| Arquivo | Conteúdo |
|---|---|
| `MANIFEST.md` | hashes, procedência, ressalva de autenticidade |
| `logs/disasm/` | disassembly `javap -c` das classes relevantes |
| `logs/pre-move-sha256.txt`, `logs/post-move-sha256.txt` | integridade da movimentação |
| `logs/dependencies-sha256.txt` | inventário das dependências |
| `logs/asm-lib-sha256.txt` | biblioteca ASM usada pelas ferramentas |
| `build/sites-jrmcore.tsv` | inventário bruto dos sítios de TP |
| `build/sites-npcdbc.tsv`, `build/sites-dbc.tsv` | idem, para NPCDBC e DBC |

## Regra de independência cumprida

Nenhuma classe, método, corpo, patcher, script, lista de sítios ou teste da implementação antiga
foi copiado ou adaptado. As descobertas foram reobtidas por análise do bytecode original. A
referência antiga foi usada apenas como fonte de perguntas — não de respostas prontas.
