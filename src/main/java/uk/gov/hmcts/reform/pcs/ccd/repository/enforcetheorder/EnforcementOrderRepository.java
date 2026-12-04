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
     * Applications awaiting submission that are due a draft reminder. Counted as the deletion job counts it
     * ({@link #updateStateForExpiredUnsubmittedDrafts}), from the oldest enforcement draft on the case: last saved
     * before {@code remindIfSavedBefore}, not yet old enough to have been discarded, and not reminded since.
     */
    @Query("""
        select application.id from EnforcementOrderEntity application
        where application.state = :awaitingState
          and (select min(draft.lastModifiedAt) from DraftCaseDataEntity draft
               where draft.caseReference = application.pcsCase.caseReference
                 and draft.eventId = :eventId) < :remindIfSavedBefore
          and (select min(draft.lastModifiedAt) from DraftCaseDataEntity draft
               where draft.caseReference = application.pcsCase.caseReference
                 and draft.eventId = :eventId) >= :deletedIfSavedBefore
          and (application.draftReminderSentAt is null
               or application.draftReminderSentAt < (select min(draft.lastModifiedAt) from DraftCaseDataEntity draft
                                                      where draft.caseReference = application.pcsCase.caseReference
                                                        and draft.eventId = :eventId))
        """)
    List<UUID> findIdsOfAwaitingApplicationsDueDraftReminder(
        @Param("awaitingState") EnforcementState awaitingState,
        @Param("eventId") EventId eventId,
        @Param("remindIfSavedBefore") Instant remindIfSavedBefore,
        @Param("deletedIfSavedBefore") Instant deletedIfSavedBefore
    );

    /**
     * Submitted applications not yet paid for that are due a draft reminder. Counted as the deletion job counts it
     * ({@link #updateStateForExpiredSubmittedDrafts}), from the application's own {@code lastModifiedAt}, which is
     * set when it is submitted.
     */
    @Query("""
        select application.id from EnforcementOrderEntity application
        where application.state = :pendingState
          and application.lastModifiedAt < :remindIfSavedBefore
          and application.lastModifiedAt >= :deletedIfSavedBefore
          and (application.draftReminderSentAt is null
               or application.draftReminderSentAt < application.lastModifiedAt)
        """)
    List<UUID> findIdsOfSubmittedApplicationsDueDraftReminder(
        @Param("pendingState") EnforcementState pendingState,
        @Param("remindIfSavedBefore") Instant remindIfSavedBefore,
        @Param("deletedIfSavedBefore") Instant deletedIfSavedBefore
    );

    /**
     * Records that the draft reminder was sent. A bulk update, so {@code lastModifiedAt} is not changed: for a
     * submitted application that would restart the deletion clock.
     */
    @Modifying
    @Query("update EnforcementOrderEntity e set e.draftReminderSentAt = :sentAt where e.id = :id")
    int markDraftReminderSent(@Param("id") UUID id, @Param("sentAt") Instant sentAt);
}
