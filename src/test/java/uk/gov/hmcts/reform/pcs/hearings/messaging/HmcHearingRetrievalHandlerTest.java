package uk.gov.hmcts.reform.pcs.hearings.messaging;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDetails;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingListingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingUpdate;
import uk.gov.hmcts.reform.pcs.hearings.model.RequestDetails;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingNoticeScheduler;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingPersistenceService;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingService;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
    @Mock
    private HmcHearingNoticeScheduler hmcHearingNoticeScheduler;

    private HmcHearingRetrievalHandler handler;
    private Logger handlerLogger;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void setUp() {
        handler = new HmcHearingRetrievalHandler(hmcHearingService, hmcHearingPersistenceService,
                                                 hmcHearingNoticeScheduler);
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

    @Test
    void shouldScheduleNoticeTaskWhenHearingIsListedAndFixedAndANewPlannedVersionWasSaved() {
        // given
        HmcHearingResponse notification = notification("LISTED");
        when(hmcHearingService.getHearing(CASE_REF, HEARING_ID)).thenReturn(hearing("FIXED"));
        when(hmcHearingPersistenceService.save(any(), any(), any())).thenReturn(Optional.of(4));

        // when
        handler.handle(MESSAGE_ID, notification);

        // then
        ArgumentCaptor<HmcHearingNoticeTaskData> taskData = ArgumentCaptor.forClass(HmcHearingNoticeTaskData.class);
        verify(hmcHearingNoticeScheduler).schedule(taskData.capture());
        assertThat(taskData.getValue().getCaseReference()).isEqualTo(Long.parseLong(CASE_REF));
        assertThat(taskData.getValue().getHmcHearingId()).isEqualTo(HEARING_ID);
        assertThat(taskData.getValue().getRequestVersion()).isEqualTo(3);
        assertThat(taskData.getValue().getPlannedHearingVersion()).isEqualTo(4);
        assertThat(taskData.getValue().getHearingPriority()).isEqualTo("Urgent");
        assertThat(logMessages()).noneMatch(message -> message.startsWith("No hearing notice"));
    }

    @Test
    void shouldNotScheduleNoticeTaskWhenTheSaveAddedNoPlannedVersion() {
        // given
        HmcHearingResponse notification = notification("LISTED");
        when(hmcHearingService.getHearing(CASE_REF, HEARING_ID)).thenReturn(hearing("FIXED"));
        when(hmcHearingPersistenceService.save(any(), any(), any())).thenReturn(Optional.empty());

        // when
        handler.handle(MESSAGE_ID, notification);

        // then
        assertSkippedWith("listing unchanged since the last planned version");
    }

    @Test
    void shouldNotScheduleNoticeTaskWhenSaveFails() {
        // given
        HmcHearingResponse notification = notification("LISTED");
        when(hmcHearingService.getHearing(CASE_REF, HEARING_ID)).thenReturn(hearing("FIXED"));
        when(hmcHearingPersistenceService.save(any(), any(), any()))
            .thenThrow(new IllegalStateException("No case"));

        // when
        // then
        assertThatThrownBy(() -> handler.handle(MESSAGE_ID, notification))
            .isInstanceOf(IllegalStateException.class);
        verify(hmcHearingNoticeScheduler, never()).schedule(any());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"HEARING_REQUESTED", "AWAITING_LISTING", "UPDATE_SUBMITTED", "CANCELLED", "EXCEPTION"})
    void shouldNotScheduleNoticeTaskWhenHearingIsNotListed(String hmcStatus) {
        // given
        HmcHearingResponse notification = notification(hmcStatus);
        GetHearingResponse hearing = hearing("FIXED");
        when(hmcHearingService.getHearing(CASE_REF, HEARING_ID)).thenReturn(hearing);

        // when
        handler.handle(MESSAGE_ID, notification);

        // then
        verify(hmcHearingPersistenceService)
            .save(notification, hearing, HmcHearingRetrievalHandler.idempotencyKey(MESSAGE_ID));
        assertSkippedWith("HMC status is " + hmcStatus + " and listing status is FIXED");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"DRAFT", "PROV", "CNCL"})
    void shouldNotScheduleNoticeTaskWhenListingIsNotFixed(String listingStatus) {
        // given
        HmcHearingResponse notification = notification("LISTED");
        when(hmcHearingService.getHearing(CASE_REF, HEARING_ID)).thenReturn(hearing(listingStatus));

        // when
        handler.handle(MESSAGE_ID, notification);

        // then
        assertSkippedWith("HMC status is LISTED and listing status is " + listingStatus);
    }

    @Test
    void shouldNotScheduleNoticeTaskWhenHmcSentNoListing() {
        // given
        HmcHearingResponse notification = notification("LISTED");
        when(hmcHearingService.getHearing(CASE_REF, HEARING_ID)).thenReturn(new GetHearingResponse());

        // when
        handler.handle(MESSAGE_ID, notification);

        // then
        assertSkippedWith("HMC status is LISTED and listing status is null");
    }

    @Test
    void shouldNotScheduleNoticeTaskWhenNotificationHasNoHearingUpdate() {
        // given
        HmcHearingResponse notification = notification();
        when(hmcHearingService.getHearing(CASE_REF, HEARING_ID)).thenReturn(hearing("FIXED"));

        // when
        handler.handle(MESSAGE_ID, notification);

        // then
        assertSkippedWith("HMC status is null and listing status is FIXED");
    }

    private void assertSkippedWith(String reason) {
        assertThat(logMessages()).anySatisfy(message -> assertThat(message)
            .startsWith("No hearing notice for hearing " + HEARING_ID + " on case " + CASE_REF)
            .endsWith(reason));
        verify(hmcHearingNoticeScheduler, never()).schedule(any());
    }

    private List<String> logMessages() {
        return logAppender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    private static GetHearingResponse hearing(String listingStatus) {
        RequestDetails requestDetails = new RequestDetails();
        requestDetails.setVersionNumber(3);
        HearingDetails details = new HearingDetails();
        details.setHearingPriorityType("Urgent");
        HearingListingResponse listing = new HearingListingResponse();
        listing.setListingStatus(listingStatus);

        GetHearingResponse hearing = new GetHearingResponse();
        hearing.setRequestDetails(requestDetails);
        hearing.setHearingDetails(details);
        hearing.setHearingResponse(listing);
        return hearing;
    }

    private static HmcHearingResponse notification(String hmcStatus) {
        HmcHearingUpdate update = new HmcHearingUpdate();
        update.setHmcStatus(hmcStatus);
        HmcHearingResponse notification = notification();
        notification.setHearingUpdate(update);
        return notification;
    }

    private static HmcHearingResponse notification() {
        HmcHearingResponse notification = new HmcHearingResponse();
        notification.setHearingID(HEARING_ID);
        notification.setCaseRef(CASE_REF);
        return notification;
    }
}
