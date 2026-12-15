package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.serializer.JacksonSerializer;
import jakarta.persistence.EntityManager;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.TranslationUpload;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ClaimOutcome;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.Issue;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.IssuedOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.OrderChange;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyContactDetailsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyOrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ContactPreferencesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.model.OrderDocumentTaskData;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.order.OrderDocumentService;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.OrderEventIT;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityType;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static uk.gov.hmcts.reform.pcs.notify.service.NotificationPersonalisationFactory.formatCaseReference;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.Action.ISSUE;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.Action.SUBMIT_FOR_REVIEW;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderSeal.COUNTY_COURT;
import static uk.gov.hmcts.reform.pcs.ccd.event.order.ConfirmOrderReview.CONFIRM_ORDER_REVIEW;
import static uk.gov.hmcts.reform.pcs.ccd.event.order.MakeOrder.MAKE_ORDER;
import static uk.gov.hmcts.reform.pcs.ccd.task.OrderDocumentGenerationComponent.ORDER_DOCUMENT_TASK_DESCRIPTOR;

/**
 * Once an issued order's document is ready, each party it is served on is emailed that it is on their digital case,
 * and it goes by post to those who receive it by post.
 */
@DisplayName("Sending an issued order")
class OrderPackIT extends OrderEventIT {

    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private IssuedCases cases;
    @Autowired
    private OrderDocumentService orderDocumentService;
    @Autowired
    private SchedulerClient schedulerClient;
    @Autowired
    private PackRecipientResolver packRecipientResolver;
    @Autowired
    private PackSendRecorder packSendRecorder;
    @Autowired
    private ClaimActivityLogRepository claimActivityLogRepository;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private ObjectMapper objectMapper;

    private long caseReference;

    @BeforeEach
    void setUp() {
        doReturn(false).when(featureToggleService).isEnabled(FeatureFlag.RELEASE_1_DOT_4);
        jdbcTemplate.update("DELETE FROM scheduled_tasks WHERE task_name = 'send-email-task'");
        caseReference = cases.issue();
    }

    @Test
    @DisplayName("posts an order served on all parties to each party, once its document is on the case")
    void postsAnOrderServedOnAllPartiesToEachParty() {
        final UUID orderId = issue(true, List.of());
        assertThat(packRecipientResolver.resolveOrderRecipients(caseId()))
            .as("nothing is posted before the order's document is ready").isEmpty();

        attachDocument();

        assertThat(claimActivityLogRepository.findCaseIdsByActivityTypeAndStatus(
            ClaimActivityType.DOCUMENTS_CREATED, ClaimActivityStatus.SUCCESS)).contains(caseId());
        List<ResolvedRecipient> recipients = packRecipientResolver.resolveOrderRecipients(caseId());
        assertThat(recipients).extracting(ResolvedRecipient::recipientName)
            .containsExactly(IssuedCases.CLAIMANT, IssuedCases.DEFENDANT);
        assertThat(recipients).allSatisfy(recipient -> {
            assertThat(recipient.letterType()).isEqualTo(LetterType.ORDER_PACK);
            assertThat(recipient.letterType().getCode()).isEqualTo("ORD-00-IN0");
            assertThat(recipient.documents()).singleElement()
                .satisfies(document -> assertThat(document.getId()).isEqualTo(orderDocumentId(orderId)));
        });
        // The defendant's is the property; the seeded claimant organisation has none, which posting records as failed.
        assertThat(recipients.getLast().address().getPostCode()).isEqualTo("W3 7RX");
    }

    @Test
    @DisplayName("posts an order served without notice only to the parties court staff chose")
    void postsAWithoutNoticeOrderOnlyToTheChosenParties() {
        issue(false, List.of(partyId("Jane")));
        attachDocument();

        assertThat(packRecipientResolver.resolveOrderRecipients(caseId()))
            .extracting(ResolvedRecipient::recipientName).containsExactly(IssuedCases.DEFENDANT);
    }

    @Test
    @DisplayName("leaves claimants out when the release excludes them from every pack")
    void leavesClaimantsOutWhenExcluded() {
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.RELEASE_1_DOT_4);
        issue(true, List.of());
        attachDocument();

