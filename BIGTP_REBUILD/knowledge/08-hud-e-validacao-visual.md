# 08 — HUD de 64 bits e o que fica por validar visualmente

O valor de TP acima de `Integer.MAX_VALUE` já era armazenado corretamente, mas **todas as telas
mostravam no máximo 2.147.483.647**, porque liam o espelho `int`. Esta entrega corrige a leitura
nos pontos de desenho.

Estado: **implementado e verificado estruturalmente. Nenhuma tela foi vista renderizada.**

---

## 1. O que o bytecode fazia

Todo ponto de exibição tinha a mesma forma, em cinco classes:

```text
GETSTATIC  JinRyuu/JRMCore/JRMCoreH.curTP:I     // espelho de 32 bits, saturado
I2L                                             // alarga para long
INVOKESTATIC JinRyuu/JRMCore/JRMCoreH.numSep:(J)Ljava/lang/String;
```

O `u2212 i2l` existia só porque `numSep` recebe `long`. O valor alargado já era o espelho saturado:
acima de 2.147.483.647 a formatação nunca via nada maior.

## 2. Transformação aplicada

```text
GETSTATIC  JinRyuu/JRMCore/JRMCoreH.curTPLong:J // autoridade de 64 bits
INVOKESTATIC JinRyuu/JRMCore/JRMCoreH.numSep:(J)Ljava/lang/String;
```

O `I2L` é removido. A pilha no ponto da chamada é `long` **antes** e **depois**, então os stack map
frames existentes continuam válidos e não é necessário recalcular frames (`COMPUTE_MAXS` basta).

`TpPatcher.retargetDisplayReads` só age quando a sequência é exatamente essa: leitura do espelho →
`I2L` → `numSep`. Um `FrameNode` entre a leitura e o alargamento aborta o sítio, porque um frame ali
fixaria o tipo na pilha.

Disassembly usado para identificar os sítios: `logs/disasm/gui/*.txt` (`javap -p -c` das cinco
classes, gerado a partir de `originals/`).

## 3. Sítios convertidos

| Classe | JAR | Sítios | Observação |
|---|---|---:|---|
| `JRMCoreGuiBars` | JRMCore | 2 | barra de TP |
| `JRMCoreGuiSCM` | JRMCore | 1 | tela de status |
| `JRMCoreGuiScreen` | JRMCore | 6 | menu principal do mod |
| `StatSheetGui` | NPCDBC | 1 | ficha de status |
| `DBCTalkGui` | Dragon Block C | 25 | diálogos de NPC |
| **Total** | | **35** | |

O Dragon Block C passou a ser patcheado **apenas** por causa disto. Ele não tem sítio de
armazenamento de TP e continua sem qualquer alteração na lógica de saldo.

## 4. O que permanece em `int`, de propósito

`JRMCoreH.curTP:I` continua existindo e continua sendo lido. As leituras que **não** formatam o
número ficaram intactas:

| Uso | Porque fica em `int` |
|---|---|
| `curTP >= custo` (DBC, GUI de skills) | o espelho é saturado em `Integer.MAX_VALUE`; com saldo enorme a comparação é verdadeira, que é o resultado correto |
| aviso "TP abaixo de 100" | com saldo acima de 2e9 o espelho vale `INT_MAX`, então o aviso não aparece — correto |
| `getstatic curTP; istore` em `JRMCoreGuiScreen` | alimenta ramo de lógica, não texto |
| `DBCData.TP` no NPCDBC | espelho do addon; a conversão para escrita já passa por `setCompat` |

Consequência visual: **qualquer barra proporcional** (largura calculada a partir de `curTP`)
continua saturando em 2,1 mil milhões. O número escrito passou a ser correto; a barra não.

## 5. Como o campo é populado

`JRMCorePStats2$Handler` → `JRMCorePacHanC.handleStats2L(JIB[I...)V` → primeira instrução é
`putstatic JRMCoreH.curTPLong:J`. O cliente recebe o valor de 64 bits pelo pacote de stats
(`PStats2` agora carrega `long`) e o campo está atualizado antes de qualquer desenho do frame.
Ver `03-jrmcore-fluxo-e-rede.md` e `05-arquitetura-nova.md`.

---

## 6. O que fica por validar visualmente — **NOT TESTED**

Nada nesta lista foi observado. Todos os itens exigem abrir o jogo.

