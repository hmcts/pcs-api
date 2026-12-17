package uk.gov.hmcts.reform.pcs.paperscan.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.DailyRentCalculator;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.RentArrearsService;
import uk.gov.hmcts.reform.pcs.ccd.service.TenancyLicenceService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;

/**
 * Saves what a caseworker confirmed on the review pages into the same tables a claim made through the service uses,
 * through the same services: the property and its court on the case, the claimant and defendants as parties on a new
 * claim, the tenancy with its rent, and the rent arrears.
 */
@Service
@RequiredArgsConstructor
public class ScanReviewService {

    private final PcsCaseService pcsCaseService;
    private final PcsCaseRepository pcsCaseRepository;
    private final ClaimRepository claimRepository;
    private final PartyRepository partyRepository;
    private final PartyService partyService;
    private final TenancyLicenceService tenancyLicenceService;
    private final RentArrearsService rentArrearsService;
    private final AddressMapper addressMapper;
    private final PaperScanService paperScanService;

    @Transactional
    public void applyReviewedClaim(long caseReference, PCSCase reviewed) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);

        pcsCaseEntity.setPropertyAddress(addressMapper.toAddressEntityAndNormalise(reviewed.getPropertyAddress()));
        pcsCaseEntity.setLegislativeCountry(reviewed.getLegislativeCountry());
        allocateCaseManagementLocation(pcsCaseEntity, reviewed);

        ClaimEntity claim = ClaimEntity.builder()
            .claimantType(ClaimantType.fromSelection(reviewed.getClaimantType()))
            .dueToRentArrears(hasArrears(reviewed) ? YesOrNo.YES : null)
            .additionalDefendants(reviewed.getAddAnotherDefendant())
            .build();
        pcsCaseEntity.addClaim(claim);
        claim.setRentArrears(rentArrearsService.createRentArrearsEntity(reviewed));
        claimRepository.save(claim);

        PartyEntity claimant = claimantParty(pcsCaseEntity);
        claimant.setOrgName(reviewed.getClaimantInformation().getFallbackClaimantName());
        claimant.setNameKnown(VerticalYesNo.YES);
        claimant.setNameOverridden(YesOrNo.NO);
        claim.addParty(partyRepository.save(claimant), PartyRole.CLAIMANT);

        partyService.createDefendants(reviewed).forEach(defendant -> {
            pcsCaseEntity.addParty(defendant);
            claim.addParty(defendant, PartyRole.DEFENDANT);
        });

        setCalculatedDailyCharge(reviewed.getRentDetails());
        pcsCaseEntity.setTenancyLicence(tenancyLicenceService.createTenancyLicenceEntity(reviewed));
        pcsCaseService.applyCaseTypeKeys(pcsCaseEntity, claim);

        pcsCaseRepository.save(pcsCaseEntity);
        paperScanService.markReviewed(caseReference);
    }

    private void allocateCaseManagementLocation(PcsCaseEntity pcsCaseEntity, PCSCase reviewed) {
        pcsCaseService.allocateRegionId(reviewed);
        pcsCaseEntity.setRegionId(reviewed.getRegionId());
        pcsCaseEntity.setBaseLocation(reviewed.getCaseManagementLocationNumber());
        pcsCaseEntity.setCaseManagementLocation(reviewed.getCaseManagementLocationNumber());
    }

    private PartyEntity claimantParty(PcsCaseEntity pcsCaseEntity) {
        return pcsCaseEntity.getParties().stream()
            .filter(PartyEntity::isClaimCreator)
            .findFirst()
            .orElseGet(() -> {
                PartyEntity stub = partyService.createUnaffiliatedClaimantStub();
                pcsCaseEntity.addParty(stub);
                return stub;
            });
    }

    private static void setCalculatedDailyCharge(RentDetails rent) {
        if (rent != null && rent.getCurrentRent() != null && rent.getFrequency() != null
            && rent.getFrequency() != RentPaymentFrequency.OTHER) {
            rent.setCalculatedDailyCharge(DailyRentCalculator.calculate(rent.getCurrentRent(), rent.getFrequency()));
        }
    }

    private static boolean hasArrears(PCSCase reviewed) {
        return reviewed.getRentArrears() != null && reviewed.getRentArrears().getTotal() != null;
    }
}
