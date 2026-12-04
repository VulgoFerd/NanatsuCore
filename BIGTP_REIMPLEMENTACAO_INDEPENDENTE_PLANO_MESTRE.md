# BigTP — Plano Mestre de Reimplementação Independente

**Projeto:** NanatsuCore / BigTP  
**Repositório de referência:** https://github.com/VulgoFerd/NanatsuCore  
**Estratégia:** reconstruir a solução a partir dos JARs originais, usando a implementação funcional atual somente como fonte de conhecimento e evidência.  
**Estado:** plano de engenharia; não autoriza implementação, patch, instalação ou publicação por si só.

---

## 1. Decisão central do projeto

O BigTP será reimplementado do zero sobre cópias comprovadamente originais dos mods-alvo.

A implementação atual que já funciona será preservada como **referência histórica e técnica**. Ela não será a base de código da nova implementação.

A equipe deve separar rigorosamente três coisas:

1. **Base original:** JARs limpos e identificados de JRMCore, Dragon Block C e NPCDBC. São os únicos JARs de entrada autorizados para a nova implementação.
2. **Referência funcional:** código, patchers, JARs modificados, relatórios, logs e testes do BigTP atual. Servem para aprender o que foi descoberto, quais problemas apareceram, quais hipóteses falharam e quais resultados foram observados.
3. **Nova implementação:** código, ferramentas, testes, patcher e JARs produzidos independentemente. Devem ser criados em um espaço isolado e não podem nascer de cópias ou adaptações do código da referência funcional.

**Princípio obrigatório: reutilizar conhecimento, não reutilizar implementação.**

Não basta renomear classes, reorganizar pacotes, reescrever superficialmente ou copiar a lógica antiga para arquivos novos. Isso continua sendo reaproveitamento de implementação e não atende ao objetivo.

## 2. Resultado esperado

Criar uma nova versão do BigTP que remova corretamente o limite de TP de 32 bits, preservando a compatibilidade necessária com os mods e com o ambiente definido neste documento.

A nova versão precisa demonstrar, por testes independentes, que funciona em:

- armazenamento e leitura do TP;
- ganhos, gastos, comparações e cálculos;
- persistência em NBT e migração de dados antigos;
- sincronização servidor-cliente;
- interface, HUD, comandos e mecânicas que utilizem TP;
- integração com NPCDBC e dependências efetivamente necessárias;
- cliente, servidor integrado e servidor dedicado;
- saves antigos e novos;
- reinicialização e reconexão.

A meta não é reproduzir a arquitetura da versão antiga. A meta é satisfazer os requisitos do jogo com a menor solução nova, verificável e sustentável.

## 3. Ambiente-alvo congelado

Não alterar esta matriz sem autorização explícita do usuário:

| Componente | Versão-alvo |
|---|---|
| Minecraft | 1.7.10 |
| Forge | 10.13.4.1614 |
| Java de execução | Java 8 |
| JRMCore | 1.3.51 |
| Dragon Block C | 1.4.85 |
| NPCDBC | 1.2.1 hotfix1 |
| CustomNPCs / CustomNPC+ | Identificar a distribuição e versão exatas presentes no ambiente; não presumir equivalência entre forks |

Ferramentas de compilação podem exigir outro JDK, mas qualquer classe entregue ao jogo deve ser compatível com Java 8 (major version 52 ou inferior, respeitando as dependências e o bytecode original).

Não atualizar versões para contornar defeitos. Não adicionar dependências sem justificar a necessidade e obter autorização.

## 4. Limites e regras de independência

### 4.1 Proibido transplantar da referência funcional

A nova implementação não pode copiar ou adaptar diretamente:

- classes Java antigas, mesmo que renomeadas;
- métodos, corpos de métodos ou blocos de lógica;
- patchers ASM antigos ou trechos de suas rotinas;
- classes auxiliares, handlers, pacotes de rede ou estruturas de dados antigos;
- scripts de build, scripts de instalação ou pipelines antigos;
- CSVs, listas de allowlist/denylist, mapas de offsets ou configurações específicas da implementação antiga;
- testes antigos como se fossem testes da nova implementação;
- JARs modificados antigos como entrada para o novo patcher.

