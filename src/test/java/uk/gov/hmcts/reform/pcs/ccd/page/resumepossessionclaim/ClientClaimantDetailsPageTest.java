package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.AddressValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.PossessiveNameService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClientClaimantDetailsPageTest extends BasePageTest {

    private static final AddressUK ADDRESS = AddressUK.builder()
        .addressLine1("1 Client Street")
        .postTown("London")
        .postCode("SW1A 1AA")
        .build();

    @Mock
    private AddressValidator addressValidator;
    @Mock
    private PossessiveNameService possessiveNameService;

    @BeforeEach
    void setUp() {
        setPageUnderTest(new ClientClaimantDetailsPage(addressValidator, possessiveNameService));
    }

    @Test
    void shouldShowOnlyWithTheFlagOnForAClient() {
        assertThat(event.getFields().getPageShowConditions())
            .containsEntry(ClientClaimantDetailsPage.PAGE_ID,
                           "featureFlags.lrPrivateLandlordMakeAClaimEnabled=\"YES\""
                               + " AND claimMadeFor=\"A_CLIENT\"");
    }

    @Test
    void shouldKeepAnIndividualsNameDropTheOrganisationNameAndSetThePossessive() {
        // Given
        when(addressValidator.validateAddressFields(ADDRESS, "the claimant")).thenReturn(List.of());
        when(possessiveNameService.applyApostrophe("Jo Smith")).thenReturn("Jo Smith’s");
        PCSCase caseData = caseWith(ClientClaimantDetails.builder()
                                        .clientClaimantType(ClientClaimantType.INDIVIDUAL)
                                        .firstName("Jo")
                                        .lastName("Smith")
                                        .organisationName("Old Ltd")
                                        .registeredAddress(ADDRESS)
                                        .build());

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getErrorMessageOverride()).isNull();
        ClientClaimantDetails client = response.getData().privateLandlordClaim().getClientClaimantDetails();
        assertThat(client.getOrganisationName()).isNull();
        assertThat(client.getFirstName()).isEqualTo("Jo");
        assertThat(response.getData().getClaimantCircumstances().getClaimantNamePossessiveForm())
            .isEqualTo("Jo Smith’s");
    }

    @Test
    void shouldKeepAnOrganisationsNameAndDropTheIndividualsName() {
        // Given
        when(addressValidator.validateAddressFields(ADDRESS, "the claimant")).thenReturn(List.of());
        when(possessiveNameService.applyApostrophe("Acme Lettings Ltd")).thenReturn("Acme Lettings Ltd’s");
        PCSCase caseData = caseWith(ClientClaimantDetails.builder()
                                        .clientClaimantType(ClientClaimantType.ORGANISATION)
                                        .firstName("Jo")
                                        .lastName("Smith")
                                        .organisationName("Acme Lettings Ltd")
                                        .registeredAddress(ADDRESS)
                                        .build());
        caseData.setClaimantCircumstances(ClaimantCircumstances.builder().build());

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        ClientClaimantDetails client = response.getData().privateLandlordClaim().getClientClaimantDetails();
        assertThat(client.getFirstName()).isNull();
        assertThat(client.getLastName()).isNull();
        assertThat(client.getOrganisationName()).isEqualTo("Acme Lettings Ltd");
        assertThat(response.getData().getClaimantCircumstances().getClaimantNamePossessiveForm())
            .isEqualTo("Acme Lettings Ltd’s");
    }

    @Test
    void shouldRequireTheIndividualsNamesAndReportAddressErrors() {
        // Given
        when(addressValidator.validateAddressFields(ADDRESS, "the claimant"))
            .thenReturn(List.of("Town or City is required for the claimant"));
        PCSCase caseData = caseWith(ClientClaimantDetails.builder()
                                        .clientClaimantType(ClientClaimantType.INDIVIDUAL)
                                        .firstName(" ")
                                        .registeredAddress(ADDRESS)
                                        .build());

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getErrorMessageOverride()).isEqualTo(String.join(
            "\n",
            ClientClaimantDetailsPage.FIRST_NAME_REQUIRED,
            ClientClaimantDetailsPage.LAST_NAME_REQUIRED,
            "Town or City is required for the claimant"
        ));
        verifyNoInteractions(possessiveNameService);
    }

    @Test
    void shouldRequireTheOrganisationNameAndTheAddress() {
        // Given
        PCSCase caseData = caseWith(ClientClaimantDetails.builder()
                                        .clientClaimantType(ClientClaimantType.ORGANISATION)
                                        .build());

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getErrorMessageOverride()).isEqualTo(
            ClientClaimantDetailsPage.ORGANISATION_NAME_REQUIRED + "\n" + ClientClaimantDetailsPage.ADDRESS_REQUIRED);
        verifyNoInteractions(addressValidator);
    }

    @Test
    void shouldRequireTheBuildingAndStreet() {
        // Given
        AddressUK noBuilding = AddressUK.builder().postTown("London").postCode("SW1A 1AA").build();
        when(addressValidator.validateAddressFields(noBuilding, "the claimant")).thenReturn(List.of());
        PCSCase caseData = caseWith(ClientClaimantDetails.builder()
                                        .clientClaimantType(ClientClaimantType.ORGANISATION)
                                        .organisationName("Acme Lettings Ltd")
                                        .registeredAddress(noBuilding)
                                        .build());

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getErrorMessageOverride())
            .isEqualTo(ClientClaimantDetailsPage.BUILDING_AND_STREET_REQUIRED);
    }

    @Test
    void shouldRequireTheKindOfClaimant() {
        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseWith(null));

        // Then
        assertThat(response.getErrorMessageOverride()).isEqualTo(ClientClaimantDetailsPage.CLAIMANT_TYPE_REQUIRED);
    }

    private static PCSCase caseWith(ClientClaimantDetails client) {
        return PCSCase.builder()
            .claimMadeFor(ClaimMadeFor.A_CLIENT)
            .privateLandlordClaim(PrivateLandlordClaim.builder().clientClaimantDetails(client).build())
            .build();
    }

}
