package uk.gov.hmcts.reform.pcs.hearings.messaging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.RequestDetails;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingUpdate;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingNoticeScheduler;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HmcHearingRetrievalHandlerTest {

    private static final String CASE_REF = "1234567890123456";
    private static final String HEARING_ID = "2000000001";

    @Mock
    private HmcHearingService hmcHearingService;
    @Mock
    private HmcHearingNoticeScheduler hmcHearingNoticeScheduler;

    private HmcHearingRetrievalHandler handler;
    private Logger handlerLogger;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void setUp() {
        handler = new HmcHearingRetrievalHandler(hmcHearingService, hmcHearingNoticeScheduler);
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
    void shouldLogRetrievedHearingAndCase() {
        // given
        when(hmcHearingService.getHearing(CASE_REF, HEARING_ID)).thenReturn(hearing(3));

        // when
        handler.handle(message("LISTED", "FIXED"));

        // then
        assertThat(logAppender.list.getFirst().getFormattedMessage()).contains(HEARING_ID, CASE_REF);
    }

    @Test
    void shouldScheduleNoticeForListedAndFixedHearingWithItsRequestVersion() {
        // given
        when(hmcHearingService.getHearing(CASE_REF, HEARING_ID)).thenReturn(hearing(3));

        // when
        handler.handle(message("LISTED", "FIXED"));

        // then
        ArgumentCaptor<HmcHearingNoticeTaskData> captor = ArgumentCaptor.forClass(HmcHearingNoticeTaskData.class);
        verify(hmcHearingNoticeScheduler).schedule(captor.capture());
        assertThat(captor.getValue().getCaseReference()).isEqualTo(Long.parseLong(CASE_REF));
        assertThat(captor.getValue().getHmcHearingId()).isEqualTo(HEARING_ID);
        assertThat(captor.getValue().getRequestVersion()).isEqualTo(3);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
        "LISTED, DRAFT",
        "LISTED, PROVISIONAL",
        "LISTED, null",
        "UPDATE_SUBMITTED, FIXED",
        "CANCELLED, FIXED",
        "null, null"
    })
    void shouldNotScheduleNoticeUnlessListedAndFixed(String hmcStatus, String listingStatus) {
        // given
        when(hmcHearingService.getHearing(CASE_REF, HEARING_ID)).thenReturn(hearing(3));

        // when
        handler.handle(message(hmcStatus, listingStatus));

        // then
        verifyNoInteractions(hmcHearingNoticeScheduler);
        assertThat(logMessages()).anySatisfy(log -> assertThat(log).startsWith("No hearing notice for hearing")
            .contains(HEARING_ID, CASE_REF, String.valueOf(hmcStatus), String.valueOf(listingStatus)));
    }

    @Test
    void shouldNotScheduleNoticeWhenMessageHasNoHearingUpdate() {
        // given
        HmcHearingResponse message = message("LISTED", "FIXED");
        message.setHearingUpdate(null);
        when(hmcHearingService.getHearing(CASE_REF, HEARING_ID)).thenReturn(hearing(3));

        // when
        handler.handle(message);

        // then
        verifyNoInteractions(hmcHearingNoticeScheduler);
        assertThat(logMessages()).anySatisfy(log -> assertThat(log).startsWith("No hearing notice for hearing")
            .contains(HEARING_ID, CASE_REF, "HMC status is null and listing status is null"));
    }

    @Test
    void shouldNotScheduleNoticeAndWarnWhenHmcReplyHasNoRequestVersion() {
        // given
        when(hmcHearingService.getHearing(CASE_REF, HEARING_ID)).thenReturn(hearing(null));

        // when
        handler.handle(message("LISTED", "FIXED"));

        // then
        verifyNoInteractions(hmcHearingNoticeScheduler);
        assertThat(logAppender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains(HEARING_ID, CASE_REF, "no request version");
        });
    }

    @Test
    void shouldNotScheduleNoticeWhenHmcReplyHasNoRequestDetails() {
        // given
        when(hmcHearingService.getHearing(CASE_REF, HEARING_ID)).thenReturn(new GetHearingResponse());

        // when
        handler.handle(message("LISTED", "FIXED"));

        // then
        verifyNoInteractions(hmcHearingNoticeScheduler);
    }

    @Test
    void shouldPropagateHmcFailureWithoutScheduling() {
        // given
        when(hmcHearingService.getHearing(CASE_REF, HEARING_ID))
            .thenThrow(new IllegalStateException("HMC unavailable"));
        HmcHearingResponse message = message("LISTED", "FIXED");

        // when
        // then
        assertThatThrownBy(() -> handler.handle(message))
            .isInstanceOf(IllegalStateException.class);
        assertThat(logAppender.list).isEmpty();
        verifyNoInteractions(hmcHearingNoticeScheduler);
    }

    private List<String> logMessages() {
        return logAppender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    private static HmcHearingResponse message(String hmcStatus, String listingStatus) {
        HmcHearingUpdate update = new HmcHearingUpdate();
        update.setHmcStatus(hmcStatus);
        update.setHearingListingStatus(listingStatus);
        HmcHearingResponse message = new HmcHearingResponse();
        message.setHearingID(HEARING_ID);
        message.setCaseRef(CASE_REF);
        message.setHearingUpdate(update);
        return message;
    }

    private static GetHearingResponse hearing(Integer requestVersion) {
        RequestDetails requestDetails = new RequestDetails();
        requestDetails.setVersionNumber(requestVersion);
        GetHearingResponse hearing = new GetHearingResponse();
        hearing.setRequestDetails(requestDetails);
        return hearing;
    }
}
