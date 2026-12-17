package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.service.ImmediateSystemEventExecutor;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HmcHearingNoticePayload;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.notice.NewHearingNoticeEmailScheduler;
import uk.gov.hmcts.reform.pcs.hearings.notice.NewHearingNoticeEmailTaskData;
import uk.gov.hmcts.reform.pcs.hearings.notice.NewHearingNoticeEmailTaskData.NoticeEmail;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingPersistenceService;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingService;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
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
class HmcHearingNoticeServiceTest {

    private static final long CASE_REFERENCE = 1234567812345678L;
    private static final HmcHearingNoticeTaskData TASK = HmcHearingNoticeTaskData.builder()
        .caseReference(CASE_REFERENCE).hmcHearingId("2000000123").requestVersion(2).plannedHearingVersion(1).build();
    private static final UUID CLAIMANT_ID = UUID.randomUUID();
    private static final UUID DEFENDANT_ID = UUID.randomUUID();
    private static final HmcHearingNoticeRenderContext CLAIMANT_CONTEXT = new HmcHearingNoticeRenderContext(
        CLAIMANT_ID, HmcHearingNoticePayload.builder().build(), HearingNoticeDocumentGenerator.HMC_TEMPLATE_ID,
        "Hearing Notice 3 - Claimant 1", 3);
    private static final HmcHearingNoticeRenderContext DEFENDANT_CONTEXT = new HmcHearingNoticeRenderContext(
        DEFENDANT_ID, HmcHearingNoticePayload.builder().build(), HearingNoticeDocumentGenerator.HMC_TEMPLATE_ID,
        "Hearing Notice 3 - Defendant 1", 3);

    @Mock
    private HmcHearingNoticePersistenceService persistenceService;
    @Mock
    private HearingNoticeDocumentGenerator documentGenerator;
    @Mock
    private DocumentImportService documentImportService;
    @Mock
    private HmcHearingService hmcHearingService;
    @Mock
    private HmcHearingPersistenceService hmcHearingPersistenceService;
    @Mock
    private NewHearingNoticeEmailScheduler newHearingNoticeEmailScheduler;
    @Spy
    private SystemEventExecutor systemEventExecutor = new ImmediateSystemEventExecutor();

    @InjectMocks
    private HmcHearingNoticeService underTest;

    @Test
    void shouldGenerateEachNoticeThenAttachThemUnderTheNoticeNumberTheyWereBuiltWith() {
        stubContexts();
        when(documentGenerator.generate(CLAIMANT_CONTEXT)).thenReturn("claimant url");
        when(documentGenerator.generate(DEFENDANT_CONTEXT)).thenReturn("defendant url");
        when(persistenceService.attachNotices(eq(TASK), eq(3), anyMap()))
            .thenReturn(Set.of(CLAIMANT_ID, DEFENDANT_ID));

        underTest.generateAndAttach(TASK);

        InOrder order = inOrder(persistenceService, documentGenerator);
        order.verify(persistenceService).buildNoticeContexts(TASK);
        order.verify(documentGenerator).generate(CLAIMANT_CONTEXT);
        order.verify(documentGenerator).generate(DEFENDANT_CONTEXT);
        order.verify(persistenceService).attachNotices(TASK, 3,
            Map.of(CLAIMANT_ID, "claimant url", DEFENDANT_ID, "defendant url"));
        verifyNoInteractions(documentImportService);
    }

    @Test
    void shouldAttachUnderAKeyForThePlannedHearingVersion() {
        stubContexts();
        when(documentGenerator.generate(any(HmcHearingNoticeRenderContext.class))).thenReturn("url");

        underTest.generateAndAttach(TASK);

        verify(systemEventExecutor).execute(eq(CASE_REFERENCE), eq(HmcHearingNoticeService.idempotencyKey(TASK)),
            any());
        // A relisting adds a planned version but keeps the request version, and must get its own notices.
        assertThat(HmcHearingNoticeService.idempotencyKey(TASK))
            .isEqualTo(HmcHearingNoticeService.idempotencyKey(task(2, 1)))
            .isNotEqualTo(HmcHearingNoticeService.idempotencyKey(task(2, 2)));
    }

    @Test
    void shouldDeleteNoticesThatWereNotAttached() {
        stubContexts();
        when(documentGenerator.generate(CLAIMANT_CONTEXT)).thenReturn("claimant url");
        when(documentGenerator.generate(DEFENDANT_CONTEXT)).thenReturn("defendant url");
        when(persistenceService.attachNotices(eq(TASK), eq(3), anyMap())).thenReturn(Set.of(CLAIMANT_ID));

        underTest.generateAndAttach(TASK);

        verify(documentImportService).deleteDocument("defendant url");
        verify(documentImportService, never()).deleteDocument("claimant url");
    }

