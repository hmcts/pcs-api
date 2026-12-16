package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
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

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"JUDGE", "BAILIFF_ADMIN"})
    void shouldGenerateCaseTitleWithCaseNameForInternalUsers(UserRole role) {
        // Given
        stubUserRole(role);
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

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"BAILIFF_ADMIN", "HEARING_CENTRE_ADMIN", "HEARING_CENTRE_TEAM_LEADER"})
    void allocationFlagShowsTheRequiredInternalHeaderWithoutTheBailiffManagementFlag(UserRole role) {
        stubUserRole(role);
        stubFeatureFlag(FeatureFlag.BAILIFF_MANAGEMENT, false);
        stubFeatureFlag(FeatureFlag.ALLOCATE_ENFORCEMENT_CASE, true);
        assertThat(underTest.buildCaseTitle(pcsCase, CASE_REFERENCE))
            .contains("Case number:", "Property address:", "${caseNameHmctsInternal}");
    }

    @Test
    void allocationFlagDoesNotChangeTheHeaderForExternalUsers() {
        stubUserRole(UserRole.CLAIMANT);
        assertThat(underTest.buildCaseTitle(pcsCase, CASE_REFERENCE)).doesNotContain("caseNameHmctsInternal");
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
