package com.mahesh.devassistant;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class DevAssistantIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void mcpToolsListAndCallReturnBoundedCodeUnits() throws Exception {
        mockMvc.perform(post("/mcp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"jsonrpc":"2.0","id":1,"method":"tools/list","params":{}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.tools", hasSize(3)))
                .andExpect(jsonPath("$.result.tools[0].name").value("search_code"));

        mockMvc.perform(post("/mcp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"read_symbol","arguments":{"symbol":"TransferService"}}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content", hasSize(greaterThan(0))));
    }

    @Test
    void boundedAgentExplainsIndexedCodeWithStepTraces() throws Exception {
        mockMvc.perform(post("/api/dev/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"How does TransferService prevent deadlocks and keep ledger writes atomic?","provider":"AUTO"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stepsUsed", lessThanOrEqualTo(5)))
                .andExpect(jsonPath("$.traces", hasSize(greaterThan(1))))
                .andExpect(jsonPath("$.referencedSymbols[0].symbolName", containsString("TransferService")));
    }
}
