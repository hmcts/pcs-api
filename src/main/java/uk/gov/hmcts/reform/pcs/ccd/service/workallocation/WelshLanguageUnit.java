package uk.gov.hmcts.reform.pcs.ccd.service.workallocation;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.camunda.CamundaService;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WelshTranslation;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantResponseStatus;
import uk.gov.hmcts.reform.pcs.ccd.entity.BaseCaseFlag;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseFlagService;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingNoticePersistenceService.noticeNumberOf;

/**
 * The Welsh Language Unit's part in what the court sends out. A case needs Welsh when it or any of its parties has an
 * active "Welsh communications" flag, or its claim or a submitted defence was completed in Welsh. An order or hearing
 * notice issued on such a case is held, seen only by court staff and judges and sent to nobody, and the unit gets one
 * task to translate it. When the unit uploads the Welsh version, both are released to the parties together. There
 * are no Welsh templates: the unit translates every document by hand.
 */
@Service
@AllArgsConstructor
public class WelshLanguageUnit {

    private final CaseFlagService caseFlagService;
    private final CamundaService camundaService;
    private final TaskDescriptionService taskDescriptionService;

    public boolean needsWelsh(PcsCaseEntity pcsCase) {
        return hasActiveWelshFlag(pcsCase.getCaseFlags())
            || partiesOnCase(pcsCase).map(PartyEntity::getDefendantFlags).anyMatch(this::hasActiveWelshFlag)
            || streamOf(pcsCase.getClaims()).map(ClaimEntity::getLanguageUsed).anyMatch(WelshLanguageUnit::isWelsh)
            || streamOf(pcsCase.getDefendantResponses())
                .filter(response -> response.getStatus() == DefendantResponseStatus.SUBMITTED)
                .anyMatch(response -> isWelsh(response.getLanguageUsed()));
    }

    /**
     * Whether an order or notice can go to the parties: once released with its Welsh version, or, never having been
     * held, while the case does not need Welsh. One the unit holds is never sent, even if the case stops needing Welsh.
     */
    public boolean isSendable(PcsCaseEntity pcsCase, DocumentEntity document) {
        return document.getWelshTranslation() == WelshTranslation.RELEASED
            || document.getWelshTranslation() == null && !needsWelsh(pcsCase);
    }

    /** The Welsh versions the unit uploaded of an order or notice, which go out with it. */
    public static List<DocumentEntity> welshVersions(PcsCaseEntity pcsCase, DocumentEntity original) {
        return streamOf(pcsCase.getDocuments())
            .filter(document -> document.getTranslationOf() != null
                && document.getTranslationOf().getId().equals(original.getId()))
            .toList();
    }

    /**
     * The orders and notices held for their Welsh versions that can still go out: every held order, and each held
     * notice that is still its hearing's notice.
     */
    public static List<DocumentEntity> awaitingTranslation(PcsCaseEntity pcsCase) {
        return streamOf(pcsCase.getDocuments())
            .filter(document -> document.getWelshTranslation() == WelshTranslation.AWAITING)
            .filter(document -> document.getHearing() == null || isCurrentNotice(document))
            .toList();
    }

    /**
     * Keeps the unit's task for a hearing's notice in step with the hearing: one task for each notice issued on a case
     * needing Welsh, and the task for a notice the hearing no longer issues (changed, no longer needing a notice, or
     * cancelled) cancelled, so one task is live for the notice that will go out.
     *
     * @param previousNoticeNumber the notice the hearing issued before the change; null for a new hearing
     */
    public void referHearingNotice(PcsCaseEntity pcsCase, HearingEntity hearing, Integer previousNoticeNumber,
                                   String action) {
        Integer currentNoticeNumber = issuesNotice(hearing) ? hearing.getNoticeNumber() : null;
        if (Objects.equals(previousNoticeNumber, currentNoticeNumber)) {
            return;
        }
        long caseReference = pcsCase.getCaseReference();
        if (previousNoticeNumber != null) {
            camundaService.cancelTaskInCategory(caseReference, TaskType.TRANSLATE_HEARING_NOTICE,
                noticeCategory(previousNoticeNumber));
        }
        if (currentNoticeNumber != null && needsWelsh(pcsCase)) {
            camundaService.createTaskInCategory(caseReference, TaskType.TRANSLATE_HEARING_NOTICE,
                taskDescriptionService.createTranslateHearingNoticeDescription(caseReference, action,
                    hearing.getHearingDate()),
                noticeCategory(currentNoticeNumber));
        }
    }

