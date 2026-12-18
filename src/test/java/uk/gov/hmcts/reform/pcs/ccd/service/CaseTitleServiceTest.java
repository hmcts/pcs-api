package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CaseTitleServiceTest {

    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private AddressFormatter addressFormatter;
    @Mock
    private UserRoleService userRoleService;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private PCSCase pcsCase;

    private CaseTitleService underTest;

    @BeforeEach
    void setUp() {
        underTest = new CaseTitleService(addressFormatter, userRoleService, featureToggleService,
                                         new DocumentIdExtractor());
    }

    @Test
    void shouldGenerateCaseTitleWithCaseNameForInternalUsers() {
        // Given
        stubUserRole(UserRole.JUDGE);
        stubFeatureFlag(FeatureFlag.BAILIFF_MANAGEMENT, true);

        // When
        String actualCaseTitle = underTest.buildCaseTitle(pcsCase, CASE_REFERENCE);

        // Then
        String expectedCaseTitle = """
              <p class="govuk-!-font-size-24 govuk-!-margin-top-0 govuk-!-margin-bottom-1">
                  Case number: ${[CASE_REFERENCE]}
              </p>
              <p class="govuk-!-font-size-24 govuk-!-margin-bottom-1">
                  Property address: null
              </p>
              <p class="govuk-!-font-size-24 govuk-!-margin-bottom-0">
                  ${caseNameHmctsInternal}
              </p>""";
        assertThat(actualCaseTitle).isEqualTo(expectedCaseTitle);
    }

    @Test
    void shouldGenerateCaseTitleWithoutCaseNameForInternalUsersWhenNotEnabled() {
        // Given
        stubUserRole(UserRole.JUDGE);
        stubFeatureFlag(FeatureFlag.BAILIFF_MANAGEMENT, false);

        // When
        String actualCaseTitle = underTest.buildCaseTitle(pcsCase, CASE_REFERENCE);

        // Then
        String expectedCaseTitle = """
              <p class="govuk-!-font-size-24 govuk-!-margin-top-0 govuk-!-margin-bottom-1">
                  Case number: ${[CASE_REFERENCE]}
              </p>
              <p class="govuk-!-font-size-24 govuk-!-margin-bottom-0">
                  Property address: null
              </p>""";
        assertThat(actualCaseTitle).isEqualTo(expectedCaseTitle);
    }

    @Test
    void shouldGenerateCaseTitleWithoutCaseNameForOtherUsers() {
        // Given
        stubUserRole(UserRole.CLAIMANT);

        // When
        String actualCaseTitle = underTest.buildCaseTitle(pcsCase, CASE_REFERENCE);

        // Then
        String expectedCaseTitle = """
              <p class="govuk-!-font-size-24 govuk-!-margin-top-0 govuk-!-margin-bottom-1">
                  Case number: ${[CASE_REFERENCE]}
              </p>
              <p class="govuk-!-font-size-24 govuk-!-margin-bottom-0">
                  Property address: null
              </p>""";
        assertThat(actualCaseTitle).isEqualTo(expectedCaseTitle);
    }

    @Test
    void shouldShowAllAddressLinesExceptCountryInCaseTitleForInternalUsers() {
        // Given
        underTest = new CaseTitleService(new AddressFormatter(), userRoleService, featureToggleService,
                                         new DocumentIdExtractor());
        stubUserRole(UserRole.JUDGE);
        stubFeatureFlag(FeatureFlag.BAILIFF_MANAGEMENT, true);

        // When
        String actualCaseTitle = underTest.buildCaseTitle(caseWithFullPropertyAddress(), CASE_REFERENCE);

        // Then
        assertThat(actualCaseTitle)
            .contains("Property address: 264a, Flat 2, Upper Richmond Road, London, Greater London, SW15 6TQ")
            .doesNotContain("United Kingdom");
    }

    @Test
    void shouldShowAllAddressLinesExceptCountryInCaseTitleForOtherUsers() {
        // Given
        underTest = new CaseTitleService(new AddressFormatter(), userRoleService, featureToggleService,
                                         new DocumentIdExtractor());
        stubUserRole(UserRole.CLAIMANT);

        // When
        String actualCaseTitle = underTest.buildCaseTitle(caseWithFullPropertyAddress(), CASE_REFERENCE);

        // Then
        assertThat(actualCaseTitle)
            .contains("Property address: 264a, Flat 2, Upper Richmond Road, London, Greater London, SW15 6TQ")
            .doesNotContain("United Kingdom");
    }

    @Test
    void shouldShowStreetFromAddressLine3InCaseTitleWhenAddressLine2IsBlank() {
        // Given
        underTest = new CaseTitleService(new AddressFormatter(), userRoleService, featureToggleService,
                                         new DocumentIdExtractor());
        stubUserRole(UserRole.CLAIMANT);
        PCSCase caseData = PCSCase.builder()
            .propertyAddress(AddressUK.builder()
                                 .addressLine1("264a")
                                 .addressLine2("")
                                 .addressLine3("Upper Richmond Road")
                                 .postTown("London")
                                 .postCode("SW15 6TQ")
                                 .country("United Kingdom")
                                 .build())
            .build();

        // When
        String actualCaseTitle = underTest.buildCaseTitle(caseData, CASE_REFERENCE);

        // Then
        assertThat(actualCaseTitle).contains("Property address: 264a, Upper Richmond Road, London, SW15 6TQ\n");
    }

    private static PCSCase caseWithFullPropertyAddress() {
        return PCSCase.builder()
            .propertyAddress(AddressUK.builder()
                                 .addressLine1("264a")
                                 .addressLine2("Flat 2")
                                 .addressLine3("Upper Richmond Road")
                                 .postTown("London")
                                 .county("Greater London")
                                 .postCode("SW15 6TQ")
                                 .country("United Kingdom")
                                 .build())
            .build();
    }

    private void stubUserRole(UserRole userRole) {
        UserRoles userRoles = new UserRoles("some-user-id", List.of(userRole.getRole()));
        when(userRoleService.getCurrentUserCaseRoles(CASE_REFERENCE))
            .thenReturn(userRoles);
    }

    @SuppressWarnings("SameParameterValue")
    private void stubFeatureFlag(FeatureFlag featureFlag, boolean isEnabled) {
        when(featureToggleService.isEnabled(featureFlag)).thenReturn(isEnabled);
    }

}
