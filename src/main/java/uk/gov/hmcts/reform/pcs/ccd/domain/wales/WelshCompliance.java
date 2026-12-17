package uk.gov.hmcts.reform.pcs.ccd.domain.wales;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.TextArea;

/**
 * What a private landlord in Wales tells the court about meeting a landlord's duties: serving the written terms and
 * the mandatory documents, Rent Smart Wales registration, the deposit and a House in Multiple Occupation licence.
 */
@Builder(toBuilder = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WelshCompliance {

    @CCD(label = "Did you give the contract holder the energy performance certificate?")
    private VerticalYesNo energyPerformanceServed;

    @CCD(label = "Why not?", typeOverride = TextArea)
    private String noEnergyPerformanceServedReason;

    @CCD(label = "How did you give the contract holder the energy performance certificate?")
    private DocumentServiceDetails energyPerformanceService;

    @CCD(label = "Did you give the contract holder the gas safety report?")
    private VerticalYesNo gasSafetyReportServed;

    @CCD(label = "Why not?", typeOverride = TextArea)
    private String noGasSafetyReportServedReason;

    @CCD(label = "How did you give the contract holder the gas safety report?")
    private DocumentServiceDetails gasSafetyReportService;

    @CCD(label = "Did you give the contract holder the Electrical Installation Condition Report (EICR)?")
    private VerticalYesNo electricalInstallationServed;

    @CCD(label = "Why not?", typeOverride = TextArea)
    private String noElectricalInstallationServedReason;

    @CCD(label = "How did you give the contract holder the EICR?")
    private DocumentServiceDetails electricalInstallationService;

    // Not having served the written terms stops the claim
    @CCD(label = "Did you give the contract holder the written terms of the occupation contract?")
    private VerticalYesNo writtenTermsServed;

    @CCD(label = "How did you give the contract holder the written terms?")
    private DocumentServiceDetails writtenTermsService;

    @CCD(label = "Can you upload a copy of the written terms?")
    private VerticalYesNo writtenTermsAvailable;

    @CCD(label = "Why can you not upload a copy of the written terms?", typeOverride = TextArea)
    private String noWrittenTermsReason;

    @CCD(label = "Written terms of the occupation contract")
    private List<ListValue<Document>> writtenTermsDocuments;

    // Neither licensed nor using a licensed agent stops the claim
    @CCD(label = "Are you registered and licensed with Rent Smart Wales?")
    private VerticalYesNo rentSmartWalesLicensed;

    @CCD(label = "Landlord registration number")
    private String landlordRegistrationNumber;

    @CCD(label = "Have you appointed a licensed agent?")
    private VerticalYesNo licensedAgentAppointed;

    @CCD(label = "Agent's name")
    private String licensedAgentName;

    @CCD(label = "Agent's licence number")
    private String licensedAgentRegistrationNumber;

    @CCD(label = "Did you take a deposit?")
    private VerticalYesNo depositReceived;

    @CCD(label = "Is the deposit protected by an authorised scheme?")
    private VerticalYesNo depositProtected;

    @CCD(label = "Deposit scheme reference number")
    private String depositSchemeNumber;

    @CCD(label = "Why is the deposit not protected?", typeOverride = TextArea)
    private String depositNotProtectedReason;

    @CCD(label = "Is the property a House in Multiple Occupation (HMO)?")
    private VerticalYesNo houseInMultipleOccupation;

    @CCD(label = "Can you upload a copy of the HMO licence?")
    private VerticalYesNo hmoLicenceAvailable;

    @CCD(label = "Why can you not upload a copy of the HMO licence?", typeOverride = TextArea)
    private String noHmoLicenceReason;

    @CCD(label = "HMO licence")
    private List<ListValue<Document>> hmoLicenceDocuments;

    /**
     * Clears the date and details of every way of serving a document that is not ticked.
     */
    public void clearUnchosenServiceMethods() {
        Stream.of(writtenTermsService, energyPerformanceService, gasSafetyReportService, electricalInstallationService)
            .filter(Objects::nonNull)
            .forEach(DocumentServiceDetails::clearUnchosenMethods);
    }
}
