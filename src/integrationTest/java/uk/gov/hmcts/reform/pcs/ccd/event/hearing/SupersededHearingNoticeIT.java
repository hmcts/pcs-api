package uk.gov.hmcts.reform.pcs.ccd.event.hearing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.ScheduledExecution;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.serializer.JacksonSerializer;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport.Actor;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingNoticeWording;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.ManageHearingOption;
import uk.gov.hmcts.reform.pcs.ccd.model.HearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingNoticeService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HearingNoticePayload;
import uk.gov.hmcts.reform.pcs.document.service.DocAssemblyService;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.task.HearingNoticeGenerationComponent.HEARING_NOTICE_TASK_DESCRIPTOR;

/**
 * Staff change or cancel a hearing while its notice of hearing is being generated. The notice generated from the
 * earlier details must not be filed or emailed.
 */
@PcsCcdEventTest
@DisplayName("Notice of hearing superseded during generation")
class SupersededHearingNoticeIT extends AbstractPostgresContainerIT {

    private static final int BASE_LOCATION = 20262;
    private static final LocalDateTime ORIGINAL = LocalDateTime.of(2030, 1, 2, 10, 0);
    private static final LocalDateTime RESCHEDULED = LocalDateTime.of(2030, 1, 2, 14, 30);

    @RegisterExtension
    static WireMockExtension locationReference = WireMockExtension.newInstance()
        .options(wireMockConfig().dynamicPort())
        .build();

    @DynamicPropertySource
    static void locationReferenceUrl(DynamicPropertyRegistry registry) {
        registry.add("location-reference.api-url", locationReference::baseUrl);
    }

    @Autowired
    private IssuedCases cases;
    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private HearingNoticeService hearingNoticeService;
    @Autowired
    private DocAssemblyService docAssemblyService;
    @Autowired
    private NotificationService notificationService;
    @Autowired
    private FeatureToggleService featureToggleService;
    @Autowired
    private SchedulerClient schedulerClient;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbc;

    private Actor staff;
    private long reference;
    private int hearing;

