package uk.gov.hmcts.reform.pcs.ccd.service;


import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.UploadedDocumentChecklistType;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimUploadedDocumentChecklistEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimRepository;
import uk.gov.hmcts.reform.pcs.exception.ClaimNotFoundException;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
public class ClaimService {

    private final ClaimRepository claimRepository;
    private final ClaimGroundService claimGroundService;
    private final PossessionAlternativesService possessionAlternativesService;
    private final AsbProhibitedConductService asbProhibitedConductService;
    private final RentArrearsService rentArrearsService;
    private final NoticeOfPossessionService noticeOfPossessionService;
    private final StatementOfTruthService statementOfTruthService;
    private final Clock utcClock;

    public ClaimEntity createMainClaimEntity(PCSCase pcsCase) {
        ClaimEntity claimEntity = buildClaimEntity(pcsCase);

        List<ClaimGroundEntity> claimGrounds = claimGroundService.createClaimGroundEntities(pcsCase);
        claimEntity.addClaimGrounds(claimGrounds);

        if (!isPrivateLandlord(pcsCase)) {
            claimEntity.setPossessionAlternativesEntity(
                possessionAlternativesService.createPossessionAlternativesEntity(pcsCase));
        }

        if (pcsCase.getLegislativeCountry() == LegislativeCountry.WALES) {
            claimEntity
                .setAsbProhibitedConductEntity(asbProhibitedConductService.createAsbProhibitedConductEntity(pcsCase));

            WalesDocuments walesDocuments = pcsCase.getRequiredDocumentsWales();
            if (walesDocuments != null) {
                VerticalYesNo hasEnergyPerformanceCertificate = walesDocuments.getHasEnergyPerformanceCertificate();
                claimEntity.setEnergyPerformanceCertificateProvided(hasEnergyPerformanceCertificate);
                if (hasEnergyPerformanceCertificate == VerticalYesNo.NO) {
                    claimEntity.setNoEnergyPerformanceCertificateReason(
                        walesDocuments.getNoEpcReason()
                    );
                }

                VerticalYesNo hasGasSafetyReport = walesDocuments.getHasGasSafetyReport();
                claimEntity.setGasSafetyReportProvided(hasGasSafetyReport);
                if (hasGasSafetyReport == VerticalYesNo.NO) {
                    claimEntity.setNoGasSafetyReportReason(walesDocuments.getNoGasReportReason());
                }

                VerticalYesNo hasElectricalInstallationConditionReport =
                    walesDocuments.getHasElectricalInstallationConditionReport();
                claimEntity.setElectricalInstallationConditionProvided(hasElectricalInstallationConditionReport);
                if (hasElectricalInstallationConditionReport == VerticalYesNo.NO) {
                    claimEntity.setNoElectricalInstallationConditionReason(
                        walesDocuments.getNoEicrReason()
                    );
                }
            }

            Set<UploadedDocumentChecklistType> documentsYouveUploaded = pcsCase.getDocumentsYouveUploaded();
            if (documentsYouveUploaded != null && !documentsYouveUploaded.isEmpty()) {
                claimEntity.addUploadedDocumentChecklist(
                    documentsYouveUploaded.stream()
                        .map(documentType -> ClaimUploadedDocumentChecklistEntity.builder()
                            .documentType(documentType)
                            .build())
                        .collect(Collectors.toSet())
                );
            }
        }

        claimEntity.setRentArrears(rentArrearsService.createRentArrearsEntity(pcsCase));
        claimEntity.setNoticeOfPossession(noticeOfPossessionService.createNoticeOfPossessionEntity(pcsCase));
        claimEntity.setStatementOfTruth(statementOfTruthService.createStatementOfTruthEntity(pcsCase));

        return claimRepository.save(claimEntity);
    }

    public void setClaimIssuedDate(ClaimEntity claimEntity) {
        claimEntity.setClaimIssuedDate(LocalDateTime.now(utcClock));
        claimRepository.save(claimEntity);
    }


    private ClaimEntity buildClaimEntity(PCSCase pcsCase) {
        AdditionalReasons additionalReasons = pcsCase.getAdditionalReasonsForPossession();

        ClaimantCircumstances claimantCircumstances = pcsCase.getClaimantCircumstances();
        DefendantCircumstances defendantCircumstances = pcsCase.getDefendantCircumstances();

        boolean privateLandlord = isPrivateLandlord(pcsCase);

        return ClaimEntity.builder()
            .claimantType(ClaimantType.fromSelection(pcsCase.getClaimantType()))
            .againstTrespassers(pcsCase.getClaimAgainstTrespassers())
            .dueToRentArrears(pcsCase.getClaimDueToRentArrears())
            .preActionProtocolFollowed(privateLandlord ? null : pcsCase.getPreActionProtocolCompleted())
            .preActionProtocolIncompleteExplanation(
                privateLandlord ? null : pcsCase.getPreActionProtocolIncompleteExplanation())
            .mediationAttempted(pcsCase.getMediationAttempted())
            .settlementAttempted(pcsCase.getSettlementAttempted())
            .claimantCircumstancesProvided(claimantCircumstances != null
                                               ? claimantCircumstances.getClaimantCircumstancesSelect() : null)
            .claimantCircumstances(claimantCircumstances != null
                                       ? claimantCircumstances.getClaimantCircumstancesDetails() : null)
            .additionalDefendants(pcsCase.getAddAnotherDefendant())
            .defendantCircumstancesProvided(defendantCircumstances != null
                                                ? defendantCircumstances.getHasDefendantCircumstancesInfo() : null)
            .defendantCircumstances(defendantCircumstances != null
                                        ? defendantCircumstances.getDefendantCircumstancesInfo() : null)
            .additionalReasonsProvided(additionalReasons != null
                                           ? additionalReasons.getHasReasons() : null)
            .additionalReasons(additionalReasons != null
                                   ? additionalReasons.getReasons() : null)
            .underlesseeOrMortgagee(pcsCase.getHasUnderlesseeOrMortgagee())
            .additionalUnderlesseesOrMortgagees(pcsCase.getAddAdditionalUnderlesseeOrMortgagee())
            .additionalDocsProvided(pcsCase.getWantToUploadDocuments())
            .genAppExpected(pcsCase.getApplicationWithClaim())
            .languageUsed(pcsCase.getLanguageUsed())
            .isExemptLandlord(pcsCase.getIsExemptLandlord())
            .build();
    }

    // The pre-action protocol and alternatives to possession pages are hidden for a private landlord, so any answers
    // left from an earlier claimant type in the draft are not part of the claim.
    private static boolean isPrivateLandlord(PCSCase pcsCase) {
        return ClaimantType.fromSelection(pcsCase.getClaimantType()) == ClaimantType.PRIVATE_LANDLORD;
    }

    public ClaimEntity loadClaim(long caseReference) {
        return claimRepository.findClaimByCaseReference(caseReference)
            .orElseThrow(() -> new ClaimNotFoundException(caseReference));
    }
}
