package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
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
              "otherInformation": {"uploadedDocumentChecklist": ["ENERGY_PERFORMANCE_CERTIFICATE"]},
              "occupationLicenceDetailsWales": {
                "occupationLicenceTypeWales": "STANDARD_CONTRACT",
                "licenceStartDate": "2024-03-01",
                "hasCopyOfLicence": "NO",
                "reasonsForNoLicenceDocuments": "Never given one"
              },
              "tenancy": {
                "writtenTermsServed": "YES",
                "writtenTermsService": {"methods": ["EMAIL"], "emailedTo": "holder@example.com",
                  "emailedDate": "2024-03-02"},
                "writtenTermsAvailable": "NO", "noWrittenTermsReason": "Lost",
                "rentSmartWalesLicensed": "YES", "landlordRegistrationNumber": "LR12345",
                "hasGasSafetyReport": "YES",
                "gasSafetyReportServed": "YES",
                "gasSafetyReportService": {"methods": ["FIRST_CLASS_POST"], "postedDate": "2024-02-20"},
                "gasSafetyReportDocuments": [{"id": "doc-1", "value": {
                  "document_url": "http://dm-store/documents/1",
                  "document_binary_url": "http://dm-store/documents/1/binary",
                  "document_filename": "gas.pdf"}}],
                "hasEnergyPerformanceCertificate": "NO",
                "noEnergyPerformanceCertificateReason": "Exempt"
              }}}
            """);

        CitizenClaimTenancy tenancy = claim.getTenancy();
        assertThat(claim.getConfirmedSections()).containsExactly(CitizenClaimSection.WALES_DOCUMENTS);
        assertThat(claim.getOtherInformation().getUploadedDocumentChecklist())
            .containsExactly(UploadedDocumentChecklistType.ENERGY_PERFORMANCE_CERTIFICATE);
        OccupationLicenceDetailsWales contract = claim.getOccupationLicenceDetailsWales();
        assertThat(contract.getOccupationLicenceTypeWales()).isEqualTo(OccupationLicenceTypeWales.STANDARD_CONTRACT);
        assertThat(contract.getLicenceStartDate()).isEqualTo(LocalDate.of(2024, 3, 1));
        assertThat(contract.getHasCopyOfLicence()).isEqualTo(VerticalYesNo.NO);
        assertThat(contract.getReasonsForNoLicenceDocuments()).isEqualTo("Never given one");
        assertThat(tenancy.getWrittenTermsServed()).isEqualTo(VerticalYesNo.YES);
        assertThat(tenancy.getWrittenTermsService().getMethods()).containsExactly(CitizenClaimNoticeMethod.EMAIL);
        assertThat(tenancy.getWrittenTermsService().getEmailedDate()).isEqualTo(LocalDate.of(2024, 3, 2));
        assertThat(tenancy.getNoWrittenTermsReason()).isEqualTo("Lost");
        assertThat(tenancy.getLandlordRegistrationNumber()).isEqualTo("LR12345");
        assertThat(tenancy.getGasSafetyReportService().getPostedDate()).isEqualTo(LocalDate.of(2024, 2, 20));
        assertThat(tenancy.getGasSafetyReportDocuments().getFirst().getValue().getFilename()).isEqualTo("gas.pdf");
        assertThat(tenancy.getHasEnergyPerformanceCertificate()).isEqualTo(VerticalYesNo.NO);
        assertThat(tenancy.getNoEnergyPerformanceCertificateReason()).isEqualTo("Exempt");
    }

    @Test
    void shouldReadTheWalesGroundsWithAReasonForEach() throws Exception {
        CitizenClaimGrounds grounds = read("""
            {"citizenPossessionClaim": {"grounds": {
              "walesDiscretionaryGrounds": ["RENT_ARREARS_S157", "ESTATE_MANAGEMENT_GROUNDS_S160"],
              "walesMandatoryGrounds": ["LANDLORD_NOTICE_PERIODIC_S178"],
              "walesEstateManagementGrounds": ["BUILDING_WORKS"],
              "walesGroundReasons": [{"id": "r1", "value": {"ground": "BUILDING_WORKS", "reason": "Roof"}}]
            }}}
            """).getGrounds();

        assertThat(grounds.getWalesDiscretionaryGrounds()).containsExactlyInAnyOrder(
            DiscretionaryGroundWales.RENT_ARREARS_S157, DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160);
        assertThat(grounds.getWalesMandatoryGrounds())
            .containsExactly(MandatoryGroundWales.LANDLORD_NOTICE_PERIODIC_S178);
        assertThat(grounds.getWalesEstateManagementGrounds())
            .containsExactly(EstateManagementGroundsWales.BUILDING_WORKS);
        assertThat(grounds.getWalesGroundReasons().getFirst().getValue().getReason()).isEqualTo("Roof");
    }

    @Test
    void shouldWriteTheWalesAnswersBackInTheShapeTheFrontendReads() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
            .occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
                .occupationLicenceTypeWales(OccupationLicenceTypeWales.SECURE_CONTRACT)
                .build())
            .tenancy(CitizenClaimTenancy.builder()
                .writtenTermsService(CitizenClaimServiceDetails.builder()
                    .methods(Set.of(CitizenClaimNoticeMethod.FIRST_CLASS_POST))
                    .postedDate(LocalDate.of(2024, 1, 5))
                    .build())
                .build())
            .grounds(CitizenClaimGrounds.builder()
                .walesMandatoryGrounds(Set.of(MandatoryGroundWales.LANDLORD_NOTICE_PERIODIC_S178))
                .build())
            .build();

        JsonNode json = objectMapper.valueToTree(PCSCase.builder().citizenPossessionClaim(claim).build())
            .get("citizenPossessionClaim");

        assertThat(json.at("/occupationLicenceDetailsWales/occupationLicenceTypeWales").asText())
            .isEqualTo("SECURE_CONTRACT");
        assertThat(json.at("/tenancy/writtenTermsService/methods/0").asText()).isEqualTo("FIRST_CLASS_POST");
        assertThat(json.at("/tenancy/writtenTermsService/postedDate").asText()).isEqualTo("2024-01-05");
        assertThat(json.at("/grounds/walesMandatoryGrounds/0").asText()).isEqualTo("LANDLORD_NOTICE_PERIODIC_S178");
    }

    @Test
    void shouldClearTheDateAndDetailsOfEveryWayThatIsNotTicked() {
        CitizenClaimServiceDetails service = CitizenClaimServiceDetails.builder()
            .methods(Set.of(CitizenClaimNoticeMethod.EMAIL))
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
        CitizenClaimTenancy tenancy = CitizenClaimTenancy.builder()
            .writtenTermsService(CitizenClaimServiceDetails.builder()
                .methods(Set.of(CitizenClaimNoticeMethod.EMAIL))
                .postedDate(LocalDate.of(2024, 3, 1))
                .build())
            .gasSafetyReportService(CitizenClaimServiceDetails.builder()
                .methods(Set.of(CitizenClaimNoticeMethod.FIRST_CLASS_POST))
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