Também é proibido usar decompilação de um JAR modificado como ponto de partida da nova solução.

### 4.2 Permitido consultar e aprender

Os agentes podem ler a referência funcional para produzir documentação factual sobre:

- bugs identificados e suas causas demonstradas;
- classes e métodos originais dos mods envolvidos no fluxo de TP;
- descritores JVM, campos, chaves NBT e protocolos originais relevantes;
- transformações que foram tentadas e o resultado observado;
- falhas de compatibilidade, colisões, erros de inicialização e regressões;
- cenários de teste que revelaram defeitos;
- requisitos que a versão funcional já demonstrou conseguir satisfazer;
- limitações e questões que continuam sem validação.

Essas descobertas devem ser descritas em linguagem técnica, diagramas, tabelas, referências a classes/métodos originais e casos de teste. Não devem ser transportadas como código pronto.

### 4.3 Como comprovar independência

A auditoria deve conseguir responder:

- De qual JAR original cada artefato novo foi produzido?
- Qual é o SHA-256 desse JAR de entrada?
- Quais arquivos e classes foram criados do zero?
- Quais classes originais serão transformadas e por quê?
- Existe código copiado ou derivado da referência funcional? Se sim, o trabalho não atende ao plano e deve ser refeito antes de avançar.
- O novo patcher rejeita JAR modificado, ambíguo, desconhecido ou já processado?

O uso dos mesmos nomes de classes, métodos, campos ou chaves que existem nos mods originais pode ser necessário para interoperabilidade. Isso não autoriza copiar a implementação antiga.

## 5. Conhecimento técnico já adquirido — pontos de partida, não decisões automáticas

Os pontos abaixo são conhecimento acumulado do projeto. Devem orientar a investigação, mas a nova implementação precisa validá-los contra os JARs originais e decidir sua própria arquitetura.

### 5.1 Limite numérico

- O limite de `int` assinado em Java é `2.147.483.647` (`Integer.MAX_VALUE`).
- O limite de `long` assinado em Java é `9.223.372.036.854.775.807` (`Long.MAX_VALUE`).
- `long` permite ampliar muito o intervalo, mas não representa valores acima de `Long.MAX_VALUE`.
- A nova solução precisa definir formalmente o comportamento em overflow, valores negativos, gasto insuficiente e entradas inválidas. Não pode haver overflow silencioso.

### 5.2 Compatibilidade com o formato original

Na implementação anterior foi investigada a coexistência de um valor LONG para TP e um campo INT legado, incluindo a possibilidade de manter o INT saturado em `Integer.MAX_VALUE`.

Isso é uma hipótese técnica importante, mas **não deve ser copiada como decisão pronta**. A nova auditoria dos JARs originais precisa descobrir quais campos são lidos e gravados por cada componente, qual semântica os mods esperam e se um espelho INT é realmente necessário. Só então a nova arquitetura deve decidir a estratégia de compatibilidade.

### 5.3 Rede e autoridade do estado

A implementação anterior mostrou que não basta armazenar um LONG: é necessário seguir todo o caminho de sincronização, incluindo registro do pacote, direção, serialização, handler, envio nos eventos corretos e atualização do estado no cliente.

A nova solução deve descobrir esse caminho independentemente. Não assumir que IDs de pacotes, classes de handler, métodos de registro ou pontos de injeção antigos continuam válidos.

### 5.4 Persistência e isolamento

A nova solução deve provar que:

- o saldo sobrevive a salvar, fechar, reiniciar e carregar;
- saves antigos são tratados sem perda de dados;
- migração repetida é segura;
- um jogador não recebe ou altera o saldo de outro;
- dados não relacionados a TP permanecem intactos.

