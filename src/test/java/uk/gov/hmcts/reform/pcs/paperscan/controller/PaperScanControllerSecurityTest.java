package uk.gov.hmcts.reform.pcs.paperscan.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import feign.FeignException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import uk.gov.hmcts.reform.authorisation.filters.ServiceAuthFilter;
import uk.gov.hmcts.reform.authorisation.validators.AuthTokenValidator;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.am.RoleAssignmentApi;
import uk.gov.hmcts.reform.pcs.am.RoleAssignment;
import uk.gov.hmcts.reform.pcs.am.RoleAssignmentResponse;
import uk.gov.hmcts.reform.ccd.client.CaseAssignmentApi;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoleService;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterDocumentFetcher;
import uk.gov.hmcts.reform.pcs.config.IdamAuthenticationFilter;
import uk.gov.hmcts.reform.pcs.config.SecurityConfiguration;
import uk.gov.hmcts.reform.pcs.controllers.RestExceptionHandler;
import uk.gov.hmcts.reform.pcs.idam.IdamAuthenticator;
import uk.gov.hmcts.reform.pcs.idam.IdamUserInfoApi;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewService;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanDocumentAccess;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.SCAN_ID;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.USER_ID;

/**
 * Runs the paper scan endpoints through the real security filter chain, the real IDAM authentication, and the real
 * role lookup, so that an endpoint the filters do not authenticate fails here and not at runtime.
 */
@WebMvcTest(controllers = PaperScanController.class, excludeFilters = @ComponentScan.Filter(
    type = FilterType.ASSIGNABLE_TYPE, classes = RestExceptionHandler.class))
@Import({SecurityConfiguration.class, IdamAuthenticationFilter.class, IdamAuthenticator.class,
    SecurityContextService.class, UserRoleService.class, PaperScanControllerSecurityTest.S2sConfiguration.class})
class PaperScanControllerSecurityTest {

    private static final String URL = "/paper-scans/" + SCAN_ID;

    @TestConfiguration
    static class S2sConfiguration {

        @Bean
        ServiceAuthFilter serviceAuthFilter(AuthTokenValidator validator) {
            return new ServiceAuthFilter(validator, List.of("pcs_frontend"));
        }

        // The filters run once, inside the security filter chain, as they do when the application runs.
        @Bean
        FilterRegistrationBean<ServiceAuthFilter> serviceAuthRegistration(ServiceAuthFilter filter) {
            FilterRegistrationBean<ServiceAuthFilter> registration = new FilterRegistrationBean<>(filter);
            registration.setEnabled(false);
            return registration;
        }

        @Bean
        FilterRegistrationBean<IdamAuthenticationFilter> idamRegistration(IdamAuthenticationFilter filter) {
            FilterRegistrationBean<IdamAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
            registration.setEnabled(false);
            return registration;
        }
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AuthTokenValidator authTokenValidator;
    @MockitoBean
    private IdamUserInfoApi idamUserInfoApi;
    @MockitoBean
    private RoleAssignmentApi roleAssignmentApi;
    @MockitoBean
    private CaseAssignmentApi caseAssignmentApi;
    @MockitoBean
    private AuthTokenGenerator authTokenGenerator;
    @MockitoBean
    private PaperScanService paperScanService;
    @MockitoBean
    private PaperClaimReviewService reviewService;
    @MockitoBean
    private ScanDocumentAccess documentAccess;
    @MockitoBean
    private LetterDocumentFetcher documentFetcher;

    @BeforeEach
    void setUp() {
        when(authTokenGenerator.generate()).thenReturn("pcs-s2s");
        when(authTokenValidator.getServiceName(any())).thenReturn("pcs_frontend");
        when(paperScanService.findOwnedBy(SCAN_ID, USER_ID)).thenReturn(Optional.of(
            PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).build()));
    }

