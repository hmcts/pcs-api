package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.reform.pcs.ccd.model.HearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.service.ImmediateSystemEventExecutor;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HearingNoticePayload;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HearingNoticeServiceTest {

    private static final HearingNoticeTaskData TASK = HearingNoticeTaskData.builder()
        .caseReference(1234567812345678L).hearingId(7).build();
    private static final UUID CLAIMANT_ID = UUID.randomUUID();
    private static final UUID DEFENDANT_ID = UUID.randomUUID();
    private static final LocalDateTime HEARING_DATE = LocalDateTime.of(2030, 1, 2, 10, 0);
    private static final HearingNoticePayload CLAIMANT_PAYLOAD = HearingNoticePayload.builder().build();
    private static final HearingNoticePayload DEFENDANT_PAYLOAD = HearingNoticePayload.builder().build();
    private static final HearingNoticeRenderContext CLAIMANT_CONTEXT = new HearingNoticeRenderContext(
        CLAIMANT_ID, CLAIMANT_PAYLOAD, "claimant notice", HearingNoticeDocumentGenerator.TEMPLATE_ID, HEARING_DATE);
    private static final HearingNoticeRenderContext DEFENDANT_CONTEXT = new HearingNoticeRenderContext(
        DEFENDANT_ID, DEFENDANT_PAYLOAD, "defendant notice", HearingNoticeDocumentGenerator.TEMPLATE_ID, HEARING_DATE);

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
        when(documentGenerator.generate(CLAIMANT_CONTEXT)).thenReturn("claimant url");
        when(documentGenerator.generate(DEFENDANT_CONTEXT)).thenReturn("defendant url");

        underTest.generateAndAttach(TASK);

        InOrder order = inOrder(persistenceService, documentGenerator);
        order.verify(persistenceService).buildNoticeContexts(TASK);
        order.verify(documentGenerator).generate(CLAIMANT_CONTEXT);
        order.verify(documentGenerator).generate(DEFENDANT_CONTEXT);
        order.verify(persistenceService)
            .attachNoticesAndQueueEmails(TASK, HEARING_DATE,
                Map.of(CLAIMANT_ID, "claimant url", DEFENDANT_ID, "defendant url"));
    }

    @Test
    void shouldKeepAttachedNoticesAndDeleteOnesTheHearingNoLongerNeeded() {
        stubContexts();
        when(documentGenerator.generate(CLAIMANT_CONTEXT)).thenReturn("claimant url");
        when(documentGenerator.generate(DEFENDANT_CONTEXT)).thenReturn("defendant url");
        when(persistenceService.attachNoticesAndQueueEmails(any(), any(), anyMap())).thenReturn(Set.of(CLAIMANT_ID));

        underTest.generateAndAttach(TASK);

        verify(documentImportService).deleteDocument("defendant url");
        verify(documentImportService, never()).deleteDocument("claimant url");
    }

    @Test
    void shouldSkipGenerateAndAttachWhenThereAreNoNotices() {
        when(persistenceService.buildNoticeContexts(TASK)).thenReturn(List.of());

        underTest.generateAndAttach(TASK);

        verifyNoInteractions(documentGenerator, documentImportService);
        verify(persistenceService, never()).attachNoticesAndQueueEmails(any(), any(), anyMap());
    }

    @Test
    void shouldDeleteGeneratedNoticesAndNotAttachWhenGenerationFails() {
        stubContexts();
        when(documentGenerator.generate(CLAIMANT_CONTEXT)).thenReturn("claimant url");
        when(documentGenerator.generate(DEFENDANT_CONTEXT))
            .thenThrow(new RuntimeException("docassembly 500"));

        assertThatThrownBy(() -> underTest.generateAndAttach(TASK)).isInstanceOf(RuntimeException.class);

        verify(persistenceService, never()).attachNoticesAndQueueEmails(any(), any(), anyMap());
        verify(documentImportService).deleteDocument("claimant url");
    }

    @Test
    void shouldDeleteGeneratedNoticesWhenAttachFails() {
        stubContexts();
        when(documentGenerator.generate(CLAIMANT_CONTEXT)).thenReturn("claimant url");
        when(documentGenerator.generate(DEFENDANT_CONTEXT)).thenReturn("defendant url");
        doThrow(new RuntimeException("attach failed"))
            .when(persistenceService).attachNoticesAndQueueEmails(any(), any(), anyMap());

        assertThatThrownBy(() -> underTest.generateAndAttach(TASK)).isInstanceOf(RuntimeException.class);

        verify(documentImportService).deleteDocument("claimant url");
        verify(documentImportService).deleteDocument("defendant url");
    }

    private void stubContexts() {
        when(persistenceService.buildNoticeContexts(TASK)).thenReturn(List.of(CLAIMANT_CONTEXT, DEFENDANT_CONTEXT));
    }
}
