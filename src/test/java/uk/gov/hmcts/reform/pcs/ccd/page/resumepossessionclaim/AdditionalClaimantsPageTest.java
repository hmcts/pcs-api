package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.AddressValidator;
import uk.gov.hmcts.reform.pcs.ccd.util.PostcodeValidator;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

class AdditionalClaimantsPageTest extends BasePageTest {

    private static final AddressUK ADDRESS = AddressUK.builder()
        .addressLine1("3 Co-owner Road").postTown("London").postCode("SW1A 1AA").build();

    @BeforeEach
    void setUp() {
        PostcodeValidator postcodeValidator = mock(PostcodeValidator.class);
        lenient().when(postcodeValidator.isValidPostcode(anyString())).thenReturn(true);
        setPageUnderTest(new AdditionalClaimantsPage(
            new AddressValidator(postcodeValidator, mock(FeatureToggleService.class))));
    }

    @Test
    void shouldAskOnlyAPrivateLandlordClaimingForAClient() {
        assertThat(event.getFields().getPageShowConditions())
            .containsEntry(AdditionalClaimantsPage.PAGE_ID,
                           "claimantTypePrivateLandlord=\"Yes\" AND claimMadeFor!=\"MY_ORGANISATION\"");
    }

    @Test
    void shouldRequireAnAnswer() {
        assertThat(callMidEventHandler(caseWith(null, null)).getErrorMessageOverride())
            .isEqualTo("Select whether there are any other claimants");
    }

    @Test
    void shouldRequireAClaimantOnYes() {
        assertThat(callMidEventHandler(caseWith(VerticalYesNo.YES, List.of())).getErrorMessageOverride())
            .isEqualTo("Add at least one other claimant, or select \"No\"");
    }

    @Test
    void shouldNameTheClaimantByPositionInEachError() {
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseWith(VerticalYesNo.YES, List.of(
            item(AdditionalClaimantDetails.builder().claimantType(AdditionalClaimantType.INDIVIDUAL)
                     .firstName("Pat").lastName("Jones").address(ADDRESS).build()),
            item(AdditionalClaimantDetails.builder().claimantType(AdditionalClaimantType.INDIVIDUAL)
                     .address(AddressUK.builder().build()).build()),
            item(AdditionalClaimantDetails.builder().claimantType(AdditionalClaimantType.ORGANISATION)
                     .address(ADDRESS).build()),
            item(AdditionalClaimantDetails.builder().address(ADDRESS).build()))));

        assertThat(response.getErrorMessageOverride().split("\n")).containsExactly(
            "Enter the first name for additional claimant 2",
            "Enter the last name for additional claimant 2",
            "Town or City is required for additional claimant 2",
            "Postcode is required for additional claimant 2",
            "Enter the company or organisation name for additional claimant 3",
            "Select whether additional claimant 4 is an individual or a registered company");
    }

    @Test
    void shouldDropTheOtherClaimantsOnNo() {
        PCSCase caseData = caseWith(VerticalYesNo.NO, List.of(item(AdditionalClaimantDetails.builder()
            .claimantType(AdditionalClaimantType.INDIVIDUAL).firstName("Pat").lastName("Jones").address(ADDRESS)
            .build())));

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        assertThat(response.getErrorMessageOverride()).isNull();
        assertThat(response.getData().privateLandlordClaim().getAdditionalClaimants()).isNull();
    }

    @Test
    void shouldDropTheOtherKindOfName() {
        AdditionalClaimantDetails company = AdditionalClaimantDetails.builder()
            .claimantType(AdditionalClaimantType.ORGANISATION).organisationName("Acme Lettings Ltd")
            .firstName("Pat").lastName("Jones").address(ADDRESS).build();

        callMidEventHandler(caseWith(VerticalYesNo.YES, List.of(item(company))));

        assertThat(company.getFirstName()).isNull();
        assertThat(company.getLastName()).isNull();
        assertThat(company.getOrganisationName()).isEqualTo("Acme Lettings Ltd");
        assertThat(company.displayName()).isEqualTo("Acme Lettings Ltd");
    }

    private static PCSCase caseWith(VerticalYesNo answer, List<ListValue<AdditionalClaimantDetails>> claimants) {
        return PCSCase.builder()
            .privateLandlordClaim(PrivateLandlordClaim.builder()
                                      .hasAdditionalClaimants(answer)
                                      .additionalClaimants(claimants)
                                      .build())
            .build();
    }

    private static ListValue<AdditionalClaimantDetails> item(AdditionalClaimantDetails details) {
        return ListValue.<AdditionalClaimantDetails>builder().value(details).build();
    }

}
