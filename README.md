# DevCopilot-MCP-Java — AI Developer Assistant & MCP Tool Server

Developer productivity application built with **Java 17, Spring Boot 3, AST-boundary Java/Markdown chunking, Vector Search, Bounded Multi-Step Agent Loops, Model Context Protocol (MCP) JSON-RPC 2.0, and React + TypeScript**.

## Key Capabilities
- **AST-Boundary Code Indexing:** Splits Java source along class and method signatures with exact line ranges (`Lstart-Lend`).
- **Bounded Agent Loop (`maxSteps = 4`):** Executes deterministic `PLAN -> TOOL_CALL -> OBSERVATION -> FINAL` reasoning with sliding-window session memory.
- **MCP JSON-RPC 2.0 Server (`POST /mcp`):** Supports `initialize`, `tools/list`, `tools/call` (`search_code`, `read_symbol`, `list_files`), and `resources/list`.

## Run Locally
```powershell
cd backend && mvn spring-boot:run
cd ../frontend && npm install && npm run dev
```
