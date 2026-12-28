package uk.gov.hmcts.reform.pcs.paperscan.review;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * What the caseworker confirmed or corrected when reviewing a paper claim. It is also the shape of the answers the
 * review starts with. Amounts are decimal strings in pounds, enum values are the names of the online claim's enums,
 * the start date and the date the statement of truth was signed are ISO dates.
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
    String otherGroundDescription,
    Fees fees,
    StatementOfTruth statementOfTruth) {

    public PaperClaimReviewRequest(Address propertyAddress, String legislativeCountry, Claimant claimant,
                                   List<Claimant> additionalClaimants, String claimantType,
                                   List<Defendant> defendants, Tenancy tenancy, Rent rent, DailyRate dailyRate,
                                   String arrearsTotal, List<String> grounds, String otherGroundDescription) {
        this(propertyAddress, legislativeCountry, claimant, additionalClaimants, claimantType, defendants, tenancy,
             rent, dailyRate, arrearsTotal, grounds, otherGroundDescription, null, null);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Claimant(String type, String firstName, String lastName, String organisationName) {

        public static final String PERSON = "PERSON";
        public static final String ORGANISATION = "ORGANISATION";
    }

    PaperClaimReviewRequest withClaimants(Claimant first, List<Claimant> others) {
        return new PaperClaimReviewRequest(propertyAddress, legislativeCountry, first, others, claimantType,
                                           defendants, tenancy, rent, dailyRate, arrearsTotal, grounds,
                                           otherGroundDescription, fees, statementOfTruth);
    }

    public PaperClaimReviewRequest withFeesAndStatementOfTruth(Fees newFees, StatementOfTruth newStatementOfTruth) {
        return new PaperClaimReviewRequest(propertyAddress, legislativeCountry, claimant, additionalClaimants,
                                           claimantType, defendants, tenancy, rent, dailyRate, arrearsTotal, grounds,
                                           otherGroundDescription, newFees, newStatementOfTruth);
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

    /**
     * How the court fee is paid. Either a reason payment is not included, or a payment method. The Help with Fees
     * reference goes with {@code HWF_ONLINE}, the explanation with {@code OTHER}, and the fee account number and
     * reference with the {@code PBA} method.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Fees(String notIncludedReason, String helpWithFeesReference, String otherReason,
                       String paymentMethod, String accountNumber, String reference) {
    }

    /**
     * The statement of truth. {@code completedBy} is a name of the online claim's statement of truth, and
     * {@code agreement} the agreement it ticks: {@code BELIEVE_TRUE} for the claimant and {@code AGREED} for the
     * claimant's legal representative. A firm is for the legal representative.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StatementOfTruth(String completedBy, String agreement, String fullName, String position,
                                   String firmName, String dateSigned) {
    }
}
