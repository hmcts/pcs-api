package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
            .clientClaimantDetails(client())
            .build();

        // When
        PCSCase result = callMidEventHandler(caseData).getData();

        // Then
        assertThat(result.getClientClaimantDetails()).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = ClaimMadeFor.class, names = {"A_CLIENT", "LITIGATION_FRIEND"})
    void shouldKeepTheClientDetailsWhenTheClaimIsForAClient(ClaimMadeFor claimMadeFor) {
        // Given
        ClientClaimantDetails client = client();
        PCSCase caseData = PCSCase.builder()
            .claimMadeFor(claimMadeFor)
            .clientClaimantDetails(client)
            .build();

        // When
        PCSCase result = callMidEventHandler(caseData).getData();

        // Then
        assertThat(result.getClientClaimantDetails()).isSameAs(client);
        assertThat(claimMadeFor.isForClient()).isTrue();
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
        assertThat(ClaimMadeFor.isForClient(ClaimMadeFor.LITIGATION_FRIEND)).isTrue();
    }
}