### 5.5 Histórico de ambiente e falhas

Relatórios anteriores apontaram `DuplicateModsFoundException` em inicializações onde havia mais de um JAR com o mesmo mod ID para JRMCore, DBC e NPCDBC. Isso precisa ser tratado como uma falha de instalação/configuração comprovada para aquelas execuções — não como prova de que todo erro anterior ou todo problema de rede tinha a mesma causa.

Também existem logs históricos com erros de terceiros e erros de consultas de status a `localhost:25565`. Eles não devem ser atribuídos ao BigTP sem evidência de que pertencem ao fluxo real de login, sincronização ou uso de TP.

Qualquer relatório novo deve separar claramente:

- falha de carregamento Forge;
- falha de inicialização de servidor;
- falha de handshake/login;
- falha de consulta de status/ping;
- falha de sincronização de TP;
- falha de persistência;
- falha de GUI ou cálculo;
- erro de outro mod ou do ambiente.

## 6. Invariantes que a nova solução precisa demonstrar

Estes são requisitos funcionais, não uma ordem para copiar a arquitetura anterior.

1. TP acima de `Integer.MAX_VALUE` deve ser representado, calculado, persistido e exibido sem truncamento.
2. Todos os caminhos originais relevantes de leitura, gravação, ganho, gasto e comparação de TP devem ser identificados.
3. A política de overflow deve ser explícita e consistente.
4. Nenhuma conversão para INT pode descartar silenciosamente um saldo válido.
5. A persistência e a migração devem ser seguras e idempotentes.
6. O servidor deve manter a autoridade do saldo em cenários multiplayer, segundo o protocolo definido após a auditoria.
7. A rede precisa transportar o valor integral, com registro e handler efetivamente conectados.
8. O estado de cada jogador deve permanecer isolado.
9. A implementação não deve modificar dados NBT ou comportamentos sem relação com TP.
10. Cliente e servidor dedicado devem carregar somente classes apropriadas ao seu lado.
11. O bytecode transformado deve ser válido na JVM e compatível com Java 8.
12. Recursos, manifest, Access Transformers, configurações de Mixin, refmaps e demais entradas necessárias dos JARs devem ser preservados ou tratados explicitamente.
13. Os JARs originais nunca podem ser sobrescritos.
14. O patcher deve detectar entrada já modificada, versão desconhecida, patch duplicado ou estrutura inesperada e falhar de forma clara.
15. Toda alegação de funcionamento deve estar vinculada a teste reproduzível e evidência arquivada.

## 7. Organização física e proteção dos artefatos

Manter três áreas separadas. Os caminhos abaixo são nomes lógicos sugeridos; o agente deve verificar o repositório antes de criá-los e nunca sobrescrever conteúdo existente.

```text
NanatsuCore/
├── AGENTS.md
├── BIGTP_REIMPLEMENTACAO_INDEPENDENTE_PLANO_MESTRE.md
├── BIGTP_REBUILD_PHASE_00_REPORT.md
└── AUDITORIA_DBC/
    ├── ...                         # referência funcional existente; preservar
    └── bigtp-rebuild/              # nova implementação; criar somente após autorização
        ├── knowledge/              # conhecimento documentado, sem código antigo
        ├── originals/              # cópias verificadas dos JARs originais
        ├── design/                 # especificação da solução nova
        ├── src/                    # código novo
        ├── tests/                  # testes novos
        ├── tools/                  # ferramentas novas
        ├── builds/                 # saídas geradas, nunca originais
        └── releases/               # pacotes aprovados
```

Regras:

