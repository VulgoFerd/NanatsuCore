# 10 — Protocolo do pacote de estatísticas e validação de entrada

**Evidência:** `javap -p -c -constants` do JAR original e do JAR patchado, `TpVerifier` e a suíte
offline (`bigtp.tests.ProtocolTests`, `TpIngressTests`).

---

## 1. Por que o formato do fio precisa de identificação

`JRMCorePStats2` carrega o TP do servidor para o cliente. No original:

```text
toBytes:   writeInt(curTP); writeInt(curExp); writeByte(align); N × writeInt(attrs)
fromBytes: readInt → curTP; readInt → curExp; readByte → align; N × readInt → attrs
```

O rebuild trocou o primeiro campo por `curTPLong:J` (`writeLong`/`readLong`) porque a autoridade é de
64 bits. Sem um identificador, um par cliente/servidor com builds diferentes lê os campos com
deslocamento de 4 bytes e **não há erro**: o `curExp`, o `align` e os atributos passam a vir de bytes
que não são os deles.

## 2. Formato adotado (protocolo 2)

```text
offset 0   int  magic    = 0x42545032  ("BTP2")
offset 4   int  version  = 2
offset 8   long curTPLong
offset 16  int  curExp
offset 20  byte align
offset 21  int[] PlyrAttrbts   (N × 4 bytes)
```

Constantes em `bigtp.core.Protocol`: `MAGIC`, `CURRENT_VERSION`, `MIN_SUPPORTED` (2), `MAX_SUPPORTED`
(2), `HEADER_BYTES` (8).

`MIN_SUPPORTED`/`MAX_SUPPORTED` são uma faixa para permitir que um build futuro aceite o anterior de
forma deliberada; hoje são iguais porque a versão 2 é a primeira com cabeçalho.

## 3. Ordem de validação no cliente (`fromBytes`)

```text
Protocol.checkMinimumSize(buf.readableBytes())  // < 8 bytes -> recusa
Protocol.checkMagic(buf.readInt())              // sem "BTP2" -> recusa (build stock/antigo)
Protocol.checkVersion(buf.readInt())            // fora de [2,2] -> recusa nomeando os números
... só então ... readLong -> curTPLong ; mirror -> curTP ; readInt -> curExp ; readByte -> align
```

Falha em qualquer passo lança `ProtocolException` **antes de atribuir qualquer campo**: `curTPLong`,
`curTP`, `curExp` e `align` ficam intactos e o log recebe uma linha `PROTO ...` com o motivo. A
conexão cai com mensagem legível em vez de `IndexOutOfBoundsException` ou de valores deslocados.

## 4. O que o servidor não consegue detectar

O pacote é **somente servidor → cliente** (`handleServerMessage` retorna `null`; não existe caminho
cliente → servidor de TP neste pacote). Portanto não há nada que o servidor possa validar antes de
enviar.

| Par | Resultado |
|---|---|
| novo + novo | OK |
| cliente novo + servidor antigo | cliente recusa com mensagem (`checkMagic` falha) |
| cliente antigo + servidor novo | **não detectado**; HUD do cliente erra; playerdata do servidor intacta |

Detectar o cliente antigo exigiria um handshake cliente → servidor novo (pacote novo, registro novo
no `SimpleNetworkWrapper`) ou checagem da lista de mods do FML. Nenhum dos dois foi implementado
nesta rodada: o primeiro adiciona um pacote e um caminho de registro; o segundo depende de API interna
do FML não verificada nesta máquina. A regra operacional cobre o caso: distribuir os três JARs juntos.

## 5. Valor de TP vindo do cliente

O único caminho em que um número de TP vem do cliente é `JRMCorePacHanS.handleData`
(recompensa/coleta). Ele é o único que chama `TpAccess.gainCompat`.

`bigtp.core.TpIngress`:

| Entrada | Resultado |
|---|---|
| `<= 0` (zero, negativo, `Integer.MIN_VALUE`) | recusada; saldo intacto; `INGRESS NOT_POSITIVE` no log |
| `> 2.000.000.000` | limitada a 2e9 (o `getMaxTP()` original por evento); `INGRESS CAPPED` |
| `1 .. 2e9` | aplicada como um evento |

`-Dbigtp.maxgain=<n>` permite baixar o teto (nunca acima de 2e9). O teto é **por evento**; o saldo
acumulado não tem teto além de `Long.MAX_VALUE`.

O que continua sem solução: a recompensa é calculada no cliente, então um cliente modificado pode
repetir um pacote válido. Fechar isso exige mover o cálculo da recompensa para o servidor, o que o
JRMCore original não oferece.

## 6. Como verificar em jogo

1. Subir servidor e cliente com o mesmo JAR; o log de cada lado mostra
   `PROTOCOL protocol v2 (magic 0x42545032, supported 2..2, header 8 bytes)`.
2. Subir um servidor com o JAR antigo e conectar com o cliente novo: o cliente deve recusar com
   `BigTP protocol: missing BigTP protocol header ...` e cair — sem crash de índice fora do buffer.
3. Coletar TP no minigame e conferir `INGRESS`/`SYNCPERIODIC` no `bigtp-debug.log`.
