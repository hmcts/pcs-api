package uk.gov.hmcts.reform.pcs.ccd.event.enforcetheorder;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.event.BaseEventTest;
import uk.gov.hmcts.reform.pcs.ccd.page.builder.SavingPageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.page.builder.SavingPageBuilderFactory;
import uk.gov.hmcts.reform.pcs.ccd.page.enforcetheorder.EnforcementPageConfigurer;
import uk.gov.hmcts.reform.pcs.ccd.page.enforcetheorder.warrant.WarrantPageConfigurer;
import uk.gov.hmcts.reform.pcs.ccd.page.enforcetheorder.warrantofrestitution.WarrantOfRestitutionPageConfigurer;
import uk.gov.hmcts.reform.pcs.ccd.page.enforcetheorder.writ.WritPageConfigurer;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.EnforcementApplicationService;
import uk.gov.hmcts.reform.pcs.exception.CaseAccessException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.enforceTheOrder;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.ENFORCEMENT;

@ExtendWith(MockitoExtension.class)
class ResumeDraftEnforcementOrderTest extends BaseEventTest {

    private static final String REFUSAL_EXPECTED_STRING = "This action is not available";

    @Mock
    private EnforcementPageConfigurer enforcementPageConfigurer;
    @Mock
    private WarrantPageConfigurer warrantPageConfigurer;
    @Mock
    private WritPageConfigurer writPageConfigurer;
    @Mock
    private WarrantOfRestitutionPageConfigurer warrantOfRestitutionPageConfigurer;
    @Mock
    private SavingPageBuilderFactory savingPageBuilderFactory;
    @Mock
    private EnforcementApplicationService enforcementOrderService;
    @Mock
    private SavingPageBuilder savingPageBuilder;
    @Mock
    private EnforcementSubmitEvent enforcementSubmitEvent;
    @Mock
    private EnforcementFlagGuard enforcementFlagGuard;

    @InjectMocks
    private ResumeDraftEnforcementOrder resumeDraftEnforcementOrder;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        when(savingPageBuilderFactory.create(any(EventBuilder.class), eq(enforceTheOrder), any()))
            .thenReturn(savingPageBuilder);
        setEventUnderTest(resumeDraftEnforcementOrder);
    }

    @Test
    void shouldConfigurePages() {
        verify(enforcementPageConfigurer).configurePages(savingPageBuilder);
        verify(warrantPageConfigurer).configurePages(savingPageBuilder);
        verify(writPageConfigurer).configurePages(savingPageBuilder);
        verify(warrantOfRestitutionPageConfigurer).configurePages(savingPageBuilder);
    }

    @Test
    void shouldBeConfiguredForCaseIssuedState() {
        assertConfiguredForStates(State.CASE_ISSUED);
    }

    @Test
    void shouldBeConfiguredWithExpectedName() {
        assertThat(configuredEvent.getName()).isEqualTo("Resume draft application");
    }

    @Test
    void shouldBeConfiguredWithFeatureFlagAndUnsubmittedEnforcementDataShowCondition() {
        assertConfiguredShowConditions(ShowConditions.and(ShowConditions.featureFlagsEnabled(ENFORCEMENT),
            "hasUnsubmittedEnforcementData=\"Yes\""));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"PCS_SOLICITOR", "GA_CLAIMANT_SOLICITOR", "CLAIMANT"})
    void shouldGrantCrudToSolicitorRoles(UserRole userRole) {
        assertGrants(userRole, Permission.CRUD);
    }

    @Test
    void shouldGrantHistoryOnlyAccessToJudicialHistoryRoles() {
        for (UserRole role : JUDICIAL_HISTORY_ROLES) {
            assertThat(configuredEvent.getGrants().get(role))
                .as("Grants for role %s", role)
                .contains(Permission.R);
        }
    }

    @Test
    void shouldSaveAndClearDraftDataOnSubmit() {
        // Given
        EnforcementOrder enforcementOrder = EnforcementOrder.builder().build();
        PCSCase caseData = PCSCase.builder().enforcementOrder(enforcementOrder).build();

        // When
        callSubmitHandler(caseData);

        // Then
        verify(enforcementSubmitEvent).submit(any());
        verifyNoMoreInteractions(enforcementOrderService);
    }

    @Test
    void givenEnforcementFlagOn_whenStart_thenReturnCaseDataUnchanged() {
        PCSCase expectedCaseData = PCSCase.builder().build();
        PCSCase actualCaseData = callStartHandler(expectedCaseData);

        assertThat(actualCaseData).isSameAs(expectedCaseData);
    }

    @Test
    void givenEnforcementFlagOff_whenStart_thenThrowCaseAccessException() {

        when(enforcementFlagGuard.isOff()).thenReturn(true);
        doCallRealMethod().when(enforcementFlagGuard).requireOnStart();
        PCSCase caseData = PCSCase.builder().build();

        assertThatThrownBy(() -> callStartHandler(caseData))
            .isInstanceOf(CaseAccessException.class)
            .hasMessage(REFUSAL_EXPECTED_STRING);
    }

    @Test
    void givenEnforcementFlagOff_whenStart_thenDoNotSaveEnforcementOrder() {

        when(enforcementFlagGuard.isOff()).thenReturn(true);
        doCallRealMethod().when(enforcementFlagGuard).requireOnStart();
        PCSCase caseData = PCSCase.builder().build();

        Throwable thrown = catchThrowable(() -> callStartHandler(caseData));

        assertThat(thrown).isInstanceOf(CaseAccessException.class);
        verifyNoInteractions(enforcementSubmitEvent, enforcementOrderService);
    }

    @Test
    void shouldGuardMidEventsWithEnforcementFlag() {
        when(enforcementFlagGuard.isOff()).thenReturn(true);

        verify(savingPageBuilderFactory)
            .create(any(), eq(enforceTheOrder), argThat(enabled -> !enabled.getAsBoolean()));
    }
}
