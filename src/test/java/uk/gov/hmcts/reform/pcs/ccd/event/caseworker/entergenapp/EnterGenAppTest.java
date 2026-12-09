package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.entergenapp;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.DynamicList;
import uk.gov.hmcts.ccd.sdk.type.DynamicListElement;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.EnterGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.EnterGenAppType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.event.BaseEventTest;
import uk.gov.hmcts.reform.pcs.ccd.page.caseworker.entergenapp.ApplicationDetails;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.genapp.GenAppService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.ccd.util.ConfirmationPanelBuilder;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState.GEN_APP_ISSUED;

@ExtendWith(MockitoExtension.class)
class EnterGenAppTest extends BaseEventTest {

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private PartyService partyService;
    @Mock
    private PcsCaseEntity pcsCaseEntity;
    @Mock
    private ClaimEntity claimEntity;
    @Mock
    private ApplicationDetails applicationDetails;
    @Mock
    private GenAppService genAppService;
    @Mock
    private ConfirmationPanelBuilder confirmationPanelBuilder;
    @Mock
    private FeatureToggleService featureToggleService;

    @BeforeEach
    void setUp() {
        EnterGenApp enterGenApp = new EnterGenApp(pcsCaseService, partyService, genAppService, applicationDetails,
                                                  confirmationPanelBuilder, featureToggleService);
        setEventUnderTest(enterGenApp);
    }

    @Test
    void shouldBeConfiguredForLiveCaseStatesOnly() {
        assertConfiguredForStates(
            State.CASE_ISSUED,
            State.CASE_PROGRESSION,
            State.CASE_STAYED,
            State.BREATHING_SPACE,
            State.JUDICIAL_REFERRAL,
            State.HEARING_READINESS,
            State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
            State.DECISION_OUTCOME,
            State.ALL_FINAL_ORDERS_ISSUED
        );
    }

    @Test
    void shouldBuildApplicantPartyListFromClaimantAndDefendants() {
        // Given
        UUID claimantId = UUID.randomUUID();
        UUID defendant1Id = UUID.randomUUID();
        UUID defendant2Id = UUID.randomUUID();
        UUID underlesseeId = UUID.randomUUID();

        PartyEntity claimant = PartyEntity.builder()
            .id(claimantId)
            .firstName("John")
            .lastName("Smith")
            .nameKnown(VerticalYesNo.YES)
            .build();

        PartyEntity defendant1 = PartyEntity.builder()
            .id(defendant1Id)
            .firstName("Jane")
            .lastName("Doe")
            .nameKnown(VerticalYesNo.YES)
            .build();

        PartyEntity defendant2 = PartyEntity.builder()
            .id(defendant2Id)
            .nameKnown(VerticalYesNo.NO)
            .build();

        PartyEntity removedDefendant = PartyEntity.builder()
            .id(UUID.randomUUID())
            .firstName("Robert")
            .lastName("Removed")
            .nameKnown(VerticalYesNo.YES)
            .removed(true)
            .build();

        PartyEntity underlesseeOrMortgagee = PartyEntity.builder()
            .id(underlesseeId)
            .orgName("Bank Ltd")
            .build();

        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(pcsCaseEntity.getClaims()).thenReturn(List.of(claimEntity));
        when(claimEntity.getClaimParties()).thenReturn(List.of(
            ClaimPartyEntity.builder().party(claimant).role(PartyRole.CLAIMANT).rank(1).build(),
            ClaimPartyEntity.builder().party(defendant1).role(PartyRole.DEFENDANT).rank(1).build(),
            ClaimPartyEntity.builder().party(defendant2).role(PartyRole.DEFENDANT).rank(2).build(),
            ClaimPartyEntity.builder().party(removedDefendant).role(PartyRole.DEFENDANT).rank(3).build(),
            ClaimPartyEntity.builder().party(underlesseeOrMortgagee).role(PartyRole.UNDERLESSEE_OR_MORTGAGEE)
                .rank(1).build()
        ));

        when(partyService.getPartyName(claimant)).thenReturn("John Smith");
        when(partyService.getPartyName(defendant1)).thenReturn("Jane Doe");
        when(partyService.getPartyLabel(claimEntity, claimantId)).thenReturn("Claimant 1");
        when(partyService.getPartyLabel(claimEntity, defendant1Id)).thenReturn("Defendant 1");
        when(partyService.getPartyLabel(claimEntity, defendant2Id)).thenReturn("Defendant 2");
        when(featureToggleService.isEnabled(FeatureFlag.DEFENDANT_GENERAL_APPLICATIONS_R_2)).thenReturn(false);

        PCSCase caseData = PCSCase.builder()
            .enterGenAppRequest(EnterGenAppRequest.builder().build())
            .build();

        // When
        PCSCase result = callStartHandler(caseData);

        // Then
        List<DynamicListElement> listItems = result.getPartyRadioList().getListItems();

        assertThat(listItems).containsExactly(
            DynamicListElement.builder().code(claimantId).label("John Smith - Claimant 1").build(),
            DynamicListElement.builder().code(defendant1Id).label("Jane Doe - Defendant 1").build(),
            DynamicListElement.builder().code(defendant2Id).label("Person unknown - Defendant 2").build()
        );
    }