    /** A cancelled hearing's notice no longer goes out, so the unit need not translate it. */
    public void hearingCancelled(HearingEntity hearing) {
        if (hearing.getIssueNotice() == VerticalYesNo.YES && hearing.getNoticeNumber() != null) {
            camundaService.cancelTaskInCategory(hearing.getPcsCase().getCaseReference(),
                TaskType.TRANSLATE_HEARING_NOTICE, noticeCategory(hearing.getNoticeNumber()));
        }
    }

    /** The unit's task to translate an order issued on a case needing Welsh. */
    public void referOrder(long caseReference, OrderEntity order, String orderType) {
        camundaService.createTaskInCategory(caseReference, TaskType.TRANSLATE_ORDER,
            taskDescriptionService.createTranslateOrderDescription(caseReference, orderType),
            orderCategory(order.getId()));
    }

    /** Closes the unit's task for a released order, or for a notice once none of its copies is still held. */
    public void closeTaskFor(PcsCaseEntity pcsCase, DocumentEntity released, OrderEntity order) {
        long caseReference = pcsCase.getCaseReference();
        if (order != null) {
            camundaService.cancelTaskInCategory(caseReference, TaskType.TRANSLATE_ORDER, orderCategory(order.getId()));
            return;
        }
        OptionalInt noticeNumber = noticeNumberOf(released.getFileName());
        boolean copiesHeld = awaitingTranslation(pcsCase).stream()
            .anyMatch(document -> noticeNumberOf(document.getFileName()).equals(noticeNumber));
        if (noticeNumber.isPresent() && !copiesHeld) {
            camundaService.cancelTaskInCategory(caseReference, TaskType.TRANSLATE_HEARING_NOTICE,
                noticeCategory(noticeNumber.getAsInt()));
        }
    }

    static String noticeCategory(int noticeNumber) {
        return "welsh_notice_" + noticeNumber;
    }

    static String orderCategory(UUID orderId) {
        return "welsh_order_" + orderId;
    }

    private static boolean issuesNotice(HearingEntity hearing) {
        return hearing.getIssueNotice() == VerticalYesNo.YES && !Boolean.TRUE.equals(hearing.getCancelled())
            && hearing.getNoticeNumber() != null;
    }

    private static boolean isCurrentNotice(DocumentEntity notice) {
        HearingEntity hearing = notice.getHearing();
        OptionalInt noticeNumber = noticeNumberOf(notice.getFileName());
        return issuesNotice(hearing) && noticeNumber.isPresent()
            && hearing.getNoticeNumber() == noticeNumber.getAsInt();
    }

    private boolean hasActiveWelshFlag(Collection<? extends BaseCaseFlag> flags) {
        return streamOf(flags).anyMatch(caseFlagService::isWelshCommunicationsPreference);
    }

    private static Stream<PartyEntity> partiesOnCase(PcsCaseEntity pcsCase) {
        Stream<PartyEntity> claimParties = streamOf(pcsCase.getClaims())
            .map(ClaimEntity::getClaimParties)
            .flatMap(WelshLanguageUnit::streamOf)
            .map(ClaimPartyEntity::getParty);
        return Stream.concat(streamOf(pcsCase.getParties()), claimParties).filter(Objects::nonNull).distinct();
    }

    private static boolean isWelsh(LanguageUsed languageUsed) {
        return languageUsed == LanguageUsed.WELSH || languageUsed == LanguageUsed.ENGLISH_AND_WELSH;
    }

    private static <T> Stream<T> streamOf(Collection<T> values) {
        return values == null ? Stream.empty() : values.stream();
    }
}
