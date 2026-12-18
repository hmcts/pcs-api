package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.reform.pcs.ccd.model.HearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.service.ImmediateSystemEventExecutor;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HearingNoticePayload;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HmcHearingNoticePayload;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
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

    private static final long HMC_CASE_REFERENCE = 1234567812345678L;
    private static final LocalDateTime HMC_RECEIVED = LocalDateTime.of(2026, 12, 6, 9, 0);
    private static final HmcHearingNoticeTaskData HMC_TASK = hmcTask(2);
    private static final HmcHearingNoticeRenderContext HMC_CLAIMANT_CONTEXT = new HmcHearingNoticeRenderContext(
        CLAIMANT_ID, HmcHearingNoticePayload.builder().build(), HearingNoticeDocumentGenerator.HMC_TEMPLATE_ID,
        "Hearing Notice 3 - Claimant 1", 3);
    private static final HmcHearingNoticeRenderContext HMC_DEFENDANT_CONTEXT = new HmcHearingNoticeRenderContext(
        DEFENDANT_ID, HmcHearingNoticePayload.builder().build(), HearingNoticeDocumentGenerator.HMC_TEMPLATE_ID,
        "Hearing Notice 3 - Defendant 1", 3);

    @Mock
    private HearingNoticePersistenceService persistenceService;
    @Mock
    private HmcHearingNoticeDataService hmcHearingNoticeDataService;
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

    @Nested
    class HmcHearings {

        @Test
        void shouldGenerateEachNoticeThenAttachThemUnderTheNoticeNumberTheyWereBuiltWith() {
            stubHmcContexts();
            when(documentGenerator.generate(HMC_CLAIMANT_CONTEXT)).thenReturn("claimant url");
            when(documentGenerator.generate(HMC_DEFENDANT_CONTEXT)).thenReturn("defendant url");
            when(hmcHearingNoticeDataService.attachNotices(eq(HMC_TASK), eq(3), anyMap()))
                .thenReturn(Set.of(CLAIMANT_ID, DEFENDANT_ID));

            underTest.generateAndAttach(HMC_TASK);

            InOrder order = inOrder(hmcHearingNoticeDataService, documentGenerator);
            order.verify(hmcHearingNoticeDataService).buildNoticeContexts(HMC_TASK);
            order.verify(documentGenerator).generate(HMC_CLAIMANT_CONTEXT);
            order.verify(documentGenerator).generate(HMC_DEFENDANT_CONTEXT);
            order.verify(hmcHearingNoticeDataService).attachNotices(HMC_TASK, 3,
                Map.of(CLAIMANT_ID, "claimant url", DEFENDANT_ID, "defendant url"));
            verifyNoInteractions(documentImportService);
        }

        @Test
        void shouldAttachUnderAKeyForTheHearing() {
            stubHmcContexts();
            when(documentGenerator.generate(any(HmcHearingNoticeRenderContext.class))).thenReturn("url");

            underTest.generateAndAttach(HMC_TASK);

            verify(systemEventExecutor).execute(eq(HMC_CASE_REFERENCE),
                eq(HearingNoticeService.idempotencyKey(HMC_TASK)),
                any());
            // Only a hearing's first notice is issued here: an amended request or a relisting adds no more.
            assertThat(HearingNoticeService.idempotencyKey(HMC_TASK))
                .isEqualTo(HearingNoticeService.idempotencyKey(hmcTask(3)))
                .isEqualTo(HearingNoticeService.idempotencyKey(hmcTask(2, HMC_RECEIVED.plusHours(1))))
                .isNotEqualTo(HearingNoticeService.idempotencyKey(HmcHearingNoticeTaskData.builder()
                    .caseReference(HMC_CASE_REFERENCE).hmcHearingId("2000000999").requestVersion(2).build()));
        }

        @Test
        void shouldDeleteNoticesThatWereNotAttached() {
            stubHmcContexts();
            when(documentGenerator.generate(HMC_CLAIMANT_CONTEXT)).thenReturn("claimant url");
            when(documentGenerator.generate(HMC_DEFENDANT_CONTEXT)).thenReturn("defendant url");
            when(hmcHearingNoticeDataService.attachNotices(eq(HMC_TASK), eq(3), anyMap()))
                .thenReturn(Set.of(CLAIMANT_ID));

            underTest.generateAndAttach(HMC_TASK);

            verify(documentImportService).deleteDocument("defendant url");
            verify(documentImportService, never()).deleteDocument("claimant url");
        }

        @Test
        void shouldDoNothingWhenThereIsNoNoticeToGenerate() {
            when(hmcHearingNoticeDataService.buildNoticeContexts(HMC_TASK)).thenReturn(List.of());

            underTest.generateAndAttach(HMC_TASK);

            verifyNoInteractions(documentGenerator, systemEventExecutor, documentImportService);
        }

        @Test
        void shouldDeleteEveryGeneratedNoticeAndRethrowWhenAttachingFails() {
            stubHmcContexts();
            when(documentGenerator.generate(HMC_CLAIMANT_CONTEXT)).thenReturn("claimant url");
            when(documentGenerator.generate(HMC_DEFENDANT_CONTEXT)).thenReturn("defendant url");
            when(hmcHearingNoticeDataService.attachNotices(eq(HMC_TASK), anyInt(), anyMap()))
                .thenThrow(new IllegalStateException("Hearing Notice 3 was issued meanwhile"));

            assertThatThrownBy(() -> underTest.generateAndAttach(HMC_TASK)).isInstanceOf(IllegalStateException.class);

            verify(documentImportService).deleteDocument("claimant url");
            verify(documentImportService).deleteDocument("defendant url");
        }

        @Test
        void shouldDeleteNoticesAlreadyGeneratedWhenALaterOneFails() {
            stubHmcContexts();
            when(documentGenerator.generate(HMC_CLAIMANT_CONTEXT)).thenReturn("claimant url");
            when(documentGenerator.generate(HMC_DEFENDANT_CONTEXT))
                .thenThrow(new IllegalStateException("Docmosis down"));

            assertThatThrownBy(() -> underTest.generateAndAttach(HMC_TASK)).isInstanceOf(IllegalStateException.class);

            verify(documentImportService).deleteDocument("claimant url");
            verify(systemEventExecutor, never()).execute(anyLong(), any(UUID.class), any());
        }

        @Test
        void shouldStillRethrowWhenAnOrphanCannotBeDeleted() {
            stubHmcContexts();
            when(documentGenerator.generate(HMC_CLAIMANT_CONTEXT)).thenReturn("claimant url");
            when(documentGenerator.generate(HMC_DEFENDANT_CONTEXT))
                .thenThrow(new IllegalStateException("Docmosis down"));
            doThrow(new RuntimeException("CDAM down")).when(documentImportService).deleteDocument("claimant url");

            assertThatThrownBy(() -> underTest.generateAndAttach(HMC_TASK))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Docmosis down");
        }

        @Test
        void shouldFailSoTheTaskRetriesWhenMandatoryDataIsMissing() {
            when(hmcHearingNoticeDataService.buildNoticeContexts(HMC_TASK)).thenThrow(missingVenue());

            assertThatThrownBy(() -> underTest.generateAndAttach(HMC_TASK))
                .isInstanceOf(MissingHearingDataException.class)
                .hasMessageContaining("hearing venue");

            verifyNoInteractions(documentGenerator, systemEventExecutor, documentImportService);
        }

        private void stubHmcContexts() {
            when(hmcHearingNoticeDataService.buildNoticeContexts(HMC_TASK))
                .thenReturn(List.of(HMC_CLAIMANT_CONTEXT, HMC_DEFENDANT_CONTEXT));
        }
    }

    private static HmcHearingNoticeTaskData hmcTask(int requestVersion) {
        return hmcTask(requestVersion, HMC_RECEIVED);
    }

    private static HmcHearingNoticeTaskData hmcTask(int requestVersion, LocalDateTime receivedDateTime) {
        return HmcHearingNoticeTaskData.builder()
            .caseReference(HMC_CASE_REFERENCE).hmcHearingId("2000000123").requestVersion(requestVersion)
            .receivedDateTime(receivedDateTime).build();
    }

    private static MissingHearingDataException missingVenue() {
        return new MissingHearingDataException("2000000123", HMC_CASE_REFERENCE, List.of("hearing venue"));
    }
}
