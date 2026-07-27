// Unit tests for GlobalExceptionHandler covering each mapped exception -> HTTP status.
// The Temporal exception types are mocked so the test does not depend on their constructors.
package io.temporal.prototype.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import io.temporal.client.WorkflowNotFoundException;
import io.temporal.client.WorkflowUpdateException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void notFoundMapsTo404() {
        ResponseEntity<ErrorResponse> response =
            handler.handleNotFound(mock(WorkflowNotFoundException.class));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().error()).isEqualTo("NOT_FOUND");
    }

    @Test
    void updateFailureMapsTo400() {
        ResponseEntity<ErrorResponse> response =
            handler.handleUpdateFailure(mock(WorkflowUpdateException.class));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().error()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void illegalArgumentMapsTo400() {
        ResponseEntity<ErrorResponse> response =
            handler.handleValidationFailure(new IllegalArgumentException("bad"));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().message()).isEqualTo("bad");
    }
}
