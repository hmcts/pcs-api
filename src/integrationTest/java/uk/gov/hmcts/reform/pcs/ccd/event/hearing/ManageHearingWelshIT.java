package uk.gov.hmcts.reform.pcs.ccd.event.hearing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.ScheduledExecution;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.serializer.JacksonSerializer;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.launchdarkly.sdk.server.integrations.TestData;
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
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.camunda.CamundaService;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WelshTranslationUpload;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingNoticeWording;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.ManageHearingOption;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ContactPreferencesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.model.HearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingNoticeService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.document.service.DocAssemblyService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;

import java.time.LocalDateTime;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.task.HearingNoticeGenerationComponent.HEARING_NOTICE_TASK_DESCRIPTOR;

/**
 * HDPI-9712: a notice of hearing on a case needing Welsh is held for the Welsh Language Unit, which gets one task to
 * translate it. Uploading each party's Welsh version sends that party their notice with it, and the task closes once
 * every notice has gone. Changing or cancelling the hearing replaces or cancels the task.
 */
@PcsCcdEventTest
@DisplayName("Hearing notices on a case needing Welsh")
class ManageHearingWelshIT extends AbstractPostgresContainerIT {

    private static final LocalDateTime HEARING_DATE = LocalDateTime.of(2030, 1, 2, 10, 0);

    @RegisterExtension
    static WireMockExtension locationReference = WireMockExtension.newInstance()
        .options(wireMockConfig().dynamicPort())
        .build();

    @DynamicPropertySource
    static void locationReferenceUrl(DynamicPropertyRegistry registry) {
        registry.add("location-reference.api-url", locationReference::baseUrl);
    }

    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private IssuedCases cases;
    @Autowired
    private CamundaService camundaService;
    @Autowired
    private HearingNoticeService hearingNoticeService;
    @Autowired
    private SchedulerClient schedulerClient;
    @Autowired
    private DocAssemblyService docAssemblyService;
    @Autowired
    private TestData flags;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ObjectMapper objectMapper;

    private Actor staff;
    private Actor welshLanguageUnit;
    private long reference;

    @BeforeEach
    void setUp() {
        setFlags(true);
        clearInvocations(camundaService);
        locationReference.stubFor(get(urlPathEqualTo("/refdata/location/court-venues"))
            .willReturn(okJson("[{\"court_name\": \"Central London County Court\"}]")));
        when(docAssemblyService.generateDocument(any(), anyString(), any(), anyString())).thenAnswer(invocation ->
            events.documents().store(invocation.getArgument(3, String.class) + ".pdf").getUrl());
        staff = events.registerActor("Hearing", "Administrator", "caseworker-pcs");
        welshLanguageUnit = events.registerActor("Welsh", "Translator", "caseworker-pcs");
        reference = cases.issue();
        cases.update(reference, pcsCase -> {
            pcsCase.setBaseLocation(20262);
            partyOf(pcsCase, IssuedCases.CLAIMANT).setEmailAddress("claimant@example.com");
            PartyEntity defendant = partyOf(pcsCase, "Jane");
            defendant.setEmailAddress("jane@example.com");
            defendant.setContactPreferences(ContactPreferencesEntity.builder()
                .contactByEmail(VerticalYesNo.YES).build());
        });
    }

    @AfterEach
    void tearDown() {
        setFlags(false);
        jdbc.update("DELETE FROM scheduled_tasks WHERE task_name IN (?, 'send-email-task')",
            HEARING_NOTICE_TASK_DESCRIPTOR.getTaskName());
    }

    @Test
    @DisplayName("listing a hearing gives the Welsh Language Unit one task, and holds every party's notice")
    void listingAHearingHoldsItsNotices() {
        needWelsh();

        submit(hearingForm(ManageHearingOption.ADD, null));
        runNoticeJob();

        verify(camundaService, times(1)).createTaskInCategory(eq(reference), eq(TaskType.TRANSLATE_HEARING_NOTICE),
            contains("has been listed. It is on 2 January 2030 at 10:00."), eq("welsh_notice_" + noticeNumber()));
        assertThat(heldNotices()).isEqualTo(2);
        assertThat(noticeEmails()).isZero();
        assertThat(documents(party("Jane"))).isEmpty();
        assertThat(documents(events.registerActor("Court", "Staff", "hearing-centre-admin"))).hasSize(2);
    }

