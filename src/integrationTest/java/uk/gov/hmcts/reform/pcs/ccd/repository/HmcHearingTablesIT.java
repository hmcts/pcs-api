package uk.gov.hmcts.reform.pcs.ccd.repository;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingRequirementsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.PlannedHearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.PlannedHearingPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.PlannedHearingScheduleEntity;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@PcsCcdEventTest
@Transactional
class HmcHearingTablesIT extends AbstractPostgresContainerIT {

    private static final String HMC_HEARING_ID = "2000001234";
    private static final long CASE_REFERENCE = 1234567890123456L;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private HearingRepository hearingRepository;

    @Autowired
    private HearingRequirementsRepository hearingRequirementsRepository;

    @Autowired
    private PlannedHearingRepository plannedHearingRepository;

    @Autowired
    private PcsCaseRepository pcsCaseRepository;

    // These tests check the tables, not an event, so they write outside a CCD event. The hearing table's audit
    // trigger (V061) rejects that, so switch auditing off for each test's transaction, as IssuedCases does.
    @BeforeEach
    void disableAuditingForThisTransaction() {
        entityManager.createNativeQuery("SET LOCAL ccd.audit_disabled = 'true'").executeUpdate();
    }

    @Test
    void shouldSaveAHearingFromHmcWithoutTheFieldsOnlyPcsHearingsHave() {
        saveHmcHearing();

        entityManager.clear();

        HearingEntity reloaded = hearingRepository.findByHmcHearingId(HMC_HEARING_ID).orElseThrow();
        assertThat(reloaded.getHmcHearingStatus()).isEqualTo("AWAITING_LISTING");
        assertThat(reloaded.getHearingDate()).isNull();
        assertThat(reloaded.getNoticeWording()).isNull();
        assertThat(reloaded.getIssueNotice()).isNull();
    }

    @Test
    void shouldKeepEachRequestVersionWithItsChannels() {
        HearingEntity hearing = saveHmcHearing();
        hearingRequirementsRepository.save(requirements(hearing, 1, List.of("INTER")));
        hearingRequirementsRepository.save(requirements(hearing, 2, List.of("INTER", "VID")));
        entityManager.flush();

        entityManager.clear();

        HearingEntity reloadedHearing = hearingRepository.findByHmcHearingId(HMC_HEARING_ID).orElseThrow();
        HearingRequirementsEntity latest = hearingRequirementsRepository
            .findFirstByHearingOrderByVersionNumberDesc(reloadedHearing).orElseThrow();
        assertThat(latest.getVersionNumber()).isEqualTo(2);
        assertThat(latest.getHearingTypeKey()).isEqualTo("AAA3-AFP");
        assertThat(latest.getHearingChannelKeys()).containsExactlyInAnyOrder("INTER", "VID");
        assertThat(hearingRequirementsRepository.count()).isEqualTo(2);
    }

    @Test
    void shouldReplaceTheHearingDaysWhenTheListingChanges() {
        HearingEntity hearing = saveHmcHearing();
        PlannedHearingEntity plannedHearing = PlannedHearingEntity.builder()
            .hearing(hearing)
            .listingStatusKey("PROV")
            .build();
        plannedHearing.replaceSchedule(List.of(
            day(LocalDateTime.of(2026, 12, 1, 10, 0), 60),
            day(LocalDateTime.of(2026, 12, 2, 10, 0), 120)));
        plannedHearingRepository.saveAndFlush(plannedHearing);

        PlannedHearingEntity relisted = plannedHearingRepository.findByHearing(hearing).orElseThrow();
        relisted.setListingStatusKey("FIXED");
        relisted.replaceSchedule(List.of(day(LocalDateTime.of(2026, 12, 3, 14, 0), 90)));
        plannedHearingRepository.saveAndFlush(relisted);

        entityManager.clear();

        PlannedHearingEntity reloaded = plannedHearingRepository
            .findByHearing(hearingRepository.findByHmcHearingId(HMC_HEARING_ID).orElseThrow()).orElseThrow();
        assertThat(reloaded.getListingStatusKey()).isEqualTo("FIXED");
        assertThat(reloaded.getSchedule()).singleElement().satisfies(day -> {
            assertThat(day.getPlannedStartDatetime()).isEqualTo(LocalDateTime.of(2026, 12, 3, 14, 0));
            assertThat(day.getPlannedEndDatetime()).isEqualTo(LocalDateTime.of(2026, 12, 3, 15, 30));
            assertThat(day.getPlannedDurationMinutes()).isEqualTo(90);
            assertThat(day.getPlannedHearingVenueKey()).isEqualTo("231596");
        });
    }

