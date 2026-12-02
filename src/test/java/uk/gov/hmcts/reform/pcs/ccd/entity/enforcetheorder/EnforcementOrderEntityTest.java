package uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.entity.BailiffNoteEntity;

import static org.assertj.core.api.Assertions.assertThat;

class EnforcementOrderEntityTest {

    private EnforcementOrderEntity underTest;

    @BeforeEach
    void setUp() {
        underTest = new EnforcementOrderEntity();
    }

    @Test
    void shouldUpdateCaseOnTenancyLicenceWhenSet() {
        // Given
        BailiffNoteEntity bailiffNote1 = BailiffNoteEntity.builder().build();
        BailiffNoteEntity bailiffNote2 = BailiffNoteEntity.builder().build();

        // When
        underTest.addBailiffNote(bailiffNote1);
        underTest.addBailiffNote(bailiffNote2);

        // Then
        assertThat(underTest.getBailiffNotes()).containsExactly(bailiffNote1, bailiffNote2);
        assertThat(bailiffNote1.getEnforcementOrder()).isEqualTo(underTest);
        assertThat(bailiffNote2.getEnforcementOrder()).isEqualTo(underTest);
    }

}