    @Test
    @DisplayName("uploading a party's Welsh version sends them both, and the task closes once every notice has gone")
    void uploadingEachWelshVersionReleasesItsNotice() {
        needWelsh();
        submit(hearingForm(ManageHearingOption.ADD, null));
        runNoticeJob();
        final String category = "welsh_notice_" + noticeNumber();

        uploadWelshVersion(0);

        assertThat(heldNotices()).isEqualTo(1);
        assertThat(noticeEmails()).isEqualTo(1);
        verify(camundaService, never()).cancelTaskInCategory(reference, TaskType.TRANSLATE_HEARING_NOTICE, category);

        uploadWelshVersion(0);

        assertThat(heldNotices()).isZero();
        assertThat(noticeEmails()).isEqualTo(2);
        assertThat(documents(party("Jane"))).extracting(Document::getFilename)
            .hasSize(2).anyMatch(name -> name.startsWith("Welsh"));
        verify(camundaService, times(1)).cancelTaskInCategory(reference, TaskType.TRANSLATE_HEARING_NOTICE, category);
        assertThat(events.start(reference, "uploadWelshTranslation").as(welshLanguageUnit).startExpectingSuccess()
            .caseData().getWelshTranslationUpload().getOriginal()).isNull();
    }

    @Test
    @DisplayName("changing a hearing whose notice is still with the unit replaces its task with one for the new notice")
    void changingAHearingReplacesTheTask() {
        needWelsh();
        submit(hearingForm(ManageHearingOption.ADD, null));
        runNoticeJob();
        final int firstNotice = noticeNumber();

        PCSCase change = hearingForm(ManageHearingOption.EDIT, hearingId());
        change.getHearing().setDate(HEARING_DATE.plusDays(7));
        change.getHearing().setAmendmentReasonSelection(DynamicStringList.builder()
            .value(new DynamicStringListElement("adminerr", "Admin error")).build());
        submit(change);

        verify(camundaService).cancelTaskInCategory(reference, TaskType.TRANSLATE_HEARING_NOTICE,
            "welsh_notice_" + firstNotice);
        verify(camundaService).createTaskInCategory(eq(reference), eq(TaskType.TRANSLATE_HEARING_NOTICE),
            contains("has been changed. It is on 9 January 2030 at 10:00."), eq("welsh_notice_" + noticeNumber()));
        assertThat(noticeNumber()).isNotEqualTo(firstNotice);
        assertThat(heldNoticeChoices()).as("the old notices no longer go out").isNull();
    }

    @Test
    @DisplayName("cancelling a hearing cancels the unit's task for its notice")
    void cancellingAHearingCancelsTheTask() {
        needWelsh();
        submit(hearingForm(ManageHearingOption.ADD, null));
        final int notice = noticeNumber();

        PCSCase cancel = hearingForm(ManageHearingOption.CANCEL, hearingId());
        cancel.getHearing().setCancellationReasonSelection(DynamicStringList.builder()
            .value(new DynamicStringListElement("jodir", "Judicial direction")).build());
        cancel.getHearing().setCancellationReason("Judicial direction");
        submit(cancel);

        verify(camundaService).cancelTaskInCategory(reference, TaskType.TRANSLATE_HEARING_NOTICE,
            "welsh_notice_" + notice);
    }

    @Test
    @DisplayName("a hearing on a case not needing Welsh gives the unit no task and sends its notices at once")
    void noTaskWithoutWelsh() {
        submit(hearingForm(ManageHearingOption.ADD, null));
        runNoticeJob();

        verify(camundaService, never()).createTaskInCategory(anyLong(), eq(TaskType.TRANSLATE_HEARING_NOTICE),
            anyString(), anyString());
        assertThat(heldNotices()).isZero();
        assertThat(noticeEmails()).isEqualTo(2);
        assertThat(documents(party("Jane"))).hasSize(1);
    }

    @Test
    @DisplayName("a hearing listed without a notice gives the unit nothing to translate")
    void noTaskWithoutANotice() {
        needWelsh();
        PCSCase form = hearingForm(ManageHearingOption.ADD, null);
        form.getHearing().setIssueNotice(VerticalYesNo.NO);

        submit(form);

        verify(camundaService, never()).createTaskInCategory(anyLong(), eq(TaskType.TRANSLATE_HEARING_NOTICE),
            anyString(), anyString());
    }

