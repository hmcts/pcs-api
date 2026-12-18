package uk.gov.hmcts.reform.pcs.paperscan.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.TenancyLicenceEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.RentArrearsService;
import uk.gov.hmcts.reform.pcs.ccd.service.TenancyLicenceService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.ccd.util.DailyRentDetails;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;

import java.util.List;

/**
 * Makes the case for a paper claim from the answers a caseworker confirmed, in the same tables a claim made through
 * the service uses, through the same services: the property and its court on the case, the claimant and defendants as
 * parties on a new claim, the tenancy with its rent, the rent arrears and the scan as a document of the claim.
 */
@Service
@RequiredArgsConstructor
public class ScanReviewService {

    private final PcsCaseService pcsCaseService;
    private final PcsCaseRepository pcsCaseRepository;
    private final ClaimRepository claimRepository;
    private final PartyRepository partyRepository;
    private final DocumentRepository documentRepository;
    private final PartyService partyService;
    private final TenancyLicenceService tenancyLicenceService;
    private final RentArrearsService rentArrearsService;
    private final AddressMapper addressMapper;
    private final MoneyFormatter moneyFormatter;
    private final PaperScanService paperScanService;

    @Transactional
    public void createClaim(long caseReference, PaperScanSnapshot scan, PCSCase reviewed) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.createCaseFromPaperScan(caseReference);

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

        DailyRentDetails.calculate(reviewed.getRentDetails(), moneyFormatter);
        TenancyLicenceEntity tenancy = tenancyLicenceService.createTenancyLicenceEntity(reviewed);
        useRentOnTheForm(tenancy, reviewed.getRentDetails());
        pcsCaseEntity.setTenancyLicence(tenancy);
        pcsCaseService.applyCaseTypeKeys(pcsCaseEntity, claim.getClaimantType(), hasArrears(reviewed));

        DocumentEntity document = scanDocument(scan);
        document.setClaim(claim);
        pcsCaseEntity.addDocument(document);
        claim.addClaimDocuments(List.of(document));

        pcsCaseRepository.save(pcsCaseEntity);
        documentRepository.save(document);
        paperScanService.markCaseCreated(scan.id(), pcsCaseEntity);
    }

    private static DocumentEntity scanDocument(PaperScanSnapshot scan) {
        return DocumentEntity.builder()
            .url(scan.documentUrl())
            .binaryUrl(scan.documentBinaryUrl())
            .documentId(scan.documentId())
            .fileName(scan.documentFileName())
            .type(DocumentType.OTHER)
            .categoryId(CaseFileCategory.STATEMENTS_OF_CASE.getId())
            .hashToken(scan.documentHashToken())
            .build();
    }

    // A caseworker who says the worked-out daily charge is not correct enters the daily rate to use instead.
    private static void useRentOnTheForm(TenancyLicenceEntity tenancy, RentDetails rent) {
        if (tenancy != null && rent != null && rent.getPerDayCorrect() == VerticalYesNo.NO
            && rent.getFrequency() != RentPaymentFrequency.OTHER && rent.getAmendedDailyCharge() != null) {
            tenancy.setRentPerDay(rent.getAmendedDailyCharge());
        }
    }

    private void allocateCaseManagementLocation(PcsCaseEntity pcsCaseEntity, PCSCase reviewed) {
        reviewed.setRegionId(null);
        reviewed.setCaseManagementLocationNumber(null);
        pcsCaseService.allocateRegionId(reviewed);
        pcsCaseEntity.setRegionId(reviewed.getRegionId());
        pcsCaseEntity.setBaseLocation(reviewed.getCaseManagementLocationNumber());
        pcsCaseEntity.setCaseManagementLocation(reviewed.getCaseManagementLocationNumber());
    }

    private PartyEntity claimantParty(PcsCaseEntity pcsCaseEntity) {
        return partyService.findClaimantStub(pcsCaseEntity)
            .orElseGet(() -> {
                PartyEntity stub = partyService.createUnaffiliatedClaimantStub();
                pcsCaseEntity.addParty(stub);
                return stub;
            });
    }

    private static boolean hasArrears(PCSCase reviewed) {
        return reviewed.getRentArrears() != null && reviewed.getRentArrears().getTotal() != null
            && reviewed.getRentArrears().getTotal().signum() > 0;
    }
}