    @Test
    void shouldKeepEachPartysAttendanceMethodForEachHearingDay() {
        HearingEntity hearing = saveHmcHearing();
        int claimant = saveHearingParty(hearing);
        int defendant = saveHearingParty(hearing);
        PlannedHearingScheduleEntity firstDay = day(LocalDateTime.of(2026, 12, 1, 10, 0), 60);
        firstDay.addParty(party(claimant, "INTER"));
        firstDay.addParty(party(defendant, "VIDCVP"));
        PlannedHearingEntity plannedHearing = PlannedHearingEntity.builder().hearing(hearing).build();
        plannedHearing.replaceSchedule(List.of(firstDay));
        plannedHearingRepository.saveAndFlush(plannedHearing);

        entityManager.clear();

        PlannedHearingEntity reloaded = plannedHearingRepository
            .findByHearing(hearingRepository.findByHmcHearingId(HMC_HEARING_ID).orElseThrow()).orElseThrow();
        assertThat(reloaded.getSchedule()).singleElement()
            .satisfies(day -> assertThat(day.getParties())
                .extracting(PlannedHearingPartyEntity::getHearingPartyId,
                            PlannedHearingPartyEntity::getPlannedSubchannelKey)
                .containsExactlyInAnyOrder(tuple(claimant, "INTER"), tuple(defendant, "VIDCVP")));
    }

    @Test
    void shouldLeaveHmcHearingsOutOfTheCasesHearings() {
        HearingEntity hmcHearing = saveHmcHearing();
        HearingEntity pcsHearing = hearingRepository.saveAndFlush(HearingEntity.builder()
            .pcsCase(hmcHearing.getPcsCase())
            .hearingDate(LocalDateTime.of(2026, 12, 1, 10, 0))
            .durationDays(0)
            .durationHours(1)
            .durationMinutes(0)
            .build());

        entityManager.clear();

        PcsCaseEntity reloadedCase = pcsCaseRepository.findByCaseReference(CASE_REFERENCE).orElseThrow();
        assertThat(reloadedCase.getHearings()).extracting(HearingEntity::getId).containsExactly(pcsHearing.getId());
        assertThat(hearingRepository.findByHmcHearingId(HMC_HEARING_ID)).isPresent();
    }

    private HearingEntity saveHmcHearing() {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder().caseReference(CASE_REFERENCE).build();
        entityManager.persist(pcsCase);
        HearingEntity hearing = HearingEntity.builder()
            .pcsCase(pcsCase)
            .hmcHearingId(HMC_HEARING_ID)
            .hmcHearingStatus("AWAITING_LISTING")
            .durationDays(0)
            .build();
        return hearingRepository.saveAndFlush(hearing);
    }

    private int saveHearingParty(HearingEntity hearing) {
        return ((Number) entityManager.createNativeQuery("""
                INSERT INTO hearing_party (case_hearing_id, party_relationship_type_key, custody_status_key,
                  sign_language_key, unavailable_type_key, interpreter_language_key)
                VALUES (:hearingId, '12', 'C', 'ase', 'All Day', 'ach')
                RETURNING id
                """)
            .setParameter("hearingId", hearing.getId())
            .getSingleResult()).intValue();
    }

    private static PlannedHearingPartyEntity party(int hearingPartyId, String subchannel) {
        return PlannedHearingPartyEntity.builder()
            .hearingPartyId(hearingPartyId)
            .plannedSubchannelKey(subchannel)
            .build();
    }

    private static HearingRequirementsEntity requirements(HearingEntity hearing, int version, List<String> channels) {
        return HearingRequirementsEntity.builder()
            .hearing(hearing)
            .versionNumber(version)
            .hearingTypeKey("AAA3-AFP")
            .hearingPriorityKey("Standard")
            .hearingChannelKeys(channels)
            .build();
    }

    private static PlannedHearingScheduleEntity day(LocalDateTime start, int minutes) {
        return PlannedHearingScheduleEntity.builder()
            .plannedStartDatetime(start)
            .plannedEndDatetime(start.plusMinutes(minutes))
            .plannedDurationMinutes(minutes)
            .plannedHearingVenueKey("231596")
            .build();
    }
}
