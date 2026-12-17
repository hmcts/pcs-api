package uk.gov.hmcts.reform.pcs.reference.api;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.jackson2.autoconfigure.Jackson2AutoConfiguration;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.cloud.openfeign.FeignAutoConfiguration;
import org.springframework.cloud.openfeign.FeignClientsConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.exception.StaffLookupException;
import uk.gov.hmcts.reform.pcs.reference.service.StaffProfileService;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SuppressWarnings("removal")
@SpringJUnitConfig(RdCaseworkerApiHttpTest.Config.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RdCaseworkerApiHttpTest {

    private static final String PATH = "/refdata/case-worker/users/fetchUsersById";
    private static final WireMockServer RD = new WireMockServer(wireMockConfig().dynamicPort());

    static {
        RD.start();
    }

    @Autowired
    private RdCaseworkerApi api;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("rd-caseworker.api-url", RD::baseUrl);
        registry.add("spring.http.converters.preferred-json-mapper", () -> "jackson2");
    }

    @AfterAll
    static void stopServer() {
        RD.stop();
    }

    @BeforeEach
    void resetServer() {
        RD.resetAll();
    }

    @Test
    void callsStaffRdWithSelectedIdAndBothAuthenticationHeaders() {
        RD.stubFor(post(urlEqualTo(PATH)).willReturn(okJson("""
            [{"id":"selected-id","first_name":"Alex","last_name":"Smith",
              "email_id":"alex.smith@example.test","suspended":"false",
              "work_area":[{"service_code":"AAA3"}],"unknown_field":"ignored"}]
            """)));

        assertThat(service().findByIdamId("selected-id")).hasValueSatisfying(profile -> {
            assertThat(profile.id()).isEqualTo("selected-id");
            assertThat(profile.firstName()).isEqualTo("Alex");
            assertThat(profile.lastName()).isEqualTo("Smith");
            assertThat(profile.email()).isEqualTo("alex.smith@example.test");
            assertThat(profile.suspended()).isEqualTo("false");
            assertThat(profile.workAreas()).singleElement().extracting(RdCaseworkerApi.WorkArea::serviceCode)
                .isEqualTo("AAA3");
        });

        RD.verify(postRequestedFor(urlEqualTo(PATH))
            .withHeader("Authorization", equalTo("Bearer test-system-token"))
            .withHeader("ServiceAuthorization", equalTo("test-service-token"))
            .withHeader("Content-Type", equalTo("application/json"))
            .withRequestBody(equalToJson("{\"userIds\":[\"selected-id\"]}")));
    }

    @Test
    void convertsAccessDenialToASafeRetryableLookupFailure() {
        RD.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(403)
            .withBody("private upstream error details")));

        assertThatThrownBy(() -> service().findByIdamId("selected-id"))
            .isInstanceOf(StaffLookupException.class)
            .hasMessageNotContaining("private").hasNoCause();
    }

    private StaffProfileService service() {
        AuthTokenGenerator serviceTokens = mock(AuthTokenGenerator.class);
        IdamTokenProvider userTokens = mock(IdamTokenProvider.class);
        when(serviceTokens.generate()).thenReturn("test-service-token");
        when(userTokens.getAuthToken()).thenReturn("Bearer test-system-token");
        return new StaffProfileService(api, serviceTokens, userTokens, "AAA3");
    }

    @Configuration(proxyBeanMethods = false)
    @EnableFeignClients(clients = RdCaseworkerApi.class)
    @ImportAutoConfiguration({FeignAutoConfiguration.class, FeignClientsConfiguration.class,
        HttpMessageConvertersAutoConfiguration.class, Jackson2AutoConfiguration.class})
    static class Config {
    }
}
