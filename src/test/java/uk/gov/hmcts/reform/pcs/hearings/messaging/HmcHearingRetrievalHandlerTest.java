package uk.gov.hmcts.reform.pcs.hearings.messaging;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingPersistenceService;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingService;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HmcHearingRetrievalHandlerTest {

    private static final String MESSAGE_ID = "message-1";
    private static final String CASE_REF = "1234567890123456";
    private static final String HEARING_ID = "2000000001";

    @Mock
    private HmcHearingService hmcHearingService;
    @Mock
    private HmcHearingPersistenceService hmcHearingPersistenceService;

    private HmcHearingRetrievalHandler handler;
    private Logger handlerLogger;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void setUp() {
        handler = new HmcHearingRetrievalHandler(hmcHearingService, hmcHearingPersistenceService);
        handlerLogger = (Logger) LoggerFactory.getLogger(HmcHearingRetrievalHandler.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        handlerLogger.addAppender(logAppender);
    }

    @AfterEach
    void tearDown() {
        handlerLogger.detachAppender(logAppender);
    }

    @Test
    void shouldRetrieveHearingFromHmcAndSaveIt() {
        // given
        HmcHearingResponse notification = notification();
        GetHearingResponse hearing = new GetHearingResponse();
        when(hmcHearingService.getHearing(CASE_REF, HEARING_ID)).thenReturn(hearing);

        // when
        handler.handle(MESSAGE_ID, notification);

        // then
        verify(hmcHearingPersistenceService)
            .save(notification, hearing, HmcHearingRetrievalHandler.idempotencyKey(MESSAGE_ID));
        verifyNoMoreInteractions(hmcHearingService, hmcHearingPersistenceService);
    }

    @Test
    void shouldUseTheSameIdempotencyKeyForTheSameMessage() {
        // given
        UUID first = HmcHearingRetrievalHandler.idempotencyKey(MESSAGE_ID);

        // when
        UUID repeat = HmcHearingRetrievalHandler.idempotencyKey(MESSAGE_ID);
        UUID other = HmcHearingRetrievalHandler.idempotencyKey("message-2");

        // then
        assertThat(repeat).isEqualTo(first);
        assertThat(other).isNotEqualTo(first);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void shouldLogAndIgnoreAMessageWithNoId(String missingId) {
        // when
        handler.handle(missingId, notification());

        // then
        verifyNoInteractions(hmcHearingService, hmcHearingPersistenceService);
        assertThat(logAppender.list).singleElement()
            .satisfies(event -> assertThat(event.getFormattedMessage())
                .contains("no message ID", HEARING_ID, CASE_REF));
    }

    @Test
    void shouldLogRetrievedHearingAndCase() {
        // given
        HmcHearingResponse notification = notification();

        // when
        handler.handle(MESSAGE_ID, notification);

        // then
        assertThat(logAppender.list.getFirst().getFormattedMessage()).contains(HEARING_ID, CASE_REF);
    }

    @Test
    void shouldPropagateHmcFailureWithoutSaving() {
        // given
        HmcHearingResponse notification = notification();
        when(hmcHearingService.getHearing(CASE_REF, HEARING_ID))
            .thenThrow(new IllegalStateException("HMC unavailable"));

        // when
        // then
        assertThatThrownBy(() -> handler.handle(MESSAGE_ID, notification))
            .isInstanceOf(IllegalStateException.class);
        verify(hmcHearingPersistenceService, never()).save(any(), any(), any());
        assertThat(logAppender.list).isEmpty();
    }

    @Test
    void shouldPropagateSaveFailure() {
        // given
        HmcHearingResponse notification = notification();
        GetHearingResponse hearing = new GetHearingResponse();
        when(hmcHearingService.getHearing(CASE_REF, HEARING_ID)).thenReturn(hearing);
        when(hmcHearingPersistenceService.save(any(), any(), any()))
            .thenThrow(new IllegalStateException("No case"));

        // when
        // then
        assertThatThrownBy(() -> handler.handle(MESSAGE_ID, notification))
            .isInstanceOf(IllegalStateException.class);
    }

    private static HmcHearingResponse notification() {
        HmcHearingResponse notification = new HmcHearingResponse();
        notification.setHearingID(HEARING_ID);
        notification.setCaseRef(CASE_REF);
        return notification;
    }
}
