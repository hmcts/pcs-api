package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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
        when(pcsCase.getAllClaimants()).thenReturn(List.of(ListValue.<Party>builder()
            .value(Party.builder().orgName("Treetops Housing").build()).build()));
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
                  Property address: not yet known
              </p>
              <p class="govuk-!-font-size-24 govuk-!-margin-bottom-0">
                  ${caseNameHmctsInternal}
              </p>""";
        assertThat(actualCaseTitle).isEqualTo(expectedCaseTitle);
    }

    @Test
    void shouldLeaveTheCaseNameOutOfTheInternalTitleWhenTheCaseHasNoParties() {
        // Given
        stubUserRole(UserRole.JUDGE);
        stubFeatureFlag(FeatureFlag.BAILIFF_MANAGEMENT, true);

        // When
        String actualCaseTitle = underTest.buildCaseTitle(pcsCase, CASE_REFERENCE);

        // Then
        assertThat(actualCaseTitle).doesNotContain("caseNameHmctsInternal")
            .contains("Case number: ${[CASE_REFERENCE]}");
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
                  Property address: not yet known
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
                  Property address: not yet known
              </p>""";
        assertThat(actualCaseTitle).isEqualTo(expectedCaseTitle);
    }

    @Test
    void shouldShowThePropertyAddressWhenTheCaseHasOne() {
        // Given
        stubUserRole(UserRole.CLAIMANT);
        when(addressFormatter.formatShortAddress(any(), any())).thenReturn("1 High Street, Leeds, LS1 4AB");

        // When
        String actualCaseTitle = underTest.buildCaseTitle(pcsCase, CASE_REFERENCE);

        // Then
        assertThat(actualCaseTitle).contains("Property address: 1 High Street, Leeds, LS1 4AB")
            .doesNotContain("not yet known");
    }

    @Test
    void shouldSayThePropertyAddressIsNotYetKnownWhenThereIsNoneToShow() {
        // Given
        stubUserRole(UserRole.CLAIMANT);
        when(addressFormatter.formatShortAddress(any(), any())).thenReturn("");

        // When
        String actualCaseTitle = underTest.buildCaseTitle(pcsCase, CASE_REFERENCE);

        // Then
        assertThat(actualCaseTitle).contains("Property address: not yet known").doesNotContain("null");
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
