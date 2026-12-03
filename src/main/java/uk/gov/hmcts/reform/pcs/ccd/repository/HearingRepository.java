package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;

import java.time.LocalDateTime;
import java.util.List;

public interface HearingRepository extends JpaRepository<HearingEntity, Integer> {

    @Query(value = """
        SELECT key AS code, value_en AS label
        FROM public.case_management_cancellation_reason
        WHERE active = 'YES'
        ORDER BY value_en, key
        """, nativeQuery = true)
    List<CancellationReason> findActiveCancellationReasons();

    @Query(value = """
        SELECT key AS code, value_en AS label
        FROM public.change_reasons
        WHERE active = 'YES'
        ORDER BY value_en, key
        """, nativeQuery = true)
    List<ChangeReason> findActiveChangeReasons();

    /** Staff's edits to the case's hearings, newest first, as the Manage hearing events that made them say. */
    @Query(value = """
        SELECT e.created_date AS amended,
               concat_ws(' ', e.user_first_name, e.user_last_name) AS amender,
               e.summary AS reason,
               e.description AS changes
        FROM ccd.case_event e
        JOIN ccd.case_data d ON d.id = e.case_data_id
        WHERE d.reference = :caseReference
          AND e.event_id = 'manageHearing'
          AND e.description <> ''
        ORDER BY e.id DESC
        """, nativeQuery = true)
    List<Amendment> findAmendments(Long caseReference);

    interface Amendment {
        LocalDateTime getAmended();

        String getAmender();

        String getReason();

        String getChanges();
    }

    interface CancellationReason {
        String getCode();

        String getLabel();
    }

    interface ChangeReason {
        String getCode();

        String getLabel();
    }
}