    @Test
    void shouldDoNothingWhenThereIsNoNoticeToGenerate() {
        when(persistenceService.buildNoticeContexts(TASK)).thenReturn(List.of());

        underTest.generateAndAttach(TASK);

        verifyNoInteractions(documentGenerator, systemEventExecutor, documentImportService,
                             newHearingNoticeEmailScheduler);
    }

    @Test
    void shouldScheduleEachRecipientsNoticeToBeEmailedInItsLanguage() {
        HmcHearingNoticeRenderContext welshDefendant = new HmcHearingNoticeRenderContext(DEFENDANT_ID,
            HmcHearingNoticePayload.builder().recipientName("Dan Defendant").build(),
            HearingNoticeDocumentGenerator.HMC_WELSH_TEMPLATE_ID, "Hearing Notice 3 Welsh - Defendant 1", 3);
        when(persistenceService.buildNoticeContexts(TASK)).thenReturn(List.of(CLAIMANT_CONTEXT, welshDefendant));
        when(documentGenerator.generate(any(HmcHearingNoticeRenderContext.class))).thenReturn("url");
        when(persistenceService.attachNotices(eq(TASK), eq(3), anyMap())).thenReturn(Set.of(CLAIMANT_ID, DEFENDANT_ID));

        underTest.generateAndAttach(TASK);

        ArgumentCaptor<NewHearingNoticeEmailTaskData> scheduled =
            ArgumentCaptor.forClass(NewHearingNoticeEmailTaskData.class);
        verify(newHearingNoticeEmailScheduler).schedule(scheduled.capture());
        assertThat(scheduled.getValue().getCaseReference()).isEqualTo(CASE_REFERENCE);
        assertThat(scheduled.getValue().getHmcHearingId()).isEqualTo("2000000123");
        assertThat(scheduled.getValue().getPlannedHearingVersion()).isEqualTo(1);
        assertThat(scheduled.getValue().getNotices())
            .extracting(NoticeEmail::partyId, NoticeEmail::welsh)
            .containsExactly(tuple(CLAIMANT_ID, false), tuple(DEFENDANT_ID, true));
        assertThat(scheduled.getValue().getNotices().get(1).personalisation())
            .containsEntry("recipientName", "Dan Defendant");
    }

    @Test
    void shouldEmailOnlyTheRecipientsWhoseNoticeWasAttached() {
        stubContexts();
        when(documentGenerator.generate(any(HmcHearingNoticeRenderContext.class))).thenReturn("url");
        when(persistenceService.attachNotices(eq(TASK), eq(3), anyMap())).thenReturn(Set.of(CLAIMANT_ID));

        underTest.generateAndAttach(TASK);

        ArgumentCaptor<NewHearingNoticeEmailTaskData> scheduled =
            ArgumentCaptor.forClass(NewHearingNoticeEmailTaskData.class);
        verify(newHearingNoticeEmailScheduler).schedule(scheduled.capture());
        assertThat(scheduled.getValue().getNotices()).extracting(NoticeEmail::partyId).containsExactly(CLAIMANT_ID);
    }

    @Test
    void shouldEmailNobodyWhenNoNoticeWasAttached() {
        stubContexts();
        when(documentGenerator.generate(any(HmcHearingNoticeRenderContext.class))).thenReturn("url");
        when(persistenceService.attachNotices(eq(TASK), eq(3), anyMap())).thenReturn(Set.of());

        underTest.generateAndAttach(TASK);

        verifyNoInteractions(newHearingNoticeEmailScheduler);
    }

    @Test
    void shouldEmailNobodyWhenGeneratingTheNoticesFails() {
        stubContexts();
        when(documentGenerator.generate(CLAIMANT_CONTEXT)).thenThrow(new IllegalStateException("Docmosis down"));

        assertThatThrownBy(() -> underTest.generateAndAttach(TASK)).isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(newHearingNoticeEmailScheduler);
    }

    @Test
    void shouldDeleteEveryGeneratedNoticeAndRethrowWhenAttachingFails() {
        stubContexts();
        when(documentGenerator.generate(CLAIMANT_CONTEXT)).thenReturn("claimant url");
        when(documentGenerator.generate(DEFENDANT_CONTEXT)).thenReturn("defendant url");
        when(persistenceService.attachNotices(eq(TASK), anyInt(), anyMap()))
            .thenThrow(new IllegalStateException("Hearing Notice 3 was issued meanwhile"));

        assertThatThrownBy(() -> underTest.generateAndAttach(TASK)).isInstanceOf(IllegalStateException.class);

        verify(documentImportService).deleteDocument("claimant url");
        verify(documentImportService).deleteDocument("defendant url");
        verifyNoInteractions(newHearingNoticeEmailScheduler);
    }

