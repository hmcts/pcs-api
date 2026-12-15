package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CitizenPossessionClaimOtherInformationJsonTest {

    private final ObjectMapper objectMapper = new JacksonConfiguration().draftCaseDataObjectMapper();

    @Test
    void shouldReadTheFrontendShapedOtherInformation() throws Exception {
        CitizenClaimOtherInformation other = objectMapper.readValue("""
            {"citizenPossessionClaim": {"otherInformation": {
              "otherDocuments": [{"id": "doc-1", "value": {
                "document_url": "http://dm-store/documents/1",
                "document_binary_url": "http://dm-store/documents/1/binary",
                "document_filename": "letters.pdf"}}],
              "hasOtherReasons": "YES",
              "otherReasonsDetail": "The tenant has refused access for repairs.",
              "generalApplicationIntent": "NO"
            }}}
            """, PCSCase.class).getCitizenPossessionClaim().getOtherInformation();

        assertThat(other.getOtherDocuments().getFirst().getValue().getFilename()).isEqualTo("letters.pdf");
        assertThat(other.getHasOtherReasons()).isEqualTo(VerticalYesNo.YES);
        assertThat(other.getOtherReasonsDetail()).isEqualTo("The tenant has refused access for repairs.");
        assertThat(other.getGeneralApplicationIntent()).isEqualTo(VerticalYesNo.NO);
    }

    @Test
    void shouldWriteTheOtherInformationBackInTheShapeTheFrontendReads() {
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
            .otherInformation(CitizenClaimOtherInformation.builder()
                .otherDocuments(List.of(ListValue.<Document>builder().id("doc-1").value(
                    Document.builder().url("http://dm-store/documents/1")
                        .binaryUrl("http://dm-store/documents/1/binary").filename("letters.pdf").build()).build()))
                .hasOtherReasons(VerticalYesNo.NO)
                .generalApplicationIntent(VerticalYesNo.YES)
                .build())
            .build();

        JsonNode other = objectMapper.valueToTree(PCSCase.builder().citizenPossessionClaim(claim).build())
            .path("citizenPossessionClaim").path("otherInformation");

        assertThat(other.path("otherDocuments").get(0).path("value").path("document_filename").asText())
            .isEqualTo("letters.pdf");
        assertThat(other.path("hasOtherReasons").asText()).isEqualTo("NO");
        assertThat(other.path("generalApplicationIntent").asText()).isEqualTo("YES");
    }
}
