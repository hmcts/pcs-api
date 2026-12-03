package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.reform.pcs.ccd.service.ImmediateSystemEventExecutor;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HearingNoticePayload;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HearingNoticeServiceTest {

    private static final Integer HEARING_ID = 7;
    private static final UUID CLAIMANT_ID = UUID.randomUUID();
    private static final UUID DEFENDANT_ID = UUID.randomUUID();
    private static final HearingNoticePayload CLAIMANT_PAYLOAD = HearingNoticePayload.builder().build();
    private static final HearingNoticePayload DEFENDANT_PAYLOAD = HearingNoticePayload.builder().build();
    private static final HearingNoticeRevision REVISION =
        new HearingNoticeRevision(LocalDateTime.of(2030, 1, 2, 10, 0), 1, List.of(CLAIMANT_ID, DEFENDANT_ID));

    @Mock
    private HearingNoticePersistenceService persistenceService;
    @Mock
    private HearingNoticeDocumentGenerator documentGenerator;
    @Mock
    private DocumentImportService documentImportService;
    @Spy
    private SystemEventExecutor systemEventExecutor = new ImmediateSystemEventExecutor();

    @InjectMocks
    private HearingNoticeService underTest;

    @Test
    void shouldGenerateEachNoticeThenAttachTheirUrls() {
        stubContexts();
        when(documentGenerator.generate(CLAIMANT_PAYLOAD, "claimant notice")).thenReturn("claimant url");
        when(documentGenerator.generate(DEFENDANT_PAYLOAD, "defendant notice")).thenReturn("defendant url");
        when(persistenceService.attachNoticesAndQueueEmails(any(), any(), anyMap())).thenReturn(true);

        underTest.generateAndAttach(HEARING_ID);

        InOrder order = inOrder(persistenceService, documentGenerator);
        order.verify(persistenceService).buildNoticeContexts(HEARING_ID);
        order.verify(documentGenerator).generate(CLAIMANT_PAYLOAD, "claimant notice");
        order.verify(documentGenerator).generate(DEFENDANT_PAYLOAD, "defendant notice");
        order.verify(persistenceService)
            .attachNoticesAndQueueEmails(HEARING_ID, REVISION,
                Map.of(CLAIMANT_ID, "claimant url", DEFENDANT_ID, "defendant url"));
        verifyNoInteractions(documentImportService);
    }

    @Test
    void shouldDiscardNoticesAndGenerateThemAgainWhenTheHearingChangedMeanwhile() {
        stubContexts();
        when(documentGenerator.generate(CLAIMANT_PAYLOAD, "claimant notice"))
            .thenReturn("old claimant url", "claimant url");
        when(documentGenerator.generate(DEFENDANT_PAYLOAD, "defendant notice"))
            .thenReturn("old defendant url", "defendant url");
        when(persistenceService.attachNoticesAndQueueEmails(any(), any(), anyMap())).thenReturn(false, true);

        underTest.generateAndAttach(HEARING_ID);

        verify(documentImportService).deleteDocument("old claimant url");
        verify(documentImportService).deleteDocument("old defendant url");
        verify(documentImportService, never()).deleteDocument("claimant url");
        verify(persistenceService).attachNoticesAndQueueEmails(HEARING_ID, REVISION,
            Map.of(CLAIMANT_ID, "claimant url", DEFENDANT_ID, "defendant url"));
    }

    @Test
    void shouldFailForALaterRetryWhenTheHearingKeepsChanging() {
        stubContexts();
        when(documentGenerator.generate(any(), any())).thenReturn("url");
        when(persistenceService.attachNoticesAndQueueEmails(any(), any(), anyMap())).thenReturn(false);

        assertThatThrownBy(() -> underTest.generateAndAttach(HEARING_ID)).isInstanceOf(IllegalStateException.class);

        verify(persistenceService, times(3)).buildNoticeContexts(HEARING_ID);
    }

    @Test
    void shouldSkipGenerateAndAttachWhenThereAreNoNotices() {
        when(persistenceService.buildNoticeContexts(HEARING_ID)).thenReturn(List.of());

        underTest.generateAndAttach(HEARING_ID);

        verifyNoInteractions(documentGenerator, documentImportService);
        verify(persistenceService, never()).attachNoticesAndQueueEmails(any(), any(), anyMap());
    }

    @Test
    void shouldDeleteGeneratedNoticesAndNotAttachWhenGenerationFails() {
        stubContexts();
        when(documentGenerator.generate(CLAIMANT_PAYLOAD, "claimant notice")).thenReturn("claimant url");
        when(documentGenerator.generate(DEFENDANT_PAYLOAD, "defendant notice"))
            .thenThrow(new RuntimeException("docassembly 500"));

        assertThatThrownBy(() -> underTest.generateAndAttach(HEARING_ID)).isInstanceOf(RuntimeException.class);

        verify(persistenceService, never()).attachNoticesAndQueueEmails(any(), any(), anyMap());
        verify(documentImportService).deleteDocument("claimant url");
    }

    @Test
    void shouldDeleteGeneratedNoticesWhenAttachFails() {
        stubContexts();
        when(documentGenerator.generate(CLAIMANT_PAYLOAD, "claimant notice")).thenReturn("claimant url");
        when(documentGenerator.generate(DEFENDANT_PAYLOAD, "defendant notice")).thenReturn("defendant url");
        doThrow(new RuntimeException("attach failed"))
            .when(persistenceService).attachNoticesAndQueueEmails(any(), any(), anyMap());

        assertThatThrownBy(() -> underTest.generateAndAttach(HEARING_ID)).isInstanceOf(RuntimeException.class);

        verify(documentImportService).deleteDocument("claimant url");
        verify(documentImportService).deleteDocument("defendant url");
    }

    private void stubContexts() {
        when(persistenceService.buildNoticeContexts(HEARING_ID)).thenReturn(List.of(
            new HearingNoticeRenderContext(CLAIMANT_ID, CLAIMANT_PAYLOAD, "claimant notice", REVISION),
            new HearingNoticeRenderContext(DEFENDANT_ID, DEFENDANT_PAYLOAD, "defendant notice", REVISION)));
    }
}