    @Test
    void shouldDeleteNoticesAlreadyGeneratedWhenALaterOneFails() {
        stubContexts();
        when(documentGenerator.generate(CLAIMANT_CONTEXT)).thenReturn("claimant url");
        when(documentGenerator.generate(DEFENDANT_CONTEXT)).thenThrow(new IllegalStateException("Docmosis down"));

        assertThatThrownBy(() -> underTest.generateAndAttach(TASK)).isInstanceOf(IllegalStateException.class);

        verify(documentImportService).deleteDocument("claimant url");
        verify(systemEventExecutor, never()).execute(anyLong(), any(UUID.class), any());
    }

    @Test
    void shouldStillRethrowWhenAnOrphanCannotBeDeleted() {
        stubContexts();
        when(documentGenerator.generate(CLAIMANT_CONTEXT)).thenReturn("claimant url");
        when(documentGenerator.generate(DEFENDANT_CONTEXT)).thenThrow(new IllegalStateException("Docmosis down"));
        doThrow(new RuntimeException("CDAM down")).when(documentImportService).deleteDocument("claimant url");

        assertThatThrownBy(() -> underTest.generateAndAttach(TASK))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Docmosis down");
    }

    @Test
    void shouldRetrieveTheHearingFromHmcAgainWhenMandatoryDataIsMissing() {
        GetHearingResponse hmcReply = new GetHearingResponse();
        when(persistenceService.buildNoticeContexts(TASK))
            .thenThrow(missing())
            .thenReturn(List.of(CLAIMANT_CONTEXT));
        when(hmcHearingService.getHearing(String.valueOf(CASE_REFERENCE), "2000000123")).thenReturn(hmcReply);
        when(documentGenerator.generate(CLAIMANT_CONTEXT)).thenReturn("claimant url");
        when(persistenceService.attachNotices(eq(TASK), eq(3), anyMap())).thenReturn(Set.of(CLAIMANT_ID));

        underTest.generateAndAttach(TASK);

        InOrder order = inOrder(persistenceService, hmcHearingService, hmcHearingPersistenceService,
                                documentGenerator);
        order.verify(persistenceService).buildNoticeContexts(TASK);
        order.verify(hmcHearingService).getHearing(String.valueOf(CASE_REFERENCE), "2000000123");
        order.verify(hmcHearingPersistenceService).refresh(eq(CASE_REFERENCE), eq("2000000123"), eq(hmcReply),
                                                           any(UUID.class));
        order.verify(persistenceService).buildNoticeContexts(TASK);
        order.verify(documentGenerator).generate(CLAIMANT_CONTEXT);
    }

    @Test
    void shouldFailSoTheTaskRetriesWhenDataIsStillMissingAfterRetrievingTheHearingAgain() {
        when(persistenceService.buildNoticeContexts(TASK)).thenThrow(missing());

        assertThatThrownBy(() -> underTest.generateAndAttach(TASK))
            .isInstanceOf(MissingHearingDataException.class)
            .hasMessageContaining("hearing venue");

        verify(hmcHearingPersistenceService).refresh(anyLong(), any(), any(), any(UUID.class));
        verifyNoInteractions(documentGenerator, systemEventExecutor, documentImportService,
                             newHearingNoticeEmailScheduler);
    }

    @Test
    void shouldFailSoTheTaskRetriesWhenHmcCannotBeReached() {
        when(persistenceService.buildNoticeContexts(TASK)).thenThrow(missing());
        when(hmcHearingService.getHearing(any(), any())).thenThrow(new IllegalStateException("HMC down"));

        assertThatThrownBy(() -> underTest.generateAndAttach(TASK)).hasMessage("HMC down");

        verifyNoInteractions(hmcHearingPersistenceService, documentGenerator);
    }

    @Test
    void shouldNotRetrieveTheHearingAgainWhenNothingIsMissing() {
        when(persistenceService.buildNoticeContexts(TASK)).thenReturn(List.of());

        underTest.generateAndAttach(TASK);

        verifyNoInteractions(hmcHearingService, hmcHearingPersistenceService);
    }

    private static MissingHearingDataException missing() {
        return new MissingHearingDataException("2000000123", CASE_REFERENCE, List.of("hearing venue"));
    }

    private static HmcHearingNoticeTaskData task(int requestVersion, int plannedHearingVersion) {
        return HmcHearingNoticeTaskData.builder()
            .caseReference(CASE_REFERENCE).hmcHearingId("2000000123").requestVersion(requestVersion)
            .plannedHearingVersion(plannedHearingVersion).build();
    }

    private void stubContexts() {
        when(persistenceService.buildNoticeContexts(TASK)).thenReturn(List.of(CLAIMANT_CONTEXT, DEFENDANT_CONTEXT));
    }
}