    @BeforeEach
    void setUp() {
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.RELEASE_1B);
        locationReference.stubFor(get(urlPathEqualTo("/refdata/location/court-venues"))
            .willReturn(okJson("[{\"court_name\": \"Central London County Court\"}]")));
        staff = events.registerActor("Hearing", "Administrator", "caseworker-pcs");
        reference = cases.issue();
        cases.update(reference, pcsCase -> pcsCase.setBaseLocation(BASE_LOCATION));
        hearing = listHearing();
        clearInvocations(notificationService);
    }

    @AfterEach
    void dropLeftoverJobs() {
        jdbc.update("DELETE FROM scheduled_tasks WHERE task_name IN (?, 'send-email-task')",
            HEARING_NOTICE_TASK_DESCRIPTOR.getTaskName());
    }

    @Test
    @DisplayName("a hearing rescheduled while its notice is generated is sent a notice of the new time only")
    void rescheduledDuringGenerationSendsOnlyTheNewTime() {
        HearingNoticeTaskData running = markRunning();
        whileGenerating(() -> reschedule(RESCHEDULED));

        hearingNoticeService.generateAndAttach(running);
        assertThat(filedNotices()).isEmpty();
        // The edit made while the job ran queued a notice of its own.
        noticeJobs().forEach(hearingNoticeService::generateAndAttach);

        assertThat(filedNotices()).containsExactlyInAnyOrder(
            "Notice of hearing 1 - Claimant 1 at 2:30pm.pdf", "Notice of hearing 1 - Defendant 1 at 2:30pm.pdf");
        verify(notificationService, times(2)).sendHearingNoticeEmail(any(), any(), any());
    }

    @Test
    @DisplayName("a hearing cancelled while its notice is generated is sent no notice")
    void cancelledDuringGenerationSendsNothing() {
        HearingNoticeTaskData running = markRunning();
        whileGenerating(this::cancel);

        hearingNoticeService.generateAndAttach(running);

        assertThat(filedNotices()).isEmpty();
        verify(notificationService, never()).sendHearingNoticeEmail(any(), any(), any());
        assertThat(noticeJobs()).isEmpty();
    }

    /** Generated notices are named after their time, and the change happens while the first one is generated. */
    private void whileGenerating(Runnable change) {
        AtomicBoolean changed = new AtomicBoolean();
        when(docAssemblyService.generateDocument(any(), anyString(), any(), anyString())).thenAnswer(invocation -> {
            if (changed.compareAndSet(false, true)) {
                change.run();
            }
            HearingNoticePayload payload = invocation.getArgument(0);
            return events.documents()
                .store(invocation.getArgument(3, String.class) + " at " + payload.getHearingTime() + ".pdf")
                .getUrl();
        });
    }

    private int listHearing() {
        PCSCase form = events.start(reference, "manageHearing").as(staff).startExpectingSuccess().caseData();
        form.setShowManageHearingPage(VerticalYesNo.NO);
        form.setHearing(hearingForm(ORIGINAL));
        events.event(reference, "manageHearing", form).as(staff).submitExpectingSuccess();
        return jdbc.queryForObject("SELECT h.id FROM hearing h JOIN pcs_case c ON c.id = h.case_id "
            + "WHERE c.case_reference = ? ORDER BY h.id DESC LIMIT 1", Integer.class, reference);
    }

    private void reschedule(LocalDateTime date) {
        PCSCase form = events.start(reference, "manageHearing").as(staff).startExpectingSuccess().caseData();
        form.setManageHearingOption(ManageHearingOption.EDIT);
        form.setSelectedHearingId(String.valueOf(hearing));
        form.setHearing(hearingForm(date));
        events.event(reference, "manageHearing", form).as(staff).submitExpectingSuccess();
    }

    private void cancel() {
        PCSCase form = events.start(reference, "manageHearing").as(staff).startExpectingSuccess().caseData();
        form.setManageHearingOption(ManageHearingOption.CANCEL);
        form.setSelectedHearingId(String.valueOf(hearing));
        form.setHearing(Hearing.builder().cancellationReasonSelection(DynamicStringList.builder()
            .value(new DynamicStringListElement("settled", "Settled")).build()).build());
        events.event(reference, "manageHearing", form).as(staff).submitExpectingSuccess();
    }

    private static Hearing hearingForm(LocalDateTime date) {
        return Hearing.builder()
            .type(HearingType.POSSESSION)
            .noticeWording(HearingNoticeWording.TPL)
            .date(date)
            .durationDays(0)
            .durationHours(1f)
            .durationMinutes(0f)
            .issueNotice(VerticalYesNo.YES)
            .isWithoutNotice(VerticalYesNo.NO)
            .build();
    }

    private List<String> filedNotices() {
        return jdbc.queryForList("SELECT file_name FROM document WHERE hearing_id = ?", String.class, hearing);
    }

    /** Another instance has picked up the hearing's notice job and is generating it. */
    private HearingNoticeTaskData markRunning() {
        HearingNoticeTaskData job = noticeJobs().getFirst();
        jdbc.update("UPDATE scheduled_tasks SET picked = true, picked_by = 'other-instance', last_heartbeat = now() "
            + "WHERE task_name = ? AND task_instance = ?", HEARING_NOTICE_TASK_DESCRIPTOR.getTaskName(),
            String.valueOf(hearing));
        return job;
    }

    /** The hearing's notice jobs still waiting to run. */
    private List<HearingNoticeTaskData> noticeJobs() {
        return schedulerClient.getScheduledExecutionsForTask(HEARING_NOTICE_TASK_DESCRIPTOR.getTaskName()).stream()
            .filter(execution -> !execution.isPicked())
            .map(ScheduledExecution::getRawData)
            .map(data -> new JacksonSerializer(objectMapper).deserialize(HearingNoticeTaskData.class, data))
            .filter(job -> job.getHearingId() == hearing)
            .toList();
    }
}
