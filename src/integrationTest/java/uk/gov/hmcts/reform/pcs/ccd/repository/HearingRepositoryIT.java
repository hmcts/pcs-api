package uk.gov.hmcts.reform.pcs.ccd.repository;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingNoticeWording;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@PcsCcdEventTest
@Transactional
@DisplayName("Hearing lookups for the new hearing notice")
class HearingRepositoryIT extends AbstractPostgresContainerIT {

    @Autowired
    private HearingRepository hearingRepository;

    @Autowired
    private PcsCaseRepository pcsCaseRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("finds the English label for a hearing type key, and nothing for an unknown key")
    void findsHearingTypeLabel() {
        assertThat(hearingRepository.findHearingTypeLabel("AAA3-FPH")).contains("First Possession Hearing");
        assertThat(hearingRepository.findHearingTypeLabel("NOT-A-TYPE")).isEmpty();
    }

    @Test
    @DisplayName("finds the English label for a hearing channel key, and nothing for an unknown key")
    void findsHearingChannelLabel() {
        assertThat(hearingRepository.findHearingChannelLabel("INTER")).contains("In Person");
        assertThat(hearingRepository.findHearingChannelLabel("NOT-A-CHANNEL")).isEmpty();
    }

    @Test
    @DisplayName("finds the case's latest notice number across hearings added in PCS and requested through HMC")
    void findsLatestNoticeNumberAcrossPcsAndHmcHearings() {
        PcsCaseEntity thisCase = pcsCaseRepository.save(PcsCaseEntity.builder()
                                                            .caseReference(1234567890123456L).build());
        final PcsCaseEntity otherCase = pcsCaseRepository.save(PcsCaseEntity.builder()
                                                             .caseReference(6543210987654321L).build());
        // Fixture inserts run outside a CCD event, which the hearing table's auditing otherwise refuses.
        jdbcTemplate.execute("SET LOCAL ccd.audit_disabled = 'true'");
        entityManager.persist(hearing(thisCase, null, 2));
        entityManager.persist(hearing(thisCase, "2000000123", 5));
        entityManager.persist(hearing(thisCase, "2000000124", null));
        entityManager.persist(hearing(otherCase, "2000000125", 9));
        entityManager.flush();
        entityManager.clear();

        assertThat(hearingRepository.findLatestNoticeNumber(thisCase)).isEqualTo(5);
    }

    @Test
    @DisplayName("finds no notice number for a case with no notice yet")
    void findsNoNoticeNumberForCaseWithoutNotices() {
        PcsCaseEntity pcsCase = pcsCaseRepository.save(PcsCaseEntity.builder()
                                                           .caseReference(1111222233334444L).build());

        assertThat(hearingRepository.findLatestNoticeNumber(pcsCase)).isNull();
    }

    private static HearingEntity hearing(PcsCaseEntity pcsCase, String hmcHearingId, Integer noticeNumber) {
        return HearingEntity.builder()
            .pcsCase(pcsCase)
            .hmcHearingId(hmcHearingId)
            // A hearing added in PCS, with no HMC id, must have the fields managing hearings asks for
            .type(HearingType.POSSESSION)
            .noticeWording(HearingNoticeWording.TPL)
            .hearingDate(LocalDateTime.of(2026, 3, 2, 10, 0))
            .durationDays(0)
            .durationHours(1)
            .durationMinutes(0)
            .issueNotice(VerticalYesNo.YES)
            .noticeNumber(noticeNumber)
            .build();
    }
}
