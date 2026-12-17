package uk.gov.hmcts.reform.pcs.hearings.notice;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.config.NotificationTemplateConfiguration;
import uk.gov.hmcts.reform.pcs.hearings.notice.NewHearingNoticeEmailTaskData.NoticeEmail;
import uk.gov.hmcts.reform.pcs.notify.model.EmailNotificationResponse;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationRecipient;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

/**
 * Emails each party their New Hearing Notice through Gov Notify, in English or Welsh as their notice is, with the
 * notice's own content.
 *
 * <p>All of a hearing's emails are queued in one transaction: either every recipient's email is queued, or none is
 * and the task retries, so a retry never emails anyone twice. Each queued email is recorded as a case notification,
 * which is the audit of what was sent, to whom and when.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NewHearingNoticeEmailService {

    private final PcsCaseRepository pcsCaseRepository;
    private final NewHearingNoticeRecipientResolver recipientResolver;
    private final NotificationService notificationService;
    private final NotificationTemplateConfiguration templateConfiguration;
    private final FeatureToggleService featureToggleService;

    @Transactional
    public void sendEmails(NewHearingNoticeEmailTaskData task) {
        if (!featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)) {
            log.info("HMC integration is off: no new hearing notice email for hearing {} on case {}",
                     task.getHmcHearingId(), task.getCaseReference());
            return;
        }
        if (!templateConfiguration.isConfigured(EmailTemplate.NEW_HEARING_NOTICE)
            || !templateConfiguration.isConfigured(EmailTemplate.NEW_HEARING_NOTICE_WELSH)) {
            log.warn("No new hearing notice email for hearing {} on case {}: its Gov Notify templates are not "
                         + "configured", task.getHmcHearingId(), task.getCaseReference());
            return;
        }

        PcsCaseEntity pcsCase = pcsCaseRepository.findByCaseReference(task.getCaseReference())
            .orElseThrow(() -> new IllegalStateException("No case found for reference " + task.getCaseReference()));
        for (NoticeEmail notice : notices(task)) {
            recipientResolver.resolve(pcsCase, notice.partyId())
                .ifPresent(recipient -> send(pcsCase, task, notice, recipient));
        }
    }

    private static List<NoticeEmail> notices(NewHearingNoticeEmailTaskData task) {
        return task.getNotices() == null ? List.of() : task.getNotices();
    }

    private void send(PcsCaseEntity pcsCase, NewHearingNoticeEmailTaskData task, NoticeEmail notice,
                      NewHearingNoticeRecipient recipient) {
        EmailTemplate template = notice.welsh() ? EmailTemplate.NEW_HEARING_NOTICE_WELSH
            : EmailTemplate.NEW_HEARING_NOTICE;
        // The recipient was chosen by the hearing notice rules, so no role is given for the usual email checks.
        EmailNotificationResponse response = notificationService.sendEmail(
            new NotificationRecipient(recipient.email(), recipient.party(), pcsCase, pcsCase.getMainClaim(), null),
            template, NotificationClaimType.HEARING, new NewHearingNoticePersonalisation(notice.personalisation()));
        log.info("New hearing notice email ({}) queued for party {} ({}) on case {} for hearing {} planned version {}: "
                     + "case notification {}", notice.welsh() ? "Welsh" : "English", recipient.party().getId(),
                 recipient.role(), task.getCaseReference(), task.getHmcHearingId(), task.getPlannedHearingVersion(),
                 response == null ? null : response.getNotificationId());
    }
}
