package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;

import java.util.List;
import java.util.Optional;

public interface HearingRepository extends JpaRepository<HearingEntity, Integer> {

    Optional<HearingEntity> findByHmcHearingId(String hmcHearingId);

    @Query(value = """
        SELECT key AS code, value_en AS label
        FROM public.case_management_cancellation_reason
        WHERE active::text IN ('YES', 'Y')
        ORDER BY value_en, key
        """, nativeQuery = true)
    List<CancellationReason> findActiveCancellationReasons();

    @Query(value = "SELECT value_en FROM public.hearing_type WHERE key = :key", nativeQuery = true)
    Optional<String> findHearingTypeLabel(@Param("key") String key);

    @Query(value = "SELECT value_en FROM public.hearing_channel WHERE key = :key", nativeQuery = true)
    Optional<String> findHearingChannelLabel(@Param("key") String key);

    @Query(value = "SELECT value_cy FROM public.hearing_type WHERE key = :key", nativeQuery = true)
    Optional<String> findWelshHearingTypeLabel(@Param("key") String key);

    @Query(value = "SELECT value_cy FROM public.hearing_channel WHERE key = :key", nativeQuery = true)
    Optional<String> findWelshHearingChannelLabel(@Param("key") String key);

    // Every hearing on the case, including those requested through HMC, which PcsCaseEntity.getHearings() leaves out.
    @Query("SELECT MAX(h.noticeNumber) FROM HearingEntity h WHERE h.pcsCase = :pcsCase")
    Integer findLatestNoticeNumber(@Param("pcsCase") PcsCaseEntity pcsCase);

    @Query(value = """
        SELECT key AS code, value_en AS label
        FROM public.change_reasons
        WHERE active::text IN ('YES', 'Y')
        ORDER BY value_en, key
        """, nativeQuery = true)
    List<ChangeReason> findActiveChangeReasons();

    interface CancellationReason {
        String getCode();

        String getLabel();
    }

    interface ChangeReason {
        String getCode();

        String getLabel();
    }
}
