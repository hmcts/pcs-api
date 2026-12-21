package uk.gov.hmcts.reform.pcs.ccd.service.claimform;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.hibernate.HibernateException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionException;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.GenerationDetails;
import uk.gov.hmcts.reform.pcs.ccd.service.ImmediateSystemEventExecutor;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.document.model.claimform.ClaimFormPayload;
import uk.gov.hmcts.reform.pcs.document.model.rentstatement.RentStatementPayload;
import uk.gov.hmcts.reform.pcs.document.model.rentstatement.RentStatementRow;

import java.io.InterruptedIOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClaimFormServiceTest {

    private static final long CASE_REFERENCE = 1234567812345678L;
    private static final String DM_STORE_URL = "https://dm-store/xyz";
    private static final String RENT_URL = "https://dm-store/rent";

    @Mock
    private ClaimFormPersistenceService persistenceService;
    @Mock
    private ClaimFormDocumentGenerator documentGenerator;
    @Mock
    private RentStatementDocumentGenerator rentStatementGenerator;
    @Mock
    private DocumentImportService documentImportService;
    @Mock
    private ClaimActivityLogService claimActivityLogService;
    @Spy
    private SystemEventExecutor systemEventExecutor = new ImmediateSystemEventExecutor();

    private ClaimFormService claimFormService;

    private ListAppender<ILoggingEvent> logAppender;
    private Logger serviceLogger;

    @BeforeEach
    void captureLogs() {
        claimFormService = new ClaimFormService(persistenceService, documentGenerator, rentStatementGenerator,
                                                documentImportService, claimActivityLogService,
                                                systemEventExecutor, 0);
        serviceLogger = (Logger) LoggerFactory.getLogger(ClaimFormService.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        serviceLogger.addAppender(logAppender);
    }

    @AfterEach
    void releaseLogs() {
        serviceLogger.detachAppender(logAppender);
    }

    @Test
    void buildsThenRendersOutsideTransactionThenAttaches() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(persistenceService.attach(CASE_REFERENCE, DM_STORE_URL, null)).thenReturn(true);

        claimFormService.generateAndAttach(CASE_REFERENCE);

        InOrder order = inOrder(persistenceService, documentGenerator);
        order.verify(persistenceService).buildPayloadIfNotAttached(CASE_REFERENCE);
        order.verify(documentGenerator).generate(payload);
        order.verify(persistenceService).attach(CASE_REFERENCE, DM_STORE_URL, null);
    }

    @Test
    void skipsRenderAndAttachWhenAlreadyAttached() {
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.empty());

        claimFormService.generateAndAttach(CASE_REFERENCE);

        verifyNoInteractions(documentGenerator, documentImportService);
        verify(persistenceService, never()).attach(anyLong(), anyString(), any());
    }

    @Test
    void deletesRenderedDocumentWhenAttachFails() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        doThrow(new RuntimeException("attach failed"))
            .when(persistenceService).attach(CASE_REFERENCE, DM_STORE_URL, null);

        assertThatThrownBy(() -> claimFormService.generateAndAttach(CASE_REFERENCE))
            .hasMessage("attach failed");

        verify(documentImportService).deleteDocument(DM_STORE_URL);
    }

    @Test
    void rendersTheRentStatementAlongsideTheClaimFormAndAttachesBothInOneSystemEvent() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        RentStatementPayload rentStatement = RentStatementPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE)).thenReturn(Optional.of(rentStatement));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(rentStatementGenerator.generate(rentStatement)).thenReturn(RENT_URL);
        when(persistenceService.attach(CASE_REFERENCE, DM_STORE_URL, RENT_URL)).thenReturn(true);

        claimFormService.generateAndAttach(CASE_REFERENCE);

        verify(persistenceService).attach(CASE_REFERENCE, DM_STORE_URL, RENT_URL);
        verify(systemEventExecutor).execute(eq(CASE_REFERENCE), any(UUID.class), any());
        verify(documentImportService, never()).deleteDocument(anyString());
    }

    @Test
    void attachesOnlyTheClaimFormWhenThereIsNoRentStatementToRender() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE)).thenReturn(Optional.empty());
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(persistenceService.attach(CASE_REFERENCE, DM_STORE_URL, null)).thenReturn(true);

        claimFormService.generateAndAttach(CASE_REFERENCE);

        verifyNoInteractions(rentStatementGenerator);
        verify(persistenceService).attach(CASE_REFERENCE, DM_STORE_URL, null);
    }

    @Test
    void rethrowsWithoutRenderingAStatementWhenTheClaimFormRenderFails() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(documentGenerator.generate(payload)).thenThrow(new RuntimeException("claim form render failed"));

        assertThatThrownBy(() -> claimFormService.generateAndAttach(CASE_REFERENCE))
            .hasMessage("claim form render failed");

        verifyNoInteractions(rentStatementGenerator);
        verify(persistenceService, never()).attach(anyLong(), anyString(), any());
    }

    @Test
    void deletesBothRenderedDocumentsWhenAttachFails() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        RentStatementPayload rentStatement = RentStatementPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE)).thenReturn(Optional.of(rentStatement));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(rentStatementGenerator.generate(rentStatement)).thenReturn(RENT_URL);
        doThrow(new RuntimeException("attach failed"))
            .when(persistenceService).attach(CASE_REFERENCE, DM_STORE_URL, RENT_URL);

        assertThatThrownBy(() -> claimFormService.generateAndAttach(CASE_REFERENCE))
            .hasMessage("attach failed");

        verify(documentImportService).deleteDocument(DM_STORE_URL);
        verify(documentImportService).deleteDocument(RENT_URL);
    }

    @Test
    void doesNotLookForARentStatementWhenTheClaimFormIsAlreadyAttached() {
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.empty());

        claimFormService.generateAndAttach(CASE_REFERENCE);

        verify(persistenceService, never()).buildRentStatementPayload(anyLong());
    }

    @Test
    void deletesBothRenderedDocumentsWhenTheClaimFormWasAttachedByAnotherRun() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        RentStatementPayload rentStatement = RentStatementPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE)).thenReturn(Optional.of(rentStatement));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(rentStatementGenerator.generate(rentStatement)).thenReturn(RENT_URL);
        when(persistenceService.attach(CASE_REFERENCE, DM_STORE_URL, RENT_URL)).thenReturn(false);

        claimFormService.generateAndAttach(CASE_REFERENCE);

        verify(documentImportService).deleteDocument(DM_STORE_URL);
        verify(documentImportService).deleteDocument(RENT_URL);
    }

    @Test
    void deletesTheClaimFormRenderWhenAnotherRunAttachedFirstAndThereIsNoStatement() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(persistenceService.attach(CASE_REFERENCE, DM_STORE_URL, null)).thenReturn(false);

        claimFormService.generateAndAttach(CASE_REFERENCE);

        verify(documentImportService).deleteDocument(DM_STORE_URL);
        verify(documentImportService, never()).deleteDocument(RENT_URL);
    }

    @Test
    void attachesTheStatementWithoutAnErrorWhenItsRenderFailsTwiceThenSucceeds() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        RentStatementPayload rentStatement = RentStatementPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE)).thenReturn(Optional.of(rentStatement));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(rentStatementGenerator.generate(rentStatement))
            .thenThrow(new RuntimeException("render failed"))
            .thenThrow(new RuntimeException("render failed"))
            .thenReturn(RENT_URL);
        when(persistenceService.attach(CASE_REFERENCE, DM_STORE_URL, RENT_URL)).thenReturn(true);

        claimFormService.generateAndAttach(CASE_REFERENCE);

        verify(rentStatementGenerator, times(3)).generate(rentStatement);
        verify(persistenceService).attach(CASE_REFERENCE, DM_STORE_URL, RENT_URL);
        verifyNoInteractions(claimActivityLogService);
        assertThat(logAppender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void attachesTheClaimFormAloneAndReportsOnceAfterTheAttachWhenTheRenderFailsThreeTimes() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        RentStatementPayload rentStatement = RentStatementPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE)).thenReturn(Optional.of(rentStatement));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(rentStatementGenerator.generate(rentStatement)).thenThrow(new RuntimeException("render failed"));
        when(persistenceService.attach(CASE_REFERENCE, DM_STORE_URL, null)).thenReturn(true);

        claimFormService.generateAndAttach(CASE_REFERENCE);

        verify(rentStatementGenerator, times(3)).generate(rentStatement);
        verify(documentImportService, never()).deleteDocument(anyString());
        assertSingleStatementErrorWithMissingStatementMdc("render failed");
        InOrder order = inOrder(persistenceService, claimActivityLogService);
        order.verify(persistenceService).attach(CASE_REFERENCE, DM_STORE_URL, null);
        order.verify(claimActivityLogService).logGenerationFailure(eq(CASE_REFERENCE),
            argThat((GenerationDetails details) -> details.documentType() == DocumentType.RENT_STATEMENT
                && details.terminal()));
    }

    @Test
    void attachesTheClaimFormAloneWithoutRenderingWhenTheStatementPayloadCannotBeRead() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE))
            .thenThrow(new IllegalStateException("Unable to read the submitted citizen claim"));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(persistenceService.attach(CASE_REFERENCE, DM_STORE_URL, null)).thenReturn(true);

        claimFormService.generateAndAttach(CASE_REFERENCE);

        verifyNoInteractions(rentStatementGenerator);
        verify(persistenceService).attach(CASE_REFERENCE, DM_STORE_URL, null);
        verify(claimActivityLogService).logGenerationFailure(eq(CASE_REFERENCE), any(GenerationDetails.class));
        assertSingleStatementErrorWithMissingStatementMdc("Unable to read the submitted citizen claim");
    }

    @Test
    void treatsAnyNonInfrastructureErrorBuildingTheStatementPayloadAsASoftFailure() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE))
            .thenThrow(new NullPointerException("unexpected null"));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(persistenceService.attach(CASE_REFERENCE, DM_STORE_URL, null)).thenReturn(true);

        claimFormService.generateAndAttach(CASE_REFERENCE);

        verify(persistenceService).attach(CASE_REFERENCE, DM_STORE_URL, null);
        verify(claimActivityLogService).logGenerationFailure(eq(CASE_REFERENCE), any(GenerationDetails.class));
    }

    @Test
    void propagatesADatabaseFailureBuildingTheStatementPayloadAndDeletesTheClaimFormRender() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE))
            .thenThrow(new DataAccessResourceFailureException("db down"));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);

        assertThatThrownBy(() -> claimFormService.generateAndAttach(CASE_REFERENCE))
            .isInstanceOf(DataAccessException.class);

        verify(documentImportService).deleteDocument(DM_STORE_URL);
        verify(persistenceService, never()).attach(anyLong(), anyString(), any());
        verifyNoInteractions(rentStatementGenerator, claimActivityLogService);
        assertThat(logAppender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void propagatesAHibernateFailureBuildingTheStatementPayload() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE))
            .thenThrow(new HibernateException("session closed"));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);

        assertThatThrownBy(() -> claimFormService.generateAndAttach(CASE_REFERENCE))
            .isInstanceOf(HibernateException.class);

        verify(documentImportService).deleteDocument(DM_STORE_URL);
        verify(persistenceService, never()).attach(anyLong(), anyString(), any());
    }

    @Test
    void propagatesAFailureCausedByASqlException() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE)).thenThrow(
            new IllegalStateException("wrapped", new SQLException("connection reset")));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);

        assertThatThrownBy(() -> claimFormService.generateAndAttach(CASE_REFERENCE))
            .isInstanceOf(IllegalStateException.class);

        verify(persistenceService, never()).attach(anyLong(), anyString(), any());
    }

    @Test
    void fallsBackToTheEnglishTemplateWhenTheWelshRenderFails() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        RentStatementPayload rentStatement = RentStatementPayload.builder().welsh(true).build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE)).thenReturn(Optional.of(rentStatement));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(rentStatementGenerator.generate(rentStatement)).thenThrow(new RuntimeException("no template"));
        RentStatementPayload english = RentStatementPayload.builder()
            .rentStatementRows(List.of(RentStatementRow.builder().dateDue("1 June 2026").build())).build();
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE, true)).thenReturn(Optional.of(english));
        when(rentStatementGenerator.generateWithEnglishTemplate(english)).thenReturn("https://dm-store/eng");
        when(persistenceService.attach(CASE_REFERENCE, DM_STORE_URL, "https://dm-store/eng")).thenReturn(true);

        claimFormService.generateAndAttach(CASE_REFERENCE);

        verify(rentStatementGenerator, times(3)).generate(rentStatement);
        // the fallback renders a payload rebuilt in English, not the Welsh one
        verify(rentStatementGenerator, never()).generateWithEnglishTemplate(rentStatement);
        ArgumentCaptor<RentStatementPayload> rendered = ArgumentCaptor.forClass(RentStatementPayload.class);
        verify(rentStatementGenerator).generateWithEnglishTemplate(rendered.capture());
        assertThat(rendered.getValue().isWelsh()).isFalse();
        assertThat(rendered.getValue().getRentStatementRows().getFirst().getDateDue()).isEqualTo("1 June 2026");
        verify(persistenceService).attach(CASE_REFERENCE, DM_STORE_URL, "https://dm-store/eng");
        verifyNoInteractions(claimActivityLogService);
        assertThat(logAppender.list).anyMatch(event -> event.getLevel() == Level.WARN
            && event.getFormattedMessage().contains("CV-PCS-GRS-WEL-Rent-Statement.docx"));
        assertThat(logAppender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void isASoftFailureOnlyWhenTheEnglishFallbackFailsToo() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        RentStatementPayload rentStatement = RentStatementPayload.builder().welsh(true).build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE)).thenReturn(Optional.of(rentStatement));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(rentStatementGenerator.generate(rentStatement)).thenThrow(new RuntimeException("no template"));
        RentStatementPayload english = RentStatementPayload.builder().build();
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE, true)).thenReturn(Optional.of(english));
        when(rentStatementGenerator.generateWithEnglishTemplate(english))
            .thenThrow(new RuntimeException("docmosis down"));
        when(persistenceService.attach(CASE_REFERENCE, DM_STORE_URL, null)).thenReturn(true);

        claimFormService.generateAndAttach(CASE_REFERENCE);

        verify(persistenceService).attach(CASE_REFERENCE, DM_STORE_URL, null);
        verify(claimActivityLogService).logGenerationFailure(eq(CASE_REFERENCE), any(GenerationDetails.class));
    }

    @Test
    void isASoftFailureNotASelfSuppressionWhenTheFallbackRethrowsTheLastWelshFailure() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        RentStatementPayload rentStatement = RentStatementPayload.builder().welsh(true).build();
        RentStatementPayload english = RentStatementPayload.builder().build();
        RuntimeException same = new RuntimeException("docmosis down");
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE)).thenReturn(Optional.of(rentStatement));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE, true)).thenReturn(Optional.of(english));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(rentStatementGenerator.generate(rentStatement)).thenThrow(same);
        when(rentStatementGenerator.generateWithEnglishTemplate(english)).thenThrow(same);
        when(persistenceService.attach(CASE_REFERENCE, DM_STORE_URL, null)).thenReturn(true);

        claimFormService.generateAndAttach(CASE_REFERENCE);

        verify(persistenceService).attach(CASE_REFERENCE, DM_STORE_URL, null);
        verify(claimActivityLogService).logGenerationFailure(eq(CASE_REFERENCE), any(GenerationDetails.class));
    }

    @Test
    void isASoftFailureWhenRebuildingTheEnglishPayloadFails() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        RentStatementPayload rentStatement = RentStatementPayload.builder().welsh(true).build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE)).thenReturn(Optional.of(rentStatement));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE, true))
            .thenThrow(new IllegalStateException("bad rows"));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(rentStatementGenerator.generate(rentStatement)).thenThrow(new RuntimeException("no template"));
        when(persistenceService.attach(CASE_REFERENCE, DM_STORE_URL, null)).thenReturn(true);

        claimFormService.generateAndAttach(CASE_REFERENCE);

        verify(persistenceService).attach(CASE_REFERENCE, DM_STORE_URL, null);
        verify(claimActivityLogService).logGenerationFailure(eq(CASE_REFERENCE), any(GenerationDetails.class));
    }

    @Test
    void propagatesATransactionFailureBuildingTheStatementPayload() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE))
            .thenThrow(new CannotCreateTransactionException("no connection"));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);

        assertThatThrownBy(() -> claimFormService.generateAndAttach(CASE_REFERENCE))
            .isInstanceOf(TransactionException.class);

        verify(documentImportService).deleteDocument(DM_STORE_URL);
        verify(persistenceService, never()).attach(anyLong(), anyString(), any());
    }

    @Test
    void failsTheTaskAndDeletesTheRendersWhenInterruptedDuringTheRetryPause() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        RentStatementPayload rentStatement = RentStatementPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE)).thenReturn(Optional.of(rentStatement));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(rentStatementGenerator.generate(rentStatement)).thenThrow(new RuntimeException("render failed"));
        AtomicBoolean interruptedAtDelete = new AtomicBoolean(true);
        doAnswer(invocation -> {
            interruptedAtDelete.set(Thread.currentThread().isInterrupted());
            return null;
        }).when(documentImportService).deleteDocument(DM_STORE_URL);
        Thread.currentThread().interrupt();

        try {
            assertThatThrownBy(() -> claimFormService.generateAndAttach(CASE_REFERENCE))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Interrupted while retrying the rent statement render")
                .hasCauseInstanceOf(InterruptedException.class);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
            assertThat(interruptedAtDelete).isFalse();
        } finally {
            Thread.interrupted();
        }

        verify(rentStatementGenerator, times(1)).generate(rentStatement);
        verify(documentImportService).deleteDocument(DM_STORE_URL);
        verify(persistenceService, never()).attach(anyLong(), anyString(), any());
        verifyNoInteractions(claimActivityLogService);
    }

    @Test
    void recordsAndLogsNothingAboutTheStatementWhenAnotherRunAttachedFirst() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        RentStatementPayload rentStatement = RentStatementPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE)).thenReturn(Optional.of(rentStatement));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(rentStatementGenerator.generate(rentStatement)).thenThrow(new RuntimeException("render failed"));
        when(persistenceService.attach(CASE_REFERENCE, DM_STORE_URL, null)).thenReturn(false);

        claimFormService.generateAndAttach(CASE_REFERENCE);

        verify(documentImportService).deleteDocument(DM_STORE_URL);
        verifyNoInteractions(claimActivityLogService);
        assertThat(logAppender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void recordsAndLogsNothingAboutTheStatementWhenTheAttachFails() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE))
            .thenThrow(new IllegalStateException("no claim"));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        doThrow(new RuntimeException("attach failed"))
            .when(persistenceService).attach(CASE_REFERENCE, DM_STORE_URL, null);

        assertThatThrownBy(() -> claimFormService.generateAndAttach(CASE_REFERENCE))
            .hasMessage("attach failed");

        verify(documentImportService).deleteDocument(DM_STORE_URL);
        verifyNoInteractions(claimActivityLogService);
        assertThat(logAppender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void failureToRecordTheStatementFailureDoesNotStopTheClaimFormBeingAttached() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE))
            .thenThrow(new IllegalStateException("no claim"));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(persistenceService.attach(CASE_REFERENCE, DM_STORE_URL, null)).thenReturn(true);
        doThrow(new RuntimeException("log write failed"))
            .when(claimActivityLogService).logGenerationFailure(eq(CASE_REFERENCE), any(GenerationDetails.class));

        claimFormService.generateAndAttach(CASE_REFERENCE);

        verify(persistenceService).attach(CASE_REFERENCE, DM_STORE_URL, null);
        verify(documentImportService, never()).deleteDocument(anyString());
    }

    private void assertSingleStatementErrorWithMissingStatementMdc(String reason) {
        assertThat(logAppender.list).filteredOn(event -> event.getLevel() == Level.ERROR)
            .singleElement()
            .satisfies(event -> {
                assertThat(event.getFormattedMessage())
                    .isEqualTo("Rent statement not generated for case " + CASE_REFERENCE
                                   + ", claim form attached without it");
                assertThat(event.getMDCPropertyMap())
                    .containsEntry("rentStatementMissing", "true")
                    .doesNotContainKey("terminalFailure")
                    .containsEntry("failureReason", reason);
            });
        assertThat(MDC.get("rentStatementMissing")).isNull();
        assertThat(MDC.get("failureReason")).isNull();
    }

    @Test
    void doesNotRetryARenderInterruptedInsideTheCall() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        RentStatementPayload rentStatement = RentStatementPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE)).thenReturn(Optional.of(rentStatement));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(rentStatementGenerator.generate(rentStatement)).thenThrow(
            new RuntimeException("render failed", new InterruptedIOException("interrupted")));

        try {
            assertThatThrownBy(() -> claimFormService.generateAndAttach(CASE_REFERENCE))
                .isInstanceOf(IllegalStateException.class)
                .hasCauseInstanceOf(InterruptedException.class);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }

        verify(rentStatementGenerator, times(1)).generate(rentStatement);
        verify(documentImportService).deleteDocument(DM_STORE_URL);
        verify(persistenceService, never()).attach(anyLong(), anyString(), any());
        verifyNoInteractions(claimActivityLogService);
    }

    @Test
    void retriesTheEnglishFallbackInPlace() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        RentStatementPayload rentStatement = RentStatementPayload.builder().welsh(true).build();
        RentStatementPayload english = RentStatementPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE)).thenReturn(Optional.of(rentStatement));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE, true)).thenReturn(Optional.of(english));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(rentStatementGenerator.generate(rentStatement)).thenThrow(new RuntimeException("no template"));
        when(rentStatementGenerator.generateWithEnglishTemplate(english))
            .thenThrow(new RuntimeException("blip"))
            .thenReturn("https://dm-store/eng");
        when(persistenceService.attach(CASE_REFERENCE, DM_STORE_URL, "https://dm-store/eng")).thenReturn(true);

        claimFormService.generateAndAttach(CASE_REFERENCE);

        verify(rentStatementGenerator, times(2)).generateWithEnglishTemplate(english);
        verify(persistenceService).attach(CASE_REFERENCE, DM_STORE_URL, "https://dm-store/eng");
        verifyNoInteractions(claimActivityLogService);
    }

    @Test
    void doesNotSwallowAnInterruptDuringTheEnglishFallback() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        RentStatementPayload rentStatement = RentStatementPayload.builder().welsh(true).build();
        RentStatementPayload english = RentStatementPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE)).thenReturn(Optional.of(rentStatement));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE, true)).thenReturn(Optional.of(english));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(rentStatementGenerator.generate(rentStatement)).thenThrow(new RuntimeException("no template"));
        when(rentStatementGenerator.generateWithEnglishTemplate(english)).thenThrow(
            new RuntimeException("render failed", new InterruptedIOException("interrupted")));

        try {
            assertThatThrownBy(() -> claimFormService.generateAndAttach(CASE_REFERENCE))
                .isInstanceOf(IllegalStateException.class)
                .hasCauseInstanceOf(InterruptedException.class);
        } finally {
            Thread.interrupted();
        }

        verify(persistenceService, never()).attach(anyLong(), anyString(), any());
        verifyNoInteractions(claimActivityLogService);
    }

    @Test
    void doesNotSwallowADatabaseFailureOfTheEnglishFallback() {
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        RentStatementPayload rentStatement = RentStatementPayload.builder().welsh(true).build();
        RentStatementPayload english = RentStatementPayload.builder().build();
        when(persistenceService.buildPayloadIfNotAttached(CASE_REFERENCE)).thenReturn(Optional.of(payload));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE)).thenReturn(Optional.of(rentStatement));
        when(persistenceService.buildRentStatementPayload(CASE_REFERENCE, true)).thenReturn(Optional.of(english));
        when(documentGenerator.generate(payload)).thenReturn(DM_STORE_URL);
        when(rentStatementGenerator.generate(rentStatement)).thenThrow(new RuntimeException("no template"));
        when(rentStatementGenerator.generateWithEnglishTemplate(english))
            .thenThrow(new RuntimeException("render failed", new SQLException("db down")));

        assertThatThrownBy(() -> claimFormService.generateAndAttach(CASE_REFERENCE))
            .isInstanceOf(RuntimeException.class);

        verify(persistenceService, never()).attach(anyLong(), anyString(), any());
    }

}
