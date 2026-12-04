# Teste de carga multiplayer — execução e resultado

**Executado em 2026-12-03, 20:03–20:31 (servidor de teste `AUDITORIA_DBC/BigTP_Test_Server`).**

Resultado em uma linha: **só a Etapa 1 (2 jogadores) rodou, e em parte.** A janela com os dois
jogadores online durou 11 min 38 s, mas o amostrador estava com bug de parser nesse trecho; depois da
correção, a amostragem válida foi com 1 jogador (20 TPS, MSPT 4,94–8,88 ms). **Os dois clientes
caíram sozinhos** com a mesma exceção de rede sob sincronização de TP. As Etapas 2 a 5 **não foram
executadas** (limite da máquina e crash reproduzido).

Nada de teste unitário, simulação ou teste automatizado é apresentado aqui como multiplayer real.

---

## 1. Ambiente e método

| Item | Valor |
|---|---|
| Servidor | cópia `AUDITORIA_DBC/BigTP_Test_Server` (`online-mode=false`, `max-players=20`) |
| JARs | `JRMCore 044f9fa2…` (2.574.669 B), `npcdbc d64f9b2d…` (5.152.088 B), `DBC 3fdbf8c5…` |
| Java | JRE 1.8.0_503 64-bit (mesma JVM de execução) |
| Servidor JVM | `-Xmx2G -Xms1G -XX:+PrintGCDetails -XX:+PrintGCApplicationStoppedTime -Xloggc:logs/gc-loadtest.log` |
| Clientes | `-Xmx1024M -Xms256M`, gameDir `nntdarkmp_testD`, render distance 6, 40 fps |
| Máquina | Windows 10 Pro, 4 núcleos lógicos, 14,9 GB RAM (livre no início: 6,9 GB) |
| Amostragem | RCON 25575: `forge tps` (15 s), `list` (15 s), RSS do processo (15 s), GC pelo log |
| Carga | RCON `jrmctp 1000000 <jogador>` a cada 30 s em cada jogador |
| Pré-requisito | `check_mods_duplicados.sh`: 5 pastas `mods/`, nenhuma duplicata |

`forge tps` responde no locale pt-BR (`Dim 0 : Mean tick time: 16,576 ms`), então o amostrador
converte vírgula decimal. O RSS é do processo java cujo *command line* contém `forge-1.7.10`, escolhido
pelo maior `WorkingSetSize` (o lançador cria processos auxiliares pequenos com a mesma linha de comando).

Scripts: `AUDITORIA_FINAL/tools/rcon.py`, `AUDITORIA_FINAL/tools/loadtest_stage.py`
(por etapa: CSV em `BIGTP_REBUILD/logs/loadtest-<tag>.csv` e resumo com GC no console).

**Alterações de configuração feitas e revertidas ao final:** `enable-rcon=true` + `rcon.port=25575` +
`rcon.password` no `server.properties` da cópia (backup `server.properties.bak-loadtest`), e
`renderDistance:6`/`maxFps:40` no `nntdarkmp_testD/options.txt` (backup `.bak-loadtest`). Ambos
restaurados; nenhum JAR do servidor de produção foi tocado.

---

## 2. Etapas

| Etapa | Jogadores | Estado | Duração efetiva | Motivo |
|---|---:|---|---|---|
| 1 | 2 | **PARCIAL** | 11 min 38 s com 2 online (20:07:27–20:19:05); amostragem válida só com 1→0 jogador | os 2 clientes caíram durante a etapa (§4) |
| 2 | 3 | **NÃO EXECUTADA** | — | crash dos clientes reproduzido + RAM livre 2,26 GB (§3) |
| 3 | 5 | **NÃO EXECUTADA** | — | limite da máquina (§3) |
| 4 | 10 | **NÃO EXECUTADA** | — | limite da máquina (§3) |
| 5 | 15/20 | **NÃO EXECUTADA** | — | limite da máquina (§3) |

Entradas registradas no servidor: `Auditor2 logged in` 20:07:24, `VulgoFerd logged in` 20:07:27.
Saídas: `VulgoFerd` 20:19:05 (crash do cliente), `Auditor2` 20:22:04 (crash do cliente). O servidor
ficou de pé durante toda a etapa, sem kick e sem exceção.

## 3. Limite de máquina (por que 3+ não foi executado)

| Medida | Valor |
|---|---:|
| RAM total | 14,9 GB (15,3 GiB) |
| RAM livre com servidor + 2 clientes | **2,26 GB** |
| RSS do servidor | 1,87–1,93 GB (`-Xmx2G`) |
| RSS por cliente | 1,06 GB e 2,02 GB (`-Xmx1024M`, é o limite real do cliente) |
| Núcleos lógicos | 4 |

Um terceiro cliente real (1–2 GB de working set) mais o servidor (1,9 GB) não cabe nos 2,26 GB livres
sem paginação/OOM — o próprio usuário relatou que a máquina “mal aguenta 3 abertos ao mesmo tempo”.
Por isso as Etapas 2–5 estão **NÃO EXECUTADAS**, e não “passaram”. Alternativa para executá-las:
servidor de homologação em outra máquina (§6).

## 4. Métricas medidas — Etapa 1

### 4.1 Janela com 2 jogadores (20:07:27–20:19:05, 11 min 38 s)

**Sem amostras numéricas válidas.** O primeiro amostrador usava regex do formato `en_US`
(`Dim 0 (overworld)`) e devolveu dimensões vazias nesse intervalo; a correção do parser só entrou
depois. A evidência dessa janela é o log do servidor (logins/TP a cada 30 s) e o trecho de GC de
20:09–20:23, que cobre o fim dessa janela junto com o início da seguinte. **Não há TPS/MSPT medido
com 2 jogadores** — não preencher este número por inferência.

