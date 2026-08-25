// REST controller for the rule entity workflow.
// Maps HTTP endpoints to Temporal workflow start, query, updates, plus the Visibility list and the
// API-level copy. Path/DTO conventions follow the Workflow <-> app contract parity standard.
package io.temporal.prototype.api;

import io.temporal.prototype.rule.models.FieldUpdate;
import io.temporal.prototype.rule.models.RuleState;
import io.temporal.prototype.rule.models.RuleStatus;
import io.temporal.prototype.rule.models.RuleSummary;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/rules")
public class RuleController {

    private final RuleService ruleService;

    public RuleController(RuleService ruleService) {
        this.ruleService = ruleService;
    }

    @PostMapping
    public ResponseEntity<StartRuleResponse> start(@RequestBody StartRuleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ruleService.start(request));
    }

    // Visibility list, optionally filtered by status (?status=ACTIVE). Backed by the ruleStatus
    // search attribute; beyond the fixed path conventions (see spec §9/§10).
    @GetMapping
    public List<RuleSummary> list(@RequestParam(required = false) RuleStatus status) {
        return ruleService.list(status);
    }

    @GetMapping("/{ruleId}")
    public RuleState get(@PathVariable String ruleId) {
        return ruleService.getRule(ruleId);
    }

    @PostMapping("/{ruleId}/updateCondition")
    public RuleState updateCondition(
            @PathVariable String ruleId, @RequestBody FieldUpdate update) {
        return ruleService.updateCondition(ruleId, update);
    }

    @PostMapping("/{ruleId}/updateConsequence")
    public RuleState updateConsequence(
            @PathVariable String ruleId, @RequestBody FieldUpdate update) {
        return ruleService.updateConsequence(ruleId, update);
    }

    @PostMapping("/{ruleId}/updateDescription")
    public RuleState updateDescription(
            @PathVariable String ruleId, @RequestBody FieldUpdate update) {
        return ruleService.updateDescription(ruleId, update);
    }

    @PostMapping("/{ruleId}/deleteRule")
    public RuleState deleteRule(@PathVariable String ruleId) {
        return ruleService.deleteRule(ruleId);
    }

    // Signal: fire-and-forget, so 202 like the booking signals — the roll happens once the rule's
    // queue is drained, and the caller keeps using the same ruleId either way.
    @PostMapping("/{ruleId}/forceContinueAsNew")
    public ResponseEntity<Void> forceContinueAsNew(@PathVariable String ruleId) {
        ruleService.forceContinueAsNew(ruleId);
        return ResponseEntity.accepted().build();
    }

    // Copy Rule (API-level, no workflow): starts a new run cloned from the source; returns the new id.
    @PostMapping("/{ruleId}/copy")
    public ResponseEntity<StartRuleResponse> copy(@PathVariable String ruleId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ruleService.copy(ruleId));
    }
}
