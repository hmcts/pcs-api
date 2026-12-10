package uk.gov.hmcts.reform.pcs.notify.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseFlagService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class EnforcementNotificationService {

    private final NotificationService notificationService;
    private final PartyService partyService;
    private final CaseFlagService caseFlagService;

    public void sendApplicationSubmittedEmail(EnforcementOrderEntity enforcementOrderEntity) {

        SelectEnforcementType enforcementType = SelectEnforcementType.valueOf(
            enforcementOrderEntity.getEnforcementOrder()
                .getChooseEnforcementType()
                .getValueCode());

        EmailTemplate template = submittedEmailTemplate(enforcementType);
        if (template == null) {
            log.info("No submitted email for enforcement type {} on enforcement app {}",
                     enforcementType, enforcementOrderEntity.getId());
            return;
        }

        PcsCaseEntity pcsCase = enforcementOrderEntity.getPcsCase();
        PartyEntity claimant = partyService.getPrimaryClaimantPartyEntity(pcsCase);
        LanguageUsed languageUsed = caseFlagService
            .shouldReceiveWelshCommunications(claimant, pcsCase) ? LanguageUsed.WELSH : LanguageUsed.ENGLISH;

        notificationService.sendEnforcementEmail(claimant, template, languageUsed);
    }

    private static EmailTemplate submittedEmailTemplate(SelectEnforcementType enforcementType) {
        return switch (enforcementType) {
            case WARRANT -> EmailTemplate.WARRANT_OF_POSSESSION_SUBMITTED;
            case WRIT -> EmailTemplate.WRIT_OF_POSSESSION_SUBMITTED;
            case WARRANT_OF_RESTITUTION, WRIT_OF_RESTITUTION -> null;
        };
    }
}
