package uk.gov.hmcts.reform.pcs.notify.template.personalisation;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PreRenderedPersonalisationTest {

    @Test
    void shouldBuildMapWithValues() {
        // Given
        PreRenderedPersonalisation preRenderedPersonalisation = PreRenderedPersonalisation.builder()
            .subject("some subject")
            .emailContent("some email content")
            .build();

        // When
        Map<String, Object> personalisationMap = preRenderedPersonalisation.toMap();

        // Then
        assertThat(personalisationMap)
            .containsEntry("subject", "some subject")
            .containsEntry("emailContent", "some email content");
    }

}
