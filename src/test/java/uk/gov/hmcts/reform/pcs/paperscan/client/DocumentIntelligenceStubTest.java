package uk.gov.hmcts.reform.pcs.paperscan.client;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.paperscan.client.AnalysisOutcome.State;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FieldOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanFieldMapper;

import java.util.List;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the client against the mappings in wiremock/mappings/ai-gateway, the stub used for local runs.
 */
class DocumentIntelligenceStubTest {

    private WireMockServer stub;
    private DocumentIntelligenceClient client;

    @BeforeEach
    void setUp() {
        stub = new WireMockServer(options().dynamicPort().withRootDirectory("wiremock").globalTemplating(true));
        stub.start();

        DocumentIntelligenceProperties properties = new DocumentIntelligenceProperties();
        properties.setBaseUrl(stub.baseUrl() + "/ai/platform/v1/document-intelligence");
        properties.setEnvironment("local");
        properties.setApiVersion("2024-11-30");
        properties.setModelId("prebuilt-layout");
        properties.setFeatures("keyValuePairs");
        client = new DocumentIntelligenceClient(properties, null, new JacksonConfiguration().getMapper());
    }

    @AfterEach
    void tearDown() {
        stub.stop();
    }

    @Test
    void shouldRunAnalysisThatIsFirstRunningAndThenSucceeds() {
        // When
        String location = client.startAnalysis(new byte[] {1, 2, 3});
        AnalysisOutcome firstPoll = client.getResult(location);
        AnalysisOutcome secondPoll = client.getResult(location);

        // Then
        assertThat(location).startsWith(stub.baseUrl() + "/ai/platform/v1/document-intelligence/documentModels/");
        assertThat(firstPoll.state()).isEqualTo(State.RUNNING);
        assertThat(secondPoll.state()).isEqualTo(State.SUCCEEDED);

        List<ExtractedField> fields = new ScanFieldMapper().map(secondPoll.result());
        assertThat(fields).extracting(ExtractedField::outcome)
            .containsOnly(FieldOutcome.EXTRACTED, FieldOutcome.LOW_CONFIDENCE, FieldOutcome.MISSING);
        assertThat(fields).filteredOn(field -> field.field() == ScanField.TOTAL_ARREARS)
            .singleElement().returns(FieldOutcome.MISSING, ExtractedField::outcome);
        assertThat(fields).filteredOn(field -> field.field() == ScanField.RENT_FREQUENCY)
            .singleElement().returns("month", ExtractedField::text);
    }

    @Test
    void shouldStartAgainFromRunningForTheNextDocument() {
        // Given
        String location = client.startAnalysis(new byte[] {1});
        client.getResult(location);
        client.getResult(location);

        // When
        String nextLocation = client.startAnalysis(new byte[] {2});

        // Then
        assertThat(client.getResult(nextLocation).state()).isEqualTo(State.RUNNING);
    }
}
