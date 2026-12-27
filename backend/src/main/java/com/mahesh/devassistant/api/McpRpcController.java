package com.mahesh.devassistant.api;

import com.mahesh.devassistant.api.dto.DevAssistantDtos.McpJsonRpcRequest;
import com.mahesh.devassistant.service.AstAwareCodeIndexerService;
import com.mahesh.devassistant.service.DevToolRegistryService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/mcp")
@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:5175"})
public class McpRpcController {

    private final DevToolRegistryService toolRegistry;
    private final AstAwareCodeIndexerService indexerService;

    public McpRpcController(DevToolRegistryService toolRegistry, AstAwareCodeIndexerService indexerService) {
        this.toolRegistry = toolRegistry;
        this.indexerService = indexerService;
    }

    @PostMapping
    @SuppressWarnings("unchecked")
    public Map<String, Object> handleRpc(@Valid @RequestBody McpJsonRpcRequest req) {
        Object result = switch (req.method()) {
            case "initialize" -> Map.of(
                    "protocolVersion", "2024-11-05",
                    "serverInfo", Map.of("name", "ai-developer-assistant-mcp", "version", "1.0.0"),
                    "capabilities", Map.of("tools", Map.of(), "resources", Map.of())
            );
            case "tools/list" -> Map.of("tools", toolRegistry.listTools());
            case "tools/call" -> {
                Map<String, Object> params = req.params() == null ? Map.of() : req.params();
                String name = String.valueOf(params.getOrDefault("name", ""));
                Map<String, Object> args = (Map<String, Object>) params.getOrDefault("arguments", Map.of());
                yield Map.of("content", toolRegistry.invokeTool(name, args));
            }
            case "resources/list" -> Map.of("resources", indexerService.listAll().stream()
                    .map(s -> Map.of("uri", "workspace://" + s.filePath(), "name", s.symbolName()))
                    .toList());
            default -> throw new IllegalArgumentException("Unsupported MCP method: " + req.method());
        };
        return Map.of(
                "jsonrpc", "2.0",
                "id", req.id() == null ? 1 : req.id(),
                "result", result
        );
    }
}
