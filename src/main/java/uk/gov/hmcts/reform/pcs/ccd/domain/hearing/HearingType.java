package uk.gov.hmcts.reform.pcs.ccd.domain.hearing;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;

import java.util.Arrays;
import java.util.Optional;

/**
 * Hearing type.
 *
 * <p>This enum is the single, central mapping between the legacy stored {@code hearing.type} value and
 * its Master Reference Data (MRD) key written to {@code hearing.hearing_type_key} (the {@code hearing_type}
 * reference-data cache table, category {@code hearingType}).
 *
 * <p>The {@code mrdKey} values are the real MRD keys for service AAA3 (category {@code HearingType}),
 * as already seeded in the {@code hearing_type} table (migration V038), except where noted. The same
 * keys are used in the test seed data.
 */
@AllArgsConstructor
@Getter
public enum HearingType implements HasLabel {
    POSSESSION("Possession first hearing", "AAA3-FPH"),
    APPLICATION("Application hearing", "AAA3-APP"),
    ADJOURNED("Adjourned first hearing", "AAA3-AFP"),
    // TODO(HDPI-8826): no "Other" hearing type exists in the AAA3 HearingType catalogue
    // — placeholder kept until DA confirms which key to use.
    OTHER("Other", "TODO-hearingType-OTHER");

    private final String label;
    private final String mrdKey;

    /**
     * Resolves the hearing type from a stored MRD key, returning empty when the key is null/blank or
     * unknown (so callers can fall back to the legacy column).
     */
    public static Optional<HearingType> fromMrdKey(String mrdKey) {
        if (mrdKey == null || mrdKey.isBlank()) {
            return Optional.empty();
        }
        return Arrays.stream(values())
            .filter(value -> value.mrdKey.equals(mrdKey))
            .findFirst();
    }
}
