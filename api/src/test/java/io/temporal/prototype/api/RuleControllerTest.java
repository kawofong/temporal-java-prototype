// Web-layer tests for RuleController using standalone MockMvc (no Spring context, so the Temporal
// client auto-config is not loaded). Verifies request/response mapping for create, list, query, the
// three edits, delete, the forceContinueAsNew signal, copy, and the 400 path via
// GlobalExceptionHandler.
package io.temporal.prototype.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.temporal.prototype.rule.models.FieldUpdate;
import io.temporal.prototype.rule.models.RuleState;
import io.temporal.prototype.rule.models.RuleStatus;
import io.temporal.prototype.rule.models.RuleSummary;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class RuleControllerTest {

    private RuleService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = Mockito.mock(RuleService.class);
        mockMvc = MockMvcBuilders
            .standaloneSetup(new RuleController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    private RuleState stateAt(String version, RuleStatus status) {
        RuleState state = new RuleState();
        state.setRuleId("r1");
        state.setVersion(version);
        state.setStatus(status);
        state.setCondition("temperature > 100");
        return state;
    }

    @Test
    void startReturns201WithRuleId() throws Exception {
        when(service.start(any())).thenReturn(new StartRuleResponse("r1", "created"));
        mockMvc.perform(post("/api/v1/rules")
                .contentType("application/json")
                .content("{\"ruleId\":\"r1\",\"condition\":\"c\",\"consequence\":\"q\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.ruleId").value("r1"));
    }

    @Test
    void listReturnsSummaries() throws Exception {
        when(service.list(RuleStatus.ACTIVE))
            .thenReturn(List.of(new RuleSummary("r1", RuleStatus.ACTIVE)));
        mockMvc.perform(get("/api/v1/rules").param("status", "ACTIVE"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].ruleId").value("r1"))
            .andExpect(jsonPath("$[0].status").value("ACTIVE"));
    }

    @Test
    void listWithoutStatusPassesNull() throws Exception {
        when(service.list(null)).thenReturn(List.of());
        mockMvc.perform(get("/api/v1/rules"))
            .andExpect(status().isOk());
    }

    @Test
    void getReturnsRuleState() throws Exception {
        when(service.getRule("r1")).thenReturn(stateAt("v2", RuleStatus.ACTIVE));
        mockMvc.perform(get("/api/v1/rules/r1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value("v2"))
            .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void updateConditionReturnsState() throws Exception {
        when(service.updateCondition(eq("r1"), any(FieldUpdate.class)))
            .thenReturn(stateAt("v2", RuleStatus.ACTIVE));
        mockMvc.perform(post("/api/v1/rules/r1/updateCondition")
                .contentType("application/json").content("{\"value\":\"temperature > 120\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value("v2"));
    }

    @Test
    void updateConsequenceReturnsState() throws Exception {
        when(service.updateConsequence(eq("r1"), any(FieldUpdate.class)))
            .thenReturn(stateAt("v2", RuleStatus.ACTIVE));
        mockMvc.perform(post("/api/v1/rules/r1/updateConsequence")
                .contentType("application/json").content("{\"value\":\"page on-call\"}"))
            .andExpect(status().isOk());
    }

    @Test
    void updateDescriptionReturnsState() throws Exception {
        when(service.updateDescription(eq("r1"), any(FieldUpdate.class)))
            .thenReturn(stateAt("v2", RuleStatus.ACTIVE));
        mockMvc.perform(post("/api/v1/rules/r1/updateDescription")
                .contentType("application/json").content("{\"value\":\"\"}"))
            .andExpect(status().isOk());
    }

    @Test
    void deleteRuleReturnsInactiveState() throws Exception {
        when(service.deleteRule("r1")).thenReturn(stateAt("v2", RuleStatus.INACTIVE));
        mockMvc.perform(post("/api/v1/rules/r1/deleteRule"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("INACTIVE"));
    }

    @Test
    void forceContinueAsNewReturns202() throws Exception {
        mockMvc.perform(post("/api/v1/rules/r1/forceContinueAsNew"))
            .andExpect(status().isAccepted());
        Mockito.verify(service).forceContinueAsNew("r1");
    }

    @Test
    void copyReturns201WithNewId() throws Exception {
        when(service.copy("r1")).thenReturn(new StartRuleResponse("r2", "copied"));
        mockMvc.perform(post("/api/v1/rules/r1/copy"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.ruleId").value("r2"));
    }

    @Test
    void updateRejectionMapsTo400() throws Exception {
        // A validator rejection surfaces as a WorkflowUpdateException the GlobalExceptionHandler maps
        // to 400; that mapping is covered by GlobalExceptionHandlerTest. Here an IllegalArgumentException
        // exercises the same 400 path through the controller without constructing an SDK exception.
        doThrow(new IllegalArgumentException("condition must not be blank"))
            .when(service).updateCondition(eq("r1"), any(FieldUpdate.class));
        mockMvc.perform(post("/api/v1/rules/r1/updateCondition")
                .contentType("application/json").content("{\"value\":\"  \"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
    }
}