- A referência funcional deve permanecer intacta e utilizável.
- `originals/` conterá cópias de trabalho dos JARs originais, sempre acompanhadas de origem, versão, tamanho e SHA-256. A cópia nunca substitui o arquivo-fonte original.
- Se não for possível provar que um JAR é original, classificá-lo como **origem não verificada** e não usá-lo para build.
- Os JARs de saída devem ser criados somente em `builds/` ou em diretório de saída isolado equivalente.
- Nunca instalar automaticamente novos JARs na pasta `mods` real do servidor ou cliente.
- Não misturar JAR original, JAR da referência funcional e JAR novo na mesma pasta de teste. Cada cenário deve ter exatamente as cópias exigidas, sem duplicidade de mod ID.
- Antes de qualquer teste destrutivo, usar cópia descartável de mundo e configuração.
- Não apagar artefatos antigos para “limpar” o ambiente.

## 8. Protocolo geral para agentes de IA

Todo agente deve:

- Ler integralmente este documento e o `AGENTS.md` aplicável antes de executar qualquer tarefa.
- Confirmar branch, commit, estado do working tree e diretório de trabalho.
- Declarar explicitamente em qual das três áreas está trabalhando: original, referência funcional ou nova implementação.
- Trabalhar somente na fase autorizada pelo usuário.
- Não modificar a referência funcional nem os JARs originais.
- Não copiar código da referência funcional para a nova implementação.
- Não criar uma arquitetura ou código novo antes de concluir as fases de investigação e design.
- Não executar builds, patches, instalações, alterações de mundo ou testes de jogo quando a fase não os autorizar.
- Não realizar commit, push, merge, release ou publicação sem autorização expressa.
- Não iniciar agentes paralelos que possam editar o mesmo workspace. Agentes auxiliares podem fazer análises read-only separadas, desde que suas descobertas sejam consolidadas e não alterem arquivos.
- Não fazer refatoração especulativa nem expandir o escopo.
- Não declarar PASS com base apenas em inspeção visual, presença de classe ou relatório anterior.
- Registrar comandos executados, arquivos lidos/alterados, hashes e resultados relevantes.
- Classificar cada conclusão como **COMPROVADO**, **INDÍCIO**, **HIPÓTESE**, **NÃO TESTADO** ou **BLOQUEADO**.
- Diante de divergência entre documentação, código e artefato, não escolher silenciosamente uma versão: documentar a divergência e identificar qual evidência falta.

### Formato obrigatório dos relatórios

1. Fase e escopo autorizado.
2. Branch, commit, working tree e ambiente.
3. O que foi inspecionado e o que ficou inacessível.
4. Achados com severidade e estado de evidência.
5. Caminhos, linhas, hashes, comandos e logs que sustentam as conclusões.
6. Critérios com resultado `PASS`, `FAIL`, `NOT TESTED` ou `BLOCKED`.
7. Arquivos criados/modificados, com motivo.
8. Riscos, dúvidas e dependências para a próxima fase.
9. Próxima fase recomendada — sem executá-la.

---

## 9. Fases do projeto e portões de aprovação

Avançar uma fase por vez. Ao concluir uma fase, o agente deve parar e entregar o relatório. A fase seguinte só começa após revisão e autorização do usuário.

### Fase 0 — Congelamento e inventário das duas bases (READ-ONLY)

**Objetivo:** preservar a referência funcional e identificar, sem ambiguidade, quais JARs são os originais que servirão de entrada para a reimplementação.

Atividades:

- Confirmar branch, commit, estado local e alterações pendentes.
- Identificar a versão funcional atualmente utilizada, seus JARs, ferramentas, fontes, relatórios, logs, testes e diretórios de execução.
- Calcular SHA-256 de cada JAR relevante, relacionando hash ao caminho físico e tamanho.
- Localizar as cópias candidatas a originais de JRMCore, DBC e NPCDBC.
- Registrar origem de cada cópia original: distribuição, arquivo de backup, download, mídia ou outra proveniência disponível.
- Verificar a autenticidade por hash oficial/confiável, quando existir. Se não houver referência independente, não chamar o arquivo de original confirmado.
- Registrar versões, manifests, nomes de mod, dependências e conteúdo relevante dos candidatos.
- Identificar JARs duplicados por mod ID nas instalações de teste, sem removê-los.
- Registrar versões exatas de Java, Forge, Minecraft e mods instalados, distinguindo ambiente de cliente e servidor.
- Verificar se o documento antigo `BIGTP_PLANO_MESTRE_E_PROTOCOLO_DE_IA.md` existe e marcá-lo como plano anterior, não como autoridade para a nova estratégia.
- Identificar arquivos de mundo/configuração que precisam ser preservados, sem abri-los para escrita nem executar o jogo.

