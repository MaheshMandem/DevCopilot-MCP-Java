package com.mahesh.devassistant.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mahesh.devassistant.api.dto.DevAssistantDtos.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class BoundedAgentService {

    private final DevToolRegistryService toolRegistry;
    private final AstAwareCodeIndexerService indexerService;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final int maxSteps;
    private final int memoryWindow;
    private final String geminiApiKey;
    private final String geminiModel;
    private final String anthropicApiKey;
    private final String anthropicModel;

    private final Map<String, Deque<String>> sessionMemory = new ConcurrentHashMap<>();

    public BoundedAgentService(
            DevToolRegistryService toolRegistry,
            AstAwareCodeIndexerService indexerService,
            ObjectMapper objectMapper,
            @Value("${app.agent.max-steps:4}") int maxSteps,
            @Value("${app.agent.memory-window:6}") int memoryWindow,
            @Value("${app.llm.gemini-api-key:}") String geminiApiKey,
            @Value("${app.llm.gemini-model:gemini-2.0-flash}") String geminiModel,
            @Value("${app.llm.anthropic-api-key:}") String anthropicApiKey,
            @Value("${app.llm.anthropic-model:claude-3-5-sonnet-latest}") String anthropicModel) {
        this.toolRegistry = toolRegistry;
        this.indexerService = indexerService;
        this.objectMapper = objectMapper;
        this.restClient = RestClient.builder().build();
        this.maxSteps = maxSteps;
        this.memoryWindow = memoryWindow;
        this.geminiApiKey = geminiApiKey == null ? "" : geminiApiKey.trim();
        this.geminiModel = geminiModel;
        this.anthropicApiKey = anthropicApiKey == null ? "" : anthropicApiKey.trim();
        this.anthropicModel = anthropicModel;
    }

    @SuppressWarnings("unchecked")
    public AskDevResponse ask(AskDevRequest req) {
        String sessionId = (req.sessionId() == null || req.sessionId().isBlank())
                ? UUID.randomUUID().toString()
                : req.sessionId();

        List<AgentStepTrace> traces = new ArrayList<>();
        int step = 0;

        // Step 1: Bounded search_code tool invocation
        step++;
        traces.add(new AgentStepTrace(step, "PLAN", "search_code",
                "Searching indexed Java symbols and documentation for: " + req.question()));
        List<CodeUnitSummary> searchHits = (List<CodeUnitSummary>) toolRegistry.invokeTool(
                "search_code", Map.of("query", req.question()));
        traces.add(new AgentStepTrace(step, "OBSERVATION", "search_code",
                "Retrieved " + searchHits.size() + " AST-bounded symbols."));

        // Step 2: If top symbol found, inspect exact symbol details
        if (!searchHits.isEmpty() && step < maxSteps) {
            step++;
            String topSymbol = searchHits.get(0).symbolName();
            traces.add(new AgentStepTrace(step, "TOOL_CALL", "read_symbol",
                    "Inspecting boundary lines for symbol: " + topSymbol));
            List<CodeUnitSummary> exact = (List<CodeUnitSummary>) toolRegistry.invokeTool(
                    "read_symbol", Map.of("symbol", topSymbol));
            traces.add(new AgentStepTrace(step, "OBSERVATION", "read_symbol",
                    "Verified " + exact.size() + " symbol definition(s) in " + searchHits.get(0).filePath()));
        }

        String memorySummary = buildMemorySummary(sessionId);
        String providerChoice = req.provider() == null ? "AUTO" : req.provider().toUpperCase();
        String answer;
        String providerUsed;

        if (searchHits.isEmpty()) {
            answer = "No matching indexed symbols or architecture docs were found. Index the relevant Java files or Markdown docs first.";
            providerUsed = "BOUNDED_TOOL_GUARDRAIL";
        } else {
            String prompt = buildPrompt(req.question(), memorySummary, searchHits);
            if (("CLAUDE".equals(providerChoice) || "AUTO".equals(providerChoice)) && !anthropicApiKey.isEmpty()) {
                answer = tryClaude(prompt).orElseGet(() -> synthesizeFromCodeUnits(req.question(), searchHits));
                providerUsed = "CLAUDE (" + anthropicModel + ")";
            } else if (("GEMINI".equals(providerChoice) || "AUTO".equals(providerChoice)) && !geminiApiKey.isEmpty()) {
                answer = tryGemini(prompt).orElseGet(() -> synthesizeFromCodeUnits(req.question(), searchHits));
                providerUsed = "GEMINI (" + geminiModel + ")";
            } else {
                answer = synthesizeFromCodeUnits(req.question(), searchHits);
                providerUsed = "TOOL_GROUNDED_LOCAL";
            }
        }

        step++;
        traces.add(new AgentStepTrace(Math.min(step, maxSteps), "FINAL", "synthesizer",
                "Completed within maxSteps=" + maxSteps + " budget."));

        recordMemory(sessionId, "Q: " + req.question() + " -> Symbols: " +
                searchHits.stream().map(CodeUnitSummary::symbolName).collect(Collectors.joining(", ")));

        return new AskDevResponse(sessionId, answer, providerUsed, traces.size(), traces, searchHits);
    }

    private String synthesizeFromCodeUnits(String question, List<CodeUnitSummary> units) {
        StringBuilder sb = new StringBuilder();
        sb.append("Grounded code analysis for: \"").append(question).append("\"\n\n");
        for (CodeUnitSummary u : units) {
            sb.append("• **").append(u.symbolName()).append("** (`")
              .append(u.filePath()).append("`, lines ")
              .append(u.startLine()).append("-").append(u.endLine()).append("):\n")
              .append("  ").append(u.preview().replace('\n', ' ')).append("\n\n");
        }
        return sb.toString().trim();
    }

    private String buildPrompt(String question, String memory, List<CodeUnitSummary> units) {
        String ctx = units.stream()
                .map(u -> "%s (%s L%d-%d):\n%s".formatted(u.symbolName(), u.filePath(), u.startLine(), u.endLine(), u.preview()))
                .collect(Collectors.joining("\n\n"));
        return "Sliding Memory:\n" + memory + "\n\nCode Context:\n" + ctx + "\n\nDeveloper Question:\n" + question;
    }

    private Optional<String> tryGemini(String prompt) {
        try {
            String url = "https://generativelanguage.googleapis.com/v1beta/models/" + geminiModel + ":generateContent?key=" + geminiApiKey;
            Map<String, Object> body = Map.of("contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))));
            String raw = restClient.post().uri(url).contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(String.class);
            return Optional.of(objectMapper.readTree(raw).path("candidates").path(0).path("content").path("parts").path(0).path("text").asText());
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private Optional<String> tryClaude(String prompt) {
        try {
            Map<String, Object> body = Map.of(
                    "model", anthropicModel,
                    "max_tokens", 700,
                    "messages", List.of(Map.of("role", "user", "content", prompt))
            );
            String raw = restClient.post()
                    .uri("https://api.anthropic.com/v1/messages")
                    .header("x-api-key", anthropicApiKey)
                    .header("anthropic-version", "2023-06-01")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
            JsonNode root = objectMapper.readTree(raw);
            return Optional.of(root.path("content").path(0).path("text").asText());
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private String buildMemorySummary(String sessionId) {
        Deque<String> deque = sessionMemory.get(sessionId);
        if (deque == null || deque.isEmpty()) return "(new session)";
        return String.join("\n", deque);
    }

    private void recordMemory(String sessionId, String entry) {
        Deque<String> deque = sessionMemory.computeIfAbsent(sessionId, k -> new ArrayDeque<>());
        synchronized (deque) {
            deque.addLast(entry);
            while (deque.size() > memoryWindow) {
                deque.removeFirst();
            }
        }
    }
}
