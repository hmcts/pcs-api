package uk.gov.hmcts.reform.pcs.judicial;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.cloud.openfeign.FeignAutoConfiguration;
import org.springframework.cloud.openfeign.FeignClientsConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.config.ClockConfiguration;
import uk.gov.hmcts.reform.pcs.location.model.CourtVenue;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;
import uk.gov.hmcts.reform.pcs.location.service.api.LocationReferenceApi;
import uk.gov.hmcts.reform.pcs.reference.api.RdJudicialApi;
import uk.gov.hmcts.reform.pcs.reference.service.JudicialProfileService;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.serviceUnavailable;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringJUnitConfig(classes = {JudicialCourtService.class, JudicialProfileService.class, LocationReferenceService.class,
    ClockConfiguration.class})
@EnableFeignClients(clients = {RdJudicialApi.class, LocationReferenceApi.class})
@ImportAutoConfiguration({FeignAutoConfiguration.class, FeignClientsConfiguration.class,
    HttpMessageConvertersAutoConfiguration.class, JacksonAutoConfiguration.class})
@TestPropertySource(properties = {
    "rd-judicial.enabled=true", "hmc.serviceId=AAA3", "location-reference.court-county-type-id=10"
})
class JudicialCourtServiceTest {

    private static final String JUDICIAL_USERS = "/refdata/judicial/users";
    private static final String COURT_VENUES = "/refdata/location/court-venues";
    private static final String JRD_VERSION = "application/vnd.jrd.api+json;Version=2.0";

    @RegisterExtension
    static final WireMockExtension REFERENCE_DATA = WireMockExtension.newInstance().build();

    @DynamicPropertySource
    static void referenceDataProperties(DynamicPropertyRegistry registry) {
        registry.add("rd-judicial.api-url", REFERENCE_DATA::baseUrl);
        registry.add("location-reference.api-url", REFERENCE_DATA::baseUrl);
    }

    @MockitoBean("systemUpdateUserTokenProvider")
    private IdamTokenProvider systemUser;

    @MockitoBean
    private AuthTokenGenerator serviceAuth;

    @Autowired
    private JudicialCourtService courtService;

    @BeforeEach
    void tokens() {
        when(systemUser.getAuthToken()).thenReturn("Bearer idam");
        when(serviceAuth.generate()).thenReturn("Bearer s2s");
    }

    @Test
    void resolvesTheCurrentPrincipalCourtAndCachesItPerJudge() {
        REFERENCE_DATA.stubFor(post(JUDICIAL_USERS)
            .withHeader("Accept", equalTo(JRD_VERSION))
            .withHeader("Authorization", equalTo("Bearer idam"))
            .withHeader("ServiceAuthorization", equalTo("Bearer s2s"))
            .withRequestBody(equalToJson("{\"sidam_ids\":[\"judge-one\"]}"))
            .willReturn(okJson("""
                [
                  {"sidam_id":"other-judge","appointments":[{"is_principal_appointment":"true","epimms_id":"123"}]},
                  {"sidam_id":"judge-one","appointments":[
                    {"is_principal_appointment":"true","epimms_id":"123","end_date":"2000-01-01"},
                    {"is_principal_appointment":"false","epimms_id":"123"},
                    {"is_principal_appointment":"true","epimms_id":"456","start_date":"2000-01-01"}
                  ]}
                ]
                """).withHeader("Content-Type", JRD_VERSION)));
        REFERENCE_DATA.stubFor(get(urlPathEqualTo(COURT_VENUES))
            .withQueryParam("epimms_id", equalTo("456"))
            .willReturn(okJson("[{\"court_name\":\"County Court at Bristol\"}]")));

        assertThat(courtService.principalCourt("judge-one")).map(CourtVenue::courtName)
            .contains("County Court at Bristol");
        assertThat(courtService.principalCourt("judge-one")).map(CourtVenue::courtName)
            .contains("County Court at Bristol");
        assertThat(courtService.principalCourt("judge-two")).isEmpty();
        REFERENCE_DATA.verify(1, postRequestedFor(urlPathEqualTo(JUDICIAL_USERS))
            .withRequestBody(equalToJson("{\"sidam_ids\":[\"judge-one\"]}")));
    }

    @Test
    void retriesAfterAnUpstreamFailure() {
        var lookup = post(JUDICIAL_USERS).withRequestBody(equalToJson("{\"sidam_ids\":[\"judge-retry\"]}"));
        var failingLookup = REFERENCE_DATA.stubFor(lookup.willReturn(serviceUnavailable()));
        assertThat(courtService.principalCourt("judge-retry")).isEmpty();

        REFERENCE_DATA.removeStub(failingLookup);
        REFERENCE_DATA.stubFor(lookup.willReturn(okJson("""
            [{"sidam_id":"judge-retry","appointments":[{"is_principal_appointment":"true","epimms_id":"789"}]}]
            """)));
        var failingCourts = REFERENCE_DATA.stubFor(get(urlPathEqualTo(COURT_VENUES)).willReturn(serverError()));
        assertThat(courtService.principalCourt("judge-retry")).isEmpty();

        REFERENCE_DATA.removeStub(failingCourts);
        REFERENCE_DATA.stubFor(get(urlPathEqualTo(COURT_VENUES))
            .withQueryParam("epimms_id", equalTo("789"))
            .willReturn(okJson("[{\"court_name\":\"County Court at Leeds\"}]")));
        assertThat(courtService.principalCourt("judge-retry")).map(CourtVenue::courtName)
            .contains("County Court at Leeds");
    }
}
