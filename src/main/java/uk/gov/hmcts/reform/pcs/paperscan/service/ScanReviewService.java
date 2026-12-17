package uk.gov.hmcts.reform.pcs.paperscan.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.TenancyLicenceEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.RentArrearsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.DailyRentCalculator;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Saves what a caseworker confirmed on the review pages into the same tables a claim made through the service uses:
 * the property address and country on the case, the claimant and defendants as parties on a new claim, the tenancy
 * with its rent, and the rent arrears.
 */
@Service
@RequiredArgsConstructor
public class ScanReviewService {

    static final String TENANCY_TYPE_NOT_RECORDED = "Type of tenancy not recorded from the paper claim";

    private final PcsCaseService pcsCaseService;
    private final PcsCaseRepository pcsCaseRepository;
    private final ClaimRepository claimRepository;
    private final PartyRepository partyRepository;
    private final PartyService partyService;
    private final AddressMapper addressMapper;
    private final PaperScanService paperScanService;

    @Transactional
    public void applyReviewedClaim(long caseReference, PCSCase reviewed) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);

        pcsCaseEntity.setPropertyAddress(addressMapper.toAddressEntityAndNormalise(reviewed.getPropertyAddress()));
        pcsCaseEntity.setLegislativeCountry(reviewed.getLegislativeCountry());
        allocateCaseManagementLocation(pcsCaseEntity, reviewed);

        ClaimEntity claim = ClaimEntity.builder()
            .dueToRentArrears(hasArrears(reviewed) ? YesOrNo.YES : null)
            .additionalDefendants(reviewed.getAddAnotherDefendant())
            .build();
        pcsCaseEntity.addClaim(claim);
        claimRepository.save(claim);

        PartyEntity claimant = claimantParty(pcsCaseEntity);
        claimant.setOrgName(reviewed.getClaimantInformation().getFallbackClaimantName());
        claimant.setNameKnown(VerticalYesNo.YES);
        claimant.setNameOverridden(YesOrNo.NO);
        claim.addParty(partyRepository.save(claimant), PartyRole.CLAIMANT);

        List<PartyEntity> defendants = partyRepository.saveAll(defendantParties(reviewed));
        defendants.forEach(defendant -> {
            pcsCaseEntity.addParty(defendant);
            claim.addParty(defendant, PartyRole.DEFENDANT);
        });

        pcsCaseEntity.setTenancyLicence(tenancyLicence(reviewed));

        if (hasArrears(reviewed)) {
            claim.setRentArrears(RentArrearsEntity.builder()
                                     .totalRentArrears(reviewed.getRentArrears().getTotal())
                                     .build());
        }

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

    private List<PartyEntity> defendantParties(PCSCase reviewed) {
        List<DefendantDetails> details = new ArrayList<>();
        details.add(reviewed.getDefendant1());
        if (reviewed.getAddAnotherDefendant() == VerticalYesNo.YES && reviewed.getAdditionalDefendants() != null) {
            reviewed.getAdditionalDefendants().stream().map(ListValue::getValue).forEach(details::add);
        }
        return details.stream().map(partyService::createDefendant).toList();
    }

    private TenancyLicenceEntity tenancyLicence(PCSCase reviewed) {
        TenancyLicenceDetails tenancy = reviewed.getTenancyLicenceDetails();

        TenancyLicenceEntity entity = new TenancyLicenceEntity();
        CombinedLicenceType type = tenancy == null ? null : tenancy.combinedLicenceType();
        entity.setType(type != null ? type : CombinedLicenceType.OTHER);
        if (entity.getType() == CombinedLicenceType.OTHER) {
            entity.setOtherTypeDetails(Optional.ofNullable(tenancy)
                                           .map(TenancyLicenceDetails::otherTenancyTypeDetails)
                                           .orElse(TENANCY_TYPE_NOT_RECORDED));
        }
        if (tenancy != null) {
            entity.setStartDate(tenancy.getTenancyLicenceDate());
        }

        RentDetails rent = reviewed.getRentDetails();
        if (rent != null && rent.getFrequency() != null) {
            entity.setRentAmount(rent.getCurrentRent());
            entity.setRentFrequency(rent.getFrequency());
            entity.setRentPerDay(dailyRent(rent));
            if (rent.getFrequency() == RentPaymentFrequency.OTHER) {
                entity.setOtherRentFrequency(rent.getOtherFrequency());
            }
        }
        return entity;
    }

    private static BigDecimal dailyRent(RentDetails rent) {
        if (rent.getFrequency() == RentPaymentFrequency.OTHER) {
            return rent.getDailyCharge();
        }
        return rent.getCurrentRent() == null
            ? null : DailyRentCalculator.calculate(rent.getCurrentRent(), rent.getFrequency());
    }

    private static boolean hasArrears(PCSCase reviewed) {
        return reviewed.getRentArrears() != null && reviewed.getRentArrears().getTotal() != null;
    }
}
