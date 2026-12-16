package uk.gov.hmcts.reform.pcs.ccd.service.refdata;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory;

import static org.assertj.core.api.Assertions.assertThat;

class GroundsKeyMapperTest {

    @Test
    void shouldMapKnownGroundCodeToTypeKey() {
        assertThat(GroundsKeyMapper.groundsTypeKey(
            ClaimGroundCategory.ASSURED_DISCRETIONARY, "RENT_ARREARS_GROUND10", CombinedLicenceType.ASSURED_TENANCY))
            .contains("AAA3-grounds-038");
    }

    @Test
    void shouldMapIntroductoryOtherJourneyByTenancyTypeOnly() {
        assertThat(GroundsKeyMapper.groundsTypeKey(
            ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "ANTI_SOCIAL", CombinedLicenceType.OTHER))
            .contains("AAA3-grounds-010");
        // Not an OTHER tenancy -> not in the crosswalk -> no key
        assertThat(GroundsKeyMapper.groundsTypeKey(
            ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "ANTI_SOCIAL", CombinedLicenceType.INTRODUCTORY_TENANCY))
            .isEmpty();
    }

    @Test
    void shouldReturnEmptyForUnmappedGround() {
        assertThat(GroundsKeyMapper.groundsTypeKey(
            ClaimGroundCategory.ASSURED_DISCRETIONARY, "DOMESTIC_VIOLENCE_GROUND14A",
            CombinedLicenceType.ASSURED_TENANCY))
            .isEmpty();
    }

}
