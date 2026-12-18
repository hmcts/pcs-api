package uk.gov.hmcts.reform.pcs.paperscan.review;

import uk.gov.hmcts.ccd.sdk.api.HasLabel;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.service.DailyRentCalculator;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart.Option;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart.Options;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The choices the review offers, labelled as the online claim labels them.
 */
public final class PaperClaimOptions {

    static final Set<LegislativeCountry> SUPPORTED_COUNTRIES =
        EnumSet.of(LegislativeCountry.ENGLAND, LegislativeCountry.WALES);

    private PaperClaimOptions() {
    }

    public static Options all() {
        Map<String, List<Option>> claimantTypes = new LinkedHashMap<>();
        SUPPORTED_COUNTRIES.forEach(country -> claimantTypes.put(country.name(), Arrays.stream(ClaimantType.values())
            .filter(type -> type.isApplicableFor(country))
            .map(type -> new Option(type.name(), type.getLabel()))
            .toList()));

        Map<String, BigDecimal> divisors = new LinkedHashMap<>();
        for (RentPaymentFrequency frequency : RentPaymentFrequency.values()) {
            if (frequency != RentPaymentFrequency.OTHER) {
                divisors.put(frequency.name(), DailyRentCalculator.divisor(frequency));
            }
        }

        return new Options(claimantTypes, options(TenancyLicenceType.values()),
                           options(OccupationLicenceTypeWales.values()), options(RentPaymentFrequency.values()),
                           divisors);
    }

    private static <E extends Enum<E> & HasLabel> List<Option> options(E[] values) {
        return Arrays.stream(values).map(value -> new Option(value.name(), value.getLabel())).toList();
    }
}
