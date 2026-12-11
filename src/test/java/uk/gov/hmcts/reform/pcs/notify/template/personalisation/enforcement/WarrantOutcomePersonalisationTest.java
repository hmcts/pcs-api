package uk.gov.hmcts.reform.pcs.notify.template.personalisation.enforcement;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class WarrantOutcomePersonalisationTest {

    @Test
    void shouldBuildMapWithValues() {
        // Given
        WarrantOutcomePersonalisation warrantOutcomePersonalisation = WarrantOutcomePersonalisation.builder()
            .salutationName("some salutation name")
            .caseNumber("some case number")
            .caseName("some case name")
            .caseOverviewUrl("some case overview URL")
            .bailiffComments("some bailiff comments")
            .build();

        // When
        Map<String, Object> personalisationMap = warrantOutcomePersonalisation.toMap();

        // Then
        assertThat(personalisationMap)
            .containsEntry("salutationName", "some salutation name")
            .containsEntry("caseNumber", "some case number")
            .containsEntry("caseName", "some case name")
            .containsEntry("caseOverviewUrl", "some case overview URL")
            .containsEntry("bailiffComments", "some bailiff comments");
    }

}
