package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;

import java.util.List;
import java.util.Optional;

public interface HearingRepository extends JpaRepository<HearingEntity, Integer> {

    @Query(value = """
        SELECT key AS code, value_en AS label
        FROM public.case_management_cancellation_reason
        WHERE active::text IN ('YES', 'Y')
        ORDER BY value_en, key
        """, nativeQuery = true)
    List<CancellationReason> findActiveCancellationReasons();

    @Query(value = """
        SELECT value_en
        FROM public.case_management_cancellation_reason
        WHERE key = :key
        """, nativeQuery = true)
    Optional<String> findCancellationReasonLabel(@Param("key") String key);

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
