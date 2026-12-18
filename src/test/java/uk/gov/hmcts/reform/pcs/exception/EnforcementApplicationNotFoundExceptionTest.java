package uk.gov.hmcts.reform.pcs.exception;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class EnforcementApplicationNotFoundExceptionTest {

    @Test
    void shouldSetErrorMessageFromApplicationId() {
        // Given
        UUID applicationId = UUID.fromString("243466de-ac25-4615-8648-f2d9edaeb86b");

        // When
        EnforcementApplicationNotFoundException exception = new EnforcementApplicationNotFoundException(applicationId);

        // Then
        assertThat(exception)
            .hasMessage("No enforcement application found with ID 243466de-ac25-4615-8648-f2d9edaeb86b");
    }

}
