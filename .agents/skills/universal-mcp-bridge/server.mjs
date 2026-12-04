#!/usr/bin/env node
/**
 * universal-mcp-bridge — servidor MCP mínimo (stdio, JSON-RPC 2.0, zero dependências).
 *
 * Expõe uma única ferramenta, `ping`, para provar que a bridge está viva e que o
 * servidor MCP responde ao cliente. Também implementa o método nativo `ping` do MCP.
 *
 * Uso:
 *   node server.mjs
 *
 * Registro no Freebuff (Settings -> MCP -> Add server):
 *   command: node
 *   args:    ["<caminho absoluto deste arquivo>"]
 *
 * Protocolo: mensagens JSON por linha em stdin/stdout (MCP stdio transport).
 */

import readline from "node:readline";

const SERVER_NAME = "universal-mcp-bridge";
const SERVER_VERSION = "1.0.0";
const PROTOCOL_VERSION = "2024-11-05";
const STARTED_AT = Date.now();

const TOOLS = [
  {
    name: "ping",
    description:
      "Health check da bridge. Retorna 'pong' com nome, versão, uptime, pid e plataforma do servidor MCP.",
    inputSchema: {
      type: "object",
      properties: {},
      additionalProperties: false,
    },
  },
];

function send(message) {
  process.stdout.write(JSON.stringify(message) + "\n");
}

function reply(id, result) {
  send({ jsonrpc: "2.0", id, result });
}

function fail(id, code, message) {
  send({ jsonrpc: "2.0", id, error: { code, message } });
}

function pong() {
  const uptimeMs = Date.now() - STARTED_AT;
  return {
    status: "pong",
    server: SERVER_NAME,
    version: SERVER_VERSION,
    uptimeMs,
    pid: process.pid,
    platform: process.platform,
    node: process.version,
  };
}

function handle(message) {
  const { id, method, params } = message;
  const isNotification = id === undefined || id === null;

  switch (method) {
    case "initialize":
      reply(id, {
        protocolVersion: PROTOCOL_VERSION,
        capabilities: { tools: {} },
        serverInfo: { name: SERVER_NAME, version: SERVER_VERSION },
      });
      return;

    case "notifications/initialized":
    case "notifications/cancelled":
      return;

    case "ping":
      if (!isNotification) reply(id, {});
      return;

    case "tools/list":
      reply(id, { tools: TOOLS });
      return;

    case "tools/call": {
      const name = params && params.name;
      if (name !== "ping") {
        reply(id, {
          content: [{ type: "text", text: `unknown tool: ${name}` }],
          isError: true,
        });
        return;
      }
      reply(id, {
        content: [{ type: "text", text: JSON.stringify(pong(), null, 2) }],
        isError: false,
      });
      return;
    }

    case "resources/list":
      reply(id, { resources: [] });
      return;

    case "prompts/list":
      reply(id, { prompts: [] });
      return;

    default:
      if (!isNotification) fail(id, -32601, `method not found: ${method}`);
  }
}

const rl = readline.createInterface({ input: process.stdin, crlfDelay: Infinity });

rl.on("line", (line) => {
  const trimmed = line.trim();
  if (!trimmed) return;
  let message;
  try {
    message = JSON.parse(trimmed);
  } catch (err) {
    send({
      jsonrpc: "2.0",
      id: null,
      error: { code: -32700, message: "parse error: " + err.message },
    });
    return;
  }
  try {
    handle(message);
  } catch (err) {
    fail(message.id ?? null, -32603, "internal error: " + err.message);
  }
});

rl.on("close", () => process.exit(0));
process.stderr.write(`[${SERVER_NAME}] v${SERVER_VERSION} escutando em stdio\n`);
