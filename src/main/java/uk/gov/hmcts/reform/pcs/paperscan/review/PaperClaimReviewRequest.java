package uk.gov.hmcts.reform.pcs.paperscan.review;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * What the caseworker confirmed or corrected when reviewing a paper claim. It is also the shape of the answers the
 * review starts with. Amounts are decimal strings in pounds, enum values are the names of the online claim's enums,
 * and the start date is an ISO date.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PaperClaimReviewRequest(
    Address propertyAddress,
    String legislativeCountry,
    Claimant claimant,
    List<Claimant> additionalClaimants,
    String claimantType,
    List<Defendant> defendants,
    Tenancy tenancy,
    Rent rent,
    DailyRate dailyRate,
    String arrearsTotal,
    List<String> grounds,
    String otherGroundDescription) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Claimant(String type, String firstName, String lastName, String organisationName) {

        public static final String PERSON = "PERSON";
        public static final String ORGANISATION = "ORGANISATION";
    }

    PaperClaimReviewRequest withClaimants(Claimant first, List<Claimant> others) {
        return new PaperClaimReviewRequest(propertyAddress, legislativeCountry, first, others, claimantType,
                                           defendants, tenancy, rent, dailyRate, arrearsTotal, grounds,
                                           otherGroundDescription);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Address(String addressLine1, String addressLine2, String addressLine3, String postTown,
                          String county, String postCode) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Defendant(Boolean nameKnown, String firstName, String lastName, Boolean addressKnown,
                            Boolean addressSameAsProperty, Address correspondenceAddress) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Tenancy(String type, String otherTypeDetails, String walesType, String walesOtherTypeDetails,
                          String startDate) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Rent(String amount, String frequency, String otherFrequency, String dailyCharge) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DailyRate(String onForm, Boolean perDayCorrect, String amended) {
    }
}
