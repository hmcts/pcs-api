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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport.Actor;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingNoticeWording;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.ManageHearingOption;
import uk.gov.hmcts.reform.pcs.ccd.entity.CasePartyFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.FlagRefDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.model.HearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.repository.FlagRefDataRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingNoticeService;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.document.service.DocAssemblyService;
import uk.gov.hmcts.reform.pcs.notify.model.SendEmailTaskData;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.task.HearingNoticeGenerationComponent.HEARING_NOTICE_TASK_DESCRIPTOR;

/**
 * Court staff add a hearing in Manage hearing and ask for a notice. The job the event schedules generates a notice
 * for each party from the template for the chosen wording.
 */
@PcsCcdEventTest
@DisplayName("Notice of hearing")
class HearingNoticeIT extends AbstractPostgresContainerIT {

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
    private SchedulerClient schedulerClient;
    @Autowired
    private DocAssemblyService docAssemblyService;
    @Autowired
    private TestData flags;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private FlagRefDataRepository flagRefDataRepository;

    private Actor staff;
    private long reference;

    @BeforeEach
    void setUp() {
        setFlags(true);
        locationReference.stubFor(get(urlPathEqualTo("/refdata/location/court-venues"))
            .willReturn(okJson("[{\"court_name\": \"Central London County Court\"}]")));
        // Doc Assembly is outside pcs-api; this stand-in stores a PDF whose content names the template it was given.
        when(docAssemblyService.generateDocument(any(), anyString(), any(), anyString())).thenAnswer(invocation ->
            events.documents().store(invocation.getArgument(3, String.class) + ".pdf", "application/pdf",
                invocation.getArgument(1, String.class).getBytes(StandardCharsets.UTF_8)).getUrl());
        staff = events.registerActor("Hearing", "Administrator", "caseworker-pcs");
        reference = cases.issue();
        cases.update(reference, pcsCase -> pcsCase.setBaseLocation(20262));
    }