### 4.2 Amostragem válida (20:22–20:30, 1 jogador, 33 amostras)

| Métrica | Valor |
|---|---|
| Jogadores online observados | 1 (7 amostras) e 0 (26 amostras) |
| TPS overworld | **20,000** em todas as amostras |
| MSPT overworld (1 jogador) | **4,94 / 6,70 / 8,88 ms** (mín./média/máx.) |
| MSPT `Overall` (bruto) | 6,84–8,33 ms |
| RSS do servidor | **1.927,3–1.928,4 MB** (estável) |
| Duração amostrada | 480 s |

### 4.3 GC e heap — janela 20:09–20:23 do log de GC

| Métrica | Valor |
|---|---|
| Coletas young | **30** |
| Coletas full | **0** |
| Pausas stop-the-world | 389 (safepoints, inclui RCON/log) |
| Soma das pausas | 4,53 s |
| Pausa máxima | **2,405 s** (1 evento; não atribuído) |
| Heap após GC (máx.) | 346 MB de 1.309 MB |

- Jovem típica: `PSYoungGen 405508K->21331K(484352K)`, `0,0146 s` de pausa.
- CPU por processo **não foi medida** nesta execução (sem coletor de CPU); não há número a reportar.

### 4.4 Erros

| Onde | Ocorrências | Detalhe |
|---|---:|---|
| Servidor, durante a etapa | **0** | as 17 linhas com `Exception/ERROR` em `logs/loadtest-server.log` são todas do boot (mixin/classpath, antes de `Done (2,187s)`) |
| Servidor, `last_run.log` | 23 | todas de 17:52 (sessão anterior), desconexão de `LPZ_LuiiziinNN` |
| Clientes | **2 crashes** | mesma exceção, às 20:19:05 e 20:22:04 — ver §5 |
| `bigtp-debug.log` | sem exceção | só `setCompat`/`SYNCPERIODIC` |
| `bigtp-debug.log` tamanho | 208 KB | rotação em 1 MiB **não disparou** |

---

## 5. Achado do teste: cliente cai decodificando `S1DPacketEntityEffect`

Os dois clientes encerraram sozinhos, cada um sob sincronização de TP (`jrmctp`), com a mesma pilha:

```text
[Netty Client IO #x/ERROR]: NetworkDispatcher exception
io.netty.handler.codec.DecoderException: java.lang.IndexOutOfBoundsException:
  readerIndex(9) + length(1) exceeds writerIndex(9): UnpooledHeapByteBuf(ridx: 9, widx: 9, cap: 9)
    at net.minecraft.network.PacketBuffer.readByte(SourceFile:496)
    at net.minecraft.network.play.server.S1DPacketEntityEffect.func_148837_a(SourceFile:37)
    at net.minecraft.util.MessageDeserializer.decode(SourceFile:40)
```

- O buffer do pacote tinha **9 bytes** e o decodificador tentou ler o 10º — frame truncado/desalinhado.
- Repetido em **dois clientes independentes**, em momentos diferentes (20:19:05 e 20:22:04), ambos logo
  após alteração de TP. Não ocorreu antes do início dos comandos de carga.
- **Causa atribuída (2026-12-04, reprodução controlada):** o frame não sai truncado do servidor.
  Reprodução: servidor de teste sem Ars Magica 2, cliente com Ars Magica 2; comando `effect TestInvest 1 10 1`
  fez o servidor enviar `S1DPacketEntityEffect` vanilla e o cliente (transformado pelo preloader do AM2)
  caiu em `readByte` no 9º byte. O servidor permaneceu de pé, sem exceção. Causa real: incompatibilidade de modpack (AM2 client-only), não bug do BigTP. Detalhe em
  `REMAINING_RISKS.md` B4.
- **Correção de registro (2026-12-04, rodada 2):** o log do **cliente** mostra o AM2 reescrevendo
  `S1DPacketEntityEffect` (`readByte`→`readInt`); nenhum dos quatro logs de **servidor** mostra isso
  (com AM2 instalado, só `World` aparece). Portanto a assimetria de formato **não está comprovada
  como eliminada**: B4 é NÃO VERIFICADO, não RESOLVIDO. A checagem está em
  `COMPATIBILITY_MATRIX.md` §4.3.
- Registrado como **B4** em `REMAINING_RISKS.md`.

Crash anterior do cliente (17:52, `Rendering item`, `ItemStack.func_77960_j`) é de GUI de inventário
criativo e **não** tem relação com este teste.

---

## 6. Para executar 3–20 jogadores

1. Servidor de homologação em **outra máquina** (≥ 8 GB de RAM e 4+ núcleos só para o servidor), com a
   mesma cópia de `world/` e o mesmo pacote de JARs (conferir SHA-256).
2. Clientes em máquinas separadas (1 cliente por máquina, 2 GB de RAM cada) ou VMs com GPU.
3. Repetir `MULTIPLAYER_LOAD_TEST.md` §2 com as 5 etapas e as métricas obrigatórias (TPS, MSPT, CPU,
   RAM, GC, erros, tempo de sync, login/logout no meio, `save-all` sob carga).
4. Antes de qualquer etapa com 3+ jogadores, reproduzir e capturar o crash de §5.

## 7. Regras de leitura

- Etapa **PARCIAL** não é etapa aprovada: significa que só parte das medições existe.
- Nenhum número deste documento foi estimado; o que não foi medido está escrito como não medido ou
  não executado.
- “Servidor de pé durante a etapa” não significa “capacidade validada”: não houve etapa com 3+ jogadores.
