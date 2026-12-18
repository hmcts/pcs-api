package uk.gov.hmcts.reform.pcs.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;

import static org.assertj.core.api.Assertions.assertThat;

class PcsCaseCaseLinksDeserialisationTest {

    private static final String JSON_WITHOUT_CASE_LINKS =
        "{\"propertyAddress\": {\"AddressLine1\": \"1 High Street\"}}";

    private final JacksonConfiguration jacksonConfiguration = new JacksonConfiguration();

    @Test
    void shouldLeaveCaseLinksNullWhenAbsentFromJson() throws JsonProcessingException {
        ObjectMapper mapper = jacksonConfiguration.getMapper();

        PCSCase pcsCase = mapper.readValue(JSON_WITHOUT_CASE_LINKS, PCSCase.class);

        assertThat(pcsCase.getCaseLinks()).isNull();
    }

    @Test
    void shouldLeaveCaseLinksNullWhenAbsentFromDraftJson() throws JsonProcessingException {
        ObjectMapper mapper = jacksonConfiguration.draftCaseDataObjectMapper();

        PCSCase pcsCase = mapper.readValue(JSON_WITHOUT_CASE_LINKS, PCSCase.class);

        assertThat(pcsCase.getCaseLinks()).isNull();
    }

    @Test
    void shouldLeaveCaseLinksNullWhenBuiltWithoutThem() {
        assertThat(PCSCase.builder().build().getCaseLinks()).isNull();
    }
}
