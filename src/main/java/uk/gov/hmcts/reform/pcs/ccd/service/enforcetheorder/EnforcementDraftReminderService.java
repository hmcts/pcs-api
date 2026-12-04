package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.entity.BaseCaseFlag;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.repository.DraftCaseDataRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseFlagService;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationPersonalisationFactory;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.AWAITING_SUBMISSION_TO_HMCTS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.PENDING_CASE_ISSUED;
import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

/**
 * Emails whoever last saved a draft enforcement application when it is due to be deleted soon (HDPI-2544).
 *
 * <p>An application counts as a draft until it is submitted and paid for, so both
 * {@link EnforcementState#AWAITING_SUBMISSION_TO_HMCTS} and {@link EnforcementState#PENDING_CASE_ISSUED} are
 * reminded. Applications in breathing space have moved to another state and are not reminded.
 *
 * <p>The time to deletion is counted the same way as {@link DraftEnforcementDeletionService} counts it (HDPI-9684):
 * <ul>
 *   <li>awaiting submission: from the oldest {@code enforceTheOrder} draft's {@code last_modified_at} on the case,
 *       as the deletion job discards the application once any of its drafts is past the cut-off;</li>
 *   <li>pending case issued: from {@code enf_application.last_modified_at}, set on submission (the draft is gone).</li>
 * </ul>
 * Saving the draft again restarts that time, so a new reminder is due after each save.
 */
@Slf4j
@Service
public class EnforcementDraftReminderService {

    private static final String WELSH_LANGUAGE_TAG = "cy";

