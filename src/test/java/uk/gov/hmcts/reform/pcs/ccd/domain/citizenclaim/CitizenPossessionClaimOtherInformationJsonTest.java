package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CitizenPossessionClaimOtherInformationJsonTest {

    private final ObjectMapper objectMapper = new JacksonConfiguration().draftCaseDataObjectMapper();

    @Test
    void shouldReadTheFrontendShapedOtherInformation() throws Exception {
        CitizenPossessionClaim other = objectMapper.readValue("""
            {"citizenPossessionClaim": {
              "otherDocuments": [{"id": "doc-1", "value": {
                "document_url": "http://dm-store/documents/1",
                "document_binary_url": "http://dm-store/documents/1/binary",
                "document_filename": "letters.pdf"}}],
              "additionalReasonsForPossession": {
                "hasReasons": "YES",
                "reasons": "The tenant has refused access for repairs."
              },
              "applicationWithClaim": "NO"
            }}
            """, PCSCase.class).getCitizenPossessionClaim();

        assertThat(other.getOtherDocuments().getFirst().getValue().getFilename()).isEqualTo("letters.pdf");
        assertThat(other.getAdditionalReasonsForPossession().getHasReasons()).isEqualTo(VerticalYesNo.YES);
        assertThat(other.getAdditionalReasonsForPossession().getReasons())
            .isEqualTo("The tenant has refused access for repairs.");
        assertThat(other.getApplicationWithClaim()).isEqualTo(VerticalYesNo.NO);
    }

    @Test
    void shouldWriteTheOtherInformationBackInTheShapeTheFrontendReads() {
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
            .otherDocuments(List.of(ListValue.<Document>builder().id("doc-1").value(
                Document.builder().url("http://dm-store/documents/1")
                    .binaryUrl("http://dm-store/documents/1/binary").filename("letters.pdf").build()).build()))
            .additionalReasonsForPossession(AdditionalReasons.builder().hasReasons(VerticalYesNo.NO).build())
            .applicationWithClaim(VerticalYesNo.YES)
            .build();

        JsonNode other = objectMapper.valueToTree(PCSCase.builder().citizenPossessionClaim(claim).build())
            .path("citizenPossessionClaim");

        assertThat(other.path("otherDocuments").get(0).path("value").path("document_filename").asText())
            .isEqualTo("letters.pdf");
        assertThat(other.path("additionalReasonsForPossession").path("hasReasons").asText()).isEqualTo("NO");
        assertThat(other.path("applicationWithClaim").asText()).isEqualTo("YES");
    }
}
