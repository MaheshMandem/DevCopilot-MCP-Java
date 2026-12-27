package com.mahesh.devassistant.api;

import com.mahesh.devassistant.api.dto.DevAssistantDtos.*;
import com.mahesh.devassistant.service.AstAwareCodeIndexerService;
import com.mahesh.devassistant.service.BoundedAgentService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dev")
@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:5175"})
public class DevAssistantController {

    private final AstAwareCodeIndexerService indexerService;
    private final BoundedAgentService agentService;

    public DevAssistantController(AstAwareCodeIndexerService indexerService, BoundedAgentService agentService) {
        this.indexerService = indexerService;
        this.agentService = agentService;
    }

    @PostMapping("/index")
    @ResponseStatus(HttpStatus.CREATED)
    public List<CodeUnitSummary> index(@Valid @RequestBody IndexFileRequest req) {
        return indexerService.indexFile(req.filePath(), req.content());
    }

    @GetMapping("/symbols")
    public List<CodeUnitSummary> symbols() {
        return indexerService.listAll();
    }

    @PostMapping("/ask")
    public AskDevResponse ask(@Valid @RequestBody AskDevRequest req) {
        return agentService.ask(req);
    }
}
