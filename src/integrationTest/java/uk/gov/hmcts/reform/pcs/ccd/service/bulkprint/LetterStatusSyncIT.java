package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.PackDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.LetterEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.LetterRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.AccessCodeActivityLogService;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

@PcsCcdEventTest
class LetterStatusSyncIT extends AbstractPostgresContainerIT {

    @RegisterExtension
    static WireMockExtension sendLetter = WireMockExtension.newInstance()
        .options(wireMockConfig().dynamicPort())
        .build();

    @DynamicPropertySource
    static void sendLetterUrl(DynamicPropertyRegistry registry) {
        registry.add("send-letter.url", sendLetter::baseUrl);
    }

    @Autowired
    private AccessCodeActivityLogService accessCodeActivityLogService;
    @Autowired
    private LetterStatusSyncService letterStatusSyncService;
    @Autowired
    private LetterRepository letterRepository;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private EntityManager entityManager;

    @Test
    void recordsTheLetterSendLetterAcceptedAgainstItsPackSentRow() {
        PartyEntity recipient = saveCaseWithParty();
        UUID letterId = UUID.randomUUID();

        accessCodeActivityLogService.recordPackSent(recipient.getPcsCase(), recipient,
            PackDetails.sent(LetterType.DEFENCE_PACK, List.of(), letterId),
            new SentLetter(letterId, "Jane Doe", List.of("1 High Street", "London", "W1 1AA")));

        LetterEntity letter = letterRepository.findBySendLetterId(letterId).orElseThrow();
        assertThat(letter.getStatus()).isEqualTo(LetterStatus.CREATED);
        assertThat(letter.getLetterType()).isEqualTo(LetterType.DEFENCE_PACK);
        assertThat(letter.getRecipientName()).isEqualTo("Jane Doe");
        assertThat(letter.getRecipientAddress()).containsExactly("1 High Street", "London", "W1 1AA");
        assertThat(attemptsAt(letterId)).containsExactly("PACK_SENT");
    }

    @Test
    void recordsFailedAttemptsAndTheSendThatFollowsAsOneLetter() {
        PartyEntity recipient = saveCaseWithParty();
        final UUID letterId = UUID.randomUUID();

        failToSend(recipient, LetterType.DEFENCE_PACK);
        failToSend(recipient, LetterType.DEFENCE_PACK);
        final Long unsentId = letterRepository.findUnsent(recipient.getPcsCase(), recipient, LetterType.DEFENCE_PACK)
            .orElseThrow().getId();
        assertThat(letterRepository.findById(unsentId).orElseThrow().getStatus()).isEqualTo(LetterStatus.SEND_FAILED);

        accessCodeActivityLogService.recordPackSent(recipient.getPcsCase(), recipient,
            PackDetails.sent(LetterType.DEFENCE_PACK, List.of(), letterId), sentLetter(letterId));

        LetterEntity letter = letterRepository.findBySendLetterId(letterId).orElseThrow();
        assertThat(letter.getId()).isEqualTo(unsentId);
        assertThat(letter.getStatus()).isEqualTo(LetterStatus.CREATED);
        assertThat(attemptsAt(letterId)).containsExactly("PACK_FAILED", "PACK_FAILED", "PACK_SENT");
        assertThat(letterRepository.findUnsent(recipient.getPcsCase(), recipient, LetterType.DEFENCE_PACK)).isEmpty();
    }

    @Test
    void startsANewLetterOnceTheLastOneWasAccepted() {
        PartyEntity recipient = saveCaseWithParty();
        UUID first = UUID.randomUUID();
        accessCodeActivityLogService.recordPackSent(recipient.getPcsCase(), recipient,
            PackDetails.sent(LetterType.DEFENCE_PACK, List.of(), first), sentLetter(first));

        failToSend(recipient, LetterType.DEFENCE_PACK);
        failToSend(recipient, LetterType.HEARING_NOTICE_PACK);

        assertThat(attemptsAt(first)).containsExactly("PACK_SENT");
        assertThat(letterRepository.findUnsent(recipient.getPcsCase(), recipient, LetterType.DEFENCE_PACK))
            .isPresent();
        assertThat(letterRepository.findUnsent(recipient.getPcsCase(), recipient, LetterType.HEARING_NOTICE_PACK))
            .isPresent();
    }

