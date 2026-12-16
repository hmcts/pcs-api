package uk.gov.hmcts.reform.pcs.ccd.domain.hearing;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HearingTypeTest {

    @Test
    void shouldUseExpectedLabels() {
        assertThat(HearingType.POSSESSION.getLabel()).isEqualTo("Possession first hearing");
        assertThat(HearingType.APPLICATION.getLabel()).isEqualTo("Application hearing");
        assertThat(HearingType.ADJOURNED.getLabel()).isEqualTo("Adjourned first hearing");
        assertThat(HearingType.OTHER.getLabel()).isEqualTo("Other");
    }

    @Test
    void shouldHaveNoMrdKeyForOther() {
        // MRD has no "Other" hearing type, and hearing_type_key only accepts keys in hearing_type
        assertThat(HearingType.OTHER.getMrdKey()).isNull();
    }

    @Test
    void shouldResolveAKnownKeyWithoutFailingOnTypesThatHaveNone() {
        assertThat(HearingType.fromMrdKey("AAA3-FPH")).contains(HearingType.POSSESSION);
        assertThat(HearingType.fromMrdKey("AAA3-UNKNOWN")).isEmpty();
        assertThat(HearingType.fromMrdKey(null)).isEmpty();
    }
}
