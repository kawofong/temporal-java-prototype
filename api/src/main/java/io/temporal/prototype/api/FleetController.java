// REST controller for the fleet analysis workflow.
// Maps HTTP endpoints to Temporal workflow start and the getStatus query.
package io.temporal.prototype.api;

import io.temporal.prototype.fleet.models.FleetAnalysisState;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/fleet")
public class FleetController {

    private final FleetService fleetService;

    public FleetController(FleetService fleetService) {
        this.fleetService = fleetService;
    }

    @PostMapping
    public ResponseEntity<StartFleetAnalysisResponse> start(
            @RequestBody StartFleetAnalysisRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(fleetService.start(request));
    }

    @GetMapping("/{analysisId}")
    public FleetAnalysisState get(@PathVariable String analysisId) {
        return fleetService.getStatus(analysisId);
    }
}
