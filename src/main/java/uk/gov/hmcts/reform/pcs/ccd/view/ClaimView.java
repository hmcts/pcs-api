package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimUploadedDocumentChecklistEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter.BR_DELIMITER;

@Component
@RequiredArgsConstructor
public class ClaimView {

    private final UploadTimestampProvider uploadTimestampProvider;
    private final AddressFormatter addressFormatter;

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        if (!pcsCaseEntity.getClaims().isEmpty()) {
            ClaimEntity mainClaim = pcsCaseEntity.getClaims().getFirst();
            mapBasicClaimFields(pcsCase, mainClaim);
            mapComplexClaimFields(pcsCase, mainClaim, pcsCaseEntity);
        }
    }

    private void mapBasicClaimFields(PCSCase pcsCase, ClaimEntity claim) {
        pcsCase.setClaimAgainstTrespassers(claim.getAgainstTrespassers());
        pcsCase.setClaimMadeFor(claim.getClaimMadeFor());
        pcsCase.setClaimDueToRentArrears(claim.getDueToRentArrears());
        pcsCase.setPreActionProtocolCompleted(claim.getPreActionProtocolFollowed());
        pcsCase.setPreActionProtocolIncompleteExplanation(claim.getPreActionProtocolIncompleteExplanation());
        pcsCase.setMediationAttempted(claim.getMediationAttempted());
        pcsCase.setSettlementAttempted(claim.getSettlementAttempted());
        pcsCase.setAddAnotherDefendant(claim.getAdditionalDefendants());
        pcsCase.setHasUnderlesseeOrMortgagee(claim.getUnderlesseeOrMortgagee());
        pcsCase.setAddAdditionalUnderlesseeOrMortgagee(claim.getAdditionalUnderlesseesOrMortgagees());
        pcsCase.setApplicationWithClaim(claim.getGenAppExpected());
        pcsCase.setLanguageUsed(claim.getLanguageUsed());
        pcsCase.setWantToUploadDocuments(claim.getAdditionalDocsProvided());
        pcsCase.setIsExemptLandlord(claim.getIsExemptLandlord());

        // workaround for https://hmcts.atlassian.net/browse/EXUI-5537
        pcsCase.setFormattedPropertyAddress(
            addressFormatter.formatMediumAddress(pcsCase.getPropertyAddress(), BR_DELIMITER));
    }

    private void mapComplexClaimFields(PCSCase pcsCase, ClaimEntity claim, PcsCaseEntity pcsCaseEntity) {
        pcsCase.setClaimantCircumstances(
            ClaimantCircumstances.builder()
                .claimantCircumstancesSelect(claim.getClaimantCircumstancesProvided())
                .claimantCircumstancesDetails(claim.getClaimantCircumstances())
                .build()
        );

        pcsCase.setDefendantCircumstances(
            DefendantCircumstances.builder()
                .hasDefendantCircumstancesInfo(claim.getDefendantCircumstancesProvided())
                .defendantCircumstancesInfo(claim.getDefendantCircumstances())
                .build()
        );

        pcsCase.setAdditionalReasonsForPossession(
            AdditionalReasons.builder()
                .hasReasons(claim.getAdditionalReasonsProvided())
                .reasons(claim.getAdditionalReasons())
                .build()
        );

        Set<ClaimUploadedDocumentChecklistEntity> checklistItems = claim.getUploadedDocumentChecklist();
        if (!CollectionUtils.isEmpty(checklistItems)) {
            pcsCase.setDocumentsYouveUploaded(
                checklistItems.stream()
                    .map(ClaimUploadedDocumentChecklistEntity::getDocumentType)
                    .collect(Collectors.toSet())
            );
        }

        pcsCase.setRequiredDocumentsWales(
            WalesDocuments.builder()
                .hasEnergyPerformanceCertificate(claim.getEnergyPerformanceCertificateProvided())
                .hasGasSafetyReport(claim.getGasSafetyReportProvided())
                .hasElectricalInstallationConditionReport(claim.getElectricalInstallationConditionProvided())
                .noEpcReason(claim.getNoEnergyPerformanceCertificateReason())
                .noGasReportReason(claim.getNoGasSafetyReportReason())
                .noEicrReason(claim.getNoElectricalInstallationConditionReason())
                .energyPerformance(getEnergyPerformanceCertificate(pcsCaseEntity))
                .gasSafetyReport(getGasSafetyReport(pcsCaseEntity))
                .electricalInstallation(getElectricalInstallationCondition(pcsCaseEntity))
                .build()
        );

        ClaimantType claimantType = resolveClaimantType(claim);
        if (claimantType != null) {
            pcsCase.setClaimantType(DynamicStringList.builder()
                                        .value(DynamicStringListElement.builder().code(claimantType.name())
                                                   .label(claimantType.getLabel())
                                                   .build())
                                        .build());
        }
        if (claim.isPrivateLandlordClaim()) {
            pcsCase.setClaimantTypePrivateLandlord(YesOrNo.YES);
        }

    }

    /**
     * Resolves the claimant type from the MRD key stored on the claimant party
     * ({@code claim_party.claimant_type_key}), falling back to the legacy {@code claim.claimant_type}
     * column when the key is null/unresolved (e.g. old un-backfilled cases).
     */
    private ClaimantType resolveClaimantType(ClaimEntity claim) {
        String claimantTypeKey = claim.getClaimParties().stream()
            .filter(claimParty -> claimParty.getRole() == PartyRole.CLAIMANT)
            .map(ClaimPartyEntity::getClaimantTypeKey)
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(null);

        return ClaimantType.fromMrdKey(claimantTypeKey).orElseGet(claim::getClaimantType);
    }

    private List<ListValue<Document>> getEnergyPerformanceCertificate(PcsCaseEntity pcsCaseEntity) {
        if (CollectionUtils.isEmpty(pcsCaseEntity.getDocuments())) {
            return new ArrayList<>();
        }

        return pcsCaseEntity.getDocuments().stream()
            .filter(ClaimView::isEnergyPerformanceCertificate)
            .filter(DocumentsView::isNotGenAppDocument)
            .filter(DocumentsView::isDescriptionEmpty)
            .map(this::toDocument)
            .toList();
    }

    private List<ListValue<Document>> getGasSafetyReport(PcsCaseEntity pcsCaseEntity) {
        if (CollectionUtils.isEmpty(pcsCaseEntity.getDocuments())) {
            return new ArrayList<>();
        }

        return pcsCaseEntity.getDocuments().stream()
            .filter(ClaimView::isGasSafetyReport)
            .filter(DocumentsView::isNotGenAppDocument)
            .filter(DocumentsView::isDescriptionEmpty)
            .map(this::toDocument)
            .toList();
    }

    private List<ListValue<Document>> getElectricalInstallationCondition(PcsCaseEntity pcsCaseEntity) {
        if (CollectionUtils.isEmpty(pcsCaseEntity.getDocuments())) {
            return new ArrayList<>();
        }

        return pcsCaseEntity.getDocuments().stream()
            .filter(ClaimView::isElectricalInstallationCondition)
            .filter(DocumentsView::isNotGenAppDocument)
            .filter(DocumentsView::isDescriptionEmpty)
            .map(this::toDocument)
            .toList();
    }

    private static boolean isEnergyPerformanceCertificate(DocumentEntity documentEntity) {
        return documentEntity.getType() == DocumentType.ENERGY_PERFORMANCE_CERTIFICATE;
    }

    private static boolean isGasSafetyReport(DocumentEntity documentEntity) {
        return documentEntity.getType() == DocumentType.GAS_SAFETY_CERTIFICATE;
    }

    private static boolean isElectricalInstallationCondition(DocumentEntity documentEntity) {
        return documentEntity.getType() == DocumentType.EICR_REPORT;
    }

    private ListValue<Document> toDocument(DocumentEntity documentEntity) {
        return ListValue.<Document>builder()
            .id(documentEntity.getId().toString())
            .value(
                Document.builder()
                    .url(documentEntity.getUrl())
                    .filename(documentEntity.getFileName())
                    .binaryUrl(documentEntity.getBinaryUrl())
                    .categoryId(documentEntity.getCategoryId())
                    .uploadTimestamp(uploadTimestampProvider.uploadTimestamp(documentEntity))
                    .build()
            ).build();
    }

}
