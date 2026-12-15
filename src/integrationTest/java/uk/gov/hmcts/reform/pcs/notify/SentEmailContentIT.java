package uk.gov.hmcts.reform.pcs.notify;

import jakarta.persistence.EntityManager;
import org.json.JSONObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.notify.entities.CaseNotification;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationStatus;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationType;
import uk.gov.hmcts.reform.pcs.notify.repository.NotificationRepository;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.service.notify.SendEmailResponse;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Tests share one database: a context running scheduled tasks would take other tests' tasks.
@SpringBootTest(properties = {"db-scheduler.executor-enabled=false", "testing-support.enabled=false"})
@ActiveProfiles("integration")
@Transactional
@DisplayName("Sent email content")
class SentEmailContentIT extends AbstractPostgresContainerIT {

    private static final String SUBJECT = "Notice of hearing for case 1234-5678-9012-3456";
    // Longer than 255 characters, as real emails are.
    private static final String BODY =
        "Dear Sam Jones,\n\n# Your hearing\n\n" + "Your hearing is on 3 December 2026. ".repeat(10);

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private PcsCaseRepository pcsCaseRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("keeps the subject and body Notify sent")
    void keepsTheEmailNotifySent() {
        Integer id = queuedEmail().getId();

        notificationService.updateNotificationAfterSending(id, notifyAccepted());
        entityManager.flush();
        entityManager.clear();

        CaseNotification saved = notificationRepository.findById(id).orElseThrow();
        assertThat(saved.getSubject()).isEqualTo(SUBJECT);
        assertThat(saved.getBody()).isEqualTo(BODY);
    }

    private CaseNotification queuedEmail() {
        PcsCaseEntity pcsCase = pcsCaseRepository.save(
            PcsCaseEntity.builder().caseReference(1234567890123456L).build());
        CaseNotification notification = new CaseNotification();
        notification.setPcsCase(pcsCase);
        notification.setStatus(NotificationStatus.SCHEDULED);
        notification.setType(NotificationType.EMAIL);
        notification.setClaimType(NotificationClaimType.HEARING);
        notification.setRecipient("sam.jones@example.com");
        return notificationRepository.save(notification);
    }

    private static SendEmailResponse notifyAccepted() {
        return new SendEmailResponse(new JSONObject()
            .put("id", UUID.randomUUID().toString())
            .put("content", new JSONObject().put("subject", SUBJECT).put("body", BODY))
            .put("template", new JSONObject()
                .put("id", UUID.randomUUID().toString())
                .put("version", 3)
                .put("uri", "https://notify.example/template"))
            .toString());
    }
}