    private final EnforcementOrderRepository enforcementOrderRepository;
    private final DraftCaseDataRepository draftCaseDataRepository;
    private final DraftCaseDataService draftCaseDataService;
    private final PartyService partyService;
    private final CaseFlagService caseFlagService;
    private final NotificationService notificationService;
    private final NotificationPersonalisationFactory personalisationFactory;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public EnforcementDraftReminderService(EnforcementOrderRepository enforcementOrderRepository,
                                           DraftCaseDataRepository draftCaseDataRepository,
                                           DraftCaseDataService draftCaseDataService,
                                           PartyService partyService,
                                           CaseFlagService caseFlagService,
                                           NotificationService notificationService,
                                           NotificationPersonalisationFactory personalisationFactory,
                                           TransactionTemplate transactionTemplate,
                                           @Qualifier("utcClock") Clock clock) {
        this.enforcementOrderRepository = enforcementOrderRepository;
        this.draftCaseDataRepository = draftCaseDataRepository;
        this.draftCaseDataService = draftCaseDataService;
        this.partyService = partyService;
        this.caseFlagService = caseFlagService;
        this.notificationService = notificationService;
        this.personalisationFactory = personalisationFactory;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    /**
     * Sends a reminder for every draft enforcement application that will be deleted within
     * {@code remindDaysBeforeDeletion} days and has not already been reminded since it was last saved.
     * A failure for one application is logged and does not stop the others; it is retried on the next run.
     *
     * @param discardAfterDays how long after its last save a draft is deleted
     * @param remindDaysBeforeDeletion how many days before deletion the reminder is sent
     * @return the number of reminders sent
     */
    public int sendDraftRemindersBatch(int discardAfterDays, int remindDaysBeforeDeletion) {
        Instant now = clock.instant();
        Instant remindIfSavedBefore = now.minus(Duration.ofDays((long) discardAfterDays - remindDaysBeforeDeletion));
        Instant deletedIfSavedBefore = now.minus(Duration.ofDays(discardAfterDays));

        List<UUID> dueIds = new ArrayList<>(enforcementOrderRepository.findIdsOfAwaitingApplicationsDueDraftReminder(
            AWAITING_SUBMISSION_TO_HMCTS, EventId.enforceTheOrder, remindIfSavedBefore, deletedIfSavedBefore));
        dueIds.addAll(enforcementOrderRepository.findIdsOfSubmittedApplicationsDueDraftReminder(
            PENDING_CASE_ISSUED, remindIfSavedBefore, deletedIfSavedBefore));
        log.info("Enforcement draft reminders: {} application(s) due", dueIds.size());

        int sent = 0;
        for (UUID id : dueIds) {
            try {
                Boolean wasSent = transactionTemplate.execute(status -> sendReminder(id, discardAfterDays, now));
                if (Boolean.TRUE.equals(wasSent)) {
                    sent++;
                }
            } catch (RuntimeException e) {
                log.error("Failed to send enforcement draft reminder for application {}", id, e);
            }
        }

        log.info("Enforcement draft reminders: sent {} of {}", sent, dueIds.size());
        return sent;
    }

    private boolean sendReminder(UUID id, int discardAfterDays, Instant now) {
        Optional<EnforcementOrderEntity> found = enforcementOrderRepository.findById(id);
        if (found.isEmpty()) {
            return false;
        }
        EnforcementOrderEntity enfApplication = found.get();

        Optional<SelectEnforcementType> enforcementType = findEnforcementType(enfApplication);
        if (enforcementType.isEmpty()) {
            log.warn("Skipping enforcement draft reminder for application {}: enforcement type not found", id);
            return false;
        }

        Optional<Instant> lastSaved = findLastSaved(enfApplication);
        if (lastSaved.isEmpty()) {
            log.warn("Skipping enforcement draft reminder for application {}: no saved draft", id);
            return false;
        }

        boolean welsh = isWelsh(enfApplication.getPcsCase());
        EmailTemplate template = selectTemplate(enforcementType.get(), welsh);
        LocalDate deletionDate = LocalDate.ofInstant(
            lastSaved.get().plus(Duration.ofDays(discardAfterDays)), UK_ZONE_ID);
        Locale locale = welsh ? Locale.forLanguageTag(WELSH_LANGUAGE_TAG) : Locale.UK;

        if (notificationService.sendEnforcementDraftReminderEmailNotification(
            enfApplication,
            template,
            personalisationFactory.enforcementDraftReminder(enfApplication, deletionDate, locale)
        ) == null) {
            return false;
        }

        enforcementOrderRepository.markDraftReminderSent(id, now);
        return true;
    }

    /**
     * When the deletion clock started: the oldest draft save while awaiting submission, otherwise the application's
     * own last change (its submission).
     */
    private Optional<Instant> findLastSaved(EnforcementOrderEntity enfApplication) {
        if (enfApplication.getState() == AWAITING_SUBMISSION_TO_HMCTS) {
            return draftCaseDataRepository.findEarliestLastModifiedAt(
                enfApplication.getPcsCase().getCaseReference(), EventId.enforceTheOrder);
        }
        return Optional.ofNullable(enfApplication.getLastModifiedAt());
    }

    /**
     * The enforcement type chosen for the application. A submitted application holds it in the application itself;
     * before that it is only in the saved draft.
     */
    private Optional<SelectEnforcementType> findEnforcementType(EnforcementOrderEntity enfApplication) {
        Optional<SelectEnforcementType> submittedType = toEnforcementType(enfApplication.getEnforcementOrder());
        if (submittedType.isPresent()) {
            return submittedType;
        }

        return draftCaseDataRepository
            .findFirstByCaseReferenceAndEventIdOrderByLastModifiedAtDesc(
                enfApplication.getPcsCase().getCaseReference(), EventId.enforceTheOrder)
            .map(draft -> draftCaseDataService.parseCaseDataJson(draft.getCaseData()))
            .map(PCSCase::getEnforcementOrder)
            .flatMap(EnforcementDraftReminderService::toEnforcementType);
    }

    private static Optional<SelectEnforcementType> toEnforcementType(EnforcementOrder enforcementOrder) {
        return Optional.ofNullable(enforcementOrder)
            .map(EnforcementOrder::getChooseEnforcementType)
            .map(DynamicStringList::getValueCode)
            .flatMap(EnforcementDraftReminderService::parseEnforcementType);
    }

    private static Optional<SelectEnforcementType> parseEnforcementType(String code) {
        try {
            return Optional.of(SelectEnforcementType.valueOf(code));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /**
     * Welsh if the case, or the claimant party, has the Welsh communications preference flag (PF0026).
     */
    private boolean isWelsh(PcsCaseEntity pcsCase) {
        if (hasWelshFlag(pcsCase.getCaseFlags())) {
            return true;
        }

        PartyEntity claimant = pcsCase.getClaims() == null || pcsCase.getClaims().isEmpty()
            ? null
            : partyService.getPrimaryClaimantPartyEntity(pcsCase);
        return claimant != null && hasWelshFlag(claimant.getDefendantFlags());
    }

    private boolean hasWelshFlag(Collection<? extends BaseCaseFlag> flags) {
        return flags != null && flags.stream().anyMatch(caseFlagService::isWelshCommunicationsPreference);
    }

    static EmailTemplate selectTemplate(SelectEnforcementType enforcementType, boolean welsh) {
        boolean warrant = enforcementType == SelectEnforcementType.WARRANT
            || enforcementType == SelectEnforcementType.WARRANT_OF_RESTITUTION;
        if (warrant) {
            return welsh ? EmailTemplate.ENFORCEMENT_DRAFT_REMINDER_WARRANT_WELSH
                : EmailTemplate.ENFORCEMENT_DRAFT_REMINDER_WARRANT;
        }
        return welsh ? EmailTemplate.ENFORCEMENT_DRAFT_REMINDER_WRIT_WELSH
            : EmailTemplate.ENFORCEMENT_DRAFT_REMINDER_WRIT;
    }
}
