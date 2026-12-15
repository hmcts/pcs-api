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
            PCSCase pcsCase = PCSCase.builder()
                .claimMadeFor(ClaimMadeFor.A_CLIENT).clientClaimantDetails(details).build();

            assertThat(details.displayName()).isEmpty();
            assertThat(ClientClaimantDetails.forClient(pcsCase)).isEmpty();
        }
    }

    @Test
    void shouldReturnDetailsOnlyWhenTheClaimIsMadeForAClient() {
        ClientClaimantDetails details = ClientClaimantDetails.builder()
            .clientClaimantType(ClientClaimantType.INDIVIDUAL).firstName("Jo").lastName("Smith").build();

        assertThat(ClientClaimantDetails.forClient(PCSCase.builder()
            .claimMadeFor(ClaimMadeFor.A_CLIENT).clientClaimantDetails(details).build())).contains(details);
        assertThat(ClientClaimantDetails.forClient(PCSCase.builder()
            .claimMadeFor(ClaimMadeFor.LITIGATION_FRIEND).clientClaimantDetails(details).build())).isEmpty();
        assertThat(ClientClaimantDetails.forClient(PCSCase.builder()
            .claimMadeFor(ClaimMadeFor.MY_ORGANISATION).clientClaimantDetails(details).build())).isEmpty();
    }
}
