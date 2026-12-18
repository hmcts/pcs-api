package uk.gov.hmcts.reform.pcs.ccd.page.builder;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.FieldCollection.FieldCollectionBuilder;
import uk.gov.hmcts.ccd.sdk.api.callback.MidEvent;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SavingPageBuilderFactoryTest {

    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private EventBuilder<PCSCase, UserRole, State> eventBuilder;
    @Mock
    private FieldCollectionBuilder<PCSCase, State, EventBuilder<PCSCase, UserRole, State>> fieldCollectionBuilder;

    @Test
    @SuppressWarnings("unchecked")
    void shouldOnlyNotifyListenersForTheBuildersEvent() {
        // Given
        DraftSavedListener enforcementListener = listenerFor(EventId.enforceTheOrder);
        DraftSavedListener otherListener = listenerFor(EventId.resumePossessionClaim);
        SavingPageBuilderFactory underTest = new SavingPageBuilderFactory(
            draftCaseDataService, List.of(enforcementListener, otherListener));
        when(eventBuilder.fields()).thenReturn(fieldCollectionBuilder);

        SavingPageBuilder builder = underTest.create(eventBuilder, EventId.enforceTheOrder);
        builder.page("page");

        ArgumentCaptor<MidEvent<PCSCase, State>> midEventCaptor = ArgumentCaptor.forClass(MidEvent.class);
        verify(fieldCollectionBuilder).page(eq("page"), midEventCaptor.capture());
        CaseDetails<PCSCase, State> caseDetails = CaseDetails.<PCSCase, State>builder()
            .id(CASE_REFERENCE)
            .data(mock(PCSCase.class))
            .build();

        // When
        midEventCaptor.getValue().handle(caseDetails, new CaseDetails<>());

        // Then
        verify(enforcementListener).onDraftSaved(CASE_REFERENCE);
        verify(otherListener, never()).onDraftSaved(any(Long.class));
    }

    private static DraftSavedListener listenerFor(EventId eventId) {
        DraftSavedListener listener = mock(DraftSavedListener.class);
        when(listener.eventId()).thenReturn(eventId);
        return listener;
    }
}
