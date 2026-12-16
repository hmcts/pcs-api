package uk.gov.hmcts.reform.pcs.notify.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.config.NotificationTemplateConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.exception.PartyNotFoundException;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationRecipient;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplateLanguage;
import uk.gov.hmcts.reform.pcs.notify.template.PrivateLandlordEmailTemplate;

import static org.apache.commons.lang3.StringUtils.isBlank;

/**
 * The emails a private landlord gets while making a claim in the citizen service. They are rendered here from Pebble
 * templates and sent through Notify's generic template, so their wording lives in this repo, not in Notify. They are
 * in English only until the Welsh templates are written. Until release 1.4 is on, both go the way they did before,
 * through {@link NotificationService}'s own templates, since the claimant dashboard they link to and the case name
 * they show are release 1.4.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PrivateLandlordClaimEmailService {

    private final EmailService emailService;
    private final NotificationService notificationService;
    private final NotificationTemplateConfiguration templateConfiguration;
    private final NotificationPersonalisationFactory notificationPersonalisationFactory;
    private final PartyService partyService;

    /**
     * Tells a citizen claimant their draft claim is saved, at the email address they chose for updates or, until they
     * have chosen, their account's. A failure is logged rather than thrown, so the save it follows stands.
     *
     * @param user the signed-in citizen
     */
    public void sendClaimSavedForLater(PcsCaseEntity pcsCase, CitizenPossessionClaim claim, UserInfo user) {
        if (!templateConfiguration.isRelease14Enabled()) {
            notificationService.sendCitizenClaimSavedForLaterEmailNotification(pcsCase, claim, user);
            return;
        }
        long caseReference = pcsCase.getCaseReference();
        try {
            String email = citizenClaimantEmail(claim.getClaimant(), user);
            if (isBlank(email)) {
                log.info("Skipping citizen claim saved for later email on case {}: no email address", caseReference);
                return;
            }

            emailService.sendEmail(
                new NotificationRecipient(email, null, pcsCase, null, PartyRole.CLAIMANT),
                PrivateLandlordEmailTemplate.CLAIM_SAVED_FOR_LATER,
                EmailTemplateLanguage.ENGLISH,
                notificationPersonalisationFactory.forCitizenClaimSavedForLater(caseReference, claim, user),
                NotificationClaimType.POSSESSION_CLAIM
            );
        } catch (Exception e) {
            log.error("Failed to send citizen claim saved for later email for case reference: {}", caseReference, e);
        }
    }

    /** Tells a citizen claimant their claim is issued, with a link to its dashboard in the citizen service. */
    public void sendClaimIssued(ClaimEntity claim) {
        if (!templateConfiguration.isRelease14Enabled()) {
            notificationService.sendClaimantClaimIssuedEmailNotification(claim);
            return;
        }
        PartyEntity claimant = partyService.getPrimaryClaimantPartyEntity(claim.getPcsCase());
        if (claimant == null) {
            throw new PartyNotFoundException("No claimant party found for claim: " + claim.getId());
        }

        emailService.sendEmail(
            new NotificationRecipient(
                claimant.getEmailAddress(), claimant, claim.getPcsCase(), claim, PartyRole.CLAIMANT),
            PrivateLandlordEmailTemplate.CLAIM_ISSUED,
            EmailTemplateLanguage.ENGLISH,
            notificationPersonalisationFactory.forCitizenClaimant(claim),
            NotificationClaimType.POSSESSION_CLAIM
        );
    }

    private static String citizenClaimantEmail(ClientClaimantDetails claimant, UserInfo user) {
        if (claimant != null && claimant.getContactByEmail() == VerticalYesNo.NO
            && !isBlank(claimant.getEmailAddress())) {
            return claimant.getEmailAddress();
        }
        return user != null ? user.getSub() : null;
    }
}
