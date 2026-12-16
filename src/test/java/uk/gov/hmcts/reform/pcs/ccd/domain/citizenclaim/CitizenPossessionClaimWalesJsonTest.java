package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractMandatoryGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PrivateLandlordDiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WelshCompliance;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DocumentServiceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.UploadedDocumentChecklistType;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;

import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CitizenPossessionClaimWalesJsonTest {

    private final ObjectMapper objectMapper = new JacksonConfiguration().draftCaseDataObjectMapper();

    @Test
    void shouldReadTheFrontendShapedOccupationContractAndMandatoryDocuments() throws Exception {
        CitizenPossessionClaim claim = read("""
            {"citizenPossessionClaim": {
              "confirmedSections": ["wales-documents-cya"],
              "documentsYouveUploaded": ["ENERGY_PERFORMANCE_CERTIFICATE"],
              "occupationLicenceDetailsWales": {
                "occupationLicenceTypeWales": "STANDARD_CONTRACT",
                "licenceStartDate": "2024-03-01",
                "hasCopyOfLicence": "NO",
                "reasonsForNoLicenceDocuments": "Never given one"
              },
              "welshCompliance": {
                "writtenTermsServed": "YES",
                "writtenTermsService": {"methods": ["EMAIL"], "emailedTo": "holder@example.com",
                  "emailedDate": "2024-03-02"},
                "writtenTermsAvailable": "NO", "noWrittenTermsReason": "Lost",
                "rentSmartWalesLicensed": "YES", "landlordRegistrationNumber": "LR12345",
                "gasSafetyReportServed": "YES",
                "gasSafetyReportService": {"methods": ["FIRST_CLASS_POST"], "postedDate": "2024-02-20"}
              },
              "walesDocs_HasGasSafetyReport": "YES",
              "walesDocs_GasSafetyReport": [{"id": "doc-1", "value": {
                "document_url": "http://dm-store/documents/1",
                "document_binary_url": "http://dm-store/documents/1/binary",
                "document_filename": "gas.pdf"}}],
              "walesDocs_HasEnergyPerformanceCertificate": "NO",
              "walesDocs_NoEpcReason": "Exempt"
              }}
            """);

        WelshCompliance tenancy = claim.getWelshCompliance();
        assertThat(claim.getConfirmedSections()).containsExactly(CitizenClaimSection.WALES_DOCUMENTS);
        assertThat(claim.getDocumentsYouveUploaded())
            .containsExactly(UploadedDocumentChecklistType.ENERGY_PERFORMANCE_CERTIFICATE);
        OccupationLicenceDetailsWales contract = claim.getOccupationLicenceDetailsWales();
        assertThat(contract.getOccupationLicenceTypeWales()).isEqualTo(OccupationLicenceTypeWales.STANDARD_CONTRACT);
        assertThat(contract.getLicenceStartDate()).isEqualTo(LocalDate.of(2024, 3, 1));
        assertThat(contract.getHasCopyOfLicence()).isEqualTo(VerticalYesNo.NO);
        assertThat(contract.getReasonsForNoLicenceDocuments()).isEqualTo("Never given one");
        assertThat(tenancy.getWrittenTermsServed()).isEqualTo(VerticalYesNo.YES);
        assertThat(tenancy.getWrittenTermsService().getMethods()).containsExactly(NoticeServiceMethod.EMAIL);
        assertThat(tenancy.getWrittenTermsService().getEmailedDate()).isEqualTo(LocalDate.of(2024, 3, 2));
        assertThat(tenancy.getNoWrittenTermsReason()).isEqualTo("Lost");
        assertThat(tenancy.getLandlordRegistrationNumber()).isEqualTo("LR12345");
        assertThat(tenancy.getGasSafetyReportService().getPostedDate()).isEqualTo(LocalDate.of(2024, 2, 20));
        WalesDocuments documents = claim.getRequiredDocumentsWales();
        assertThat(documents.getGasSafetyReport().getFirst().getValue().getFilename()).isEqualTo("gas.pdf");
        assertThat(documents.getHasEnergyPerformanceCertificate()).isEqualTo(VerticalYesNo.NO);
        assertThat(claim.getRequiredDocumentsWales().getNoEpcReason()).isEqualTo("Exempt");
    }

    @Test
    void shouldReadTheWalesGroundsWithAReasonForEach() throws Exception {
        CitizenPossessionClaim claim = read("""
            {"citizenPossessionClaim": {
              "possessionGroundsWales_PrivateLandlordDiscretionaryGrounds":
                ["RENT_ARREARS_S157", "ESTATE_MANAGEMENT_GROUNDS_S160"],
              "possessionGroundsWales_MandatoryGrounds": ["LANDLORD_NOTICE_PERIODIC_S178"],
              "possessionGroundsWales_EstateManagementGrounds": ["BUILDING_WORKS"],
              "walesBuildingWorksReason": "Roof",
              "secureGroundsWales_MandatoryGrounds": ["LANDLORD_NOTICE_S199"],
              "walesSecureLandlordNoticeSection199Reason": "Notice given"
            }}
            """);

        GroundsForPossessionWales grounds = claim.getGroundsForPossessionWales();
        assertThat(grounds.getPrivateLandlordDiscretionaryGrounds()).containsExactlyInAnyOrder(
            PrivateLandlordDiscretionaryGroundWales.RENT_ARREARS_S157,
            PrivateLandlordDiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160);
        assertThat(grounds.getMandatoryGrounds()).containsExactly(MandatoryGroundWales.LANDLORD_NOTICE_PERIODIC_S178);
        assertThat(grounds.getEstateManagementGrounds()).containsExactly(EstateManagementGroundsWales.BUILDING_WORKS);
        assertThat(claim.getGroundsReasonsWales().getBuildingWorksReason()).isEqualTo("Roof");
        assertThat(claim.getSecureContractGroundsForPossessionWales().getMandatoryGrounds())
            .containsExactly(SecureContractMandatoryGroundsWales.LANDLORD_NOTICE_S199);
        assertThat(claim.getGroundsReasonsWales().getSecureLandlordNoticeSection199Reason()).isEqualTo("Notice given");
    }

    @Test
    void shouldWriteTheWalesAnswersBackInTheShapeTheFrontendReads() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
            .occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
                .occupationLicenceTypeWales(OccupationLicenceTypeWales.SECURE_CONTRACT)
                .build())
            .welshCompliance(WelshCompliance.builder()
                .writtenTermsService(DocumentServiceDetails.builder()
                    .methods(Set.of(NoticeServiceMethod.FIRST_CLASS_POST))
                    .postedDate(LocalDate.of(2024, 1, 5))
                    .build())
                .build())
            .groundsForPossessionWales(GroundsForPossessionWales.builder()
                .mandatoryGrounds(Set.of(MandatoryGroundWales.LANDLORD_NOTICE_PERIODIC_S178))
                .build())
            .build();

        JsonNode json = objectMapper.valueToTree(PCSCase.builder().citizenPossessionClaim(claim).build())
            .get("citizenPossessionClaim");

        assertThat(json.at("/occupationLicenceDetailsWales/occupationLicenceTypeWales").asText())
            .isEqualTo("SECURE_CONTRACT");
        assertThat(json.at("/welshCompliance/writtenTermsService/methods/0").asText()).isEqualTo("FIRST_CLASS_POST");
        assertThat(json.at("/welshCompliance/writtenTermsService/postedDate").asText()).isEqualTo("2024-01-05");
        assertThat(json.at("/possessionGroundsWales_MandatoryGrounds/0").asText())
            .isEqualTo("LANDLORD_NOTICE_PERIODIC_S178");
    }

    @Test
    void shouldClearTheDateAndDetailsOfEveryWayThatIsNotTicked() {
        DocumentServiceDetails service = DocumentServiceDetails.builder()
            .methods(Set.of(NoticeServiceMethod.EMAIL))
            .emailedTo("holder@example.com")
            .emailedDate(LocalDate.of(2024, 3, 2))
            .postedDate(LocalDate.of(2024, 3, 1))
            .handedToName("A Holder")
            .build();

        service.clearUnchosenMethods();

        assertThat(service.getEmailedTo()).isEqualTo("holder@example.com");
        assertThat(service.getPostedDate()).isNull();
        assertThat(service.getHandedToName()).isNull();
    }

    @Test
    void shouldClearTheUnchosenWaysOfServingEveryWalesDocumentThatHasThem() {
        WelshCompliance tenancy = WelshCompliance.builder()
            .writtenTermsService(DocumentServiceDetails.builder()
                .methods(Set.of(NoticeServiceMethod.EMAIL))
                .postedDate(LocalDate.of(2024, 3, 1))
                .build())
            .gasSafetyReportService(DocumentServiceDetails.builder()
                .methods(Set.of(NoticeServiceMethod.FIRST_CLASS_POST))
                .postedDate(LocalDate.of(2024, 3, 1))
                .emailedTo("holder@example.com")
                .build())
            .build();

        tenancy.clearUnchosenServiceMethods();

        assertThat(tenancy.getWrittenTermsService().getPostedDate()).isNull();
        assertThat(tenancy.getGasSafetyReportService().getPostedDate()).isEqualTo(LocalDate.of(2024, 3, 1));
        assertThat(tenancy.getGasSafetyReportService().getEmailedTo()).isNull();
        assertThat(tenancy.getEnergyPerformanceService()).isNull();
    }

    private CitizenPossessionClaim read(String json) throws Exception {
        return objectMapper.readValue(json, PCSCase.class).getCitizenPossessionClaim();
    }
}