    @Test
    void foldsFailedAttemptsIntoTheLetterSendLetterAnswersWith() {
        PartyEntity recipient = saveCaseWithParty();
        UUID letterId = UUID.randomUUID();
        accessCodeActivityLogService.recordPackSent(recipient.getPcsCase(), recipient,
            PackDetails.sent(LetterType.DEFENCE_PACK, List.of(), letterId), sentLetter(letterId));
        failToSend(recipient, LetterType.DEFENCE_PACK);

        accessCodeActivityLogService.recordPackSent(recipient.getPcsCase(), recipient,
            PackDetails.sent(LetterType.DEFENCE_PACK, List.of(), letterId), sentLetter(letterId));

        assertThat(attemptsAt(letterId)).containsExactly("PACK_SENT", "PACK_FAILED", "PACK_SENT");
        assertThat(letterRepository.findUnsent(recipient.getPcsCase(), recipient, LetterType.DEFENCE_PACK)).isEmpty();
    }

    @Test
    void keepsOneLetterWhenSendLetterAnswersIdenticalSendsWithIt() {
        PartyEntity first = saveCaseWithParty();
        PartyEntity second = saveParty(first.getPcsCase());
        UUID letterId = UUID.randomUUID();
        final long letterCountBefore = letterRepository.count();

        accessCodeActivityLogService.recordPackSent(first.getPcsCase(), first,
            PackDetails.sent(LetterType.DEFENDANT_CLAIM_PACK, List.of(), letterId), sentLetter(letterId));
        accessCodeActivityLogService.recordPackSent(second.getPcsCase(), second,
            PackDetails.sent(LetterType.DEFENDANT_CLAIM_PACK, List.of(), letterId), sentLetter(letterId));

        assertThat(attemptsAt(letterId)).containsExactly("PACK_SENT", "PACK_SENT");
        assertThat(letterRepository.count()).isEqualTo(letterCountBefore + 1);
    }

    @Test
    void bringsLettersUpToDateWithSendLetter() {
        UUID printed = sendLetter(LetterStatus.UPLOADED);
        UUID aborted = sendLetter(LetterStatus.CREATED);
        UUID unavailable = sendLetter(LetterStatus.UPLOADED);
        stubStatus(printed, """
            {"id": "%s", "status": "Posted", "sent_to_print_at": "2026-11-20T18:00:00.000Z",
             "printed_at": "2026-11-21T09:30:00.000Z", "copies": 1}""".formatted(printed));
        stubStatus(aborted, """
            {"id": "%s", "status": "Aborted", "sent_to_print_at": null, "printed_at": null}""".formatted(aborted));
        sendLetter.stubFor(get(urlPathEqualTo("/letters/" + unavailable)).willReturn(aResponse().withStatus(503)));

        letterStatusSyncService.syncLetters();

        LetterEntity printedLetter = letterRepository.findBySendLetterId(printed).orElseThrow();
        assertThat(printedLetter.getStatus()).isEqualTo(LetterStatus.POSTED);
        assertThat(printedLetter.getSentToPrintAt()).isEqualTo(LocalDateTime.of(2026, 11, 20, 18, 0));
        assertThat(printedLetter.getPrintedAt()).isEqualTo(LocalDateTime.of(2026, 11, 21, 9, 30));
        assertThat(printedLetter.getLastCheckedAt()).isNotNull();

        assertThat(letterRepository.findBySendLetterId(aborted).orElseThrow().getStatus())
            .isEqualTo(LetterStatus.ABORTED);

        LetterEntity unavailableLetter = letterRepository.findBySendLetterId(unavailable).orElseThrow();
        assertThat(unavailableLetter.getStatus()).isEqualTo(LetterStatus.UPLOADED);
        assertThat(unavailableLetter.getLastCheckedAt()).isNotNull();
    }

    @Test
    void picksUpCorrectionsSendLetterStaffMakeToSettledLetters() {
        UUID noReport = sendLetter(LetterStatus.NO_REPORT_ABORTED);
        UUID posted = sendLetter(LetterStatus.POSTED);
        stubStatus(noReport, """
            {"id": "%s", "status": "Posted", "sent_to_print_at": "2026-11-20T18:00:00.000Z",
             "printed_at": "2026-11-27T10:00:00.000Z"}""".formatted(noReport));
        stubStatus(posted, """
            {"id": "%s", "status": "PostedLocally", "sent_to_print_at": "2026-11-20T18:00:00.000Z",
             "printed_at": null}""".formatted(posted));

        letterStatusSyncService.syncLetters();

        LetterEntity markedPosted = letterRepository.findBySendLetterId(noReport).orElseThrow();
        assertThat(markedPosted.getStatus()).isEqualTo(LetterStatus.POSTED);
        assertThat(markedPosted.getPrintedAt()).isEqualTo(LocalDateTime.of(2026, 11, 27, 10, 0));
        assertThat(letterRepository.findBySendLetterId(posted).orElseThrow().getStatus())
            .isEqualTo(LetterStatus.POSTED_LOCALLY);
    }

