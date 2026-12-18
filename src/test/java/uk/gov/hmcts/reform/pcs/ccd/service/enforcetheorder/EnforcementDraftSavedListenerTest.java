package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class EnforcementDraftSavedListenerTest {

    @Mock
    private EnforcementApplicationService enforcementApplicationService;
    @InjectMocks
    private EnforcementDraftSavedListener underTest;

    @Test
    void shouldListenToEnforcementDraftSaves() {
        assertThat(underTest.eventId()).isEqualTo(EventId.enforceTheOrder);
    }

    @Test
    void shouldRecordTheDraftSaveOnTheApplication() {
        // When
        underTest.onDraftSaved(1234L);

        // Then
        verify(enforcementApplicationService).recordDraftSaved(1234L);
    }

    @Test
    void shouldNotStopTheJourneyWhenRecordingTheSaverFails() {
        // Given
        doThrow(new IllegalStateException("database unavailable"))
            .when(enforcementApplicationService).recordDraftSaved(1234L);

        // When / Then
        assertThatNoException().isThrownBy(() -> underTest.onDraftSaved(1234L));
        verify(enforcementApplicationService).recordDraftSaved(1234L);
    }
}
