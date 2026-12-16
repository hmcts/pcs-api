package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;

import static org.assertj.core.api.Assertions.assertThat;

class ClaimMadeForPageTest extends BasePageTest {

    @BeforeEach
    void setUp() {
        setPageUnderTest(new ClaimMadeForPage());
    }

    @Test
    void shouldShowOnlyWhenTheLegalRepPrivateLandlordFlagIsOn() {
        assertThat(event.getFields().getPageShowConditions())
            .containsEntry(ClaimMadeForPage.PAGE_ID, "featureFlags.lrPrivateLandlordMakeAClaimEnabled=\"YES\"");
    }

    @Test
    void shouldOfferTheThreeAnswersInTheAgreedWording() {
        assertThat(ClaimMadeFor.values())
            .extracting(ClaimMadeFor::getLabel)
            .containsExactly(
                "My organisation - I’m authorised to act for the Company",
                "A Client - I’m their solicitor",
                "I’m the Litigation Friend"
            );
    }

    @Test
    void shouldDropTheClientDetailsWhenTheClaimIsForMyOrganisation() {
        // Given
        PCSCase caseData = PCSCase.builder()
            .claimMadeFor(ClaimMadeFor.MY_ORGANISATION)
            .privateLandlordClaim(PrivateLandlordClaim.builder().clientClaimantDetails(client()).build())
            .build();

        // When
        PCSCase result = callMidEventHandler(caseData).getData();

        // Then
        assertThat(result.privateLandlordClaim().getClientClaimantDetails()).isNull();
    }

    @Test
    void shouldKeepTheClientDetailsWhenTheClaimIsForAClient() {
        // Given
        ClientClaimantDetails client = client();
        PCSCase caseData = PCSCase.builder()
            .claimMadeFor(ClaimMadeFor.A_CLIENT)
            .privateLandlordClaim(PrivateLandlordClaim.builder().clientClaimantDetails(client).build())
            .build();

        // When
        PCSCase result = callMidEventHandler(caseData).getData();

        // Then
        assertThat(result.privateLandlordClaim().getClientClaimantDetails()).isSameAs(client);
        assertThat(ClaimMadeFor.A_CLIENT.isForClient()).isTrue();
    }

    private static ClientClaimantDetails client() {
        return ClientClaimantDetails.builder()
            .clientClaimantType(ClientClaimantType.INDIVIDUAL)
            .firstName("Jo")
            .lastName("Smith")
            .build();
    }


    @Test
    void shouldTreatNoSelectionAsNotForAClient() {
        assertThat(ClaimMadeFor.isForClient(null)).isFalse();
        assertThat(ClaimMadeFor.isForClient(ClaimMadeFor.MY_ORGANISATION)).isFalse();
        assertThat(ClaimMadeFor.isForClient(ClaimMadeFor.A_CLIENT)).isTrue();
        assertThat(ClaimMadeFor.isForClient(ClaimMadeFor.LITIGATION_FRIEND)).isFalse();
    }
}
