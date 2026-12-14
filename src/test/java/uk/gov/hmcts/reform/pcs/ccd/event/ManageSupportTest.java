package uk.gov.hmcts.reform.pcs.ccd.event;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.FlagDetail;
import uk.gov.hmcts.ccd.sdk.type.Flags;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PartySupport;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.PartyFlagDuplicateValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.ExternalCaseFlagRoles.DEFENDANT_SUPPORT_MANAGE_ROLES;

@ExtendWith(MockitoExtension.class)
class ManageSupportTest extends BaseEventTest {

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private PartyFlagDuplicateValidator partyFlagDuplicateValidator;

    @InjectMocks
    private ManageSupport underTest;

    private final PcsCaseEntity storedCase = new PcsCaseEntity();

    @BeforeEach
    void setUp() {
        setEventUnderTest(underTest);
        lenient().when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(storedCase);
    }

    @Test
    void shouldPatchCaseFlagsInSubmitCallback() {
        // Given
        PartySupport partySupport = PartySupport.builder()
            .supportFlags(Flags.builder().details(createFlagDetails()).build())
            .build();
        PCSCase pcsCase = PCSCase.builder()
            .partySupport(List.of(ListValue.<PartySupport>builder()
                .id(UUID.randomUUID().toString())
                .value(partySupport)
                .build()))
            .build();

        // When
        callSubmitHandler(pcsCase);

        // Then
        verify(pcsCaseService).patchSupportFlags(TEST_CASE_REFERENCE, pcsCase);
    }

    @Test
    void shouldReturnDuplicateFlagErrorsWithoutSavingSupportFlags() {
        // Given
        PCSCase pcsCase = PCSCase.builder().build();
        List<String> duplicateErrors = List.of("More than one of the same flag cannot be added");
        when(partyFlagDuplicateValidator.validatePartySupportFlags(pcsCase.getPartySupport(), storedCase.getParties()))
            .thenReturn(duplicateErrors);

        // When
        SubmitResponse<State> response = callSubmitHandler(pcsCase);

        // Then
        assertThat(response.getErrors()).isEqualTo(duplicateErrors);
        verify(pcsCaseService, never()).patchSupportFlags(TEST_CASE_REFERENCE, pcsCase);
    }

    @Test
    void shouldSaveSupportFlagsWhenThereAreNoDuplicateFlagErrors() {
        // Given
        PCSCase pcsCase = PCSCase.builder().build();
        when(partyFlagDuplicateValidator.validatePartySupportFlags(pcsCase.getPartySupport(), storedCase.getParties()))
            .thenReturn(List.of());

        // When
        SubmitResponse<State> response = callSubmitHandler(pcsCase);

        // Then
        assertThat(response.getErrors()).isNullOrEmpty();
        verify(pcsCaseService).patchSupportFlags(TEST_CASE_REFERENCE, pcsCase);
    }

    @Test
    void shouldUseExternalUpdateJourney() {
        assertThat(getDisplayContextParameter("flagLauncherExternal"))
            .isEqualTo("#ARGUMENT(UPDATE,EXTERNAL)");
    }

    @Test
    void shouldConfigureOnlyTheDedicatedSupportCollection() {
        assertThat(getSubFieldIds("partySupport"))
            .containsExactly("supportFlags");
    }

    /**
     * Availability before the case is issued is a confirmed requirement, so it is asserted in its own
     * right and the whole state set is spelled out, rather than mirroring whichever helper the event
     * happens to call.
     */
    @Test
    void shouldBeAvailableBeforeTheCaseIsIssued() {
        assertThat(configuredEvent.getPreState())
            .contains(State.PENDING_CASE_ISSUED);
    }

    @Test
    void shouldBeAvailableInTheRequiredStatesAndNeverInDraft() {
        assertThat(configuredEvent.getPreState())
            .containsExactlyInAnyOrder(
                State.PENDING_CASE_ISSUED,
                State.CASE_ISSUED,
                State.CASE_PROGRESSION,
                State.CASE_STAYED,
                State.BREATHING_SPACE,
                State.JUDICIAL_REFERRAL,
                State.HEARING_READINESS,
                State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
                State.DECISION_OUTCOME,
                State.ALL_FINAL_ORDERS_ISSUED)
            .doesNotContain(State.AWAITING_SUBMISSION_TO_HMCTS);
    }

    @Test
    void shouldGrantOnlyTheDefendantLegalRepresentative() {
        assertThat(configuredEvent.getGrants().keySet())
            .containsAll(List.of(DEFENDANT_SUPPORT_MANAGE_ROLES));
        for (UserRole defendantRole : DEFENDANT_SUPPORT_MANAGE_ROLES) {
            assertThat(configuredEvent.getGrants().get(defendantRole))
                .containsExactlyInAnyOrderElementsOf(Permission.CRU);
        }
    }

    @Test
    void shouldNotGrantClaimantSideProfilesAnyExecution() {
        assertThat(configuredEvent.getGrants().keySet())
            .doesNotContain(UserRole.CLAIMANT,
                            UserRole.GA_CLAIMANT_SOLICITOR,
                            UserRole.CLAIMANT_SOLICITOR,
                            UserRole.PCS_SOLICITOR);
    }

    @Test
    void shouldNotGrantCitizenJourneyProfilesExuiManageSupport() {
        assertThat(configuredEvent.getGrants().keySet())
            .doesNotContain(UserRole.CITIZEN,
                            UserRole.DEFENDANT,
                            UserRole.DEFENDANT_SOLICITOR);
    }

    @Test
    void shouldNotGrantCreateOrUpdateToAnyProfileOutsideTheManageSet() {
        assertThat(configuredEvent.getGrants().asMap())
            .allSatisfy((userRole, permissions) -> {
                if (permissions.contains(Permission.C) || permissions.contains(Permission.U)) {
                    assertThat(userRole).isIn(List.of(DEFENDANT_SUPPORT_MANAGE_ROLES));
                }
            });
    }

    @Test
    void shouldRetainOnlyEligibleDefendantSupportInStartCallback() {
        PCSCase pcsCase = PCSCase.builder().build();

        callStartHandler(pcsCase);

        verify(pcsCaseService).retainEligibleDefendantSupport(TEST_CASE_REFERENCE, pcsCase);
    }

    @Test
    void shouldGrantHearingCentreRolesHistoryOnlyAccess() {
        assertThat(configuredEvent.getHistoryOnlyRoles())
            .contains(UserRole.HEARING_CENTRE_ADMIN.getRole(), UserRole.HEARING_CENTRE_TEAM_LEADER.getRole());
        assertThat(configuredEvent.getGrants().get(UserRole.HEARING_CENTRE_ADMIN))
            .containsExactly(Permission.R);
        assertThat(configuredEvent.getGrants().get(UserRole.HEARING_CENTRE_TEAM_LEADER))
            .containsExactly(Permission.R);
    }

    @Test
    void shouldNotConfigureALineSeparatorLabel() {
        assertThat(getEventFieldIds()).noneMatch(id -> id != null && id.contains("lineSeparator"));
    }

    private List<ListValue<FlagDetail>> createFlagDetails() {

        return List.of(
            ListValue.<FlagDetail>builder()
                .id(UUID.randomUUID().toString())
                .value(FlagDetail.builder()
                           .flagCode("RA0042")
                           .name("Reasonable adjustment")
                           .status("Inactive")
                           .flagUpdateComment("No longer needed")
                           .build())
                .build());
    }
}