    private void needWelsh() {
        cases.update(reference, pcsCase -> pcsCase.getMainClaim().setLanguageUsed(LanguageUsed.WELSH));
    }

    private void uploadWelshVersion(int choice) {
        DynamicStringList held = heldNoticeChoices();
        WelshTranslationUpload upload = WelshTranslationUpload.builder()
            .original(DynamicStringList.builder().value(held.getListItems().get(choice))
                .listItems(held.getListItems()).build())
            .translation(events.documents().store("Welsh notice " + choice + ".pdf"))
            .build();
        events.event(reference, "uploadWelshTranslation", PCSCase.builder().welshTranslationUpload(upload).build())
            .as(welshLanguageUnit).submitExpectingSuccess();
    }

    private DynamicStringList heldNoticeChoices() {
        return events.start(reference, "uploadWelshTranslation").as(welshLanguageUnit).startExpectingSuccess()
            .caseData().getWelshTranslationUpload().getOriginal();
    }

    private void submit(PCSCase form) {
        events.event(reference, "manageHearing", form).as(staff).submitExpectingSuccess();
    }

    private PCSCase hearingForm(ManageHearingOption option, Integer hearingId) {
        return PCSCase.builder()
            .featureFlags(events.start(reference, "manageHearing").as(staff).startExpectingSuccess()
                .caseData().getFeatureFlags())
            .showManageHearingPage(VerticalYesNo.YES)
            .manageHearingOption(option)
            .selectedHearingId(hearingId == null ? null : String.valueOf(hearingId))
            .hearing(Hearing.builder().type(HearingType.POSSESSION)
                .noticeWording(HearingNoticeWording.TPL)
                .date(HEARING_DATE).durationDays(0).durationHours(1f).durationMinutes(0f)
                .issueNotice(VerticalYesNo.YES).isWithoutNotice(VerticalYesNo.NO).build())
            .build();
    }

    /** Runs the notice job the event scheduled, as the scheduler would. */
    private void runNoticeJob() {
        schedulerClient.getScheduledExecutionsForTask(HEARING_NOTICE_TASK_DESCRIPTOR.getTaskName()).stream()
            .map(ScheduledExecution::getRawData)
            .map(data -> new JacksonSerializer(objectMapper).deserialize(HearingNoticeTaskData.class, data))
            .forEach(hearingNoticeService::generateAndAttach);
    }

    private int hearingId() {
        return jdbc.queryForObject("SELECT max(h.id) FROM hearing h JOIN pcs_case c ON c.id = h.case_id "
            + "WHERE c.case_reference = ?", Integer.class, reference);
    }

    private int noticeNumber() {
        return jdbc.queryForObject("SELECT notice_number FROM hearing WHERE id = ?", Integer.class, hearingId());
    }

    private int heldNotices() {
        return jdbc.queryForObject("SELECT count(*) FROM document d JOIN pcs_case c ON c.id = d.case_id "
            + "WHERE c.case_reference = ? AND d.welsh_translation = 'AWAITING'", Integer.class, reference);
    }

    private int noticeEmails() {
        return jdbc.queryForObject("SELECT count(*) FROM case_notification n JOIN pcs_case c ON c.id = n.case_id "
            + "WHERE c.case_reference = ?", Integer.class, reference);
    }

    private List<Document> documents(Actor viewer) {
        return events.view(reference, viewer).getAllDocuments().stream().map(ListValue::getValue).toList();
    }

    /** A citizen signed in as the party on the case with that organisation or first name. */
    private Actor party(String name) {
        Actor actor = events.registerActor(name, "Citizen", "citizen");
        cases.update(reference, pcsCase -> partyOf(pcsCase, name).setIdamId(actor.uid()));
        return actor;
    }

    private static PartyEntity partyOf(PcsCaseEntity pcsCase, String name) {
        return pcsCase.getParties().stream()
            .filter(party -> name.equals(party.getOrgName()) || name.equals(party.getFirstName()))
            .findFirst().orElseThrow();
    }

    private void setFlags(boolean on) {
        flags.update(flags.flag(FeatureFlag.RELEASE_1B.key()).variationForAll(on));
        flags.update(flags.flag(FeatureFlag.RELEASE_1_DOT_4.key()).variationForAll(on));
    }
}
