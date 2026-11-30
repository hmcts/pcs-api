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

@SpringBootTest
@ActiveProfiles("integration")
@Transactional
@DisplayName("Sent email content")
class SentEmailContentIT extends AbstractPostgresContainerIT {

    private static final UUID NOTIFY_ID = UUID.fromString("7d2a1c7e-6f0b-4a53-9f0e-1b9f5a1e8a11");
    private static final String SUBJECT = "Notice of hearing for case 1234-5678-9012-3456";
    private static final String BODY = "Dear Sam Jones,\n\n# Your hearing\n\nYour hearing is on 3 December 2026.";

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private PcsCaseRepository pcsCaseRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("keeps the subject and body Notify sent, with its notification id")
    void keepsTheEmailNotifySent() {
        Integer id = queuedEmail().getId();

        notificationService.updateNotificationAfterSending(id, notifyAccepted(SUBJECT, BODY));
        entityManager.flush();
        entityManager.clear();

        CaseNotification saved = notificationRepository.findById(id).orElseThrow();
        assertThat(saved.getSubject()).isEqualTo(SUBJECT);
        assertThat(saved.getBody()).isEqualTo(BODY);
        assertThat(saved.getProviderNotificationId()).isEqualTo(NOTIFY_ID);
        assertThat(saved.getStatus()).isEqualTo(NotificationStatus.SUBMITTED);
        assertThat(saved.getSubmittedAt()).isNotNull();
    }

    @Test
    @DisplayName("an email not yet sent has no subject or body")
    void queuedEmailHasNoContent() {
        Integer id = queuedEmail().getId();
        entityManager.flush();
        entityManager.clear();

        CaseNotification saved = notificationRepository.findById(id).orElseThrow();
        assertThat(saved.getSubject()).isNull();
        assertThat(saved.getBody()).isNull();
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

    // Notify's response to a send, built from the JSON it returns.
    private static SendEmailResponse notifyAccepted(String subject, String body) {
        return new SendEmailResponse(new JSONObject()
            .put("id", NOTIFY_ID.toString())
            .put("content", new JSONObject().put("subject", subject).put("body", body))
            .put("template", new JSONObject()
                .put("id", UUID.randomUUID().toString())
                .put("version", 3)
                .put("uri", "https://notify.example/template"))
            .toString());
    }
}
