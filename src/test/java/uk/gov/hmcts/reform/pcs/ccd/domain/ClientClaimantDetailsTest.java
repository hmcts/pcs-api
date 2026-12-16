package uk.gov.hmcts.reform.pcs.ccd.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ClientClaimantDetailsTest {

    @Test
    void shouldNameAnIndividualByFirstAndLastName() {
        ClientClaimantDetails details = ClientClaimantDetails.builder()
            .clientClaimantType(ClientClaimantType.INDIVIDUAL).firstName("Jo").lastName("Smith").build();

        assertThat(details.displayName()).isEqualTo("Jo Smith");
    }

    @Test
    void shouldNameAnOrganisationByItsName() {
        ClientClaimantDetails details = ClientClaimantDetails.builder()
            .clientClaimantType(ClientClaimantType.ORGANISATION).organisationName("Acme Ltd").build();

        assertThat(details.displayName()).isEqualTo("Acme Ltd");
    }

    @Test
    void shouldTreatDetailsWithNoTypeOrBlankNamesAsAbsent() {
        ClientClaimantDetails noType = ClientClaimantDetails.builder().firstName("Jo").lastName("Smith").build();
        ClientClaimantDetails blank = ClientClaimantDetails.builder()
            .clientClaimantType(ClientClaimantType.INDIVIDUAL).firstName(" ").lastName("").build();
        ClientClaimantDetails blankOrg = ClientClaimantDetails.builder()
            .clientClaimantType(ClientClaimantType.ORGANISATION).organisationName("  ").build();

        for (ClientClaimantDetails details : new ClientClaimantDetails[] {noType, blank, blankOrg}) {
            assertThat(details.displayName()).isEmpty();
            assertThat(ClientClaimantDetails.forClient(claimFor(ClaimMadeFor.A_CLIENT, details))).isEmpty();
        }
    }

    @Test
    void shouldReturnDetailsOnlyWhenTheClaimIsMadeForAClient() {
        ClientClaimantDetails details = ClientClaimantDetails.builder()
            .clientClaimantType(ClientClaimantType.INDIVIDUAL).firstName("Jo").lastName("Smith").build();

        assertThat(ClientClaimantDetails.forClient(claimFor(ClaimMadeFor.A_CLIENT, details))).contains(details);
        assertThat(ClientClaimantDetails.forClient(claimFor(ClaimMadeFor.LITIGATION_FRIEND, details))).isEmpty();
        assertThat(ClientClaimantDetails.forClient(claimFor(ClaimMadeFor.MY_ORGANISATION, details))).isEmpty();
    }

    private static PCSCase claimFor(ClaimMadeFor claimMadeFor, ClientClaimantDetails details) {
        return PCSCase.builder()
            .claimMadeFor(claimMadeFor)
            .privateLandlordClaim(PrivateLandlordClaim.builder().clientClaimantDetails(details).build())
            .build();
    }
}
