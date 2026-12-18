package uk.gov.hmcts.reform.pcs.ccd.event;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.SchedulableInstance;
import com.github.kagkarlsson.scheduler.task.TaskInstance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.page.createpossessionclaim.CrossBorderPostcodeSelection;
import uk.gov.hmcts.reform.pcs.ccd.page.createpossessionclaim.EnterPropertyAddress;
import uk.gov.hmcts.reform.pcs.ccd.page.createpossessionclaim.PropertyNotEligible;
import uk.gov.hmcts.reform.pcs.ccd.model.RoleAssignmentTaskData;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.task.CaseRoleAssignmentTaskComponent;
import uk.gov.hmcts.reform.pcs.ccd.util.FeeApplier;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.reference.dto.OrganisationDetailsResponse;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.event.CreatePossessionClaim.CITIZEN_ACCOUNT_ERROR;
import static uk.gov.hmcts.reform.pcs.ccd.event.CreatePossessionClaim.NO_ORGANISATION_ERROR;

@ExtendWith(MockitoExtension.class)
class CreatePossessionClaimTest extends BaseEventTest {

    private static final String USER_ID = UUID.randomUUID().toString();

    private UserInfo userDetails;

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private FeeApplier feeApplier;
    @Mock
    private EnterPropertyAddress enterPropertyAddress;
    @Mock
    private CrossBorderPostcodeSelection crossBorderPostcodeSelection;
    @Mock
    private PropertyNotEligible propertyNotEligible;
    @Mock
    private SchedulerClient schedulerClient;
    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private FeatureFlagView featureFlagView;
    @Mock
    private OrganisationService organisationService;

    @BeforeEach
    void setUp() {
        userDetails = mock(UserInfo.class);
        lenient().when(securityContextService.getCurrentUserDetails()).thenReturn(userDetails);
        lenient().when(userDetails.getUid()).thenReturn(USER_ID);

        CreatePossessionClaim underTest = new CreatePossessionClaim(
            pcsCaseService, feeApplier, enterPropertyAddress,
            crossBorderPostcodeSelection, propertyNotEligible,
            schedulerClient, securityContextService, featureFlagView, organisationService
        );

        setEventUnderTest(underTest);
    }

    @Test
    void shouldSetFeatureFlagsForTheStartPageOnStart() {
        // Given
        givenUserOrganisation(organisation());
        PCSCase caseData = PCSCase.builder().build();

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callAboutToStart(caseData);

        // Then
        assertThat(response.getErrors()).isNullOrEmpty();
        assertThat(response.getData()).isSameAs(caseData);
        verify(featureFlagView).setCaseFields(caseData);
    }

    @Test
    void shouldStopTheClaimAtTheStartWhenTheUserHasNoOrganisation() {
        // Given
        givenUserOrganisation(null);

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callAboutToStart(PCSCase.builder().build());

        // Then
        assertThat(response.getErrors()).containsExactly(NO_ORGANISATION_ERROR);
        verifyNoInteractions(featureFlagView, feeApplier);
    }

    @Test
    void shouldTellACitizenAccountToUseItsProfessionalAccount() {
        // Given
        givenUserOrganisation(null);
        when(userDetails.getRoles()).thenReturn(List.of("citizen", "caseworker-pcs-solicitor"));

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callAboutToStart(PCSCase.builder().build());

        // Then
        assertThat(response.getErrors()).containsExactly(CITIZEN_ACCOUNT_ERROR);
    }

    @Test
    void shouldNotCreateTheCaseOnSubmitWhenTheUserHasNoOrganisation() {
        // Given
        givenUserOrganisation(null);

        // When
        SubmitResponse<State> response = callSubmitHandler(PCSCase.builder().build());

        // Then
        assertThat(response.getErrors()).containsExactly(NO_ORGANISATION_ERROR);
        verify(pcsCaseService, never()).createCase(any(Long.class), any(), any());
        verifyNoInteractions(schedulerClient);
    }

    @Test
    void shouldCreateCaseFromTheAddressAndCountryEntered() {
        // Given
        givenUserOrganisation(organisation());
        AddressUK propertyAddress = AddressUK.builder().addressLine1("1 Test Street").build();
        PCSCase caseData = PCSCase.builder()
            .propertyAddress(propertyAddress)
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .build();

        // When
        callSubmitHandler(caseData);

        // Then
        verify(pcsCaseService).createCase(TEST_CASE_REFERENCE, propertyAddress,
                                          LegislativeCountry.ENGLAND);
    }

    @Test
    void shouldScheduleCreatorRoleRevocationOnSubmit() {
        // Given
        givenUserOrganisation(organisation());

        // When
        callSubmitHandler(PCSCase.builder().build());

        // Then
        RoleAssignmentTaskData taskData = getCapturedRoleAssignmentTaskData();
        assertThat(taskData.getCaseReference()).isEqualTo(String.valueOf(TEST_CASE_REFERENCE));
        assertThat(taskData.getUserId()).isEqualTo(USER_ID);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> callAboutToStart(PCSCase caseData) {
        return configuredEvent.getAboutToStartCallback().handle(
            CaseDetails.<PCSCase, State>builder().data(caseData).build());
    }

    private void givenUserOrganisation(OrganisationDetailsResponse organisation) {
        when(organisationService.requireOrganisationDetailsForCurrentUser()).thenReturn(organisation);
    }

    private static OrganisationDetailsResponse organisation() {
        OrganisationDetailsResponse organisation = new OrganisationDetailsResponse();
        organisation.setOrganisationIdentifier("ORG-1");
        return organisation;
    }

    @SuppressWarnings("unchecked")
    private RoleAssignmentTaskData getCapturedRoleAssignmentTaskData() {
        ArgumentCaptor<SchedulableInstance<?>> captor = ArgumentCaptor.forClass(SchedulableInstance.class);
        verify(schedulerClient).scheduleIfNotExists(captor.capture());

        return captor.getAllValues().stream()
            .filter(t -> t.getTaskInstance().getTaskName()
                .equals(CaseRoleAssignmentTaskComponent.ROLE_ASSIGNMENT_TASK_DESCRIPTOR.getTaskName()))
            .map(SchedulableInstance::getTaskInstance)
            .map(TaskInstance::getData)
            .map(RoleAssignmentTaskData.class::cast)
            .findFirst()
            .orElseThrow(() -> new AssertionError("No role assignment task found"));
    }
}