        assertThat(packRecipientResolver.resolveOrderRecipients(caseId()))
            .extracting(ResolvedRecipient::recipientName).containsExactly(IssuedCases.DEFENDANT);
    }

    @Test
    @DisplayName("does not post to a defendant served through their legal representative")
    void doesNotPostToARepresentedDefendant() {
        representDefendant(null);
        issue(true, List.of());
        attachDocument();

        assertThat(packRecipientResolver.resolveOrderRecipients(caseId()))
            .extracting(ResolvedRecipient::recipientName).containsExactly(IssuedCases.CLAIMANT);
    }

    @Test
    @DisplayName("does not post to a party who has asked not to be contacted by post")
    void doesNotPostToAPartyWhoOptedOutOfPost() {
        cases.update(caseReference, pcsCase -> partyOf(pcsCase, "Jane")
            .setContactPreferences(ContactPreferencesEntity.builder().contactByPost(VerticalYesNo.NO).build()));
        issue(true, List.of());
        attachDocument();

        assertThat(packRecipientResolver.resolveOrderRecipients(caseId()))
            .extracting(ResolvedRecipient::recipientName).containsExactly(IssuedCases.CLAIMANT);
    }

    @Test
    @DisplayName("posts nothing on a case needing Welsh documents")
    void postsNothingOnAWelshCase() {
        cases.update(caseReference, pcsCase -> pcsCase.getMainClaim().setLanguageUsed(LanguageUsed.WELSH));
        issue(true, List.of());
        attachDocument();

        assertThat(packRecipientResolver.resolveOrderRecipients(caseId())).isEmpty();
    }

    @Test
    @DisplayName("does not post an order with no translation recorded on a case needing Welsh")
    void doesNotPostAnOrderIssuedBeforeTranslationsWereRecorded() {
        issue(true, List.of());
        attachDocument();
        cases.update(caseReference, pcsCase -> pcsCase.getMainClaim().setLanguageUsed(LanguageUsed.WELSH));

        assertThat(packRecipientResolver.resolveOrderRecipients(caseId())).isEmpty();
    }

    @Test
    @DisplayName("posts and emails a held order with its translation once it is uploaded from the case, even if the "
        + "case stops needing Welsh first")
    void sendsATranslatedOrderWithItsTranslation() {
        givePartiesEmail();
        cases.update(caseReference, pcsCase -> pcsCase.getMainClaim().setLanguageUsed(LanguageUsed.WELSH));
        issue(true, List.of());
        attachDocument();
        cases.update(caseReference, pcsCase -> pcsCase.getMainClaim().setLanguageUsed(LanguageUsed.ENGLISH));
        assertThat(orderEmails()).isEmpty();
        assertThat(packRecipientResolver.resolveOrderRecipients(caseId())).isEmpty();

        var unit = events.registerActor("Welsh", "Translator", "caseworker-pcs");
        var pending = events.start(caseReference, "uploadTranslation").as(unit).startExpectingSuccess()
            .caseData().getTranslation().getTranslationList();
        pending.setValue(pending.getListItems().getFirst());
        PCSCase upload = PCSCase.builder().translation(TranslationUpload.builder().translationList(pending)
            .translationUpload(events.documents().store("Gorchymyn.pdf")).build()).build();
        events.event(caseReference, "uploadTranslation", upload).as(unit).submitExpectingSuccess();

        verify(camundaService).cancelMessageTask(caseReference, pending.getValueCode(), TaskType.TRANSLATE_DOCUMENT);
        assertThat(orderEmails()).containsExactlyInAnyOrder("claimant@example.com", "jane@example.com");
        assertThat(packRecipientResolver.resolveOrderRecipients(caseId())).isNotEmpty().allSatisfy(recipient ->
            assertThat(recipient.documents()).extracting(document -> document.getFileName())
                .containsExactly("Order.pdf", "Gorchymyn.pdf"));
    }

    @Test
    @DisplayName("posts an order to a party once, and again on the next sweep only if posting it failed")
    void postsAnOrderToAPartyOnce() {
        issue(true, List.of());
        attachDocument();
        List<ResolvedRecipient> recipients = packRecipientResolver.resolveOrderRecipients(caseId());
        ResolvedRecipient claimant = recipients.getFirst();
        ResolvedRecipient defendant = recipients.getLast();

        record(claimant, () -> new SentLetter(UUID.randomUUID(), claimant.recipientName(), List.of()));
        record(defendant, () -> {
            throw new IllegalStateException("Send Letter unavailable");
        });

        assertThat(packRecipientResolver.resolveOrderRecipients(caseId()))
            .extracting(ResolvedRecipient::recipientName).containsExactly(IssuedCases.DEFENDANT);
    }

    @Test
    @DisplayName("emails each party an order served on all parties is on their digital case, once")
    void emailsEachPartyOnce() {
        givePartiesEmail();
        issue(true, List.of());
        assertThat(orderEmails()).as("nothing is emailed before the order's document is ready").isEmpty();

        attachDocument();
        attachDocument();

        assertThat(orderEmails()).containsExactlyInAnyOrder("claimant@example.com", "jane@example.com");
    }

    @Test
    @DisplayName("emails an order served without notice only to the parties court staff chose")
    void emailsAWithoutNoticeOrderOnlyToTheChosenParties() {
        givePartiesEmail();
        issue(false, List.of(partyId("Jane")));
        attachDocument();

        assertThat(orderEmails()).containsExactly("jane@example.com");
    }

    @Test
    @DisplayName("does not email a defendant who has not agreed to be contacted by email")
    void doesNotEmailADefendantWithoutConsent() {
        givePartiesEmail();
        cases.update(caseReference, pcsCase -> partyOf(pcsCase, "Jane").getContactPreferences()
            .setContactByEmail(VerticalYesNo.NO));
        issue(true, List.of());
        attachDocument();

        assertThat(orderEmails()).containsExactly("claimant@example.com");
    }

    @Test
    @DisplayName("emails no one on a case needing Welsh documents")
    void emailsNoOneOnAWelshCase() {
        givePartiesEmail();
        cases.update(caseReference, pcsCase -> pcsCase.getMainClaim().setLanguageUsed(LanguageUsed.WELSH));
        issue(true, List.of());
        attachDocument();

        assertThat(orderEmails()).isEmpty();
    }

    @Test
    @DisplayName("addresses the order email to the party, with the case number and case name")
    void addressesTheEmailToTheParty() {
        givePartiesEmail();
        issue(false, List.of(partyId("Jane")));
        attachDocument();

        assertThat(emailPersonalisation("jane@example.com"))
            .containsEntry("firstName", "Jane")
            .containsEntry("lastName", "Doe")
            .containsEntry("caseNumber", formatCaseReference(String.valueOf(caseReference)))
            .containsEntry("claimantName", IssuedCases.CLAIMANT.toUpperCase(Locale.ROOT))
            .containsKeys("primaryDefendantName", "loginUrl");
    }

    @Test
    @DisplayName("addresses the order email for a represented defendant to their legal representative's firm")
    void addressesTheEmailToTheLegalRepresentativesFirm() {
        givePartiesEmail();
        representDefendant("cases@defendant-firm.example");
        issue(false, List.of(partyId("Jane")));
        attachDocument();

        assertThat(emailPersonalisation("cases@defendant-firm.example"))
            .containsEntry("firstName", "Defendant firm")
            .containsEntry("lastName", "")
            .containsEntry("caseNumber", formatCaseReference(String.valueOf(caseReference)))
            .containsKeys("claimantName", "primaryDefendantName", "loginUrl");
    }

    private void representDefendant(String firmEmail) {
        cases.update(caseReference, pcsCase -> {
            OrganisationEntity firm = OrganisationEntity.builder()
                .organisationId("DEF-FIRM").organisationName("Defendant firm")
                .organisationProfileId("SOLICITOR_PROFILE").createdDate(LocalDateTime.now()).build();
            if (firmEmail != null) {
                firm.addClaimPartyContactDetails(ClaimPartyContactDetailsEntity.builder()
                    .pcsCase(pcsCase).emailAddress(firmEmail).build());
            }
            entityManager.persist(firm);
            PartyEntity defendant = partyOf(pcsCase, "Jane");
            ClaimPartyOrganisationEntity representation = ClaimPartyOrganisationEntity.builder()
                .party(defendant).organisation(firm).active(YesOrNo.YES)
                .startDate(Instant.parse("2026-01-01T00:00:00Z")).build();
            entityManager.persist(representation);
            defendant.getClaimPartyOrganisationList().add(representation);
        });
    }

    /** The personalisation queued for GOV.UK Notify in the email to the given address. */
    private Map<String, Object> emailPersonalisation(String emailAddress) {
        return jdbcTemplate.queryForList("SELECT task_data FROM scheduled_tasks WHERE task_name = 'send-email-task'",
                byte[].class).stream()
            .map(this::readJson)
            .filter(task -> emailAddress.equals(task.path("emailAddress").asText()))
            .map(task -> objectMapper.convertValue(task.path("personalisation"),
                new TypeReference<Map<String, Object>>() { }))
            .findFirst()
            .orElseThrow(() -> new AssertionError("No email queued to " + emailAddress));
    }

    private JsonNode readJson(byte[] data) {
        try {
            return objectMapper.readTree(data);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private void givePartiesEmail() {
        cases.update(caseReference, pcsCase -> {
            partyOf(pcsCase, IssuedCases.CLAIMANT).setEmailAddress("claimant@example.com");
            PartyEntity defendant = partyOf(pcsCase, "Jane");
            defendant.setEmailAddress("jane@example.com");
            defendant.setContactPreferences(ContactPreferencesEntity.builder()
                .contactByEmail(VerticalYesNo.YES).build());
        });
    }

    /** Who has been sent the order issued email on the case. */
    private List<String> orderEmails() {
        return jdbcTemplate.queryForList("SELECT recipient FROM case_notification WHERE case_id = ? "
            + "AND claim_type = 'ORDER'", String.class, caseId());
    }

    private void record(ResolvedRecipient recipient, java.util.function.Supplier<SentLetter> send) {
        packSendRecorder.sendAndRecord(recipient.pcsCase(), recipient.recipient(), recipient.letterType(),
            recipient.documents(), send);
    }

    /** A judge's order sent for review and issued by court staff, served as they chose; gives the order's id. */
    private UUID issue(boolean serveAllParties, List<UUID> partiesToServe) {
        var judge = events.registerActor("Sarah", "Hughes", "caseworker-pcs", "judiciary");
        var caseworker = events.registerActor("Tom", "Baker", "caseworker-pcs");
        events.external(caseReference, MAKE_ORDER).as(judge).submitExpectingSuccess(new MakeOrderRequest(
            SUBMIT_FOR_REVIEW, new OrderChange(null, 0, OrderType.FREE_FORM, Map.of(), WORDING), null));
        UUID orderId = jdbcTemplate.queryForObject("SELECT id FROM orders WHERE case_id = ?", UUID.class, caseId());
        var asCaseworker = events.external(caseReference, CONFIRM_ORDER_REVIEW).as(caseworker)
            .withClientContext(Map.of("orderId", orderId.toString()));
        var order = asCaseworker.start().order();
        asCaseworker.submitExpectingSuccess(new ConfirmOrderReviewRequest(ISSUE, order.id(), order.version(), null,
            null, new Issue(new IssuedOrder(order.orderType(), order.formData(), WORDING, "the order"), List.of(),
                COUNTY_COURT, serveAllParties, partiesToServe, true, ClaimOutcome.of(ClaimOutcome.Kind.OTHER))));
        return orderId;
    }

    /** Runs the job the issue scheduled, which adds the order's document to the case. */
    private void attachDocument() {
        when(docAssemblyService.generateDocument(any(), anyString(), any(), anyString()))
            .thenReturn(events.documents().store("Order.pdf").getUrl());
        Awaitility.await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(500))
            .until(() -> !schedulerClient.getScheduledExecutionsForTask(
                ORDER_DOCUMENT_TASK_DESCRIPTOR.getTaskName()).isEmpty());
        byte[] data = schedulerClient.getScheduledExecutionsForTask(ORDER_DOCUMENT_TASK_DESCRIPTOR.getTaskName())
            .getFirst().getRawData();
        orderDocumentService.generateAndAttach(new JacksonSerializer().deserialize(OrderDocumentTaskData.class, data));
    }

    private UUID caseId() {
        return jdbcTemplate.queryForObject("SELECT id FROM pcs_case WHERE case_reference = ?", UUID.class,
            caseReference);
    }

    private UUID orderDocumentId(UUID orderId) {
        return jdbcTemplate.queryForObject("SELECT document_id FROM orders WHERE id = ?", UUID.class, orderId);
    }

    private UUID partyId(String name) {
        UUID[] id = new UUID[1];
        cases.update(caseReference, pcsCase -> id[0] = partyOf(pcsCase, name).getId());
        return id[0];
    }

    private static PartyEntity partyOf(PcsCaseEntity pcsCase, String name) {
        return pcsCase.getParties().stream()
            .filter(party -> name.equals(party.getOrgName()) || name.equals(party.getFirstName()))
            .findFirst().orElseThrow();
    }
}