### 6.1 Valor exibido

1. Com saldo acima de 2.147.483.647, o HUD mostra o número real (ex.: `3,000,000,000`) e não o teto.
2. O valor exibido bate com o `/jrmctp` de consulta e com o NBT salvo.
3. Após sair e voltar ao mundo, o número exibido continua o mesmo.
4. Ao trocar de dimensão e ao respawnar, o número não volta para o teto nem para zero.

### 6.2 Largura do texto — risco principal

`numSep` insere separadores. `2,000,000,000` tem 13 caracteres; `9,223,372,036,854,775,807` tem 25.
Os rótulos e caixas foram desenhados para 32 bits.

5. O número não vaza da caixa nem é cortado em `DBCTalkGui` (25 sítios, muitos em caixas estreitas).
6. O número não sobrepõe o rótulo "TP:" em `JRMCoreGuiBars` e `JRMCoreGuiSCM`.
7. Em `StatSheetGui`, o valor cabe na coluna da ficha.
8. Em `JRMCoreGuiScreen`, nenhum botão ou linha vizinha é empurrado.
9. Com resolução GUI pequena (scale 2/3) e com números de 19 dígitos, nada se sobrepõe.

### 6.3 Cores e limiares

10. A cor da barra (verde/amarelo/vermelho) continua coerente com um saldo alto.
11. O aviso de TP baixo continua aparecendo **somente** com saldo realmente abaixo de 100.
12. Nenhuma tela mostra `-1` ou outro valor negativo com saldo alto (sinal de overflow em `int`).

### 6.4 Barras proporcionais

13. A barra de preenchimento satura em 2,1 mil milhões (esperado, ver §4) e não fica vazia.
14. A barra não "reinicia" nem oscila quando o saldo passa de 2.147.483.647.

### 6.4b Mensagem de coleta no chat

O chat de coleta ("You have successfully bought X TP and now has Y") passou a imprimir o saldo de
64 bits, em vez do total limitado. Falta confirmar:

13a. Após uma coleta com saldo acima de 2.147.483.647, o chat mostra o mesmo número que a HUD.
13b. O número do chat não quebra a linha nem sai da largura da mensagem (25 caracteres possíveis).
13c. O log do servidor (`PWSPlog`) mostra o mesmo valor do chat.

O trecho "and N has gone wasted!" foi **suprimido**: o excedente acima de `getMaxTP()` já não é
descartado, portanto anunciá-lo como perdido era falso. Os dois testes de branch passaram a
`ICONST_0`, forçando o caminho `"."`. Falta confirmar:

13d. Com saldo entre 2.000.000.000 e 2.147.483.647, uma coleta pequena não mostra "has gone wasted".
13e. A frase termina em `.` e não ficou nenhum fragmento solto (" and  has gone wasted").

Ver `05-arquitetura-nova.md` §4.2 para o mecanismo e `06-testes.md` §6.1 para o teste.

### 6.5 Consistência entre telas

15. `JRMCoreGuiBars`, `JRMCoreGuiSCM`, `JRMCoreGuiScreen`, `StatSheetGui` e `DBCTalkGui` mostram o
    **mesmo** número para o mesmo jogador no mesmo instante.
16. Em servidor dedicado, dois jogadores com saldos diferentes veem cada um o seu valor.

### 6.6 Compatibilidade de instalação

17. Os três JARs patcheados juntos (JRMCore, NPCDBC, DBC) sobem sem `NoSuchFieldError` em
    `curTPLong`.
18. Cliente com DBC patcheado e JRMCore **não** patcheado falha de forma visível, não silenciosa:
    `GETSTATIC curTPLong` não resolve e o primeiro desenho lança `NoSuchFieldError`. Isso é
    esperado e é o motivo de os três JARs andarem juntos.
19. CustomNPCs + NPCDBC patcheado continuam carregando (mixins do addon intactos).

---

## 7. Limites desta verificação

O verificador confirma, por classe: nenhuma leitura do espelho seguida de `I2L` restou, existe pelo
menos uma leitura de `curTPLong:J`, todas as classes parseiam, todas as versões são ≤ 52 e todos os
métodos passam análise de fluxo de dados do ASM. Isso prova **forma**, não **pixels**.

Um número correto desenhado fora da caixa é um bug que nenhum verificador estrutural pega.
