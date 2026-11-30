package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("integration")
@DisplayName("Letters listed in post_notification")
class PostNotificationIT extends AbstractPostgresContainerIT {

    private static final String BACKFILL = "db/migration/V062__backfill_post_notification.sql";

    @Autowired
    private PackSendRecorder packSendRecorder;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("a posted pack is listed with its case, recipient, type and Send Letter id")
    void listsAPostedPack() {
        PartyEntity recipient = saveCaseWithParty();
        UUID letterId = UUID.randomUUID();

        post(recipient, LetterType.DEFENCE_PACK, letterId);

        Map<String, Object> packSent = activityRows(recipient, "PACK_SENT").getFirst();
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

        assertThat(listed(first)).hasSize(1);
        assertThat(listed(second)).hasSize(1);
    }

    @Test
    @DisplayName("a pack Send Letter did not accept is not listed")
    void doesNotListAFailedSend() {
        PartyEntity recipient = saveCaseWithParty();

        packSendRecorder.sendAndRecord(recipient.getPcsCase(), recipient, LetterType.DEFENCE_PACK, List.of(), () -> {
            throw new IllegalStateException("Send Letter is down");
        });

        assertThat(listed(recipient)).isEmpty();
        assertThat(activityRows(recipient, "PACK_FAILED")).hasSize(1);
    }

    @Test
    @DisplayName("a pack that cannot be listed still counts as sent, so it is not posted again")
    void listingFailureDoesNotMarkThePackFailed() {
        PartyEntity recipient = saveCaseWithParty();

        jdbcTemplate.execute("ALTER TABLE post_notification RENAME TO post_notification_away");
        try {
            post(recipient, LetterType.DEFENCE_PACK, UUID.randomUUID());
        } finally {
            jdbcTemplate.execute("ALTER TABLE post_notification_away RENAME TO post_notification");
        }

        assertThat(activityRows(recipient, "PACK_SENT")).hasSize(1);
        assertThat(activityRows(recipient, "PACK_FAILED")).isEmpty();
        assertThat(listed(recipient)).isEmpty();
    }

    @Test
    @DisplayName("the backfill lists earlier posted packs once, and skips rows it cannot read")
    void backfillListsEarlierPacks() {
        PartyEntity recipient = saveCaseWithParty();
        UUID letterId = UUID.randomUUID();
        final Integer earlier = packSentBeforeTheTable(recipient,
            "{\"packType\": \"CLAIMANT_CLAIM_PACK\", \"letterId\": \"%s\", \"documents\": []}".formatted(letterId));
        packSentBeforeTheTable(recipient, null);
        packSentBeforeTheTable(recipient, "{\"packType\": \"DEFENCE_PACK\", \"letterId\": \"not-a-uuid\"}");
        packSentBeforeTheTable(recipient, "{\"letterId\": \"%s\"}".formatted(UUID.randomUUID()));
        packSentBeforeTheTable(recipient, "[\"not\", \"an\", \"object\"]");
        packSendRecorder.sendAndRecord(recipient.getPcsCase(), recipient, LetterType.DEFENCE_PACK, List.of(), () -> {
            throw new IllegalStateException("Send Letter is down");
        });

        runBackfill();
        runBackfill();

        assertThat(listed(recipient)).singleElement().satisfies(letter -> {
            assertThat(letter.get("activity_log_id")).isEqualTo(earlier);
            assertThat(letter.get("letter_type")).isEqualTo("CLAIMANT_CLAIM_PACK");
            assertThat(letter.get("send_letter_id")).isEqualTo(letterId);
        });
    }

    @Test
    @DisplayName("the backfill leaves a pack already listed when it was posted as it is")
    void backfillSkipsPacksAlreadyListed() {
        PartyEntity recipient = saveCaseWithParty();
        post(recipient, LetterType.GEN_APP_PACK, UUID.randomUUID());
        List<Map<String, Object>> before = listed(recipient);

        runBackfill();

        assertThat(listed(recipient)).isEqualTo(before);
    }

    private void post(PartyEntity recipient, LetterType letterType, UUID letterId) {
        packSendRecorder.sendAndRecord(recipient.getPcsCase(), recipient, letterType, List.of(), () -> letterId);
    }

    private void runBackfill() {
        new ResourceDatabasePopulator(new ClassPathResource(BACKFILL)).execute(jdbcTemplate.getDataSource());
    }

    private Integer packSentBeforeTheTable(PartyEntity recipient, String details) {
        return jdbcTemplate.queryForObject("""
            INSERT INTO claim_activity_log (case_id, party_id, activity_type, status, details)
            VALUES (?, ?, 'PACK_SENT', 'SUCCESS', ?::jsonb) RETURNING id""",
            Integer.class, recipient.getPcsCase().getId(), recipient.getId(), details);
    }

    private List<Map<String, Object>> listed(PartyEntity recipient) {
        return jdbcTemplate.queryForList("SELECT * FROM post_notification WHERE party_id = ?", recipient.getId());
    }

    private List<Map<String, Object>> activityRows(PartyEntity recipient, String activityType) {
        return jdbcTemplate.queryForList(
            "SELECT * FROM claim_activity_log WHERE party_id = ? AND activity_type = ?",
            recipient.getId(), activityType);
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