**Proibido nesta fase:** editar código, patchers, scripts, configuração, JARs, mundos ou instalações; rodar build/patcher; instalar/remover mods; iniciar cliente/servidor; mover ou renomear arquivos; fazer commit/push.

**Saída autorizada:** criar somente `BIGTP_REBUILD_PHASE_00_REPORT.md` na raiz do repositório. Se já existir, não sobrescrever: reportar o conflito e propor outro nome.

**Critérios de aprovação:**

- Referência funcional identificada e preservada.
- Candidatos a JARs originais identificados com caminho, tamanho, versão, origem e SHA-256.
- Autenticidade de cada JAR classificada como confirmada, provável ou não verificada.
- Nenhum JAR original ou funcional sobrescrito.
- Nenhuma instalação, mundo, configuração ou código alterado.
- Lacunas de evidência listadas com clareza.

### Fase 1 — Extração do conhecimento adquirido (READ-ONLY)

**Objetivo:** converter a experiência acumulada em conhecimento técnico organizado, sem transportar a implementação antiga.

Consultar fontes e artefatos da referência funcional e produzir um dossiê contendo:

- linha do tempo das tentativas e versões;
- problemas encontrados, sintomas, causa comprovada e correção que demonstrou resolver o problema;
- hipóteses descartadas e motivo da rejeição;
- mapa dos fluxos originais de TP descobertos durante o trabalho;
- campos NBT, campos de player, tipos primitivos e semântica observada;
- métodos e descritores relevantes dos mods originais;
- fluxos de rede descobertos e pontos em que a sincronização precisa ocorrer;
- integrações com HUD/GUI, comandos, NPCDBC e outros consumidores identificados;
- casos de teste, valores usados, resultados e limites ainda não testados;
- problemas de instalação e ambiente que não são defeitos do BigTP;
- itens que funcionaram apenas em testes unitários/estáticos versus testes reais de jogo.

Cada achado deve apontar para relatório, commit, classe/método original, log, teste ou evidência que o sustenta. Relatório de agente sem artefato de suporte é uma alegação, não prova.

**Regra de independência:** produzir explicações, tabelas, mapas de fluxo e especificações; não copiar classes, métodos, corpos de métodos, patchers, scripts, allowlists ou testes antigos. Não criar ainda código da nova implementação.

**Saída autorizada:** documentação nova em `AUDITORIA_DBC/bigtp-rebuild/knowledge/`, somente após verificar que o caminho não existe ou não contém dados. Nenhum arquivo da referência funcional pode ser editado.

**Critérios de aprovação:** dossiê rastreável, distinção entre fato e hipótese, lacunas explicitadas e nenhuma implementação copiada.

### Fase 2 — Engenharia reversa independente dos JARs originais (READ-ONLY)

**Objetivo:** confirmar diretamente nos JARs originais como o TP funciona antes de qualquer modificação.

Atividades:

- Inspecionar e decompilar somente cópias verificadas dos JARs originais.
- Mapear todos os campos, chaves NBT, classes, métodos e descritores relacionados a TP.
- Rastrear leituras, gravações, ganhos, gastos, limites, comparações, formatação, HUD, GUI, comandos e serialização.
- Identificar chamadas entre JRMCore, DBC, NPCDBC e dependências relevantes.
- Identificar pontos exatos onde valores são reduzidos a INT ou onde a lógica assume 32 bits.
- Mapear eventos de login, respawn, mudança de dimensão, logout, save/load e sincronização.
- Classificar cada ocorrência como TP, não TP ou falso positivo com justificativa.
- Comparar as descobertas com o dossiê da Fase 1 e registrar concordâncias/divergências.

