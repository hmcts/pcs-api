package uk.gov.hmcts.reform.pcs.ccd.page.paperscan;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import static org.assertj.core.api.Assertions.assertThat;

class ClaimantTypeOptionsTest {

    @Test
    void shouldOfferEveryTypeUntilTheCountryIsKnown() {
        assertThat(ClaimantTypeOptions.forCountry(null, null).getListItems())
            .extracting(DynamicStringListElement::getCode)
            .containsExactly("PRIVATE_LANDLORD", "PROVIDER_OF_SOCIAL_HOUSING", "COMMUNITY_LANDLORD",
                             "MORTGAGE_LENDER", "OTHER");
    }

    @Test
    void shouldOfferOnlyTheTypesThatApplyInEngland() {
        assertThat(ClaimantTypeOptions.forCountry(LegislativeCountry.ENGLAND, null).getListItems())
            .extracting(DynamicStringListElement::getCode)
            .containsExactly("PRIVATE_LANDLORD", "PROVIDER_OF_SOCIAL_HOUSING", "MORTGAGE_LENDER", "OTHER");
    }

    @Test
    void shouldKeepTheChosenTypeWhenItStillApplies() {
        // Given
        DynamicStringList previous = ClaimantTypeOptions.forCountry(null, null);
        previous.setValue(DynamicStringListElement.builder().code("PRIVATE_LANDLORD").label("x").build());

        // When
        DynamicStringList wales = ClaimantTypeOptions.forCountry(LegislativeCountry.WALES, previous);

        // Then
        assertThat(wales.getValueCode()).isEqualTo("PRIVATE_LANDLORD");
    }

    @Test
    void shouldDropTheChosenTypeWhenItNoLongerApplies() {
        // Given
        DynamicStringList previous = ClaimantTypeOptions.forCountry(null, null);
        previous.setValue(DynamicStringListElement.builder().code("PROVIDER_OF_SOCIAL_HOUSING").label("x").build());

        // When
        DynamicStringList wales = ClaimantTypeOptions.forCountry(LegislativeCountry.WALES, previous);

        // Then
        assertThat(wales.getValue()).isNull();
    }
}
