package uk.gov.hmcts.reform.pcs.controllers;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.idam.IdamUserInfoApi;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@PcsCcdEventTest
@DisplayName("Citizen claim property eligibility against the postcode court table")
class CitizenPropertyEligibilityControllerIT extends AbstractPostgresContainerIT {

    private static final String PATH = "/cases/citizen-claims/property-eligibility";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private IdamUserInfoApi idamUserInfoApi;
    @Autowired
    private FeatureToggleService featureToggleService;

    @BeforeEach
    void setUp() {
        doReturn(UserInfo.builder().uid("citizen-1").roles(List.of("citizen")).build())
            .when(idamUserInfoApi).getUserInfo(anyString());
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM);
    }

    @ParameterizedTest(name = "{0} is {1} {2}")
    @CsvSource({
        "BD10 0JB, ELIGIBLE, England",
        "M13 9PL, ELIGIBLE, England",
        "LL24 0BE, ELIGIBLE, Wales",
        "SY13 2LH, LEGISLATIVE_COUNTRY_REQUIRED,",
        "SW1A 1AA, NO_COURT,"
    })
    void shouldReportEligibilityFromThePostcodeTable(String postcode, String expectedStatus, String country)
        throws Exception {
        mockMvc.perform(check(postcode))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value(expectedStatus))
            .andExpect(country == null
                           ? jsonPath("$.legislativeCountry").doesNotExist()
                           : jsonPath("$.legislativeCountry").value(country));
    }

    @Test
    @Transactional
    @DisplayName("A property in Scotland is not eligible")
    void shouldReportAScottishPropertyAsNotInEnglandOrWales() throws Exception {
        jdbcTemplate.update("INSERT INTO postcode_court_mapping (postcode, epims_id, legislative_country, "
                                + "effective_from, audit) "
                                + "VALUES ('AB10', 99996, 'Scotland', DATE '2025-01-01', '{}'::jsonb)");

        mockMvc.perform(check("AB10 1XG"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("NOT_ENGLAND_OR_WALES"));
    }

    @Test
    @DisplayName("A cross-border property is checked against the court of the country chosen")
    void shouldGiveTheChosenCountryOfACrossBorderProperty() throws Exception {
        mockMvc.perform(check("SY13 2LH").param("legislativeCountry", "Wales"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ELIGIBLE"))
            .andExpect(jsonPath("$.legislativeCountry").value("Wales"));
    }

    private static MockHttpServletRequestBuilder check(String postcode) {
        return get(PATH)
            .param("postcode", postcode)
            .header(AUTHORIZATION, "Bearer citizen-token")
            .header("ServiceAuthorization", "ServiceAuthToken");
    }

}