**Proibido:** alterar os JARs, produzir JAR patchado, escrever código de produção ou copiar lógica da referência funcional.

**Saída autorizada:** relatório de engenharia reversa e mapas de fluxo no diretório `knowledge/`.

**Critérios de aprovação:** todos os caminhos relevantes conhecidos ou explicitamente classificados como não resolvidos; cada ponto de risco ligado à classe/método/descritor original; nenhuma edição nos JARs.

### Fase 3 — Projeto da nova arquitetura (DESIGN ONLY)

**Objetivo:** escolher uma solução nova com base na análise dos originais e no conhecimento documentado.

Definir e justificar:

- representação e fonte de verdade do TP;
- compatibilidade com campos e formatos legados;
- política de overflow e valores inválidos;
- migração de saves e rollback;
- autoridade servidor/cliente;
- desenho de sincronização, registro, serialização e tratamento de falhas;
- integração com GUI, HUD, comandos, DBC e NPCDBC;
- estratégia de transformação de bytecode (se for realmente necessária);
- classes e métodos que precisam mudar e os que devem permanecer intactos;
- preservação de manifest, recursos, Mixins, Access Transformers, refmaps e metadados;
- estrutura de código, build, testes e empacotamento novos;
- plano de testes unitários, estáticos, de integração e regressão.

A arquitetura pode ser diferente da implementação funcional. Qualquer semelhança deve decorrer dos requisitos dos mods originais, não de cópia da solução anterior.

**Saída:** especificação técnica, diagramas, matriz de riscos e critérios de aceitação. Não escrever código de produção.

**Critério de aprovação:** cada decisão importante possui justificativa e está ligada a uma exigência observada nos JARs originais ou a um requisito funcional confirmado.

### Fase 4 — Construção do ambiente e build independente

**Objetivo:** criar um pipeline novo e reproduzível.

- Criar workspace isolado `bigtp-rebuild` sem editar a referência funcional.
- Fixar ferramentas, versões e dependências com hashes quando aplicável.
- Criar scripts novos e portáveis, sem caminhos absolutos específicos da máquina.
- Validar as entradas por versão, manifest, estrutura esperada e SHA-256 registrado.
- Bloquear JAR que não corresponda à baseline ou que já esteja patchado.
- Gerar artefatos em diretório de saída novo, nunca sobre as entradas.
- Validar integridade ZIP e preservação de entradas originais.

**Critério de aprovação:** build reproduzível a partir de cópias originais verificadas; nenhuma dependência ou ferramenta não documentada.

### Fase 5 — Implementação nova, incremental

**Objetivo:** implementar a arquitetura aprovada com código desenvolvido independentemente.

Regras:

- Uma alteração lógica por vez.
- Um diff pequeno, revisável e associado a um requisito.
- Não copiar código da implementação anterior.
- Não modificar classe sem evidência de que ela participa de um fluxo de TP que precisa mudar.
- Compilar e validar após cada incremento.
- Não juntar correções de NBT, rede, GUI, NPCDBC e build em um único patch sem necessidade demonstrada.
- Parar diante de erro não explicado.

**Critério de aprovação:** cada requisito implementado possui teste correspondente e diff justificado.

### Fase 6 — Testes automatizados e validação de bytecode

Cobertura mínima:

- `0`, `1`, `Integer.MAX_VALUE`, `Integer.MAX_VALUE + 1`, bilhões, trilhões, quadrilhões e valores próximos de `Long.MAX_VALUE`;
- `Long.MAX_VALUE` e operações que excedem esse limite;
- soma, subtração, ganho, gasto, custo, saldo insuficiente, negativos e entradas inválidas;
- leitura/gravação NBT e round-trip;
- migração de dados antigos, migração repetida, tipos inesperados e preservação de dados não relacionados;
- isolamento de dois jogadores;
- serialização e desserialização do valor completo;
- caminhos de sincronização identificados na engenharia reversa;
- verificadores de bytecode, descritores, frames e carregamento;
- execução sob Java 8 com `-Xverify:all` quando aplicável;
- integridade de JAR, ausência de entradas duplicadas e preservação de metadados/recursos.

