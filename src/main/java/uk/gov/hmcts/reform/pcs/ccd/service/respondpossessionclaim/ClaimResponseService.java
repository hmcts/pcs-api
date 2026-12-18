package uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantContactDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantResponses;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.PossessionClaimResponse;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ContactPreferencesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseFlagService;
import uk.gov.hmcts.reform.pcs.model.JourneyType;

import java.util.Optional;

/**
 * Applies a submitted defendant response to their party record: contact preferences, contact
 * details, date of birth, and the reasonable adjustment flags supplied through the cui-ra microsite.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ClaimResponseService {

    private final ModelMapper modelMapper;
    private final CaseFlagService caseFlagService;

    /**
     * Saves the defendant's contact preferences, contact details and reasonable adjustment flags
     * against the given defendant party.
     *
     * @throws IllegalStateException if no party is found
     */
    public void saveDraftDataForParty(PossessionClaimResponse dataFromDraftTable, PartyEntity defendantParty,
                                      long caseReference) {
        saveDraftDataForParty(dataFromDraftTable, defendantParty, caseReference, JourneyType.CASEWORKER);
    }

    public void saveDraftDataForParty(PossessionClaimResponse dataFromDraftTable, PartyEntity defendantParty,
                                      long caseReference, JourneyType journeyType) {

        if (defendantParty == null) {
            throw new IllegalStateException("defendant party is null");
        }

        saveContactPreferences(defendantParty, dataFromDraftTable.getDefendantResponses(), journeyType);
        updatePartyContactDetails(defendantParty, dataFromDraftTable.getDefendantContactDetails(), dataFromDraftTable
            .getDefendantResponses());
        updatePcqId(defendantParty, dataFromDraftTable.getDefendantContactDetails());

        caseFlagService
            .saveReasonableAdjustmentFlags(defendantParty, dataFromDraftTable.getDefendantFlags(), caseReference);

        if (dataFromDraftTable.getDefendantResponses() != null
            && dataFromDraftTable.getDefendantResponses().getDateOfBirth() != null) {
            defendantParty.setDateOfBirth(dataFromDraftTable.getDefendantResponses().getDateOfBirth());
            log.debug("Updated date of birth from defendantResponses for party ID: {}", defendantParty.getId());
        }
    }

    /**
     * Stores the PCQ ID captured during the defendant's response journey.
     * Only set when supplied, so an existing ID is never cleared by a response that omits it.
     */
    private void updatePcqId(PartyEntity party, DefendantContactDetails defendantContactDetails) {
        String pcqId = defendantContactDetails.getParty().getPcqId();

        if (StringUtils.isNotBlank(pcqId)) {
            party.setPcqId(pcqId);
        }
    }

    /**
     * Updates party's contact details (phone number, email address, first name, and last name).
     * The name is only filled in when the claimant did not give one for this party; a name the claimant gave
     * is kept whatever the defendant answers. The defendant can change their correspondence address: it is
     * updated when they dispute the address the claimant gave or when the claimant gave none and they were
     * asked to confirm the property address. Only updates if the values are provided (non-blank).
     */
    private void updatePartyContactDetails(PartyEntity party, DefendantContactDetails defendantContactDetails,
                                           DefendantResponses defendantResponses) {
        // The name a claimant gives is never replaced by the defendant's answer: a disputed name is only
        // recorded as a party attribute assertion, and changing it needs a court order.
        boolean canFillInName = !claimantProvidedName(party);

        if (canFillInName && StringUtils.isNotBlank(defendantContactDetails.getParty().getFirstName())) {
            party.setFirstName(defendantContactDetails.getParty().getFirstName());
            log.debug("Updated first name for party ID: {}", party.getId());
        }

        if (canFillInName && StringUtils.isNotBlank(defendantContactDetails.getParty().getLastName())) {
            party.setLastName(defendantContactDetails.getParty().getLastName());
            log.debug("Updated last name for party ID: {}", party.getId());
        }

        if (canFillInName
            && (StringUtils.isNotBlank(defendantContactDetails.getParty().getFirstName())
                || StringUtils.isNotBlank(defendantContactDetails.getParty().getLastName()))) {
            party.setNameKnown(VerticalYesNo.YES);
        }

        if (defendantContactDetails.getParty().getDateOfBirth() != null) {
            party.setDateOfBirth(defendantContactDetails.getParty().getDateOfBirth());
            log.debug("Updated date of birth for party ID: {}", party.getId());
        }

        if (isContactByPhoneSelected(defendantResponses.getContactByPhone())
            && StringUtils.isNotBlank(defendantContactDetails.getParty().getPhoneNumber())) {
            party.setPhoneNumber(defendantContactDetails.getParty().getPhoneNumber());
            log.debug("Updated phone number for party ID: {}", party.getId());
        }

        if (isContactByPhoneSelected(defendantResponses.getContactByPhone())
            && isContactByTextSelected(defendantResponses.getContactByText())
            && StringUtils.isNotBlank(defendantContactDetails.getParty().getTextMessageNumber())) {
            party.setTextMessageNumber(defendantContactDetails.getParty().getTextMessageNumber());
            log.debug("Updated text message number for party ID: {}", party.getId());
        }

        if (StringUtils.isNotBlank(defendantContactDetails.getParty().getEmailAddress())) {
            party.setEmailAddress(defendantContactDetails.getParty().getEmailAddress());
            log.debug("Updated email address for party ID: {}", party.getId());
        }

        AddressUK newAddress = defendantContactDetails.getParty().getAddress();
        boolean isFallbackScenario = defendantResponses.getPropertyAddressConfirmation() != null;
        boolean disputedCorrespondenceAddress =
            defendantResponses.getCorrespondenceAddressConfirmation() == VerticalYesNo.NO;
        boolean hasNewAddress = newAddress != null && StringUtils.isNotBlank(newAddress.getAddressLine1());

        if ((isFallbackScenario || disputedCorrespondenceAddress) && hasNewAddress) {
            AddressEntity existingAddress = party.getAddress();

            if (existingAddress != null) {
                existingAddress.setAddressLine1(newAddress.getAddressLine1());
                existingAddress.setAddressLine2(newAddress.getAddressLine2());
                existingAddress.setAddressLine3(newAddress.getAddressLine3());
                existingAddress.setPostTown(newAddress.getPostTown());
                existingAddress.setCounty(newAddress.getCounty());
                existingAddress.setPostcode(newAddress.getPostCode());
                existingAddress.setCountry(newAddress.getCountry());
            } else {
                party.setAddress(modelMapper.map(newAddress, AddressEntity.class));
            }
            party.setAddressKnown(VerticalYesNo.YES);
        }

        if (disputedCorrespondenceAddress) {
            party.setAddressSameAsProperty(VerticalYesNo.NO);
        }
    }

    /**
     * Creates and saves contact preferences entity with null-safe conversion.
     * Defaults null preferences to false (no contact).
     */
    private void saveContactPreferences(PartyEntity party, DefendantResponses defendantResponse,
                                        JourneyType journeyType) {
        ContactPreferencesEntity contactPrefs = party.getContactPreferences();

        if (contactPrefs == null) {
            contactPrefs = new ContactPreferencesEntity();
            party.setContactPreferences(contactPrefs);
        }

        contactPrefs.setContactByEmail(defendantResponse.getContactByEmail());

        // The legal rep journey only asks about email, so keep any existing post, phone and text answers.
        if (journeyType == JourneyType.LEGAL_REPRESENTATIVE) {
            return;
        }

        contactPrefs.setContactByPost(defendantResponse.getContactByPost());
        contactPrefs.setContactByPhone(defendantResponse.getContactByPhone());

        if (isContactByPhoneSelected(defendantResponse.getContactByPhone())) {
            contactPrefs.setContactByText(defendantResponse.getContactByText());
        }

        // Clear any stored mobile number when the defendant is no longer opted in to text
        // messages (text answered No, or telephone later changed to No which also disables
        // text), so a stale number is not left behind on the party.
        boolean optedInToText = isContactByPhoneSelected(defendantResponse.getContactByPhone())
            && isContactByTextSelected(defendantResponse.getContactByText());
        if (!optedInToText) {
            party.setTextMessageNumber(null);
        }

        log.debug("Saved contact preferences for party ID: {}", party.getId());
    }

    private static boolean claimantProvidedName(PartyEntity party) {
        return StringUtils.isNotBlank(party.getFirstName()) || StringUtils.isNotBlank(party.getLastName());
    }

    private boolean isContactByPhoneSelected(VerticalYesNo contactByPhone) {
        return Optional.ofNullable(contactByPhone)
            .map(VerticalYesNo::toBoolean)
            .orElse(false);
    }

    private boolean isContactByTextSelected(VerticalYesNo contactByText) {
        return Optional.ofNullable(contactByText)
            .map(VerticalYesNo::toBoolean)
            .orElse(false);
    }
}
