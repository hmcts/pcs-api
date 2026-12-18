package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.TenancyLicenceEntity;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.ArrayList;
import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.mainClaim;

@Component
@RequiredArgsConstructor
public class TenancyLicenceView {

    private final UploadTimestampProvider uploadTimestampProvider;

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        TenancyLicenceEntity tenancyLicence = pcsCaseEntity.getTenancyLicence();

        if (tenancyLicence == null) {
            return;
        }

        if (pcsCase.getLegislativeCountry() == LegislativeCountry.WALES) {
            setOccupationLicenceFields(pcsCase, tenancyLicence, pcsCaseEntity);
        } else {
            setTenancyLicenceFields(pcsCase, tenancyLicence, pcsCaseEntity);
        }
    }

    private void setTenancyLicenceFields(PCSCase pcsCase, TenancyLicenceEntity tenancyLicence,
                                         PcsCaseEntity pcsCaseEntity) {
        List<ListValue<Document>> documents = getTenancyLicenceDocument(pcsCaseEntity);
        boolean privateLandlord = mainClaim(pcsCaseEntity)
            .map(ClaimEntity::isPrivateLandlordClaim)
            .orElse(false);
        CombinedLicenceType combinedLicenceType = resolveLicenceType(tenancyLicence);
        TenancyLicenceDetails tenancyLicenceDetails = TenancyLicenceDetails.builder()
            .typeOfTenancyLicence(englandTenancyType(combinedLicenceType))
            .privateLandlordTypeOfTenancyLicence(privateLandlord
                ? PrivateLandlordTenancyLicenceType.from(combinedLicenceType)
                : privateLandlordOnlyTenancyType(combinedLicenceType))
            .tenancyLicenceDate(tenancyLicence.getStartDate())
            .detailsOfOtherTypeOfTenancyLicence(tenancyLicence.getOtherTypeDetails())
            .hasCopyOfTenancyLicence(tenancyLicence.getHasCopyOfTenancyLicence())
            .reasonsForNoTenancyLicenceDocuments(tenancyLicence.getReasonsForNoTenancyLicence())
            .tenancyLicenceDocuments(documents)
            .build();

        pcsCase.setTenancyLicenceDetails(tenancyLicenceDetails);
    }

    // Regulated and excluded tenancies exist only on the private landlord type question; the rest are on both.
    private static TenancyLicenceType englandTenancyType(CombinedLicenceType combinedLicenceType) {
        return isPrivateLandlordOnly(combinedLicenceType) ? null : TenancyLicenceType.from(combinedLicenceType);
    }

    private static PrivateLandlordTenancyLicenceType privateLandlordOnlyTenancyType(
        CombinedLicenceType combinedLicenceType) {
        return isPrivateLandlordOnly(combinedLicenceType)
            ? PrivateLandlordTenancyLicenceType.from(combinedLicenceType) : null;
    }

    private static boolean isPrivateLandlordOnly(CombinedLicenceType combinedLicenceType) {
        return combinedLicenceType == CombinedLicenceType.REGULATED_TENANCY
            || combinedLicenceType == CombinedLicenceType.EXCLUDED_TENANCY;
    }

    private void setOccupationLicenceFields(PCSCase pcsCase, TenancyLicenceEntity tenancyLicence,
                                            PcsCaseEntity pcsCaseEntity) {
        CombinedLicenceType combinedLicenceType = resolveLicenceType(tenancyLicence);
        List<ListValue<Document>> documents = getOccupationLicenceDocument(pcsCaseEntity);

        OccupationLicenceDetailsWales occupationLicence = OccupationLicenceDetailsWales.builder()
            .occupationLicenceTypeWales(OccupationLicenceTypeWales.from(combinedLicenceType))
            .licenceStartDate(tenancyLicence.getStartDate())
            .otherLicenceTypeDetails(tenancyLicence.getOtherTypeDetails())
            .licenceDocuments(documents)
            .build();

        pcsCase.setOccupationLicenceDetailsWales(occupationLicence);
    }

    /**
     * Resolves the tenancy type from the MRD key ({@code tenancy_type_key}), falling back to the legacy
     * {@code type} column when the key is null/unresolved (e.g. old un-backfilled cases). The resolved
     * {@link CombinedLicenceType} drives the enum label shown to the user.
     */
    private CombinedLicenceType resolveLicenceType(TenancyLicenceEntity tenancyLicence) {
        return CombinedLicenceType.fromMrdKey(tenancyLicence.getTenancyTypeKey())
            .orElseGet(tenancyLicence::getType);
    }

    private List<ListValue<Document>> getTenancyLicenceDocument(PcsCaseEntity pcsCaseEntity) {
        if (CollectionUtils.isEmpty(pcsCaseEntity.getDocuments())) {
            return new ArrayList<>();
        }

        return pcsCaseEntity.getDocuments().stream()
            .filter(TenancyLicenceView::isTenancyLicence)
            .filter(DocumentsView::isNotGenAppDocument)
            .filter(DocumentsView::isDescriptionEmpty)
            .map(this::toDocument)
            .toList();
    }

    private static boolean isTenancyLicence(DocumentEntity documentEntity) {
        return documentEntity.getType() == DocumentType.TENANCY_AGREEMENT;
    }

    private List<ListValue<Document>> getOccupationLicenceDocument(PcsCaseEntity pcsCaseEntity) {
        if (CollectionUtils.isEmpty(pcsCaseEntity.getDocuments())) {
            return new ArrayList<>();
        }

        return pcsCaseEntity.getDocuments().stream()
            .filter(TenancyLicenceView::isOccupationLicence)
            .filter(DocumentsView::isNotGenAppDocument)
            .filter(DocumentsView::isDescriptionEmpty)
            .map(this::toDocument)
            .toList();
    }

    private static boolean isOccupationLicence(DocumentEntity documentEntity) {
        return documentEntity.getType() == DocumentType.OCCUPATION_LICENCE;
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