Testes antigos podem orientar cenários, mas precisam ser reescritos ou recriados de forma independente e executar contra o novo código.

**Critério de aprovação:** todos os testes previstos passam; falhas e warnings são explicados; nenhum teste é desativado para obter PASS.

### Fase 7 — Inicialização em instalação descartável

**Objetivo:** validar o carregamento real com a menor instalação controlada possível.

- Criar diretório descartável, separado da instalação e dos mundos reais.
- Instalar exatamente um JAR por mod ID.
- Usar apenas versões verificadas e registrar hashes.
- Iniciar primeiro o servidor dedicado com dependências mínimas necessárias.
- Guardar logs integrais e comprovar que o servidor está pronto para conexões.
- Investigar erros de carregamento sem atribuir automaticamente ao BigTP.
- Não reutilizar mundos importantes.

**Critério de aprovação:** inicialização limpa sem mod duplicado, erro de linkage, VerifyError, falha de registro ou crash atribuível ao patch.

### Fase 8 — Integração real cliente/servidor

Testar ao menos dois clientes independentes:

- login e sincronização inicial;
- saldo acima de `Integer.MAX_VALUE`;
- ganho e gasto por mecânicas normais;
- compras, upgrades e skills que consumam TP;
- HUD, GUIs, comandos e formatação;
- isolamento de saldo entre jogadores;
- morte, respawn, dimensão, logout/login e reconexão;
- salvar, desligar, reiniciar e carregar novamente;
- migração de save antigo;
- integração ativa com NPCDBC e dependências exigidas;
- valores próximos do limite do tipo numérico e tratamento de entrada inválida.

Capturar logs do servidor e de cada cliente, valores observados no jogo e dados persistidos antes/depois.

**Critério de aprovação:** o valor é consistente no servidor, nos clientes, na interface e no save em todos os cenários executados. Cenários não executados ficam `NOT TESTED`.

### Fase 9 — Regressão, compatibilidade e liberação

- Comparar classes e recursos não relacionados a TP com os originais.
- Testar combinações de mods por grupos, registrando versões e hashes.
- Repetir cenários críticos após qualquer correção.
- Criar pacote final isolado, com nomes inequívocos, hashes, instruções de instalação e rollback.
- Documentar a matriz real de compatibilidade; nunca declarar compatibilidade universal sem teste.
- Manter os JARs originais e a referência funcional preservados.

**Critério de aprovação:** pacote reproduzível, rastreável e reversível, com todos os limites conhecidos documentados.

---

## 10. Regra de conclusão

O BigTP novo só pode ser considerado concluído quando:

- foi construído a partir dos JARs originais verificados;
- sua implementação foi desenvolvida independentemente;
- todos os fluxos de TP relevantes foram mapeados;
- testes automatizados e validação de bytecode passaram;
- servidor dedicado inicializou em instalação limpa;
- integração com dois clientes foi demonstrada;
- persistência e migração foram demonstradas;
- compatibilidade e regressões foram avaliadas;
- os artefatos finais possuem hashes, instruções e rollback.

**“Compilou”, “o servidor abriu” ou “funcionou uma vez” não equivalem a aprovação final.**

## 11. Primeira tarefa autorizada

Neste momento, está autorizada somente a **Fase 0 — Congelamento e inventário das duas bases (READ-ONLY)**.

O agente deve parar ao concluir a Fase 0 e aguardar revisão. Não deve começar a extração de conhecimento, engenharia reversa aprofundada, design ou implementação antes de receber autorização para a fase seguinte.
