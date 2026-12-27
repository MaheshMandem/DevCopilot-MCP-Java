package com.mahesh.devassistant.api.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.Map;

public final class DevAssistantDtos {
    private DevAssistantDtos() {}

    public record IndexFileRequest(
            @NotBlank String filePath,
            @NotBlank String content
    ) {}

    public record CodeUnitSummary(
            String filePath,
            String symbolName,
            String unitType,
            int startLine,
            int endLine,
            double score,
            String preview
    ) {}

    public record AgentStepTrace(
            int step,
            String phase, // PLAN, TOOL_CALL, OBSERVATION, FINAL
            String toolName,
            String detail
    ) {}

    public record AskDevRequest(
            String sessionId,
            @NotBlank String question,
            String provider
    ) {}

    public record AskDevResponse(
            String sessionId,
            String answer,
            String providerUsed,
            int stepsUsed,
            List<AgentStepTrace> traces,
            List<CodeUnitSummary> referencedSymbols
    ) {}

    public record McpJsonRpcRequest(
            String jsonrpc,
            Object id,
            @NotBlank String method,
            Map<String, Object> params
    ) {}

    public record McpToolDescriptor(
            String name,
            String description,
            Map<String, Object> inputSchema
    ) {}
}
