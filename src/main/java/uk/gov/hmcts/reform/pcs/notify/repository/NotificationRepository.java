package uk.gov.hmcts.reform.pcs.notify.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import uk.gov.hmcts.reform.pcs.notify.entities.CaseNotification;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<CaseNotification, Integer> {
    /**
     * Find a case notification by its provider notification ID.
     *
     * @param providerNotificationId The provider notification ID to search for
     * @return An Optional containing the CaseNotification if found
     */
    Optional<CaseNotification> findByProviderNotificationId(UUID providerNotificationId);

    List<CaseNotification> findAllByPcsCase_Id(UUID caseId);

    void deleteByPcsCase_Id(UUID caseId);
}