    @Test
    void shouldExcludeSuspendApplicationTypeWhenDefendantGeneralApplicationsR2IsDisabled() {
        // Given
        givenCaseWithClaimParties(List.of());
        when(featureToggleService.isEnabled(FeatureFlag.DEFENDANT_GENERAL_APPLICATIONS_R_2)).thenReturn(false);

        // When
        PCSCase result = callStartHandler(PCSCase.builder().build());

        // Then
        assertThat(result.getEnterGenAppRequest().getApplicationTypeOptionList().getListItems())
            .extracting(DynamicStringListElement::getCode)
            .containsExactly(
                EnterGenAppType.ADJOURN.name(),
                EnterGenAppType.SET_ASIDE.name(),
                EnterGenAppType.SOMETHING_ELSE.name()
            );
    }

    @Test
    void shouldIncludeSuspendApplicationTypeWhenDefendantGeneralApplicationsR2IsEnabled() {
        // Given
        givenCaseWithClaimParties(List.of());
        when(featureToggleService.isEnabled(FeatureFlag.DEFENDANT_GENERAL_APPLICATIONS_R_2)).thenReturn(true);

        // When
        PCSCase result = callStartHandler(PCSCase.builder().build());

        // Then
        assertThat(result.getEnterGenAppRequest().getApplicationTypeOptionList().getListItems())
            .extracting(DynamicStringListElement::getCode)
            .containsExactly(
                EnterGenAppType.SUSPEND.name(),
                EnterGenAppType.ADJOURN.name(),
                EnterGenAppType.SET_ASIDE.name(),
                EnterGenAppType.SOMETHING_ELSE.name()
            );
    }

    private void givenCaseWithClaimParties(List<ClaimPartyEntity> claimParties) {
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(pcsCaseEntity.getClaims()).thenReturn(List.of(claimEntity));
        when(claimEntity.getClaimParties()).thenReturn(claimParties);
    }

    @Test
    void shouldCreateGenAppEntityOnSubmit() {
        // Given
        UUID applicantPartyId = UUID.randomUUID();
        PartyEntity applicantParty = mock(PartyEntity.class);

        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(partyService.getPartyEntityByEntityId(applicantPartyId, TEST_CASE_REFERENCE))
            .thenReturn(applicantParty);

        EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder().build();

        DynamicList partyRadioList = DynamicList.builder()
            .value(DynamicListElement.builder().code(applicantPartyId).build())
            .build();

        PCSCase caseData = PCSCase.builder()
            .enterGenAppRequest(enterGenAppRequest)
            .partyRadioList(partyRadioList)
            .build();

        String confirmationPanelMarkup = "confirmation panel markup";
        when(confirmationPanelBuilder
                 .buildStandardConfirmationPanel("Application entered", caseData, TEST_CASE_REFERENCE))
            .thenReturn(confirmationPanelMarkup);


        // When
        SubmitResponse<State> response = callSubmitHandler(caseData);

        // Then
        verify(genAppService)
            .createGenAppEntity(caseData, pcsCaseEntity, applicantParty, GEN_APP_ISSUED);
        assertThat(response.getConfirmationBody()).contains(confirmationPanelMarkup);
    }

}
