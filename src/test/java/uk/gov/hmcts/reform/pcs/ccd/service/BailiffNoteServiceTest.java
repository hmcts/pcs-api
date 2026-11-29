package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.bailiff.AddBailiffNoteRequest;
import uk.gov.hmcts.reform.pcs.ccd.enforcementorder.EnforcementOrderMediator;
import uk.gov.hmcts.reform.pcs.ccd.entity.BailiffNoteEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.UserNameEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.exception.EnforcementApplicationNotFoundException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BailiffNoteServiceTest {

    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private EnforcementOrderMediator enforcementOrderMediator;
    @Mock
    private UserNameService userNameService;
    @Mock
    private PcsCaseEntity pcsCaseEntity;

    private BailiffNoteService underTest;

    @BeforeEach
    void setUp() {
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        underTest = new BailiffNoteService(pcsCaseService, enforcementOrderMediator, userNameService);
    }

    @Test
    void shouldThrowExceptionWhenEnforcementOrderNotFound() {
        // Given
        AddBailiffNoteRequest addBailiffNoteRequest = AddBailiffNoteRequest.builder()
            .build();

        when(enforcementOrderMediator.getEnforcementOrder(pcsCaseEntity)).thenReturn(Optional.empty());

        // When
        Throwable throwable = catchThrowable(() -> underTest.addBailiffNote(CASE_REFERENCE, addBailiffNoteRequest));

        // Then
        assertThat(throwable)
            .isInstanceOf(EnforcementApplicationNotFoundException.class)
            .hasMessage("No enforcement found for case %d", CASE_REFERENCE);
    }

    @Test
    void shouldAddBailiffNoteToEnforcementOrder() {
        // Given
        String noteContent = "test note";
        AddBailiffNoteRequest addBailiffNoteRequest = AddBailiffNoteRequest.builder()
            .noteContent(noteContent)
            .build();

        EnforcementApplicationEntity enforcementApplication = mock(EnforcementApplicationEntity.class);
        when(enforcementOrderMediator.getEnforcementOrder(pcsCaseEntity))
            .thenReturn(Optional.of(enforcementApplication));


        UserNameEntity userNameEntity = mock(UserNameEntity.class);
        when(userNameService.getOrCreateUserNameEntity()).thenReturn(userNameEntity);

        // When
        underTest.addBailiffNote(CASE_REFERENCE, addBailiffNoteRequest);

        // Then
        ArgumentCaptor<BailiffNoteEntity> bailiffNoteCaptor = ArgumentCaptor.forClass(BailiffNoteEntity.class);
        verify(enforcementApplication).addBailiffNote(bailiffNoteCaptor.capture());

        BailiffNoteEntity addedNote = bailiffNoteCaptor.getValue();
        assertThat(addedNote.getNote()).isEqualTo(noteContent);
        assertThat(addedNote.getUser()).isEqualTo(userNameEntity);

    }

}
