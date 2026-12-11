package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.manageparty;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.server.ResponseStatusException;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.DynamicList;
import uk.gov.hmcts.ccd.sdk.type.DynamicListElement;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.AddPartyDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.ManagePartyOptions;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.PartyType;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.RemovePartyDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.UpdatePartyDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.caseworker.manageparty.AddPartyService;
import uk.gov.hmcts.reform.pcs.ccd.service.caseworker.manageparty.RemovePartyService;
import uk.gov.hmcts.reform.pcs.ccd.service.caseworker.manageparty.UpdatePartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.ConfirmationPanelBuilder;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubmitEventHandlerTest {

    private static final long TEST_CASE_REFERENCE = 1234L;

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private AddPartyService addPartyService;
    @Mock
    private UpdatePartyService updatePartyService;
    @Mock
    private RemovePartyService removePartyService;
    @Mock
    private ConfirmationPanelBuilder confirmationPanelBuilder;

    private SubmitEventHandler underTest;

    @BeforeEach
    void setUp() {
        underTest = new SubmitEventHandler(
            pcsCaseService, addPartyService, updatePartyService, removePartyService, confirmationPanelBuilder);
    }

    @ParameterizedTest
    @MethodSource("addConfirmationPageScenarios")
    void shouldBuildAddConfirmationPage(AddPartyDetails partyDetails, UUID actingForPartyId,
                                         String expectedPartyDescription) {
        // Given
        ClaimEntity mainClaim = ClaimEntity.builder().build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().claims(List.of(mainClaim)).build();
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        AddressUK propertyAddress = AddressUK.builder().addressLine1("1 Test Street").build();

        PCSCase caseData = PCSCase.builder()
            .addPartyDetails(partyDetails)
            .propertyAddress(propertyAddress)
            .caseNameHmctsInternal("Smith v Jones")
            .build();

        String confirmationPanelMarkup = stubConfirmationPanelBuilder();

        EventPayload<PCSCase, State> eventPayload = new EventPayload<>(TEST_CASE_REFERENCE, caseData, null);

        // When
        SubmitResponse<State> response = underTest.submit(eventPayload);

        // Then
        verify(addPartyService).addParty(partyDetails, pcsCaseEntity, mainClaim, actingForPartyId);

        verify(confirmationPanelBuilder)
            .buildStandardConfirmationPanel(expectedPartyDescription + " added", caseData, TEST_CASE_REFERENCE);

        assertThat(response.getConfirmationBody())
            .contains(confirmationPanelMarkup);
    }

    @ParameterizedTest
    @MethodSource("updateConfirmationPageScenarios")
    void shouldBuildUpdateConfirmationPage(PartyType partyType, String expectedPartyDescription) {
        // Given
        UpdatePartyDetails updatePartyDetails = UpdatePartyDetails.builder()
            .partyType(partyType)
            .build();

        AddPartyDetails partyDetails = AddPartyDetails.builder()
            .managePartyOptions(ManagePartyOptions.UPDATE)
            .build();

        AddressUK propertyAddress = AddressUK.builder().addressLine1("1 Test Street").build();

        PCSCase caseData = PCSCase.builder()
            .addPartyDetails(partyDetails)
            .updatePartyDetails(updatePartyDetails)
            .propertyAddress(propertyAddress)
            .caseNameHmctsInternal("Smith v Jones")
            .build();

        String confirmationPanelMarkup = stubConfirmationPanelBuilder();

        EventPayload<PCSCase, State> eventPayload = new EventPayload<>(TEST_CASE_REFERENCE, caseData, null);

        // When
        SubmitResponse<State> response = underTest.submit(eventPayload);

        // Then
        verify(updatePartyService).updateParty(updatePartyDetails, TEST_CASE_REFERENCE);

        verify(confirmationPanelBuilder)
            .buildStandardConfirmationPanel(expectedPartyDescription + " details updated",
                                            caseData, TEST_CASE_REFERENCE);

        assertThat(response.getConfirmationBody())
            .contains(confirmationPanelMarkup);
    }

    @ParameterizedTest
    @MethodSource("partyConflicts")
    void shouldReturnHttpConflictWhenTheSelectedPartyHasChanged(OptimisticLockingFailureException conflict) {
        // Given
        UpdatePartyDetails details = UpdatePartyDetails.builder()
            .partyToUpdate(DynamicList.builder()
                .value(DynamicListElement.builder().code(UUID.randomUUID()).build()).build())
            .build();
        PCSCase caseData = PCSCase.builder()
            .addPartyDetails(AddPartyDetails.builder().managePartyOptions(ManagePartyOptions.UPDATE).build())
            .updatePartyDetails(details)
            .build();
        doThrow(conflict).when(updatePartyService).updateParty(details, TEST_CASE_REFERENCE);

        // When / Then
        assertThatThrownBy(() -> underTest.submit(new EventPayload<>(TEST_CASE_REFERENCE, caseData, null)))
            .isInstanceOfSatisfying(ResponseStatusException.class, exception -> {
                assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                assertThat(exception.getCause()).isSameAs(conflict);
            });
        verifyNoInteractions(confirmationPanelBuilder, addPartyService, removePartyService);
    }

    private static Stream<OptimisticLockingFailureException> partyConflicts() {
        return Stream.of(
            new OptimisticLockingFailureException("Party changed"),
            new ObjectOptimisticLockingFailureException(Object.class, UUID.randomUUID())
        );
    }

    @Test
    void shouldPropagateUnexpectedPartyUpdateFailure() {
        // Given
        UpdatePartyDetails details = UpdatePartyDetails.builder().build();
        PCSCase caseData = PCSCase.builder()
            .addPartyDetails(AddPartyDetails.builder().managePartyOptions(ManagePartyOptions.UPDATE).build())
            .updatePartyDetails(details)
            .build();
        var failure = new IllegalArgumentException("Invalid party update");
        doThrow(failure).when(updatePartyService).updateParty(details, TEST_CASE_REFERENCE);

        // When / Then
        assertThatThrownBy(() -> underTest.submit(new EventPayload<>(TEST_CASE_REFERENCE, caseData, null)))
            .isSameAs(failure);
        verifyNoInteractions(confirmationPanelBuilder, addPartyService, removePartyService);
    }

    @ParameterizedTest
    @MethodSource("removeConfirmationPageScenarios")
    void shouldBuildRemoveConfirmationPage(PartyRole partyRole, String partyName, String expectedPartyDescription) {
        // Given
        AddPartyDetails partyDetails = AddPartyDetails.builder()
            .managePartyOptions(ManagePartyOptions.REMOVE_PARTY)
            .build();
        RemovePartyDetails removePartyDetails = RemovePartyDetails.builder().build();

        when(removePartyService.removeParty(removePartyDetails, TEST_CASE_REFERENCE))
            .thenReturn(new RemovePartyService.RemovedParty(partyName, partyRole, partyRole.name()));

        PCSCase caseData = PCSCase.builder()
            .addPartyDetails(partyDetails)
            .removePartyDetails(removePartyDetails)
            .featureFlags(FeatureFlags.builder().release1dot4Enabled(VerticalYesNo.YES).build())
            .caseNameHmctsInternal("Smith v Jones")
            .build();

        String confirmationPanelMarkup = stubConfirmationPanelBuilder();

        EventPayload<PCSCase, State> eventPayload = new EventPayload<>(TEST_CASE_REFERENCE, caseData, null);

        // When
        SubmitResponse<State> response = underTest.submit(eventPayload);

        // Then
        verify(removePartyService).removeParty(removePartyDetails, TEST_CASE_REFERENCE);

        verify(confirmationPanelBuilder)
            .buildStandardConfirmationPanel(expectedPartyDescription + " removed", caseData, TEST_CASE_REFERENCE);

        assertThat(response.getConfirmationBody())
            .contains(confirmationPanelMarkup);
    }

    @Test
    void shouldNotRemovePartyWhenRelease14IsDisabled() {
        // Given
        AddPartyDetails partyDetails = AddPartyDetails.builder()
            .managePartyOptions(ManagePartyOptions.REMOVE_PARTY)
            .build();

        PCSCase caseData = PCSCase.builder()
            .addPartyDetails(partyDetails)
            .featureFlags(FeatureFlags.builder().release1dot4Enabled(VerticalYesNo.NO).build())
            .build();
        EventPayload<PCSCase, State> eventPayload = new EventPayload<>(TEST_CASE_REFERENCE, caseData, null);

        // When
        SubmitResponse<State> response = underTest.submit(eventPayload);

        // Then
        assertThat(response.getConfirmationBody()).isNull();
        verifyNoInteractions(removePartyService);
    }

    private static Stream<Arguments> removeConfirmationPageScenarios() {
        return Stream.of(
            Arguments.of(PartyRole.CLAIMANT, "Treetops Housing", "Claimant Treetops Housing"),
            Arguments.of(PartyRole.DEFENDANT, "Billy Wright", "Defendant Billy Wright")
        );
    }

    private static Stream<Arguments> updateConfirmationPageScenarios() {
        return Stream.of(
            Arguments.of(PartyType.CLAIMANT, "Claimant's"),
            Arguments.of(PartyType.DEFENDANT, "Defendant's")
        );
    }

    private static Stream<Arguments> addConfirmationPageScenarios() {
        UUID actingForPartyId = UUID.randomUUID();
        DynamicList partyRadioList = DynamicList.builder()
            .value(DynamicListElement.builder().code(actingForPartyId).label("Jane Doe - Claimant 1").build())
            .build();

        return Stream.of(
            Arguments.of(
                AddPartyDetails.builder()
                    .managePartyOptions(ManagePartyOptions.ADD_PARTY)
                    .addPartyType(PartyType.CLAIMANT)
                    .claimantFirstName("Jane")
                    .claimantLastName("Doe")
                    .build(),
                null,
                "Claimant Jane Doe"
            ),
            Arguments.of(
                AddPartyDetails.builder()
                    .managePartyOptions(ManagePartyOptions.ADD_PARTY)
                    .addPartyType(PartyType.DEFENDANT)
                    .firstName("John")
                    .lastName("Smith")
                    .build(),
                null,
                "Defendant John Smith"
            ),
            Arguments.of(
                AddPartyDetails.builder()
                    .managePartyOptions(ManagePartyOptions.ADD_PARTY)
                    .addPartyType(PartyType.LITIGATION_FRIEND)
                    .litigationFriendOrganisationName("Acme Ltd")
                    .litigationFriendFirstName("Bob")
                    .litigationFriendLastName("Jones")
                    .partyRadioList(partyRadioList)
                    .build(),
                actingForPartyId,
                "Litigation friend Bob Jones"
            )
        );
    }

    private String stubConfirmationPanelBuilder() {
        String confirmationPanelMarkup = "confirmation panel markup";
        when(confirmationPanelBuilder
                 .buildStandardConfirmationPanel(anyString(), any(PCSCase.class), anyLong()))
            .thenReturn(confirmationPanelMarkup);

        return confirmationPanelMarkup;
    }

}
