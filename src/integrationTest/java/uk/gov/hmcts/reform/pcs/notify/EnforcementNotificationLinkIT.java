package uk.gov.hmcts.reform.pcs.notify;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.notify.entities.CaseNotification;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationStatus;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationType;
import uk.gov.hmcts.reform.pcs.notify.repository.NotificationRepository;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("integration")
@Transactional
@DisplayName("Notifications about an enforcement application")
class EnforcementNotificationLinkIT extends AbstractPostgresContainerIT {

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private PcsCaseRepository pcsCaseRepository;

    @Autowired
    private EnforcementOrderRepository enforcementOrderRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("keeps the template and the enforcement application the email is about")
    void keepsTemplateAndEnforcementApplication() {
        EnforcementApplicationEntity enfApplication = draftEnforcementApplication();
        Integer id = notificationAbout(enfApplication).getId();
        entityManager.flush();
        entityManager.clear();

        CaseNotification saved = notificationRepository.findById(id).orElseThrow();
        assertThat(saved.getTemplate())
            .isEqualTo(EmailTemplate.ENFORCEMENT_DRAFT_REMINDER_WARRANT.getTemplateKey());
        assertThat(saved.getEnfApplication().getId()).isEqualTo(enfApplication.getId());
    }

    @Test
    @DisplayName("keeps the notification when the enforcement application is deleted")
    void keepsNotificationWhenEnforcementApplicationIsDeleted() {
        EnforcementApplicationEntity enfApplication = draftEnforcementApplication();
        final Integer id = notificationAbout(enfApplication).getId();
        entityManager.flush();

        entityManager.createNativeQuery("DELETE FROM enf_application WHERE id = :id")
            .setParameter("id", enfApplication.getId())
            .executeUpdate();
        entityManager.clear();

        CaseNotification saved = notificationRepository.findById(id).orElseThrow();
        assertThat(saved.getEnfApplication()).isNull();
    }

    private EnforcementApplicationEntity draftEnforcementApplication() {
        PcsCaseEntity pcsCase = pcsCaseRepository.save(
            PcsCaseEntity.builder().caseReference(1234567890123456L).build());
        return enforcementOrderRepository.save(EnforcementApplicationEntity.builder()
            .pcsCase(pcsCase)
            .enforcementOrder(EnforcementOrder.builder().build())
            .state(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS)
            .build());
    }

    private CaseNotification notificationAbout(EnforcementApplicationEntity enfApplication) {
        CaseNotification notification = new CaseNotification();
        notification.setPcsCase(enfApplication.getPcsCase());
        notification.setEnfApplication(enfApplication);
        notification.setTemplate(EmailTemplate.ENFORCEMENT_DRAFT_REMINDER_WARRANT.getTemplateKey());
        notification.setStatus(NotificationStatus.SCHEDULED);
        notification.setType(NotificationType.EMAIL);
        notification.setClaimType(NotificationClaimType.ENFORCEMENT);
        notification.setRecipient("sam.jones@example.com");
        return notificationRepository.save(notification);
    }
}
