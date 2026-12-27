package com.mahesh.devassistant.service;

import com.mahesh.devassistant.api.dto.DevAssistantDtos.CodeUnitSummary;
import com.mahesh.devassistant.domain.IndexedCodeUnit;
import com.mahesh.devassistant.repository.IndexedCodeUnitRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AstAwareCodeIndexerService {

    private static final Pattern JAVA_CLASS_PATTERN =
            Pattern.compile("(?:public|protected|private)?\\s*(?:class|interface|record|enum)\\s+([A-Za-z0-9_]+)");
    private static final Pattern JAVA_METHOD_PATTERN =
            Pattern.compile("^\\s*(?:public|protected|private)\\s+(?:static\\s+)?[\\w<>\\[\\],\\s]+\\s+([a-zA-Z0-9_]+)\\s*\\(");

    private final IndexedCodeUnitRepository repository;
    private final CodeEmbeddingService embeddingService;

    public AstAwareCodeIndexerService(
            IndexedCodeUnitRepository repository,
            CodeEmbeddingService embeddingService) {
        this.repository = repository;
        this.embeddingService = embeddingService;
    }

    /**
     * Splits Java source along class/method boundaries and Markdown along heading sections
     * rather than arbitrary character offsets.
     */
    @Transactional
    public List<CodeUnitSummary> indexFile(String filePath, String content) {
        String cleanPath = filePath.replace('\\', '/').trim();
        repository.deleteByFilePath(cleanPath);

        List<IndexedCodeUnit> units = cleanPath.endsWith(".java")
                ? parseJavaUnits(cleanPath, content)
                : parseDocUnits(cleanPath, content);

        repository.saveAll(units);
        return units.stream().map(u -> toSummary(u, 1.0)).toList();
    }

    private List<IndexedCodeUnit> parseJavaUnits(String filePath, String content) {
        String[] lines = content.split("\\R");
        List<IndexedCodeUnit> units = new ArrayList<>();

        String currentClass = extractClassName(content);
        int blockStart = 1;
        String currentSymbol = currentClass;
        String currentType = "CLASS";
        StringBuilder buffer = new StringBuilder();

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            Matcher methodMatcher = JAVA_METHOD_PATTERN.matcher(line);
            if (methodMatcher.find() && buffer.length() > 0) {
                units.add(buildUnit(filePath, currentSymbol, currentType, blockStart, i, buffer.toString()));
                buffer.setLength(0);
                blockStart = i + 1;
                currentSymbol = currentClass + "#" + methodMatcher.group(1);
                currentType = "METHOD";
            }
            buffer.append(line).append('\n');
        }
        if (buffer.length() > 0) {
            units.add(buildUnit(filePath, currentSymbol, currentType, blockStart, lines.length, buffer.toString()));
        }
        return units;
    }

    private List<IndexedCodeUnit> parseDocUnits(String filePath, String content) {
        String[] lines = content.split("\\R");
        List<IndexedCodeUnit> units = new ArrayList<>();
        int start = 1;
        String heading = filePath;
        StringBuilder buf = new StringBuilder();

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.startsWith("#") && buf.length() > 0) {
                units.add(buildUnit(filePath, heading, "DOC_SECTION", start, i, buf.toString()));
                buf.setLength(0);
                start = i + 1;
                heading = line.replaceAll("^#+\\s*", "").trim();
            }
            buf.append(line).append('\n');
        }
        if (buf.length() > 0) {
            units.add(buildUnit(filePath, heading, "DOC_SECTION", start, lines.length, buf.toString()));
        }
        return units;
    }

    private String extractClassName(String content) {
        Matcher m = JAVA_CLASS_PATTERN.matcher(content);
        return m.find() ? m.group(1) : "TopLevelUnit";
    }

    private IndexedCodeUnit buildUnit(
            String filePath, String symbol, String type, int startLine, int endLine, String body) {
        IndexedCodeUnit u = new IndexedCodeUnit();
        u.setFilePath(filePath);
        u.setSymbolName(symbol);
        u.setUnitType(type);
        u.setStartLine(startLine);
        u.setEndLine(endLine);
        u.setContent(body.trim());
        u.setEmbeddingJson(embeddingService.serialize(embeddingService.embed(symbol + " " + filePath + " " + body)));
        return u;
    }

    @Transactional(readOnly = true)
    public List<CodeUnitSummary> searchSemantic(String query, int limit) {
        double[] qVec = embeddingService.embed(query);
        return repository.findAll().stream()
                .map(u -> toSummary(u, embeddingService.cosine(qVec, embeddingService.deserialize(u.getEmbeddingJson()))))
                .filter(s -> s.score() >= 0.08)
                .sorted(Comparator.comparingDouble(CodeUnitSummary::score).reversed())
                .limit(limit)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CodeUnitSummary> listAll() {
        return repository.findAll().stream().map(u -> toSummary(u, 1.0)).toList();
    }

    public CodeUnitSummary toSummary(IndexedCodeUnit u, double score) {
        String preview = u.getContent().length() > 380 ? u.getContent().substring(0, 380) + "..." : u.getContent();
        return new CodeUnitSummary(
                u.getFilePath(),
                u.getSymbolName(),
                u.getUnitType(),
                u.getStartLine(),
                u.getEndLine(),
                Math.round(score * 1000.0) / 1000.0,
                preview
        );
    }
}
