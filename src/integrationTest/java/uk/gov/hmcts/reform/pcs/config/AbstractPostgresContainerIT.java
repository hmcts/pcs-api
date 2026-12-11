package uk.gov.hmcts.reform.pcs.config;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

public abstract class AbstractPostgresContainerIT {

    protected static final WireMockServer JUDICIAL_REFERENCE_DATA = new WireMockServer(wireMockConfig().dynamicPort());
    protected static final WireMockServer LOCATION_REFERENCE_DATA = new WireMockServer(wireMockConfig().dynamicPort());

    static final PostgreSQLContainer<?> postgres =
        new PostgreSQLContainer<>("postgres:16-alpine")
            .withCommand("postgres", "-c", "max_connections=300");

    static {
        postgres.start();
        JUDICIAL_REFERENCE_DATA.start();
        LOCATION_REFERENCE_DATA.start();
    }

    protected static final String COURT_NAME = "Central London County Court";
    protected static final String COURT_ADDRESS = "Thomas More Building, Royal Courts of Justice, Strand, London";
    protected static final String COURT_POSTCODE = "WC2A 2LL";

    /** Location reference data knows the court managing an issued case, which orders name. */
    @BeforeEach
    protected void courtIsKnown() {
        LOCATION_REFERENCE_DATA.resetAll();
        LOCATION_REFERENCE_DATA.stubFor(get(urlPathEqualTo("/refdata/location/court-venues"))
            .withQueryParam("epimms_id", equalTo(String.valueOf(IssuedCases.COURT_EPIMMS_ID)))
            .willReturn(okJson("""
                [{"epimms_id": "%d", "court_name": "%s", "court_address": "%s", "postcode": "%s"}]
                """.formatted(IssuedCases.COURT_EPIMMS_ID, COURT_NAME, COURT_ADDRESS, COURT_POSTCODE))));
    }

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        registry.add("rd-judicial.enabled", () -> "true");
        registry.add("rd-judicial.api-url", JUDICIAL_REFERENCE_DATA::baseUrl);
        registry.add("location-reference.api-url", LOCATION_REFERENCE_DATA::baseUrl);
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
    }

}
