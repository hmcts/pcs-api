package uk.gov.hmcts.reform.pcs.ccd.service.refdata;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import static org.assertj.core.api.Assertions.assertThat;

class ClaimTypeKeyMapperTest {

    @Test
    void shouldMapPrivateLandlordByCountry() {
        assertThat(ClaimTypeKeyMapper.keyFor(ClaimantType.PRIVATE_LANDLORD, LegislativeCountry.ENGLAND, null))
            .contains("AAA3-PLD");
        assertThat(ClaimTypeKeyMapper.keyFor(ClaimantType.PRIVATE_LANDLORD, LegislativeCountry.WALES, null))
            .contains("AAA3-WPL");
    }

    @Test
    void shouldMapSocialLandlordAndMortgage() {
        assertThat(ClaimTypeKeyMapper.keyFor(ClaimantType.PROVIDER_OF_SOCIAL_HOUSING, LegislativeCountry.ENGLAND, null))
            .contains("AAA3-SLD");
        assertThat(ClaimTypeKeyMapper.keyFor(ClaimantType.COMMUNITY_LANDLORD, LegislativeCountry.WALES, null))
            .contains("AAA3-WSL");
        assertThat(ClaimTypeKeyMapper.keyFor(ClaimantType.MORTGAGE_LENDER, LegislativeCountry.ENGLAND, null))
            .contains("AAA3-MOR");
    }

    @Test
    void shouldReturnEmptyForTrespassClaim() {
        assertThat(ClaimTypeKeyMapper.keyFor(ClaimantType.PRIVATE_LANDLORD, LegislativeCountry.ENGLAND,
            VerticalYesNo.YES)).isEmpty();
    }

    @Test
    void shouldReturnEmptyForUnmappedOrMissingInputs() {
        assertThat(ClaimTypeKeyMapper.keyFor(ClaimantType.OTHER, LegislativeCountry.ENGLAND, null)).isEmpty();
        assertThat(ClaimTypeKeyMapper.keyFor(null, LegislativeCountry.ENGLAND, null)).isEmpty();
        assertThat(ClaimTypeKeyMapper.keyFor(ClaimantType.PRIVATE_LANDLORD, null, null)).isEmpty();
    }

    @Test
    void shouldReturnEmptyForUnconfirmedCrossCountryCombos() {
        // Only the production-confirmed country combos are mapped; see NULLED_KEYS_HDPI-8826 note.
        assertThat(ClaimTypeKeyMapper.keyFor(ClaimantType.PROVIDER_OF_SOCIAL_HOUSING,
            LegislativeCountry.WALES, null)).isEmpty();
        assertThat(ClaimTypeKeyMapper.keyFor(ClaimantType.COMMUNITY_LANDLORD,
            LegislativeCountry.ENGLAND, null)).isEmpty();
    }
}
