package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.TextArea;

@Builder(toBuilder = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CitizenClaimTenancy {

    private CitizenClaimTenancyType tenancyType;

    private String otherTenancyTypeDetails;

    // Asked instead of the tenancy type for a property in Wales; the start date and agreement fields are shared
    private OccupationLicenceTypeWales occupationContractType;

    private String otherOccupationContractDetails;

    private LocalDate tenancyStartDate;

    private VerticalYesNo tenancyAgreementAvailable;

    @CCD(typeOverride = TextArea)
    private String noTenancyAgreementReason;

    private List<ListValue<Document>> tenancyAgreementDocuments;

    // Wales only: the documents a landlord must have given the contract holder
    private VerticalYesNo hasEnergyPerformanceCertificate;

    private List<ListValue<Document>> energyPerformanceDocuments;

    @CCD(typeOverride = TextArea)
    private String noEnergyPerformanceCertificateReason;

    private VerticalYesNo hasGasSafetyReport;

    private List<ListValue<Document>> gasSafetyReportDocuments;

    @CCD(typeOverride = TextArea)
    private String noGasSafetyReportReason;

    private VerticalYesNo hasElectricalInstallationConditionReport;

    private List<ListValue<Document>> electricalInstallationDocuments;

    @CCD(typeOverride = TextArea)
    private String noElectricalInstallationConditionReason;

    // Wales only: whether each of the three documents was served on the contract holder, and how, or why not
    private VerticalYesNo energyPerformanceServed;

    @CCD(typeOverride = TextArea)
    private String noEnergyPerformanceServedReason;

    private CitizenClaimServiceDetails energyPerformanceService;

    private VerticalYesNo gasSafetyReportServed;

    @CCD(typeOverride = TextArea)
    private String noGasSafetyReportServedReason;

    private CitizenClaimServiceDetails gasSafetyReportService;

    private VerticalYesNo electricalInstallationServed;

    @CCD(typeOverride = TextArea)
    private String noElectricalInstallationServedReason;

    private CitizenClaimServiceDetails electricalInstallationService;

    // Wales only: the written terms of the occupation contract. Not having served them stops the claim.
    private VerticalYesNo writtenTermsServed;

    private CitizenClaimServiceDetails writtenTermsService;

    private VerticalYesNo writtenTermsAvailable;

    @CCD(typeOverride = TextArea)
    private String noWrittenTermsReason;

    private List<ListValue<Document>> writtenTermsDocuments;

    // Wales only: Rent Smart Wales. Neither licensed nor using a licensed agent stops the claim.
    private VerticalYesNo rentSmartWalesLicensed;

    private String landlordRegistrationNumber;

    private VerticalYesNo licensedAgentAppointed;

    private String licensedAgentName;

    private String licensedAgentRegistrationNumber;

    // Wales only: the deposit and whether it was protected
    private VerticalYesNo depositReceived;

    private VerticalYesNo depositProtected;

    private String depositSchemeNumber;

    @CCD(typeOverride = TextArea)
    private String depositNotProtectedReason;

    // Wales only: a House in Multiple Occupation and its licence
    private VerticalYesNo houseInMultipleOccupation;

    private VerticalYesNo hmoLicenceAvailable;

    @CCD(typeOverride = TextArea)
    private String noHmoLicenceReason;

    private List<ListValue<Document>> hmoLicenceDocuments;

    /**
     * Clears the date and details of every way of serving a Wales document that is not ticked.
     */
    public void clearUnchosenServiceMethods() {
        Stream.of(writtenTermsService, energyPerformanceService, gasSafetyReportService, electricalInstallationService)
            .filter(Objects::nonNull)
            .forEach(CitizenClaimServiceDetails::clearUnchosenMethods);
    }

}
