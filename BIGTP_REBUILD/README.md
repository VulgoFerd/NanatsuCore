> **HISTÓRICO — SUPERADO PELA HOMOLOGAÇÃO FINAL DE 06/12/2026.** Este README descreve o estado
> inicial do projeto. A referência atual é `FINAL_HOMOLOGATION_REPORT.md` e `FINAL_FREEZE_REPORT.md`.

# BIGTP_REBUILD — nova implementação do BigTP

Reimplementação independente do BigTP para **Minecraft 1.7.10 / Forge 10.13.4.1614 / Java 8**,
construída a partir dos JARs originais de JRMCore 1.3.51, Dragon Block C 1.4.85 e NPCDBC
1.2.1-hotfix1.

Objetivo: permitir TP acima de `Integer.MAX_VALUE` (até `Long.MAX_VALUE`,
`9.223.372.036.854.775.807`) sem quebrar os sistemas antigos.

---

## Estado atual, sem enfeite

| Item | Situação |
|---|---|
| Base preservada e verificada por hash | feito |
| Inventário completo dos sítios de TP no bytecode | feito (54 + 2 + 0) |
| Runtime de 64 bits (`bigtp.core`) + regras do patcher | implementado, 29/29 testes unitários PASS |
| Patcher + verificador independentes | implementados |
| JRMCore patcheado | gerado e verificado estruturalmente (31/31) |
| NPCDBC patcheado | gerado e verificado estruturalmente (10/10) |
| Dragon Block C | patcheado só na exibição (10/10), sem runtime injetado |
| HUD lendo valor > 2.147.483.647 | implementado em 35 sítios de desenho |
| **Teste em jogo** | **NÃO EXECUTADO** |
| **Validação visual do HUD** | **NÃO FEITA** — lista em `knowledge/08` |

Nada aqui foi validado dentro do Minecraft. O que existe é: bytecode válido, contrato presente,
lógica de armazenamento testada isoladamente.

---

## Estrutura

```text
BIGTP_REBUILD/
├── originals/      JARs originais preservados — NUNCA escrever aqui
├── mods/           cópias de trabalho dos três JARs
├── dependencies/   CustomNPCs 1.11.1 + Scala 2.11.1
├── knowledge/      documentação técnica (comece por 00-INDICE.md)
├── src/            runtime (bigtp.core), stubs de compilação
├── src/patcher/    patcher ASM, verificador, diagnóstico
├── tools/          scanner de sítios, libs ASM, build.sh
├── tests/          suíte offline (sem dependências externas)
├── build/          artefatos intermediários (classes, TSVs, disassembly)
├── dist/           JARs gerados
├── logs/           hashes, dumps, logs de execução
├── MANIFEST.md     procedência, hashes e ressalvas
└── README.md       este arquivo
```

---

## Como construir

```bash
bash tools/build.sh
```

O script valida os hashes de `originals/`, compila com alvo Java 8, roda os testes unitários,
gera os dois JARs e roda o verificador. Ele **nunca** escreve em `originals/`.

Os JARs são patchados em `build/staging/` e só são movidos para `dist/` depois de o
verificador passar. Isso torna o script idempotente sem jamais pedir ao patcher que
sobrescreva algo: uma segunda execução funciona, e uma falha em qualquer etapa deixa o
`dist/` anterior intacto em vez de apagá-lo.

O `TpPatcher` **continua recusando** escrever sobre um arquivo existente — a proteção vale
para invocações manuais, que precisam apagar a saída antes. O `TpVerifier` recebe o JAR
patchado como primeiro argumento e o original como segundo.

Requisitos: `javac` 17 no PATH (produz bytecode 52) e `java` 8 para executar.

### Execução manual das ferramentas

```bash
ASM="tools/lib/asm-9.7.1.jar;tools/lib/asm-tree-9.7.1.jar;tools/lib/asm-commons-9.7.1.jar;tools/lib/asm-analysis-9.7.1.jar;tools/lib/asm-util-9.7.1.jar"

# inventário de sítios (read-only)
java -cp "build/tool-classes;$ASM" bigtp.scan.TpSiteScanner \
     originals/JRMCore-v1.3.51-original.jar build/sites-jrmcore.tsv jrmcTpint

# patch
java -cp "build/patcher-classes;build/classes;build/stub-classes;$ASM" bigtp.patcher.TpPatcher \
     originals/JRMCore-v1.3.51-original.jar dist/JRMCore-v1.3.51-bigtp-rebuild.jar \
     0614265D665B6E60456D460255C1488377CAD1200AD6BD9444128D835FC28946 build/classes

# verificação
java -cp "build/patcher-classes;$ASM" bigtp.patcher.TpVerifier \
     dist/JRMCore-v1.3.51-bigtp-rebuild.jar originals/JRMCore-v1.3.51-original.jar
```

---

## A ideia em uma frase

O espelho `int` (`jrmcTpint`) continua sendo o que o jogo lê; a autoridade `long` (`jrmcTpL`)
é o que o jogo altera. Toda escrita legada de `int` é reinterpretada como **delta** contra o
espelho, o que mantém intactos os 54 sítios originais de aritmética e ainda assim preserva um
saldo de 64 bits.

Detalhes, incluindo o argumento de correção e as limitações, em
`knowledge/05-arquitetura-nova.md`.

---

## Instalação (quando houver teste em jogo)

1. Use **um** JAR por mod id. Dois JARs do mesmo mod derrubam o FML
   (`DuplicateModsFoundException`).
2. Cliente **e** servidor precisam do mesmo `JRMCore-v1.3.51-bigtp-rebuild.jar`. O formato do
   pacote de stats mudou de `int` para `long`; cliente antigo com servidor novo lê lixo.
3. `DragonBlockC-v1.4.85-bigtp-rebuild.jar` substitui o DBC original. A única mudança é o HUD;
   sem este JAR o número volta a saturar em 2.147.483.647.
4. `npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar` substitui o NPCDBC original.
5. CustomNPCs 1.11.1 e os três JARs Scala continuam necessários.
6. Os **três** JARs andam juntos. `DBCTalkGui` patcheado sobre JRMCore não patcheado lança
   `NoSuchFieldError` no primeiro desenho, porque `curTPLong` não existe lá.

**Faça backup do mundo antes.** Nada disso foi testado em jogo.

---

## Regras do diretório

- `originals/` é somente leitura, para sempre.
- Toda alteração de bytecode é feita por `bigtp.patcher.TpPatcher` e registrada em log.
- Nenhuma classe de `src/stubs` é empacotada em `dist/`.
- Nenhum JAR modificado da implementação anterior é usado como entrada.
