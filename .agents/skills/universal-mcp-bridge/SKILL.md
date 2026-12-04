---
name: universal-mcp-bridge
description: Bridge MCP local (stdio) que expõe a ferramenta `ping` para provar que um servidor MCP está conectado e respondendo. Use quando o usuário pedir para instalar/validar a universal-mcp-bridge, testar conectividade MCP, ou pedir "quais ferramentas MCP estão disponíveis".
---

# universal-mcp-bridge

Servidor MCP mínimo, **stdio / JSON-RPC 2.0**, sem dependências (`node` apenas).
Expõe uma ferramenta: **`ping`**.

## O que ele faz

| Ferramenta | Retorno |
|---|---|
| `ping` | `pong` + `server`, `version`, `uptimeMs`, `pid`, `platform`, `node` |

Implementa também o método nativo MCP `ping`, `initialize`, `tools/list`,
`notifications/initialized`, `resources/list` e `prompts/list`.

## Arquivos

```
.agents/skills/universal-mcp-bridge/
├── SKILL.md      este arquivo
└── server.mjs    o servidor MCP (stdio)
```

## Registro no Freebuff (Desktop)

O arquivo `~/.freebuff/mcp.json` é o cache interno do app (contém `launchHash`,
`manifestHash`, `approvedManifest`, `generation`) e **não deve ser editado à mão** —
entradas escritas manualmente não passam pelo fluxo de aprovação. Use a UI:

1. Abra **Settings → MCP** (ou o painel de MCP do Desktop).
2. **Add server → Command**.
3. `command`: `node`
4. `args`: `["C:\\Users\\Fernando\\Desktop\\NanatsuCore\\.agents\\skills\\universal-mcp-bridge\\server.mjs"]`
5. Salve e reinicie a sessão do Freebuff (a lista de ferramentas é carregada no início da sessão).

Depois disso a ferramenta aparece como `universal-mcp-bridge › ping`.

## Verificação sem o app (reproduzível)

```bash
cd /c/Users/Fernando/Desktop/NanatsuCore
printf '%s\n' \
  '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05","capabilities":{},"clientInfo":{"name":"cli","version":"1"}}}' \
  '{"jsonrpc":"2.0","method":"notifications/initialized"}' \
  '{"jsonrpc":"2.0","id":2,"method":"tools/list"}' \
  '{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"ping","arguments":{}}}' \
  | node .agents/skills/universal-mcp-bridge/server.mjs
```

Saída esperada (uma linha JSON por resposta):

1. `initialize` → `serverInfo.name = "universal-mcp-bridge"`
2. `tools/list` → `[{"name":"ping", ...}]`
3. `tools/call ping` → `content[0].text` contendo `"status": "pong"`

## Limitações

- Não descobre servidores MCP existentes; é um alvo de teste de conectividade.
- Não faz proxy para servidores remotos.
- Uma instância por sessão; usa apenas stdin/stdout.
