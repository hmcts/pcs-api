package uk.gov.hmcts.reform.pcs.notify.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationRecipient;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.EvictionScheduledPersonalisation;

import java.util.List;

@Service
@RequiredArgsConstructor
public class EvictionScheduledNotificationService {

    private final NotificationService notificationService;
    private final NotificationPersonalisationFactory notificationPersonalisationFactory;
    private final PartyService partyService;
    private final CaseReferenceFormatter caseReferenceFormatter;

    @Value("${manage_case.url}")
    private String manageCaseUrl;

    public void sendClaimantEvictionScheduledEmailNotification(PcsCaseEntity pcsCaseEntity) {
        List<PartyEntity> claimants = getActiveClaimants(pcsCaseEntity);

        for (PartyEntity claimant : claimants) {
            notificationService.sendEmail(
                getNotificationRecipient(pcsCaseEntity, claimant),
                EmailTemplate.EVICTION_DATE_SCHEDULED,
                NotificationClaimType.ENFORCEMENT,
                buildPersonalisation(pcsCaseEntity, claimant)
            );
        }
    }

    private NotificationRecipient getNotificationRecipient(PcsCaseEntity pcsCaseEntity, PartyEntity partyEntity) {
        return new NotificationRecipient(
            partyEntity.getEmailAddress(),
            partyEntity,
            pcsCaseEntity,
            null,
            PartyRole.CLAIMANT
        );
    }

    private List<PartyEntity> getActiveClaimants(PcsCaseEntity pcsCaseEntity) {
        return pcsCaseEntity.getClaims().getFirst().getClaimParties().stream()
            .filter(claimParty -> claimParty.getRole() == PartyRole.CLAIMANT)
            .map(ClaimPartyEntity::getParty)
            .filter(this::isActiveParty)
            .toList();
    }

    private boolean isActiveParty(PartyEntity party) {
        return party != null && !party.isRemoved();
    }

    private EvictionScheduledPersonalisation buildPersonalisation(
        PcsCaseEntity pcsCaseEntity,
        PartyEntity partyEntity
    ) {
        Long caseReference = pcsCaseEntity.getCaseReference();
        return EvictionScheduledPersonalisation.builder()
            .caseNumber(caseReferenceFormatter.formatCaseReferenceWithDashes(caseReference))
            .caseName(notificationPersonalisationFactory.getFormattedCaseName(pcsCaseEntity))
            .claimantName(partyService.getPartyName(partyEntity))
            .nextStepUrl(manageCasesUrl(caseReference.toString()))
            .build();
    }

    private String manageCasesUrl(String caseReference) {
        return String.format("%s/cases/case-details/PCS/PCS/%s", manageCaseUrl, caseReference);
    }
}
