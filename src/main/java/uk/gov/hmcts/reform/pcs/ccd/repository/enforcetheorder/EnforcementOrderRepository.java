package uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EnforcementOrderRepository extends JpaRepository<EnforcementApplicationEntity, UUID> {

    Optional<EnforcementApplicationEntity> findFirstByPcsCaseCaseReferenceAndState(
        long caseReference,
        EnforcementState state
    );

    @Query("""
        SELECT application.id
        FROM EnforcementApplicationEntity application
        WHERE application.state = :state
          AND application.lastModifiedAt < :cutoff
        """)
    List<UUID> findIdsByStateAndLastModifiedAtBefore(
        @Param("state") EnforcementState state,
        @Param("cutoff") Instant cutoff
    );

    @Query("""
        SELECT application.draftCaseData.id
        FROM EnforcementApplicationEntity application
        WHERE application.id IN (:ids)
          AND application.draftCaseData IS NOT NULL
        """)
    List<Integer> findDraftCaseDataIdsByIdIn(@Param("ids") Collection<UUID> ids);

    /**
     * Discards applications whose own draft has not been updated since the cutoff. An application with no
     * draft (the journey was started but nothing was saved) is judged on its own last update instead.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE EnforcementApplicationEntity application
        SET application.state = :newState,
            application.lastModifiedAt = CURRENT_TIMESTAMP
        WHERE application.state = :currentState
          AND (
              EXISTS (
                  SELECT draft.id
                  FROM DraftCaseDataEntity draft
                  WHERE draft.id = application.draftCaseData.id
                    AND draft.lastModifiedAt < :cutoff
              )
              OR (application.draftCaseData IS NULL AND application.lastModifiedAt < :cutoff)
          )
        """)
    int updateStateForExpiredUnsubmittedDrafts(
            @Param("cutoff") Instant cutoff,
            @Param("currentState") EnforcementState currentState,
            @Param("newState") EnforcementState newState
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE EnforcementApplicationEntity application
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
        UPDATE EnforcementApplicationEntity application
        SET application.state = :newState,
            application.lastModifiedAt = CURRENT_TIMESTAMP
        WHERE application.id IN (:ids)
          AND application.state = :currentState
        """)
    int updateStateByIdInAndState(
        @Param("ids") Collection<UUID> ids,
        @Param("currentState") EnforcementState currentState,
        @Param("newState") EnforcementState newState
    );

    int deleteByState(@Param("state") EnforcementState state);

    Optional<EnforcementOrderEntity> findFirstByPcsCaseCaseReferenceAndState(long caseReference,
                                                                             EnforcementState state);

    /**
     * Finds applications that are due a draft reminder: last saved before {@code remindIfSavedBefore}, not yet
     * old enough to have been deleted, and not reminded since they were last saved.
     */
    @Query("""
        select e.id from EnforcementOrderEntity e
        where e.state in :states
          and e.lastModifiedAt < :remindIfSavedBefore
          and e.lastModifiedAt >= :deletedIfSavedBefore
          and (e.draftReminderSentAt is null or e.draftReminderSentAt < e.lastModifiedAt)
        """)
    List<UUID> findIdsDueDraftReminder(@Param("states") Collection<EnforcementState> states,
                                       @Param("remindIfSavedBefore") Instant remindIfSavedBefore,
                                       @Param("deletedIfSavedBefore") Instant deletedIfSavedBefore);

    /**
     * Records that the draft reminder was sent. A bulk update, so {@code lastModifiedAt} is not changed and the
     * deletion clock is not reset.
     */
    @Modifying
    @Query("update EnforcementOrderEntity e set e.draftReminderSentAt = :sentAt where e.id = :id")
    int markDraftReminderSent(@Param("id") UUID id, @Param("sentAt") Instant sentAt);
}
