// Web-layer tests for FleetController using standalone MockMvc (no Spring context, so the Temporal
// client auto-config is not loaded). Verifies request/response mapping for start and the status
// query, plus the 400 path via GlobalExceptionHandler.
package io.temporal.prototype.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.temporal.prototype.fleet.models.FleetAnalysisState;
import io.temporal.prototype.fleet.models.FleetAnalysisStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class FleetControllerTest {

    private FleetService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = Mockito.mock(FleetService.class);
        mockMvc = MockMvcBuilders
            .standaloneSetup(new FleetController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @Test
    void startReturns201WithAnalysisId() throws Exception {
        when(service.start(any())).thenReturn(new StartFleetAnalysisResponse("analysis-1", "started"));
        mockMvc.perform(post("/api/v1/fleet")
                .contentType("application/json")
                .content("{\"region\":\"us-west\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.analysisId").value("analysis-1"));
    }

    @Test
    void getReturnsFleetAnalysisState() throws Exception {
        FleetAnalysisState state = new FleetAnalysisState();
        state.setRegion("us-west");
        state.setStatus(FleetAnalysisStatus.CREATING_ALARM);
        when(service.getStatus("analysis-1")).thenReturn(state);
        mockMvc.perform(get("/api/v1/fleet/analysis-1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("CREATING_ALARM"))
            .andExpect(jsonPath("$.region").value("us-west"));
    }

    @Test
    void startWithBadInputReturns400() throws Exception {
        doThrow(new IllegalArgumentException("region is required")).when(service).start(any());
        mockMvc.perform(post("/api/v1/fleet")
                .contentType("application/json").content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
    }
}
