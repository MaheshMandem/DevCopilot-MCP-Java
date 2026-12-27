package com.mahesh.devassistant.service;

import com.mahesh.devassistant.api.dto.DevAssistantDtos.CodeUnitSummary;
import com.mahesh.devassistant.api.dto.DevAssistantDtos.McpToolDescriptor;
import com.mahesh.devassistant.domain.IndexedCodeUnit;
import com.mahesh.devassistant.repository.IndexedCodeUnitRepository;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class DevToolRegistryService {

    private final AstAwareCodeIndexerService indexerService;
    private final IndexedCodeUnitRepository repository;

    public DevToolRegistryService(
            AstAwareCodeIndexerService indexerService,
            IndexedCodeUnitRepository repository) {
        this.indexerService = indexerService;
        this.repository = repository;
    }

    public List<McpToolDescriptor> listTools() {
        return List.of(
                new McpToolDescriptor(
                        "search_code",
                        "Semantic search across AST-chunked Java classes, methods, and markdown docs",
                        Map.of(
                                "type", "object",
                                "properties", Map.of("query", Map.of("type", "string")),
                                "required", List.of("query")
                        )
                ),
                new McpToolDescriptor(
                        "read_symbol",
                        "Read exact source code for a Java class or method symbol",
                        Map.of(
                                "type", "object",
                                "properties", Map.of("symbol", Map.of("type", "string")),
                                "required", List.of("symbol")
                        )
                ),
                new McpToolDescriptor(
                        "list_files",
                        "List all indexed source files and symbol boundaries",
                        Map.of("type", "object", "properties", Map.of())
                )
        );
    }

    public Object invokeTool(String toolName, Map<String, Object> args) {
        return switch (toolName) {
            case "search_code" -> {
                String query = String.valueOf(args.getOrDefault("query", "")).trim();
                if (query.isEmpty()) throw new IllegalArgumentException("query parameter is required");
                yield indexerService.searchSemantic(query, 4);
            }
            case "read_symbol" -> {
                String symbol = String.valueOf(args.getOrDefault("symbol", "")).trim();
                if (symbol.isEmpty()) throw new IllegalArgumentException("symbol parameter is required");
                List<IndexedCodeUnit> matches = repository.findBySymbolNameContainingIgnoreCase(symbol);
                yield matches.stream().map(u -> indexerService.toSummary(u, 1.0)).toList();
            }
            case "list_files" -> indexerService.listAll().stream()
                    .map(CodeUnitSummary::filePath)
                    .distinct()
                    .toList();
            default -> throw new IllegalArgumentException("Unknown read-only tool: " + toolName);
        };
    }
}
