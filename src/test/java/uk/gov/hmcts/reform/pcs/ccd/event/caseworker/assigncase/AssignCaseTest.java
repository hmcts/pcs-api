package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.assigncase;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.AllocatedBailiff;
import uk.gov.hmcts.reform.pcs.ccd.event.BaseEventTest;
import uk.gov.hmcts.reform.pcs.ccd.page.caseworker.assigncase.FindBailiff;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.BailiffAssignmentService;
import uk.gov.hmcts.reform.pcs.ccd.util.ConfirmationPanelBuilder;
import uk.gov.hmcts.reform.pcs.exception.StaffLookupException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssignCaseTest extends BaseEventTest {

    @Mock
    private BailiffAssignmentService service;
    @Mock
    private ConfirmationPanelBuilder panels;

    @BeforeEach
    void setUp() {
        setEventUnderTest(new AssignCase(service, new FindBailiff(service), panels));
    }

    @Test
    void onlyCaseworkersAndBailiffAdministratorsCanAssignCases() {
        assertThat(configuredEvent.getGrants().keySet().stream()
            .filter(role -> configuredEvent.getGrants().get(role).contains(Permission.C))).containsExactlyInAnyOrder(
            UserRole.HEARING_CENTRE_TEAM_LEADER, UserRole.HEARING_CENTRE_ADMIN,
            UserRole.BAILIFF_ADMIN);
        assertGrants(UserRole.BAILIFF_ADMIN, Permission.CRU);
        assertThat(configuredEvent.isShowSummary()).isTrue();
        assertThat(configuredEvent.getEndButtonLabel()).isEqualTo("Continue");
        assertThat(configuredEvent.getShowCondition())
            .isEqualTo("featureFlags.allocateEnforcementCaseEnabled=\"YES\" AND bailiffAssignmentAvailable=\"Yes\"");
        assertThat(getSubFieldIds("bailiffDetails")).contains("name", "email");
    }

    @Test
    void startsWithTheStoredAllocation() {
        var data = PCSCase.builder().build();
        when(service.start(TEST_CASE_REFERENCE, data)).thenReturn(data);
        assertThat(callStartHandler(data)).isSameAs(data);
    }

    @Test
    void confirmationUsesTheResolvedFullNameAndKeepsTheMainCaseState() {
        var data = PCSCase.builder().build();
        when(service.assign(TEST_CASE_REFERENCE, data))
            .thenReturn(new AllocatedBailiff("id", "Alex", "Smith", "alex@example.test"));
        when(panels.buildStandardConfirmationPanel("Case assigned to Alex Smith", data, TEST_CASE_REFERENCE))
            .thenReturn("confirmation panel");
        var response = callSubmitHandler(data);
        assertThat(response.getConfirmationBody()).contains("confirmation panel");
        assertThat(response.getState()).isNull();
        verify(panels).buildStandardConfirmationPanel("Case assigned to Alex Smith", data, TEST_CASE_REFERENCE);
    }

    @Test
    void failedLookupDoesNotProduceAConfirmation() {
        var data = PCSCase.builder().build();
        when(service.assign(TEST_CASE_REFERENCE, data)).thenThrow(new StaffLookupException("private failure"));
        var response = callSubmitHandler(data);
        assertThat(response.getErrors()).containsExactly(FindBailiff.LOOKUP_FAILED);
        assertThat(response.getConfirmationBody()).isNull();
    }
}