    @AfterEach
    void tearDown() {
        flags.update(flags.flag(FeatureFlag.CASE_MANAGEMENT_R2.key()).variationForAll(true));
        flags.update(flags.flag(FeatureFlag.RELEASE_1_DOT_4.key()).variationForAll(false));
        jdbc.update("DELETE FROM scheduled_tasks WHERE task_name IN (?, 'send-email-task')",
            HEARING_NOTICE_TASK_DESCRIPTOR.getTaskName());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "TPL, CV-PCS-HNO-ENG-Hearing-Notice.docx",
        "ADJ, CV-PCS-HNO-ENG-Hearing-Notice-Adjourned.docx",
        "RES, CV-PCS-HNO-ENG-Hearing-Notice-Restored.docx"
    })
    @DisplayName("each party's notice is generated from the template for the chosen wording")
    void noticeUsesTheTemplateForItsWording(HearingNoticeWording wording, String template) {
        addHearing(wording);

        runNoticeJob();

        assertThat(noticesInCaseFile()).extracting(this::templateOf).containsExactly(template, template);
    }

    @Test
    @DisplayName("before case management release 2 and release 1.4, only chosen staff have notices sent and emailed")
    void beforeCaseManagementR2OnlyChosenStaffHaveNoticesSent() {
        final Actor chosen = events.registerActor("Chosen", "Administrator", "caseworker-pcs");
        flags.update(flags.flag(FeatureFlag.CASE_MANAGEMENT_R2.key()).variationForAll(false));
        flags.update(flags.flag(FeatureFlag.RELEASE_1_DOT_4.key()).variationForAll(false));
        cases.update(reference, pcsCase -> pcsCase.getParties().stream()
            .filter(party -> IssuedCases.CLAIMANT.equals(party.getOrgName())).findFirst().orElseThrow()
            .setEmailAddress("claimant@example.com"));
        flags.update(flags.flag(FeatureFlag.HEARING_NOTICES.key()).clearTargets().variationForAll(false)
            .variationForUser(chosen.uid(), true));

        addHearing(staff, HearingNoticeWording.TPL);
        runNoticeJob();
        assertThat(noticesInCaseFile()).isEmpty();

        addHearing(chosen, HearingNoticeWording.TPL);
        runNoticeJob();
        assertThat(noticesInCaseFile()).hasSize(2);
        assertThat(emails()).singleElement().satisfies(email -> {
            assertThat(email.getTemplateId()).isEqualTo("f2025c6f-0287-4d9d-a447-d7815d33f608");
            assertThat(email.getPersonalisation()).hasEntrySatisfying("caseName",
                caseName -> assertThat(caseName).asString().isNotBlank());
        });
    }

    @Test
    @DisplayName("a party who needs Welsh is sent a Welsh notice and a Welsh email, and everyone else English")
    void partyWhoNeedsWelshGetsAWelshNoticeAndEmail() {
        FlagRefDataEntity welsh = flagRefDataRepository.findByFlagCode("PF0026")
            .orElseGet(() -> flagRefDataRepository.save(FlagRefDataEntity.builder().flagCode("PF0026")
                .flagName("Welsh communications").hearingRelevant(false).availableExternally(true).build()));
        cases.update(reference, pcsCase -> {
            PartyEntity claimant = pcsCase.getParties().stream()
                .filter(party -> IssuedCases.CLAIMANT.equals(party.getOrgName())).findFirst().orElseThrow();
            claimant.setEmailAddress("claimant@example.com");
            CasePartyFlagEntity flag = new CasePartyFlagEntity();
            flag.setFlagRefData(welsh);
            flag.setDefaultStatus("Active");
            flag.setVisibility("Internal");
            flag.setPaths(":Party");
            flag.setDateTimeCreated(LocalDateTime.of(2029, 12, 1, 9, 0));
            flag.setParty(claimant);
            claimant.getDefendantFlags().add(flag);
        });

        addHearing(HearingNoticeWording.RES);
        runNoticeJob();

        assertThat(noticesInCaseFile()).extracting(this::templateOf).containsExactlyInAnyOrder(
            "CV-PCS-HNO-WEL-Hearing-Notice-Restored.docx", "CV-PCS-HNO-ENG-Hearing-Notice-Restored.docx");
        assertThat(emails()).singleElement().satisfies(email -> {
            assertThat(email.getEmailAddress()).isEqualTo("claimant@example.com");
            assertThat(email.getTemplateId()).isEqualTo("33fab377-012e-4199-9492-3a2b82c10f55");
        });
    }

    private void addHearing(HearingNoticeWording wording) {
        addHearing(staff, wording);
    }

    private void addHearing(Actor actor, HearingNoticeWording wording) {
        PCSCase form = events.start(reference, "manageHearing").as(actor).startExpectingSuccess().caseData();
        form.setManageHearingOption(ManageHearingOption.ADD);
        form.setHearing(Hearing.builder()
            .type(HearingType.POSSESSION)
            .noticeWording(wording)
            .date(LocalDateTime.of(2030, 1, 2, 10, 0))
            .durationDays(0)
            .durationHours(1f)
            .durationMinutes(0f)
            .issueNotice(VerticalYesNo.YES)
            .isWithoutNotice(VerticalYesNo.NO)
            .build());
        events.event(reference, "manageHearing", form).as(actor).submitExpectingSuccess();
    }

    private List<SendEmailTaskData> emails() {
        return schedulerClient.getScheduledExecutionsForTask("send-email-task").stream()
            .map(ScheduledExecution::getRawData)
            .map(data -> new JacksonSerializer(objectMapper).deserialize(SendEmailTaskData.class, data))
            .toList();
    }

    /** Runs the notice job the event scheduled, as the scheduler would. */
    private void runNoticeJob() {
        schedulerClient.getScheduledExecutionsForTask(HEARING_NOTICE_TASK_DESCRIPTOR.getTaskName()).stream()
            .map(ScheduledExecution::getRawData)
            .map(data -> new JacksonSerializer(objectMapper).deserialize(HearingNoticeTaskData.class, data))
            .forEach(hearingNoticeService::generateAndAttach);
    }

    private List<Document> noticesInCaseFile() {
        Actor courtStaff = events.registerActor("Court", "Staff", "hearing-centre-admin");
        return events.view(reference, courtStaff).getAllDocuments().stream().map(ListValue::getValue)
            .filter(document -> document.getFilename().startsWith("Notice of hearing"))
            .toList();
    }

    /** The template the notice was generated from, as the Doc Assembly stand-in recorded it. */
    private String templateOf(Document notice) {
        return new String(events.documents().content(notice), StandardCharsets.UTF_8);
    }

    private void setFlags(boolean on) {
        flags.update(flags.flag(FeatureFlag.CASE_MANAGEMENT_R2.key()).variationForAll(on));
        flags.update(flags.flag(FeatureFlag.RELEASE_1_DOT_4.key()).variationForAll(on));
        flags.update(flags.flag(FeatureFlag.HEARING_NOTICES.key()).clearTargets().variationForAll(false));
    }
}