    @Test
    void shouldAuthenticateTheCaseworkerAndTakeTheirHearingCentreRoleFromAm() throws Exception {
        // Given
        when(idamUserInfoApi.getUserInfo("Bearer user-token"))
            .thenReturn(UserInfo.builder().uid(USER_ID).roles(List.of("caseworker")).build());
        when(roleAssignmentApi.getRoles("pcs-s2s", "Bearer user-token", USER_ID))
            .thenReturn(assignments("hearing-centre-admin"));

        // When / Then
        mockMvc.perform(get(URL).header("Authorization", "Bearer user-token").header("ServiceAuthorization", "s2s"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.scanId").value(SCAN_ID.toString()))
            .andExpect(jsonPath("$.status").value("EXTRACTED"));
    }

    @Test
    void shouldRefuseAUserWithNoHearingCentreRole() throws Exception {
        // Given
        when(idamUserInfoApi.getUserInfo("Bearer other-token"))
            .thenReturn(UserInfo.builder().uid("other-user").roles(List.of("caseworker")).build());
        when(roleAssignmentApi.getRoles("pcs-s2s", "Bearer other-token", "other-user"))
            .thenReturn(assignments("some-other-role"));

        // When / Then
        mockMvc.perform(get(URL).header("Authorization", "Bearer other-token").header("ServiceAuthorization", "s2s"))
            .andExpect(status().isForbidden());
    }

    @Test
    void shouldRefuseTheDocumentToAUserWithNoHearingCentreRoleWithoutABody() throws Exception {
        // Given
        when(idamUserInfoApi.getUserInfo("Bearer citizen-token"))
            .thenReturn(UserInfo.builder().uid("citizen-user").roles(List.of("citizen")).build());
        when(roleAssignmentApi.getRoles("pcs-s2s", "Bearer citizen-token", "citizen-user"))
            .thenReturn(assignments("citizen"));

        // When / Then
        mockMvc.perform(get(URL + "/document").accept(MediaType.APPLICATION_PDF)
                            .header("Authorization", "Bearer citizen-token").header("ServiceAuthorization", "s2s"))
            .andExpect(status().isForbidden())
            .andExpect(content().string(""));
    }

    @Test
    void shouldAnswerNotFoundToTheDocumentOfAScanSomeoneElseUploaded() throws Exception {
        // Given
        when(idamUserInfoApi.getUserInfo("Bearer second-token"))
            .thenReturn(UserInfo.builder().uid("second-caseworker").roles(List.of("caseworker")).build());
        when(roleAssignmentApi.getRoles("pcs-s2s", "Bearer second-token", "second-caseworker"))
            .thenReturn(assignments("hearing-centre-admin"));
        when(paperScanService.findOwnedBy(SCAN_ID, "second-caseworker")).thenReturn(Optional.empty());

        // When / Then
        mockMvc.perform(get(URL + "/document").accept(MediaType.APPLICATION_PDF)
                            .header("Authorization", "Bearer second-token").header("ServiceAuthorization", "s2s"))
            .andExpect(status().isNotFound());
    }

    @Test
    void shouldStreamTheDocumentAsAPdfToItsUploader() throws Exception {
        // Given
        when(idamUserInfoApi.getUserInfo("Bearer user-token"))
            .thenReturn(UserInfo.builder().uid(USER_ID).roles(List.of("caseworker")).build());
        when(roleAssignmentApi.getRoles("pcs-s2s", "Bearer user-token", USER_ID))
            .thenReturn(assignments("hearing-centre-admin"));
        when(documentFetcher.fetchBytes(PaperScanFixtures.DOCUMENT_ID)).thenReturn(new byte[] {'%', 'P', 'D', 'F'});

        // When / Then
        mockMvc.perform(get(URL + "/document").accept(MediaType.APPLICATION_PDF)
                            .header("Authorization", "Bearer user-token").header("ServiceAuthorization", "s2s"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_PDF))
            .andExpect(content().bytes(new byte[] {'%', 'P', 'D', 'F'}));
    }

    @Test
    void shouldRefuseATokenIdamDoesNotAccept() throws Exception {
        // Given
        when(idamUserInfoApi.getUserInfo(any())).thenThrow(mock(FeignException.Unauthorized.class));

        // When / Then
        mockMvc.perform(get(URL).header("Authorization", "Bearer bad-token").header("ServiceAuthorization", "s2s"))
            .andExpect(status().isUnauthorized());
    }

    private static RoleAssignmentResponse assignments(String... roleNames) {
        return RoleAssignmentResponse.builder()
            .roleAssignment(Arrays.stream(roleNames)
                                .map(name -> RoleAssignment.builder().roleName(name).build())
                                .toList())
            .build();
    }
}