    @Test
    void fillsInTheRecipientOfALetterSentBeforePcsRecordedIt() {
        UUID backfilled = sendLetter(LetterStatus.POSTED_LOCALLY);
        jdbcTemplate.update("UPDATE letter SET recipient_name = NULL, recipient_address = NULL "
            + "WHERE send_letter_id = ?", backfilled);
        jdbcTemplate.update("UPDATE letter SET created_at = now() - interval '120 days' WHERE send_letter_id = ?",
            backfilled);
        stubStatus(backfilled, """
            {"id": "%s", "status": "PostedLocally", "sent_to_print_at": null, "printed_at": null,
             "additional_data": {"caseReference": "1234-5678-9012-3456",
                                 "recipients": ["Jane Doe", "1 High Street", "London", "W1 1AA"]}}"""
            .formatted(backfilled));

        letterStatusSyncService.syncLetters();

        sendLetter.verify(getRequestedFor(urlPathEqualTo("/letters/" + backfilled))
            .withQueryParam("include-additional-info", equalTo("true")));
        LetterEntity letter = letterRepository.findBySendLetterId(backfilled).orElseThrow();
        assertThat(letter.getRecipientName()).isEqualTo("Jane Doe");
        assertThat(letter.getRecipientAddress()).containsExactly("1 High Street", "London", "W1 1AA");
    }

    @Test
    void leavesPostedLocallyAndOldLettersAlone() {
        UUID posted = sendLetter(LetterStatus.POSTED_LOCALLY);
        UUID old = sendLetter(LetterStatus.UPLOADED);
        jdbcTemplate.update("UPDATE letter SET created_at = now() - interval '200 days' WHERE send_letter_id = ?",
            old);

        letterStatusSyncService.syncLetters();

        sendLetter.verify(0, getRequestedFor(urlPathEqualTo("/letters/" + posted)));
        sendLetter.verify(0, getRequestedFor(urlPathEqualTo("/letters/" + old)));
        assertThat(letterRepository.findBySendLetterId(old).orElseThrow().getLastCheckedAt()).isNull();
    }

    private UUID sendLetter(LetterStatus status) {
        PartyEntity recipient = saveCaseWithParty();
        UUID letterId = UUID.randomUUID();
        accessCodeActivityLogService.recordPackSent(recipient.getPcsCase(), recipient,
            PackDetails.sent(LetterType.DEFENCE_PACK, List.of(), letterId), sentLetter(letterId));
        jdbcTemplate.update("UPDATE letter SET status = ? WHERE send_letter_id = ?", status.name(), letterId);
        return letterId;
    }

    private static SentLetter sentLetter(UUID letterId) {
        return new SentLetter(letterId, "Recipient", List.of("1 High Street", "London"));
    }

    private void stubStatus(UUID letterId, String body) {
        sendLetter.stubFor(get(urlPathEqualTo("/letters/" + letterId)).willReturn(okJson(body)));
    }

    private void failToSend(PartyEntity recipient, LetterType letterType) {
        accessCodeActivityLogService.recordPackFailed(recipient.getPcsCase(), recipient,
            PackDetails.failed(letterType, List.of(), new IllegalStateException("Send Letter unavailable")));
    }

    private List<String> attemptsAt(UUID letterId) {
        return jdbcTemplate.queryForList(
            "SELECT activity_type FROM claim_activity_log JOIN letter ON letter.id = claim_activity_log.letter_id "
                + "WHERE letter.send_letter_id = ? ORDER BY claim_activity_log.id",
            String.class, letterId);
    }

    private PartyEntity saveCaseWithParty() {
        return transactionTemplate.execute(status -> {
            PcsCaseEntity pcsCase = PcsCaseEntity.builder()
                .caseReference(ThreadLocalRandom.current().nextLong(1_000_000_000_000_000L, 9_999_999_999_999_999L))
                .build();
            entityManager.persist(pcsCase);
            PartyEntity party = PartyEntity.builder().pcsCase(pcsCase).orgName("Recipient").build();
            entityManager.persist(party);
            return party;
        });
    }

    private PartyEntity saveParty(PcsCaseEntity pcsCase) {
        return transactionTemplate.execute(status -> {
            PartyEntity party = PartyEntity.builder()
                .pcsCase(entityManager.merge(pcsCase))
                .orgName("Recipient")
                .build();
            entityManager.persist(party);
            return party;
        });
    }
}
