package uk.gov.hmcts.reform.pcs.notify.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseNameFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplateLanguage;
import uk.gov.hmcts.reform.pcs.notify.template.EnforcementEmailTemplate;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.enforcement.WarrantOutcomePersonalisation;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

@Slf4j
@Service
@RequiredArgsConstructor
public class EnforcementNotificationService {

    private final NotificationService notificationService;
    private final EmailService emailService;
    private final PartyService partyService;
    private final CaseNameFormatter caseNameFormatter;
    private final CaseReferenceFormatter caseReferenceFormatter;

    public void sendApplicationSubmittedEmail(EnforcementOrderEntity enforcementOrderEntity) {

        SelectEnforcementType enforcementType = SelectEnforcementType
            .valueOf(enforcementOrderEntity.getEnforcementOrder()
                .getChooseEnforcementType()
                .getValueCode());

        EnforcementEmailTemplate template = submittedEmailTemplate(enforcementType);
        if (template == null) {
            log.info("No submitted email for enforcement type {} on enforcement app {}",
                     enforcementType, enforcementOrderEntity.getId());
            return;
        }

        PcsCaseEntity pcsCase = enforcementOrderEntity.getPcsCase();
        PartyEntity claimant = partyService.getPrimaryClaimantPartyEntity(pcsCase);
        EmailTemplateLanguage language = emailLanguage(pcsCase);

        WarrantOutcomePersonalisation personalisation = WarrantOutcomePersonalisation.builder()
            .salutationName(partyService.getPartyName(claimant))
            .caseNumber(caseReferenceFormatter.formatCaseReferenceWithDashes(pcsCase.getCaseReference()))
            .caseName(caseNameFormatter.formatCaseName(pcsCase))
            .build();

        emailService.sendEmail(notificationService.claimantRecipient(pcsCase.getMainClaim(), claimant),
                               template, language, personalisation, NotificationClaimType.ENFORCEMENT);
    }

    //This can be replaced for the language flag once BA get the ticket
    private static EmailTemplateLanguage emailLanguage(PcsCaseEntity pcsCase) {
        return pcsCase.getLegislativeCountry() == LegislativeCountry.WALES
            ? EmailTemplateLanguage.WELSH
            : EmailTemplateLanguage.ENGLISH;
    }

    private static EnforcementEmailTemplate submittedEmailTemplate(SelectEnforcementType enforcementType) {

        return switch (enforcementType) {
            case WARRANT -> EnforcementEmailTemplate.WARRANT_OF_POSSESSION_SUBMITTED;
            case WRIT -> EnforcementEmailTemplate.WRIT_OF_POSSESSION_SUBMITTED;
            case WARRANT_OF_RESTITUTION, WRIT_OF_RESTITUTION -> null;
        };
    }
}
