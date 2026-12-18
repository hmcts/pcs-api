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
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.TenancyLicenceEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyType;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.RentArrearsService;
import uk.gov.hmcts.reform.pcs.ccd.service.TenancyLicenceService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.ccd.util.DailyRentDetails;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperGrounds;

import java.util.List;
import java.util.Optional;

/**
 * Makes the case for a paper claim from the answers a caseworker confirmed, in the same tables a claim made through
 * the service uses, through the same services: the property and its court on the case, the claimant and defendants as
 * parties on a new claim, the tenancy with its rent, the rent arrears and the scan as a document of the claim.
 */
@Service
@RequiredArgsConstructor
public class ScanReviewService {

    private final PcsCaseService pcsCaseService;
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

        PaperClaimReviewRequest answers = scan.answers();
        PaperGrounds.Family family = groundsFamily(answers);
        List<ClaimGroundEntity> grounds = PaperGrounds.entities(family, answers.grounds(),
                                                                answers.otherGroundDescription());

        ClaimEntity claim = ClaimEntity.builder()
            .claimantType(ClaimantType.fromSelection(reviewed.getClaimantType()))
            .dueToRentArrears(dueToRentArrears(family, grounds))
            .additionalDefendants(reviewed.getAddAnotherDefendant())
            .build();
        pcsCaseEntity.addClaim(claim);
        claim.addClaimGrounds(grounds);
        claim.setRentArrears(rentArrearsService.createRentArrearsEntity(reviewed));
        claimRepository.save(claim);

        PartyEntity claimant = claimantParty(pcsCaseEntity);
        applyClaimant(claimant, answers.claimant());
        claimant.setNameOverridden(YesOrNo.NO);
        claim.addParty(partyRepository.save(claimant), PartyRole.CLAIMANT);
        Optional.ofNullable(answers.additionalClaimants()).orElse(List.of()).forEach(additional -> {
            PartyEntity party = new PartyEntity();
            party.setRemoved(false);
            applyClaimant(party, additional);
            pcsCaseEntity.addParty(party);
            claim.addParty(partyRepository.save(party), PartyRole.CLAIMANT);
        });

        partyService.createDefendants(reviewed).forEach(defendant -> {
            pcsCaseEntity.addParty(defendant);
            claim.addParty(defendant, PartyRole.DEFENDANT);
        });

        DailyRentDetails.calculate(reviewed.getRentDetails(), moneyFormatter);
        TenancyLicenceEntity tenancy = tenancyLicenceService.createTenancyLicenceEntity(reviewed);
        useRentOnTheForm(tenancy, reviewed.getRentDetails());
        pcsCaseEntity.setTenancyLicence(tenancy);
        pcsCaseService.applyCaseTypeKeys(pcsCaseEntity, claim);

        DocumentEntity document = scanDocument(scan);
        document.setClaim(claim);
        pcsCaseEntity.addDocument(document);
        documentRepository.save(document);
        claim.addClaimDocuments(List.of(document));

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

    private static PaperGrounds.Family groundsFamily(PaperClaimReviewRequest answers) {
        PaperClaimReviewRequest.Tenancy tenancy = answers.tenancy();
        return PaperGrounds.family(answers.legislativeCountry(), tenancy.type(), tenancy.walesType(),
                                   answers.claimantType())
            .orElseThrow(() -> new IllegalStateException("No grounds for the answers of a reviewed paper claim"));
    }

    private static YesOrNo dueToRentArrears(PaperGrounds.Family family, List<ClaimGroundEntity> grounds) {
        if (!PaperGrounds.asksIfDueToRentArrears(family)) {
            return null;
        }
        return grounds.stream().anyMatch(ClaimGroundEntity::getIsRentArrears) ? YesOrNo.YES : YesOrNo.NO;
    }

    private static void applyClaimant(PartyEntity party, PaperClaimReviewRequest.Claimant claimant) {
        party.setNameKnown(VerticalYesNo.YES);
        if (PaperClaimReviewRequest.Claimant.ORGANISATION.equals(claimant.type())) {
            party.setType(PartyType.ORGANISATION);
            party.setOrgName(claimant.organisationName());
        } else {
            party.setType(PartyType.INDIVIDUAL);
            party.setFirstName(claimant.firstName());
            party.setLastName(claimant.lastName());
        }
    }
}
