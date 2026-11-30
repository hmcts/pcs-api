package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.PackDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.AccessCodeActivityLogService;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("integration")
@DisplayName("Letters listed in post_notification")
class PostNotificationIT extends AbstractPostgresContainerIT {

    private static final String BACKFILL = "db/migration/V061__backfill_post_notification.sql";

    @Autowired
    private AccessCodeActivityLogService accessCodeActivityLogService;
    @Autowired
    private ClaimActivityLogRepository claimActivityLogRepository;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("a posted pack is listed once, with its case, recipient, type and Send Letter id")
    void listsAPostedPackOnce() {
        PartyEntity recipient = saveCaseWithParty();
        UUID letterId = UUID.randomUUID();
        post(recipient, LetterType.DEFENCE_PACK, letterId);

        claimActivityLogRepository.listPostedPacks();
        claimActivityLogRepository.listPostedPacks();

        Map<String, Object> packSent = jdbcTemplate.queryForMap(
            "SELECT * FROM claim_activity_log WHERE party_id = ?", recipient.getId());
        assertThat(listed(recipient)).singleElement().satisfies(letter -> {
            assertThat(letter.get("activity_log_id")).isEqualTo(packSent.get("id"));
            assertThat(letter.get("case_id")).isEqualTo(recipient.getPcsCase().getId());
            assertThat(letter.get("letter_type")).isEqualTo("DEFENCE_PACK");
            assertThat(letter.get("send_letter_id")).isEqualTo(letterId);
            assertThat(letter.get("sent_at")).isEqualTo(packSent.get("created_at"));
        });
    }

    @Test
    @DisplayName("recipients Send Letter answered with the same letter are each listed")
    void listsEachRecipientOfASharedLetter() {
        PartyEntity first = saveCaseWithParty();
        PartyEntity second = saveParty(first.getPcsCase());
        UUID letterId = UUID.randomUUID();
        post(first, LetterType.DEFENDANT_CLAIM_PACK, letterId);
        post(second, LetterType.DEFENDANT_CLAIM_PACK, letterId);

        claimActivityLogRepository.listPostedPacks();

        assertThat(listed(first)).hasSize(1);
        assertThat(listed(second)).hasSize(1);
    }

    @Test
    @DisplayName("a failed send, and a row that cannot be read, are left out without stopping the rest")
    void leavesOutWhatWasNotPostedOrCannotBeRead() {
        PartyEntity recipient = saveCaseWithParty();
        accessCodeActivityLogService.recordPackFailed(recipient.getPcsCase(), recipient,
            PackDetails.failed(LetterType.DEFENCE_PACK, List.of(), new IllegalStateException("Send Letter is down")));
        packSentWith(recipient, null);
        packSentWith(recipient, "{\"packType\": \"DEFENCE_PACK\", \"letterId\": \"not-a-uuid\"}");
        packSentWith(recipient, "{\"letterId\": \"%s\"}".formatted(UUID.randomUUID()));
        packSentWith(recipient, "[\"not\", \"an\", \"object\"]");
        UUID letterId = UUID.randomUUID();
        post(recipient, LetterType.GEN_APP_PACK, letterId);

        claimActivityLogRepository.listPostedPacks();

        assertThat(listed(recipient)).extracting(letter -> letter.get("send_letter_id")).containsExactly(letterId);
    }

    @Test
    @DisplayName("the backfill migration lists earlier packs the same way, and can be run again")
    void backfillListsEarlierPacks() {
        PartyEntity recipient = saveCaseWithParty();
        UUID letterId = UUID.randomUUID();
        post(recipient, LetterType.CLAIMANT_CLAIM_PACK, letterId);
        packSentWith(recipient, "{\"packType\": \"DEFENCE_PACK\", \"letterId\": \"not-a-uuid\"}");

        runBackfill();
        runBackfill();

        assertThat(listed(recipient)).extracting(letter -> letter.get("send_letter_id")).containsExactly(letterId);
    }

    private void post(PartyEntity recipient, LetterType letterType, UUID letterId) {
        accessCodeActivityLogService.recordPackSent(recipient.getPcsCase(), recipient,
            PackDetails.sent(letterType, List.of(), letterId));
    }

    private void packSentWith(PartyEntity recipient, String details) {
        jdbcTemplate.update("""
            INSERT INTO claim_activity_log (case_id, party_id, activity_type, status, details)
            VALUES (?, ?, 'PACK_SENT', 'SUCCESS', ?::jsonb)""",
            recipient.getPcsCase().getId(), recipient.getId(), details);
    }

    // The migration is one DO block, so it is run whole rather than split on its semicolons.
    private void runBackfill() {
        try {
            jdbcTemplate.execute(new ClassPathResource(BACKFILL).getContentAsString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private List<Map<String, Object>> listed(PartyEntity recipient) {
        return jdbcTemplate.queryForList("SELECT * FROM post_notification WHERE party_id = ?", recipient.getId());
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
