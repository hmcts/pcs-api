package uk.gov.hmcts.reform.pcs.config;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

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
