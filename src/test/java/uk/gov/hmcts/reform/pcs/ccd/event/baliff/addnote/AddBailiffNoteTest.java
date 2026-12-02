package uk.gov.hmcts.reform.pcs.ccd.event.baliff.addnote;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalRejection;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalStartResponse.Started;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.bailiff.AddBailiffNoteRequest;
import uk.gov.hmcts.reform.pcs.ccd.event.BaseEventTest;
import uk.gov.hmcts.reform.pcs.ccd.service.BailiffNoteService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AddBailiffNoteTest extends BaseEventTest {

    @Mock
    private BailiffNoteService bailiffNoteService;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private PCSCase caseData;

    @BeforeEach
    void setUp() {
        stubFeatureEnabled(true);

        AddBailiffNote underTest = new AddBailiffNote(bailiffNoteService, featureToggleService);
        setEventUnderTest(underTest);
    }


    @Nested
    @DisplayName("Start Handler")
    class StartHandlerTests {

        @Test
        void shouldReturnErrorWhenFeatureNotEnabled() {
            // Given
            stubFeatureEnabled(false);

            // When
            ExternalRejection<?> externalRejection = (ExternalRejection<?>) callExternalStartHandler(caseData);

            // Then
            assertThat(externalRejection.errors()).containsExactly("Adding a bailiff note is not available");
        }

        @Test
        void shouldNotReturnErrorWhenFeatureEnabled() {
            // When
            Started<?> response = (Started<?>) callExternalStartHandler(caseData);

            // Then
            assertThat(response.payload()).isNull();
        }
    }

    @Nested
    @DisplayName("Submit Handler")
    class SubmitHandlerTests {

        @Test
        void shouldReturnErrorWhenFeatureNotEnabled() {
            // Given
            stubFeatureEnabled(false);

            AddBailiffNoteRequest addBailiffNoteRequest = AddBailiffNoteRequest.builder()
                .noteContent("test note")
                .build();

            // When
            SubmitResponse<State> submitResponse = callExternalSubmitHandler(caseData, addBailiffNoteRequest);

            // Then
            assertThat(submitResponse.getErrors()).containsExactly("Adding a bailiff note is not available");
            verify(bailiffNoteService, never()).addBailiffNote(anyLong(), any());
        }

        @Test
        void shouldAddBailiffNote() {
            String maximumNote = "a".repeat(6800);
            AddBailiffNoteRequest addBailiffNoteRequest = AddBailiffNoteRequest.builder()
                .noteContent(maximumNote)
                .build();

            // When
            SubmitResponse<State> submitResponse = callExternalSubmitHandler(caseData, addBailiffNoteRequest);

            // Then
            verify(bailiffNoteService).addBailiffNote(TEST_CASE_REFERENCE, addBailiffNoteRequest);
            assertThat(submitResponse.getErrors()).isNullOrEmpty();
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", " "})
        void shouldReturnErrorWhenNoteContentIsMissing(String noteContent) {
            AddBailiffNoteRequest addBailiffNoteRequest = AddBailiffNoteRequest.builder()
                .noteContent(noteContent)
                .build();

            // When
            SubmitResponse<State> submitResponse = callExternalSubmitHandler(caseData, addBailiffNoteRequest);

            // Then
            assertThat(submitResponse.getErrors()).containsExactly("Note content must not be null or blank");
            verify(bailiffNoteService, never()).addBailiffNote(anyLong(), any());
        }

        @Test
        void shouldReturnErrorWhenNoteContentIsTooLong() {
            String tooLongNote = "a".repeat(6801);

            AddBailiffNoteRequest addBailiffNoteRequest = AddBailiffNoteRequest.builder()
                .noteContent(tooLongNote)
                .build();

            // When
            SubmitResponse<State> submitResponse = callExternalSubmitHandler(caseData, addBailiffNoteRequest);

            // Then
            assertThat(submitResponse.getErrors())
                .containsExactly("Note content must not be longer than 6800 characters");
            verify(bailiffNoteService, never()).addBailiffNote(anyLong(), any());
        }

    }

    private void stubFeatureEnabled(boolean flagValue) {
        when(featureToggleService.isEnabled(FeatureFlag.ASSESS_RISK_LEVEL)).thenReturn(flagValue);
    }

}
