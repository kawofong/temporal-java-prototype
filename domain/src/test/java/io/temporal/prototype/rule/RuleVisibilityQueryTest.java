// Unit tests for the Visibility list query builder and the workflow-id <-> ruleId mapping. These are
// pure string logic, tested in isolation because TestWorkflowEnvironment does not implement
// ListWorkflowExecutions (the list flow itself is verified against a real dev server).
package io.temporal.prototype.rule;

import static org.assertj.core.api.Assertions.assertThat;

import io.temporal.prototype.rule.models.RuleStatus;
import org.junit.jupiter.api.Test;

class RuleVisibilityQueryTest {

    @Test
    void allMatchesEveryRuleWorkflow() {
        assertThat(RuleVisibilityQuery.all()).isEqualTo("WorkflowType = 'RuleWorkflow'");
    }

    @Test
    void forStatusAddsTheRuleStatusClause() {
        assertThat(RuleVisibilityQuery.forStatus(RuleStatus.ACTIVE))
            .isEqualTo("WorkflowType = 'RuleWorkflow' AND ruleStatus = 'ACTIVE'");
        assertThat(RuleVisibilityQuery.forStatus(RuleStatus.INACTIVE))
            .isEqualTo("WorkflowType = 'RuleWorkflow' AND ruleStatus = 'INACTIVE'");
    }

    @Test
    void forStatusNullFallsBackToAll() {
        assertThat(RuleVisibilityQuery.forStatus(null)).isEqualTo(RuleVisibilityQuery.all());
    }

    @Test
    void workflowIdRoundTripsWithRuleId() {
        String ruleId = "3f2504e0-4f89-41d3-9a0c-0305e82c3301";
        assertThat(RuleWorkflowId.of(ruleId)).isEqualTo("rule/" + ruleId);
        assertThat(RuleWorkflowId.ruleIdOf(RuleWorkflowId.of(ruleId))).isEqualTo(ruleId);
    }

    @Test
    void ruleIdOfToleratesMissingPrefix() {
        assertThat(RuleWorkflowId.ruleIdOf("bare-id")).isEqualTo("bare-id");
    }
}
