package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.Optional;

import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.citizenMakePossessionClaim;

@Service
@RequiredArgsConstructor
public class CitizenPossessionClaimCaseService {

    public static final String PROPERTY_ADDRESS_REQUIRED = "PROPERTY_ADDRESS_REQUIRED";

    private final CitizenPropertyCheckService citizenPropertyCheckService;
    private final PcsCaseRepository pcsCaseRepository;
    private final AddressMapper addressMapper;
    private final DraftCaseDataService draftCaseDataService;
    private final SecurityContextService securityContextService;

    /**
     * Refuses an address without a postcode, then checks the postcode with
     * {@link CitizenPropertyCheckService#checkPostcode}.
     *
     * @param chosenCountry the country the claimant chose for a cross-border postcode, if they were asked
     */
    public CitizenPropertyCheck checkProperty(AddressUK propertyAddress, LegislativeCountry chosenCountry) {
        if (propertyAddress == null || StringUtils.isBlank(propertyAddress.getPostCode())) {
            return CitizenPropertyCheck.refused(PROPERTY_ADDRESS_REQUIRED);
        }
        return citizenPropertyCheckService.checkPostcode(propertyAddress.getPostCode(), chosenCountry);
    }

    /**
     * Creates the shell case for a citizen claimant. Unlike the ExUI claim there is no organisation:
     * the citizen reaches the case through the [CREATOR] case role CCD grants on creation.
     */
    public void createCase(long caseReference, AddressUK propertyAddress, CitizenClaimEligibility eligibility,
                           LegislativeCountry legislativeCountry) {
        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();
        pcsCaseEntity.setCaseReference(caseReference);
        pcsCaseEntity.setPropertyAddress(addressMapper.toAddressEntityAndNormalise(propertyAddress));
        pcsCaseEntity.setLegislativeCountry(legislativeCountry);

        PartyEntity claimantParty = new PartyEntity();
        claimantParty.setRemoved(false);
        claimantParty.setIdamId(securityContextService.getCurrentUserId());
        claimantParty.setClaimCreator(true);
        pcsCaseEntity.addParty(claimantParty);

        pcsCaseRepository.save(pcsCaseEntity);

        PCSCase draft = PCSCase.builder()
            .citizenPossessionClaim(CitizenPossessionClaim.builder()
                                        .propertyAddress(propertyAddress)
                                        .eligibility(withCountry(eligibility, legislativeCountry))
                                        .build())
            .build();
        draftCaseDataService.patchUnsubmittedEventData(caseReference, draft, citizenMakePossessionClaim);
    }

    private static CitizenClaimEligibility withCountry(CitizenClaimEligibility eligibility,
                                                       LegislativeCountry legislativeCountry) {
        return Optional.ofNullable(eligibility)
            .map(CitizenClaimEligibility::toBuilder)
            .orElseGet(CitizenClaimEligibility::builder)
            .legislativeCountry(legislativeCountry)
            .build();
    }

}
