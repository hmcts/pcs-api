package uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EnforcementOrderRepository extends JpaRepository<EnforcementOrderEntity, UUID> {

    Optional<EnforcementOrderEntity> findFirstByPcsCaseCaseReferenceAndState(
        long caseReference,
        EnforcementState state
    );

    @Query("""
        SELECT DISTINCT pcsCase.caseReference
        FROM EnforcementOrderEntity application
        JOIN application.pcsCase pcsCase
        WHERE application.state = :state
          AND application.lastModifiedAt < :cutoff
        """)
    List<Long> findCaseReferencesByStateAndLastModifiedAtBefore(
        @Param("state") EnforcementState state,
        @Param("cutoff") Instant cutoff
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE EnforcementOrderEntity application
        SET application.state = :newState,
            application.lastModifiedAt = CURRENT_TIMESTAMP
        WHERE application.state = :state
          AND EXISTS (
              SELECT draft.id
              FROM DraftCaseDataEntity draft
              WHERE draft.caseReference = application.pcsCase.caseReference
                AND draft.eventId = :eventId
                AND draft.lastModifiedAt < :cutoff
          )
        """)
    int updateStateForExpiredUnsubmittedDrafts(
            @Param("cutoff") Instant cutoff,
            @Param("state") EnforcementState state,
            @Param("newState") EnforcementState newState,
            @Param("eventId") EventId eventId
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE EnforcementOrderEntity application
        SET application.state = :newState,
            application.lastModifiedAt = CURRENT_TIMESTAMP
        WHERE application.lastModifiedAt < :cutoff
          AND application.state = :currentState
        """)
    int updateStateForExpiredSubmittedDrafts(
            @Param("cutoff") Instant cutoff,
            @Param("currentState") EnforcementState currentState,
            @Param("newState") EnforcementState newState
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE EnforcementOrderEntity application
        SET application.state = :newState,
            application.lastModifiedAt = CURRENT_TIMESTAMP
        WHERE application.pcsCase.caseReference IN (:caseReferences)
          AND application.state = :currentState
        """)
    int updateStateByCaseReferenceInAndState(
        @Param("caseReferences") Collection<Long> caseReferences,
        @Param("currentState") EnforcementState currentState,
        @Param("newState") EnforcementState newState
    );

    int deleteByState(@Param("state") EnforcementState state);
}
